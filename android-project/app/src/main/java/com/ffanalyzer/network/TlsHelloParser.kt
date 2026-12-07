package com.ffanalyzer.network

/**
 * Reads only the parts of a TLS handshake that travel in the clear: the record header,
 * the ClientHello version list and the SNI / ALPN extensions. Application data is never
 * decrypted and no certificate pinning is bypassed.
 */
data class TlsHelloInfo(
    val serverName: String?,
    val alpnProtocols: List<String>,
    val tlsVersion: String
)

object TlsHelloParser {

    fun parseClientHello(buffer: ByteArray, offset: Int, length: Int): TlsHelloInfo? {
        if (length < 9 || offset < 0) return null
        if (offset + length > buffer.size) return null
        if ((buffer[offset].toInt() and 0xFF) != 0x16) return null
        if ((buffer[offset + 1].toInt() and 0xFF) != 0x03) return null

        val recordLength = u16(buffer, offset + 3)
        if (recordLength < 4) return null
        val recordEnd = minOf(offset + 5 + recordLength, offset + length)

        var cursor = offset + 5
        if (cursor + 4 > recordEnd) return null
        if ((buffer[cursor].toInt() and 0xFF) != 0x01) return null

        val handshakeLength = u24(buffer, cursor + 1)
        cursor += 4
        val handshakeEnd = minOf(cursor + handshakeLength, recordEnd)
        if (cursor + 35 > handshakeEnd) return null

        val legacyVersion = u16(buffer, cursor)
        cursor += 34

        val sessionIdLength = buffer[cursor].toInt() and 0xFF
        cursor += 1 + sessionIdLength
        if (cursor + 2 > handshakeEnd) return null

        val cipherLength = u16(buffer, cursor)
        cursor += 2 + cipherLength
        if (cursor + 1 > handshakeEnd) return null

        val compressionLength = buffer[cursor].toInt() and 0xFF
        cursor += 1 + compressionLength

        var serverName: String? = null
        var alpn: List<String> = emptyList()
        var negotiatedVersion: Int? = null

        if (cursor + 2 <= handshakeEnd) {
            val extensionsLength = u16(buffer, cursor)
            cursor += 2
            val extensionsEnd = minOf(cursor + extensionsLength, handshakeEnd)
            while (cursor + 4 <= extensionsEnd) {
                val type = u16(buffer, cursor)
                val extLength = u16(buffer, cursor + 2)
                val body = cursor + 4
                if (body + extLength > extensionsEnd) break
                when (type) {
                    0x0000 -> serverName = parseServerName(buffer, body, extLength) ?: serverName
                    0x0010 -> alpn = parseAlpn(buffer, body, extLength)
                    0x002B -> negotiatedVersion = parseSupportedVersion(buffer, body, extLength)
                }
                cursor = body + extLength
            }
        }

        return TlsHelloInfo(
            serverName = serverName,
            alpnProtocols = alpn,
            tlsVersion = versionName(negotiatedVersion ?: legacyVersion)
        )
    }

    private fun parseServerName(buffer: ByteArray, offset: Int, length: Int): String? {
        if (length < 5) return null
        val listEnd = minOf(offset + 2 + u16(buffer, offset), offset + length)
        var cursor = offset + 2
        while (cursor + 3 <= listEnd) {
            val nameType = buffer[cursor].toInt() and 0xFF
            val nameLength = u16(buffer, cursor + 1)
            val nameStart = cursor + 3
            if (nameStart + nameLength > listEnd) return null
            if (nameType == 0 && nameLength in 1..255) {
                return String(buffer, nameStart, nameLength, Charsets.US_ASCII)
            }
            cursor = nameStart + nameLength
        }
        return null
    }

    private fun parseAlpn(buffer: ByteArray, offset: Int, length: Int): List<String> {
        if (length < 3) return emptyList()
        val listEnd = minOf(offset + 2 + u16(buffer, offset), offset + length)
        val protocols = mutableListOf<String>()
        var cursor = offset + 2
        while (cursor + 1 <= listEnd) {
            val itemLength = buffer[cursor].toInt() and 0xFF
            val start = cursor + 1
            if (start + itemLength > listEnd || itemLength == 0) break
            protocols.add(String(buffer, start, itemLength, Charsets.US_ASCII))
            cursor = start + itemLength
        }
        return protocols
    }

    private fun parseSupportedVersion(buffer: ByteArray, offset: Int, length: Int): Int? {
        if (length < 3) return null
        val count = buffer[offset].toInt() and 0xFF
        var best: Int? = null
        for (index in 0 until count) {
            val start = offset + 1 + index * 2
            if (start + 2 > offset + length) break
            val version = u16(buffer, start)
            if (best == null || version > best) best = version
        }
        return best
    }

    private fun versionName(version: Int): String = when (version) {
        0x0304 -> "TLS 1.3"
        0x0303 -> "TLS 1.2"
        0x0302 -> "TLS 1.1"
        0x0301 -> "TLS 1.0"
        else -> "TLS 0x" + Integer.toHexString(version)
    }

    private fun u16(buffer: ByteArray, offset: Int): Int =
        ((buffer[offset].toInt() and 0xFF) shl 8) or (buffer[offset + 1].toInt() and 0xFF)

    private fun u24(buffer: ByteArray, offset: Int): Int =
        ((buffer[offset].toInt() and 0xFF) shl 16) or
            ((buffer[offset + 1].toInt() and 0xFF) shl 8) or
            (buffer[offset + 2].toInt() and 0xFF)
}
