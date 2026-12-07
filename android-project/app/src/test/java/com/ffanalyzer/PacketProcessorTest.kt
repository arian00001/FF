package com.ffanalyzer

import com.ffanalyzer.network.DnsObserver
import com.ffanalyzer.network.PacketProcessor
import com.ffanalyzer.network.TransportProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketProcessorTest {

    @Test
    fun parsesIpv4TcpSynPacketMetadata() {
        val packet = byteArrayOf(
            0x45, 0x00, 0x00, 0x28, 0x00, 0x01, 0x40, 0x00, 0x40, 0x06, 0x00, 0x00,
            10, 88, 0, 2,
            203.toByte(), 0, 113, 10,
            0xD4.toByte(), 0x31, 0x01, 0xBB.toByte(),
            0x00, 0x00, 0x00, 0x01,
            0x00, 0x00, 0x00, 0x00,
            0x50, 0x02, 0xFA.toByte(), 0xF0.toByte(),
            0x00, 0x00, 0x00, 0x00
        )

        val meta = PacketProcessor.parse(packet, packet.size)
        assertNotNull(meta)
        assertEquals(4, meta!!.ipVersion)
        assertEquals("10.88.0.2", meta.sourceIp)
        assertEquals("203.0.113.10", meta.destinationIp)
        assertEquals(54321, meta.sourcePort)
        assertEquals(443, meta.destinationPort)
        assertEquals(TransportProtocol.TCP, meta.protocol)
        assertTrue(meta.isSyn)
    }

    @Test
    fun handlesFragmentedIpv4PacketSafely() {
        // Non-initial IPv4 fragment (offset > 0: 0x00 0x05)
        val packet = byteArrayOf(
            0x45, 0x00, 0x00, 0x20, 0x00, 0x01, 0x00, 0x05, 0x40, 0x11, 0x00, 0x00,
            10, 88, 0, 2,
            203.toByte(), 0, 113, 10,
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0A, 0x0B, 0x0C
        )
        val meta = PacketProcessor.parse(packet, packet.size)
        assertNotNull(meta)
        assertTrue(meta!!.isFragmented)
        assertEquals(TransportProtocol.UDP, meta.protocol)
        assertEquals(0, meta.destinationPort)
    }

    @Test
    fun parsesDnsResponseARecordAndRcode() {
        val observer = DnsObserver()
        val dnsPayload = byteArrayOf(
            0x12, 0x34, 0x81.toByte(), 0x80.toByte(),
            0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00,
            0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
            0x04, 't'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(),
            0x00, 0x00, 0x01, 0x00, 0x01,
            0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01,
            0x00, 0x00, 0x00, 0x3C, 0x00, 0x04,
            203.toByte(), 0, 113, 10
        )

        val mappings = observer.observeDnsPacket(dnsPayload, 1_000_000L)
        assertEquals(1, mappings.size)
        assertEquals("example.test", mappings[0].domain)
        assertEquals("203.0.113.10", mappings[0].resolvedIp)
        assertEquals("NOERROR", mappings[0].responseStatus)
        assertEquals("DIRECT_QUERY", observer.resolveDomainForIp("203.0.113.10", 1_001_000L)?.confidence)
    }

    @Test
    fun ignoresMalformedAndTruncatedPackets() {
        assertEquals(null, PacketProcessor.parse(byteArrayOf(0x45, 0x00), 2))
        assertEquals(null, PacketProcessor.parse(byteArrayOf(0x75, 0x00, 0x00, 0x14, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 20))
    }

    @Test
    fun parsesIpv6TcpAndNeverTreatsTlsClientHelloAsCleartextHttp() {
        // IPv6 40-byte header + 20-byte TCP header + 16-byte TLS ClientHello (0x16 0x03 0x01)
        val packet = ByteArray(76)
        packet[0] = 0x60 // IPv6
        packet[4] = 0x00; packet[5] = 36 // payload length = 36
        packet[6] = 6 // Next header = TCP
        // src ::1, dst 2001:db8::1
        packet[23] = 1
        packet[24] = 0x20; packet[25] = 0x01; packet[26] = 0x0d; packet[27] = 0xb8.toByte(); packet[39] = 1
        // TCP src port 50000, dst port 8080, dataOffset 5 (20 bytes), SYN+ACK
        packet[40] = 0xC3.toByte(); packet[41] = 0x50
        packet[42] = 0x1F; packet[43] = 0x90.toByte()
        packet[52] = 0x50
        packet[53] = 0x12
        // TLS handshake record header 0x16 0x03 0x01
        packet[60] = 0x16; packet[61] = 0x03; packet[62] = 0x01

        val meta = PacketProcessor.parse(packet, packet.size)
        assertNotNull(meta)
        assertEquals(6, meta!!.ipVersion)
        assertEquals(8080, meta.destinationPort)
        assertEquals(TransportProtocol.TCP, meta.protocol)
        assertEquals(null, meta.cleartextHttp)
    }

    @Test
    fun recordsDnsNxdomainResponseStatus() {
        val observer = DnsObserver()
        val nxDomainPayload = byteArrayOf(
            0x12, 0x35, 0x81.toByte(), 0x83.toByte(), // RCODE = 3 (NXDOMAIN)
            0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x07, 'm'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte(), 's'.code.toByte(), 'i'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(),
            0x04, 't'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(),
            0x00, 0x00, 0x01, 0x00, 0x01
        )
        val mappings = observer.observeDnsPacket(nxDomainPayload, 2_000_000L)
        assertEquals(1, mappings.size)
        assertEquals("missing.test", mappings[0].domain)
        assertEquals("NXDOMAIN", mappings[0].responseStatus)
    }
}
