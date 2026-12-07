# BUG_REPORT

Status legend: FIXED-BUILD (code changed, CI build and unit tests green), DEVICE-PENDING (needs a physical device run), NOT-IMPLEMENTED, BLOCKED.

| ID | File / class | Root cause | Reproduction | Fix | Test | Status |
| --- | --- | --- | --- | --- | --- | --- |
| BUG-01 | network/NetworkMonitorService.kt forwardUdpDatagram | Every relayed DNS answer is rebuilt as an IPv4 packet, even when the query arrived over IPv6 | Dual-stack app sends AAAA query to an IPv6 resolver; the injected answer is IPv4 and the kernel drops it, so resolution fails and the app shows a network error | Added PacketProcessor.buildIpv6UdpResponse with the mandatory IPv6 UDP checksum over the pseudo-header and select the builder by parsed.ipVersion | ProtocolParsersTest.ipv6UdpResponseHasValidChecksum | FIXED-BUILD |
| BUG-02 | network/ConnectionTracker.kt handleEvent | Each DNS packet is inserted as a new row, so retransmits and repeated queries duplicate records | Start capture, leave an app idle; dns_records repeats the same qname and IP | Signature qname+ip+rcode+type suppressed inside a 30 s window, duplicates counted in duplicateEventsPrevented | Device run: dns_records row count stops growing while diagnostics.dnsEventCount rises | FIXED-BUILD |
| BUG-03 | network/ConnectionTracker.kt handleEvent | ICMP and other non-TCP/UDP packets are written as connections with ports 0 | IPv6 multicast or ICMPv6 arrives; list shows OTHER rows with port 0 | Non TCP/UDP packets increment unsupportedPacketCount and are not persisted | Device run: unsupportedPacketCount rises, connection list stays clean | FIXED-BUILD |
| BUG-04 | network/NetworkMonitorService.kt onRevoke | stopMonitoring() sets STOPPED after PERMISSION_REQUIRED, so the UI never shows that Android revoked consent | Revoke the VPN in system settings | stopMonitoring() first, then set PERMISSION_REQUIRED | Manual: revoke while capturing, state reads Permission Required | FIXED-BUILD |
| BUG-05 | network/NetworkMonitorService.kt stopMonitoring | Session totals are read from liveMetrics, which the 1 s ticker updates, so the final row can miss the last second of traffic | Capture, generate traffic, stop within the same second | ConnectionTracker.currentTotals() reads the atomic counters directly | Compare last session totalUploadBytes with the last live value | FIXED-BUILD |
| BUG-06 | export/JsonExporter.kt, CsvExporter.kt | Exporters predate schema v4, so TLS SNI, ALPN, QUIC version, category and confidence are missing from exports | Export a session captured with v1.1.0 | Extend exporters with the v4 fields | Export a session and inspect the file | NOT-IMPLEMENTED |
| BUG-07 | python_backend/ | Directory does not exist | n/a | Build the FastAPI service from the PRD | pytest suite | NOT-IMPLEMENTED |
| BUG-08 | ai/gemini_engine.py | Does not exist, no API key storage | n/a | Add key input, secure storage, connection test, evidence-only prompts | Integration test | NOT-IMPLEMENTED |
| BUG-09 | root adapter | No root detection anywhere | n/a | Optional root diagnostics behind an explicit capability check | Device with and without root | NOT-IMPLEMENTED |
| BUG-10 | authorized API debugging mode | No OkHttp interceptor, no proxy capture module | n/a | Add a localhost proxy + interceptor for apps we own | Manual test with a debug build of an owned app | NOT-IMPLEMENTED |
| BUG-11 | Free Fire MAX device verification | Not performed; no device available in this environment | n/a | Run docs/DEVICE_TEST_PLAN.md on a phone | A-K matrix | BLOCKED |
| BUG-12 | Historical capture log validation | The PRD refers to a previous capture log; no such file exists in the repository | n/a | Re-capture with v1.1.0 and compare | n/a | BLOCKED |

## Explicit non-bugs (checked, no change made)

- IPv4 UDP checksum left at 0 in buildIpv4UdpResponse: legal for IPv4 (RFC 768 allows 0 meaning not computed).
- POST_NOTIFICATIONS denied: the foreground service still runs; the notification is hidden by the OS, not by a bug.
- domain = null rows: real consequence of DoH/DoT, cached DNS or CDN IP sharing. Reported as UNKNOWN with confidence, not invented.
