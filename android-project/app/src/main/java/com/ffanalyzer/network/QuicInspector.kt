package com.ffanalyzer.network

/**
 * Identifies QUIC long-header packets (Initial / Handshake / 0-RTT / Retry) and reports the
 * negotiated version plus connection id length. QUIC payloads are encrypted from the first
 * byte, so no hostname or content can be derived from them.
 */
data class QuicInfo(
    val version: String,
    val versionNumber: Long,
    val packetType: String,
    val destinationConnectionIdLength: Int
)

object QuicInspector {

    private const val VERSION_1 = 0x00000001L
    private const val VERSION_2 = 0x6B3343CFL

    fun inspect(buffer: ByteArray, offset: Int, length: Int): QuicInfo? {
        if (length < 7 || offset < 0 || offset + 7 > buffer.size) return null
        val first = buffer[offset].toInt() and 0xFF
        if ((first and 0x80) == 0) return null
        if ((first and 0x40) == 0) return null

        val version = readU32(buffer, offset + 1)
        val dcidLength = buffer[offset + 5].toInt() and 0xFF
        if (dcidLength > 20) return null
        if (offset + 6 + dcidLength > buffer.size) return null

        val typeBits = (first shr 4) and 0x03
        val packetType = when (version) {
            VERSION_1 -> listOf("Initial", "0-RTT", "Handshake", "Retry")[typeBits]
            VERSION_2 -> listOf("Retry", "Initial", "0-RTT", "Handshake")[typeBits]
            0L -> "Version Negotiation"
            else -> "Long header"
        }

        return QuicInfo(
            version = versionLabel(version),
            versionNumber = version,
            packetType = packetType,
            destinationConnectionIdLength = dcidLength
        )
    }

    private fun versionLabel(version: Long): String = when (version) {
        0L -> "Version Negotiation"
        VERSION_1 -> "QUIC v1"
        VERSION_2 -> "QUIC v2"
        else -> "QUIC 0x" + java.lang.Long.toHexString(version)
    }

    private fun readU32(buffer: ByteArray, offset: Int): Long =
        ((buffer[offset].toLong() and 0xFF) shl 24) or
            ((buffer[offset + 1].toLong() and 0xFF) shl 16) or
            ((buffer[offset + 2].toLong() and 0xFF) shl 8) or
            (buffer[offset + 3].toLong() and 0xFF)
}
