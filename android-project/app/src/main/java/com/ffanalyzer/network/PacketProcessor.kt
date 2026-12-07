package com.ffanalyzer.network

import java.net.InetAddress
import java.nio.ByteBuffer

enum class TransportProtocol {
    TCP,
    UDP,
    OTHER
}

data class CleartextHttpObservation(
    val isRequest: Boolean,
    val method: String?,
    val path: String?,
    val host: String?,
    val statusCode: Int?,
    val contentType: String?
)

data class ParsedPacketMetadata(
    val ipVersion: Int,
    val sourceIp: String,
    val destinationIp: String,
    val sourcePort: Int,
    val destinationPort: Int,
    val protocol: TransportProtocol,
    val totalLength: Int,
    val payloadOffset: Int,
    val payloadLength: Int,
    val tcpFlags: Int,
    val tcpSeqNum: Long,
    val isSyn: Boolean,
    val isAck: Boolean,
    val isFin: Boolean,
    val isRst: Boolean,
    val isFragmented: Boolean,
    val dnsPayload: ByteArray?,
    val cleartextHttp: CleartextHttpObservation?,
    val tls: TlsHelloInfo? = null,
    val quic: QuicInfo? = null,
    val classification: TrafficClassification? = null
) {
    val isDnsTraffic: Boolean
        get() = protocol == TransportProtocol.UDP && (destinationPort == 53 || sourcePort == 53)
}

/**
 * Pure Kotlin IPv4/IPv6 + TCP/UDP header metadata parser.
 * Safely handles fragmented IPv4 packets, IPv6 extension headers, and unsupported protocols.
 * Never decrypts or inspects TLS application payloads; only extracts L3/L4 headers,
 * unencrypted UDP/53 DNS payloads, and legitimately cleartext HTTP/1.x headers on non-TLS ports.
 */
object PacketProcessor {

    private const val PROTO_TCP = 6
    private const val PROTO_UDP = 17
    private val IPV6_EXT_HEADERS = setOf(0, 43, 44, 60)
    private val HTTP_METHODS = setOf("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS")

    fun parse(packet: ByteArray, length: Int): ParsedPacketMetadata? {
        if (length < 20 || packet.size < length) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        return when (version) {
            4 -> parseIpv4(packet, length)
            6 -> parseIpv6(packet, length)
            else -> null
        }
    }

    private fun parseIpv4(packet: ByteArray, length: Int): ParsedPacketMetadata? {
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl) return null

        val totalLen = (((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF))
            .coerceAtMost(length)
        val flagsAndOffset = readUInt16(packet, 6)
        val moreFragments = (flagsAndOffset and 0x2000) != 0
        val fragmentOffset = flagsAndOffset and 0x1FFF
        val isFragmented = moreFragments || fragmentOffset > 0

        val protoNum = packet[9].toInt() and 0xFF
        val srcIp = InetAddress.getByAddress(packet.copyOfRange(12, 16)).hostAddress ?: return null
        val dstIp = InetAddress.getByAddress(packet.copyOfRange(16, 20)).hostAddress ?: return null

        // Non-initial IPv4 fragments do not carry L4 port headers
        if (fragmentOffset > 0) {
            return ParsedPacketMetadata(
                ipVersion = 4,
                sourceIp = srcIp,
                destinationIp = dstIp,
                sourcePort = 0,
                destinationPort = 0,
                protocol = when (protoNum) {
                    PROTO_TCP -> TransportProtocol.TCP
                    PROTO_UDP -> TransportProtocol.UDP
                    else -> TransportProtocol.OTHER
                },
                totalLength = totalLen,
                payloadOffset = ihl,
                payloadLength = (totalLen - ihl).coerceAtLeast(0),
                tcpFlags = 0,
                tcpSeqNum = 0L,
                isSyn = false,
                isAck = false,
                isFin = false,
                isRst = false,
                isFragmented = true,
                dnsPayload = null,
                cleartextHttp = null
            )
        }

        return parseTransport(
            ipVersion = 4,
            packet = packet,
            totalLen = totalLen,
            transportOffset = ihl,
            protoNum = protoNum,
            srcIp = srcIp,
            dstIp = dstIp,
            isFragmented = isFragmented
        )
    }

    private fun parseIpv6(packet: ByteArray, length: Int): ParsedPacketMetadata? {
        val ipv6HeaderLen = 40
        if (length < ipv6HeaderLen) return null

        val payloadLen = readUInt16(packet, 4)
        var nextHeader = packet[6].toInt() and 0xFF
        val totalLen = (ipv6HeaderLen + payloadLen).coerceAtMost(length)

        val srcIp = InetAddress.getByAddress(packet.copyOfRange(8, 24)).hostAddress ?: return null
        val dstIp = InetAddress.getByAddress(packet.copyOfRange(24, 40)).hostAddress ?: return null

        var offset = ipv6HeaderLen
        var isFragmented = false
        var extCount = 0

        while (IPV6_EXT_HEADERS.contains(nextHeader) && offset + 8 <= totalLen && extCount++ < 6) {
            if (nextHeader == 44) {
                isFragmented = true
                nextHeader = packet[offset].toInt() and 0xFF
                offset += 8
            } else {
                val hdrExtLen = ((packet[offset + 1].toInt() and 0xFF) + 1) * 8
                nextHeader = packet[offset].toInt() and 0xFF
                offset += hdrExtLen
            }
        }

        if (offset > totalLen) return null

        return parseTransport(
            ipVersion = 6,
            packet = packet,
            totalLen = totalLen,
            transportOffset = offset,
            protoNum = nextHeader,
            srcIp = srcIp,
            dstIp = dstIp,
            isFragmented = isFragmented
        )
    }

    private fun parseTransport(
        ipVersion: Int,
        packet: ByteArray,
        totalLen: Int,
        transportOffset: Int,
        protoNum: Int,
        srcIp: String,
        dstIp: String,
        isFragmented: Boolean
    ): ParsedPacketMetadata? {
        return when (protoNum) {
            PROTO_TCP -> {
                if (totalLen < transportOffset + 20) return null
                val srcPort = readUInt16(packet, transportOffset)
                val dstPort = readUInt16(packet, transportOffset + 2)
                val seqNum = readUInt32Unsigned(packet, transportOffset + 4)
                val dataOffset = ((packet[transportOffset + 12].toInt() ushr 4) and 0x0F) * 4
                if (dataOffset < 20 || totalLen < transportOffset + dataOffset) return null
                val flags = packet[transportOffset + 13].toInt() and 0xFF
                val payloadOffset = transportOffset + dataOffset
                val payloadLength = (totalLen - payloadOffset).coerceAtLeast(0)

                val httpObs = if (
                    payloadLength >= 16 &&
                    srcPort != 443 &&
                    dstPort != 443
                ) {
                    parseCleartextHttpHeader(packet, payloadOffset, payloadLength)
                } else {
                    null
                }

                // Only the unencrypted handshake fields are read here. Encrypted TLS
                // application data is never parsed.
                val tlsInfo = if (payloadLength >= 9) {
                    TlsHelloParser.parseClientHello(packet, payloadOffset, payloadLength)
                } else {
                    null
                }

                val classification = TrafficClassifier.classify(
                    protocol = TransportProtocol.TCP,
                    sourcePort = srcPort,
                    destinationPort = dstPort,
                    tls = tlsInfo,
                    quic = null,
                    http = httpObs,
                    payloadLength = payloadLength
                )

                ParsedPacketMetadata(
                    ipVersion = ipVersion,
                    sourceIp = srcIp,
                    destinationIp = dstIp,
                    sourcePort = srcPort,
                    destinationPort = dstPort,
                    protocol = TransportProtocol.TCP,
                    totalLength = totalLen,
                    payloadOffset = payloadOffset,
                    payloadLength = payloadLength,
                    tcpFlags = flags,
                    tcpSeqNum = seqNum,
                    isSyn = (flags and 0x02) != 0,
                    isAck = (flags and 0x10) != 0,
                    isFin = (flags and 0x01) != 0,
                    isRst = (flags and 0x04) != 0,
                    isFragmented = isFragmented,
                    dnsPayload = null,
                    cleartextHttp = httpObs,
                    tls = tlsInfo,
                    quic = null,
                    classification = classification
                )
            }

            PROTO_UDP -> {
                if (totalLen < transportOffset + 8) return null
                val srcPort = readUInt16(packet, transportOffset)
                val dstPort = readUInt16(packet, transportOffset + 2)
                val udpLen = readUInt16(packet, transportOffset + 4)
                val payloadOffset = transportOffset + 8
                val payloadLength = (udpLen - 8).coerceAtLeast(0)
                    .coerceAtMost((totalLen - payloadOffset).coerceAtLeast(0))

                val dnsBytes = if ((srcPort == 53 || dstPort == 53) && payloadLength >= 12) {
                    packet.copyOfRange(payloadOffset, payloadOffset + payloadLength)
                } else {
                    null
                }

                val quicInfo = if (payloadLength >= 7 && dnsBytes == null) {
                    QuicInspector.inspect(packet, payloadOffset, payloadLength)
                } else {
                    null
                }

                val classification = TrafficClassifier.classify(
                    protocol = TransportProtocol.UDP,
                    sourcePort = srcPort,
                    destinationPort = dstPort,
                    tls = null,
                    quic = quicInfo,
                    http = null,
                    payloadLength = payloadLength
                )

                ParsedPacketMetadata(
                    ipVersion = ipVersion,
                    sourceIp = srcIp,
                    destinationIp = dstIp,
                    sourcePort = srcPort,
                    destinationPort = dstPort,
                    protocol = TransportProtocol.UDP,
                    totalLength = totalLen,
                    payloadOffset = payloadOffset,
                    payloadLength = payloadLength,
                    tcpFlags = 0,
                    tcpSeqNum = 0L,
                    isSyn = false,
                    isAck = false,
                    isFin = false,
                    isRst = false,
                    isFragmented = isFragmented,
                    dnsPayload = dnsBytes,
                    cleartextHttp = null,
                    tls = null,
                    quic = quicInfo,
                    classification = classification
                )
            }

            else -> ParsedPacketMetadata(
                ipVersion = ipVersion,
                sourceIp = srcIp,
                destinationIp = dstIp,
                sourcePort = 0,
                destinationPort = 0,
                protocol = TransportProtocol.OTHER,
                totalLength = totalLen,
                payloadOffset = transportOffset,
                payloadLength = (totalLen - transportOffset).coerceAtLeast(0),
                tcpFlags = 0,
                tcpSeqNum = 0L,
                isSyn = false,
                isAck = false,
                isFin = false,
                isRst = false,
                isFragmented = isFragmented,
                dnsPayload = null,
                cleartextHttp = null
            )
        }
    }

    /**
     * Parses unencrypted HTTP/1.x request/status lines ONLY when present in cleartext
     * on non-TLS ports (e.g., local test server). Never inspects TLS ClientHello or encrypted bytes.
     */
    private fun parseCleartextHttpHeader(
        packet: ByteArray,
        offset: Int,
        length: Int
    ): CleartextHttpObservation? {
        // TLS handshake records start with 0x16 0x03; skip immediately
        if (packet[offset] == 0x16.toByte()) return null
        val previewLen = length.coerceAtMost(1024)
        val headerText = String(packet, offset, previewLen, Charsets.US_ASCII)
        val firstLineEnd = headerText.indexOf("\r\n")
        if (firstLineEnd <= 0) return null
        val firstLine = headerText.substring(0, firstLineEnd)
        val parts = firstLine.split(' ')
        if (parts.size < 2) return null

        val lines = headerText.split("\r\n")
        val hostHeader = lines.firstOrNull { it.startsWith("Host:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()
        val contentType = lines.firstOrNull { it.startsWith("Content-Type:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()

        if (HTTP_METHODS.contains(parts[0]) && parts.size >= 3 && parts[2].startsWith("HTTP/1.")) {
            return CleartextHttpObservation(
                isRequest = true,
                method = parts[0],
                path = parts[1],
                host = hostHeader,
                statusCode = null,
                contentType = contentType
            )
        }

        if (parts[0].startsWith("HTTP/1.")) {
            val code = parts[1].toIntOrNull() ?: return null
            return CleartextHttpObservation(
                isRequest = false,
                method = null,
                path = null,
                host = hostHeader,
                statusCode = code,
                contentType = contentType
            )
        }

        return null
    }

    fun buildIpv4UdpResponse(
        srcIp: InetAddress,
        dstIp: InetAddress,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val buffer = ByteBuffer.allocate(totalLen)

        buffer.put(0x45.toByte())
        buffer.put(0x00.toByte())
        buffer.putShort(totalLen.toShort())
        buffer.putShort(0.toShort())
        buffer.putShort(0x4000.toShort())
        buffer.put(64.toByte())
        buffer.put(PROTO_UDP.toByte())
        buffer.putShort(0.toShort())
        buffer.put(srcIp.address)
        buffer.put(dstIp.address)

        buffer.putShort(srcPort.toShort())
        buffer.putShort(dstPort.toShort())
        buffer.putShort((8 + payload.size).toShort())
        buffer.putShort(0.toShort())
        buffer.put(payload)

        val result = buffer.array()
        val ipChecksum = computeChecksum(result, 0, 20)
        result[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        result[11] = (ipChecksum and 0xFF).toByte()
        return result
    }

    /**
     * Builds the IPv6 UDP packet used to inject a resolver answer back into the tun.
     * Unlike IPv4, the UDP checksum is mandatory over IPv6, so it is computed over the
     * IPv6 pseudo-header plus the UDP header and payload.
     */
    fun buildIpv6UdpResponse(
        srcIp: InetAddress,
        dstIp: InetAddress,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLength = 8 + payload.size
        val buffer = ByteBuffer.allocate(40 + udpLength)

        buffer.put(0x60.toByte())
        buffer.put(0.toByte())
        buffer.put(0.toByte())
        buffer.put(0.toByte())
        buffer.putShort(udpLength.toShort())
        buffer.put(PROTO_UDP.toByte())
        buffer.put(64.toByte())
        buffer.put(srcIp.address)
        buffer.put(dstIp.address)

        buffer.putShort(srcPort.toShort())
        buffer.putShort(dstPort.toShort())
        buffer.putShort(udpLength.toShort())
        buffer.putShort(0.toShort())
        buffer.put(payload)

        val result = buffer.array()

        val pseudo = ByteBuffer.allocate(40 + udpLength)
        pseudo.put(srcIp.address)
        pseudo.put(dstIp.address)
        pseudo.putInt(udpLength)
        pseudo.put(0.toByte())
        pseudo.put(0.toByte())
        pseudo.put(0.toByte())
        pseudo.put(PROTO_UDP.toByte())
        pseudo.put(result, 40, udpLength)

        var checksum = computeChecksum(pseudo.array(), 0, pseudo.array().size)
        if (checksum == 0) checksum = 0xFFFF
        result[46] = ((checksum ushr 8) and 0xFF).toByte()
        result[47] = (checksum and 0xFF).toByte()
        return result
    }

    fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        var remaining = length
        while (remaining > 1) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
            remaining -= 2
        }
        if (remaining > 0) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun readUInt16(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun readUInt32Unsigned(data: ByteArray, offset: Int): Long {
        return ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)
    }
}
