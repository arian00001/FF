package com.ffanalyzer

import com.ffanalyzer.network.CleartextHttpObservation
import com.ffanalyzer.network.ObservationConfidence
import com.ffanalyzer.network.PacketProcessor
import com.ffanalyzer.network.QuicInspector
import com.ffanalyzer.network.TlsHelloParser
import com.ffanalyzer.network.TrafficClassifier
import com.ffanalyzer.network.TransportProtocol
import org.junit.Assert.assertEquals
import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the protocol layer against byte-exact synthetic frames, so the classification
 * claims are testable without a device.
 */
class ProtocolParsersTest {

    private fun clientHello(host: String, alpn: String): ByteArray {
        val extensions = mutableListOf<Byte>()
        fun e8(v: Int) = extensions.add((v and 0xFF).toByte())
        fun e16(v: Int) { e8(v shr 8); e8(v) }

        e16(0x0000)
        val hostBytes = host.toByteArray(Charsets.US_ASCII)
        e16(1 + 2 + hostBytes.size + 2)
        e16(1 + 2 + hostBytes.size)
        e8(0)
        e16(hostBytes.size)
        hostBytes.forEach { extensions.add(it) }

        e16(0x0010)
        val alpnBytes = alpn.toByteArray(Charsets.US_ASCII)
        e16(1 + alpnBytes.size + 2)
        e16(1 + alpnBytes.size)
        e8(alpnBytes.size)
        alpnBytes.forEach { extensions.add(it) }

        e16(0x002B)
        e16(3)
        e8(2)
        e16(0x0304)

        val body = mutableListOf<Byte>()
        fun b8(v: Int) = body.add((v and 0xFF).toByte())
        fun b16(v: Int) { b8(v shr 8); b8(v) }
        b16(0x0303)
        repeat(32) { b8(0x11) }
        b8(0)
        b16(2)
        b16(0x1301)
        b8(1)
        b8(0)
        b16(extensions.size)
        extensions.forEach { body.add(it) }

        val record = mutableListOf<Byte>()
        record.add(0x16.toByte())
        record.add(0x03.toByte())
        record.add(0x01.toByte())
        val handshakeLength = body.size + 4
        record.add((handshakeLength shr 8).toByte())
        record.add((handshakeLength and 0xFF).toByte())
        record.add(0x01.toByte())
        record.add(((body.size shr 16) and 0xFF).toByte())
        record.add(((body.size shr 8) and 0xFF).toByte())
        record.add((body.size and 0xFF).toByte())
        body.forEach { record.add(it) }
        return record.toByteArray()
    }

    private fun ipv4Tcp(destinationPort: Int, payload: ByteArray): ByteArray {
        val packet = ByteArray(40 + payload.size)
        packet[0] = 0x45
        packet[2] = ((packet.size shr 8) and 0xFF).toByte()
        packet[3] = (packet.size and 0xFF).toByte()
        packet[8] = 0x40
        packet[9] = 6
        packet[12] = 10; packet[13] = 88; packet[15] = 2
        packet[16] = 203.toByte(); packet[17] = 0; packet[18] = 113; packet[19] = 10
        packet[20] = 0xD4.toByte(); packet[21] = 0x31
        packet[22] = ((destinationPort shr 8) and 0xFF).toByte()
        packet[23] = (destinationPort and 0xFF).toByte()
        packet[32] = 0x50
        packet[33] = 0x18
        payload.copyInto(packet, 40)
        return packet
    }

    @Test
    fun extractsSniAndAlpnFromClientHello() {
        val hello = clientHello("api.example.test", "h2")
        val info = TlsHelloParser.parseClientHello(hello, 0, hello.size)
        assertNotNull(info)
        assertEquals("api.example.test", info!!.serverName)
        assertTrue(info.alpnProtocols.contains("h2"))
        assertEquals("TLS 1.3", info.tlsVersion)
    }

    @Test
    fun tlsFlowIsClassifiedAsEncryptedNotReadable() {
        val hello = clientHello("api.example.test", "h2")
        val meta = PacketProcessor.parse(ipv4Tcp(443, hello), 40 + hello.size)
        assertNotNull(meta)
        assertEquals(TransportProtocol.TCP, meta!!.protocol)
        assertEquals("api.example.test", meta.tls?.serverName)
        assertNull(meta.cleartextHttp)
        assertEquals("TLS", meta.classification?.category)
        assertEquals(ObservationConfidence.HIGH, meta.classification?.confidence)
        assertFalse(meta.classification!!.contentVisible)
    }

    @Test
    fun cleartextHttpRequestIsMarkedVisible() {
        val body = ("GET /v1/ping HTTP/1.1" + "\r\n" + "Host: api.example.test" + "\r\n" + "\r\n")
            .toByteArray(Charsets.US_ASCII)
        val meta = PacketProcessor.parse(ipv4Tcp(8080, body), 40 + body.size)
        assertNotNull(meta)
        assertEquals("HTTP", meta!!.classification?.category)
        assertTrue(meta.classification!!.contentVisible)
        assertEquals("GET", meta.cleartextHttp?.method)
    }

    @Test
    fun identifiesQuicVersionOneInitialPacket() {
        val packet = ByteArray(40)
        packet[0] = 0xC0.toByte()
        packet[4] = 0x01
        packet[5] = 8
        val info = QuicInspector.inspect(packet, 0, packet.size)
        assertNotNull(info)
        assertEquals("QUIC v1", info!!.version)
        assertEquals("Initial", info.packetType)
        assertEquals(8, info.destinationConnectionIdLength)
    }

    @Test
    fun classifierNeverReportsContentForQuic() {
        val packet = ByteArray(40)
        packet[0] = 0xC0.toByte()
        packet[4] = 0x01
        packet[5] = 8
        val quic = QuicInspector.inspect(packet, 0, packet.size)
        val result = TrafficClassifier.classify(
            protocol = TransportProtocol.UDP,
            sourcePort = 52000,
            destinationPort = 443,
            tls = null,
            quic = quic,
            http = null,
            payloadLength = 1200
        )
        assertEquals("QUIC", result.category)
        assertFalse(result.contentVisible)
    }

    @Test
    fun classifierKeepsDnsVisible() {
        val result = TrafficClassifier.classify(
            protocol = TransportProtocol.UDP,
            sourcePort = 53000,
            destinationPort = 53,
            tls = null,
            quic = null,
            http = null,
            payloadLength = 48
        )
        assertEquals("DNS", result.category)
        assertTrue(result.contentVisible)
    }

    @Test
    fun ipv6UdpResponseCarriesValidChecksum() {
        val payload = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val packet = PacketProcessor.buildIpv6UdpResponse(
            srcIp = InetAddress.getByName("2001:db8::1"),
            dstIp = InetAddress.getByName("2001:db8::2"),
            srcPort = 53,
            dstPort = 53000,
            payload = payload
        )
        assertEquals(0x60, packet[0].toInt() and 0xF0)
        assertEquals(17, packet[6].toInt() and 0xFF)
        assertEquals(40 + 8 + payload.size, packet.size)

        val udpLength = 8 + payload.size
        val pseudo = ByteArray(40 + udpLength)
        System.arraycopy(packet, 8, pseudo, 0, 32)
        pseudo[32] = ((udpLength shr 24) and 0xFF).toByte()
        pseudo[33] = ((udpLength shr 16) and 0xFF).toByte()
        pseudo[34] = ((udpLength shr 8) and 0xFF).toByte()
        pseudo[35] = (udpLength and 0xFF).toByte()
        pseudo[39] = 17
        System.arraycopy(packet, 40, pseudo, 40, udpLength)
        assertEquals(0, PacketProcessor.computeChecksum(pseudo, 0, pseudo.size))
    }

    @Test
    fun httpObservationRequiresExplicitFields() {
        val observation = CleartextHttpObservation(
            isRequest = true,
            method = "POST",
            path = "/v1/score",
            host = "api.example.test",
            statusCode = null,
            contentType = null
        )
        val result = TrafficClassifier.classify(
            protocol = TransportProtocol.TCP,
            sourcePort = 52000,
            destinationPort = 80,
            tls = null,
            quic = null,
            http = observation,
            payloadLength = 220
        )
        assertEquals("HTTP", result.category)
        assertTrue(result.contentVisible)
    }
}
