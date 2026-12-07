package com.ffanalyzer.network

enum class ObservationConfidence { HIGH, MEDIUM, LOW, UNKNOWN }

/**
 * Describes what was actually observed for a flow, so the UI can show honest confidence
 * instead of implying that encrypted payloads were read.
 */
data class TrafficClassification(
    val category: String,
    val applicationProtocol: String,
    val confidence: ObservationConfidence,
    val contentVisible: Boolean,
    val note: String?
)

object TrafficClassifier {

    private val TLS_PORTS = setOf(443, 8443, 9443)

    fun classify(
        protocol: TransportProtocol,
        sourcePort: Int,
        destinationPort: Int,
        tls: TlsHelloInfo?,
        quic: QuicInfo?,
        http: CleartextHttpObservation?,
        payloadLength: Int
    ): TrafficClassification {
        if (http != null) {
            return TrafficClassification(
                category = "HTTP",
                applicationProtocol = "http",
                confidence = ObservationConfidence.HIGH,
                contentVisible = true,
                note = "Cleartext HTTP/1.x request metadata observed."
            )
        }

        if (tls != null) {
            return TrafficClassification(
                category = "TLS",
                applicationProtocol = if (tls.alpnProtocols.contains("h2")) "h2" else "https",
                confidence = if (tls.serverName != null) ObservationConfidence.HIGH else ObservationConfidence.MEDIUM,
                contentVisible = false,
                note = if (tls.serverName != null) {
                    "Encrypted. SNI, ALPN and version are visible; payload is not."
                } else {
                    "Encrypted. ClientHello seen without SNI."
                }
            )
        }

        if (quic != null) {
            return TrafficClassification(
                category = "QUIC",
                applicationProtocol = "http3",
                confidence = ObservationConfidence.HIGH,
                contentVisible = false,
                note = "Encrypted QUIC long header. Version and connection id only."
            )
        }

        if (sourcePort == 53 || destinationPort == 53) {
            return TrafficClassification(
                category = "DNS",
                applicationProtocol = "dns",
                confidence = ObservationConfidence.HIGH,
                contentVisible = true,
                note = "Resolver query and response metadata."
            )
        }

        return when (protocol) {
            TransportProtocol.TCP -> TrafficClassification(
                category = "TCP",
                applicationProtocol = "tcp",
                confidence = if (TLS_PORTS.contains(destinationPort) || TLS_PORTS.contains(sourcePort)) {
                    ObservationConfidence.LOW
                } else {
                    ObservationConfidence.UNKNOWN
                },
                contentVisible = false,
                note = if (TLS_PORTS.contains(destinationPort)) {
                    "TLS port, but no ClientHello captured in this packet."
                } else {
                    "Encrypted or binary payload. Content not inspected."
                }
            )
            TransportProtocol.UDP -> TrafficClassification(
                category = "UDP",
                applicationProtocol = "udp",
                confidence = ObservationConfidence.UNKNOWN,
                contentVisible = false,
                note = "No plaintext protocol signature detected."
            )
            else -> TrafficClassification(
                category = "OTHER",
                applicationProtocol = "unknown",
                confidence = ObservationConfidence.UNKNOWN,
                contentVisible = false,
                note = "Unsupported transport."
            )
        }
    }
}
