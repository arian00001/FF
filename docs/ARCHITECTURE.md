# Architecture

## Pipeline

tun fd -> NetworkMonitorService.read loop -> PacketProcessor.parse -> ParsedPacketMetadata
  -> TlsHelloParser (TCP payload, ClientHello only)
  -> QuicInspector (UDP long header)
  -> TrafficClassifier (category + confidence + contentVisible)
  -> ConnectionTracker.submitPacket -> bounded channel -> single worker
  -> Room (connections, dns_records, http_metadata, runtime_logs)
  -> StateFlow<LiveTrafficMetrics> / StateFlow<CaptureDiagnostics> -> Compose UI + overlay

DNS datagrams are relayed: the service reads the datagram, sends it from a protected socket, and injects the resolver answer back into the tun as a synthesised IPv4/UDP packet, so the selected app keeps a working resolver while every query and answer is parsed locally.

## Observability matrix

| Traffic | Observed | Stored | Confidence |
| --- | --- | --- | --- |
| DNS query/answer | qname, qtype, rcode, TTL, resolved IP | yes | HIGH |
| TLS ClientHello | SNI, ALPN, TLS version | yes | HIGH |
| TLS application data | nothing | - | not readable |
| QUIC long header | version, packet type, DCID length | yes | HIGH |
| QUIC payload | nothing | - | not readable |
| Cleartext HTTP/1.x | method, host, path, status, content-type | yes | HIGH |
| TCP/UDP flow | 5-tuple, bytes, packets, state, owner UID | yes | flow only |

The UI must show contentVisible=false rows as metadata only. Nothing in this codebase invents endpoints, methods, status codes or byte counts.

## Storage

Room v4 adds traffic_category, application_protocol, tls_sni, alpn, tls_version, quic_version, observation_confidence, content_visible, observability_note to connections, plus runtime_logs. RetentionManager deletes sessions older than the window; the foreign key cascade removes their connections, DNS rows and HTTP metadata.

## Privacy

All rows stay in the app private database. No remote backend exists. Sensitive HTTP header values are never stored: only method, host, path, status and content-type are persisted.
