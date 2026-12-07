package com.ffanalyzer.network

import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

data class ObservedDnsMapping(
    val domain: String,
    val resolvedIp: String,
    val recordType: String,
    val ttlSeconds: Int,
    val responseStatus: String,
    val expiresAtMs: Long
)

data class DnsDomainLookupResult(
    val domain: String,
    val observedAtMs: Long,
    val confidence: String // "DIRECT_QUERY" or "CACHED_TTL"
)

/**
 * Observes unencrypted UDP/53 DNS questions and responses to correlate destination IPs
 * with queried domains and DNS response codes (RCODE) without any TLS interception.
 */
class DnsObserver {

    private data class CachedEntry(
        val domain: String,
        val observedAtMs: Long,
        val expiresAtMs: Long
    )

    private val ipToDomainCache = ConcurrentHashMap<String, CachedEntry>()

    fun observeDnsPacket(dnsPayload: ByteArray, nowMs: Long = System.currentTimeMillis()): List<ObservedDnsMapping> {
        if (dnsPayload.size < 12) return emptyList()

        val flags = readUInt16(dnsPayload, 2)
        val isResponse = (flags and 0x8000) != 0
        val rcode = flags and 0x000F
        val responseStatus = when (rcode) {
            0 -> "NOERROR"
            1 -> "FORMERR"
            2 -> "SERVFAIL"
            3 -> "NXDOMAIN"
            5 -> "REFUSED"
            else -> "RCODE_$rcode"
        }

        val qdCount = readUInt16(dnsPayload, 4)
        val anCount = readUInt16(dnsPayload, 6)

        if (!isResponse || qdCount == 0) {
            return emptyList()
        }

        var cursor = 12
        var firstQuestionDomain: String? = null

        for (i in 0 until qdCount) {
            val nameResult = readDnsName(dnsPayload, cursor) ?: return emptyList()
            if (i == 0) firstQuestionDomain = nameResult.name
            cursor = nameResult.nextOffset + 4
            if (cursor > dnsPayload.size) return emptyList()
        }

        val fallbackDomain = firstQuestionDomain ?: return emptyList()
        if (anCount == 0) {
            // Preserve NXDOMAIN / empty DNS response status cleanly
            return listOf(
                ObservedDnsMapping(
                    domain = fallbackDomain,
                    resolvedIp = "",
                    recordType = "QUERY",
                    ttlSeconds = 0,
                    responseStatus = responseStatus,
                    expiresAtMs = nowMs
                )
            )
        }

        val mappings = mutableListOf<ObservedDnsMapping>()

        for (i in 0 until anCount) {
            if (cursor >= dnsPayload.size) break
            val rrName = readDnsName(dnsPayload, cursor) ?: break
            cursor = rrName.nextOffset
            if (cursor + 10 > dnsPayload.size) break

            val type = readUInt16(dnsPayload, cursor)
            val rrClass = readUInt16(dnsPayload, cursor + 2)
            val ttl = readUInt32(dnsPayload, cursor + 4).coerceAtLeast(30)
            val rdLength = readUInt16(dnsPayload, cursor + 8)
            cursor += 10

            if (cursor + rdLength > dnsPayload.size) break

            if (rrClass == 1 && type == 1 && rdLength == 4) {
                val ipBytes = dnsPayload.copyOfRange(cursor, cursor + 4)
                val resolvedIp = InetAddress.getByAddress(ipBytes).hostAddress
                if (resolvedIp != null) {
                    val domainName = if (rrName.name.isNotBlank()) rrName.name else fallbackDomain
                    val expiresAt = nowMs + (ttl * 1000L)
                    ipToDomainCache[resolvedIp] = CachedEntry(domainName, nowMs, expiresAt)
                    mappings.add(
                        ObservedDnsMapping(
                            domain = domainName,
                            resolvedIp = resolvedIp,
                            recordType = "A",
                            ttlSeconds = ttl,
                            responseStatus = responseStatus,
                            expiresAtMs = expiresAt
                        )
                    )
                }
            } else if (rrClass == 1 && type == 28 && rdLength == 16) {
                val ipBytes = dnsPayload.copyOfRange(cursor, cursor + 16)
                val resolvedIp = InetAddress.getByAddress(ipBytes).hostAddress
                if (resolvedIp != null) {
                    val domainName = if (rrName.name.isNotBlank()) rrName.name else fallbackDomain
                    val expiresAt = nowMs + (ttl * 1000L)
                    ipToDomainCache[resolvedIp] = CachedEntry(domainName, nowMs, expiresAt)
                    mappings.add(
                        ObservedDnsMapping(
                            domain = domainName,
                            resolvedIp = resolvedIp,
                            recordType = "AAAA",
                            ttlSeconds = ttl,
                            responseStatus = responseStatus,
                            expiresAtMs = expiresAt
                        )
                    )
                }
            }
            cursor += rdLength
        }

        return mappings
    }

    fun resolveDomainForIp(ip: String, nowMs: Long = System.currentTimeMillis()): DnsDomainLookupResult? {
        val entry = ipToDomainCache[ip] ?: return null
        val confidence = if (nowMs <= entry.expiresAtMs && (nowMs - entry.observedAtMs) <= 5_000L) {
            "DIRECT_QUERY"
        } else {
            "CACHED_TTL"
        }
        return DnsDomainLookupResult(
            domain = entry.domain,
            observedAtMs = entry.observedAtMs,
            confidence = confidence
        )
    }

    fun clear() {
        ipToDomainCache.clear()
    }

    private data class DnsNameResult(val name: String, val nextOffset: Int)

    private fun readDnsName(buffer: ByteArray, startOffset: Int): DnsNameResult? {
        val labels = mutableListOf<String>()
        var offset = startOffset
        var jumped = false
        var nextOffsetAfterJump = startOffset
        var safetyCounter = 0

        while (offset < buffer.size && safetyCounter++ < 64) {
            val len = buffer[offset].toInt() and 0xFF
            if (len == 0) {
                if (!jumped) nextOffsetAfterJump = offset + 1
                return DnsNameResult(labels.joinToString("."), nextOffsetAfterJump)
            }
            if ((len and 0xC0) == 0xC0) {
                if (offset + 1 >= buffer.size) return null
                val pointer = ((len and 0x3F) shl 8) or (buffer[offset + 1].toInt() and 0xFF)
                if (!jumped) nextOffsetAfterJump = offset + 2
                jumped = true
                offset = pointer
            } else {
                val labelStart = offset + 1
                val labelEnd = labelStart + len
                if (labelEnd > buffer.size) return null
                labels.add(String(buffer, labelStart, len, Charsets.US_ASCII))
                offset = labelEnd
                if (!jumped) nextOffsetAfterJump = offset
            }
        }
        return null
    }

    private fun readUInt16(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun readUInt32(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }
}
