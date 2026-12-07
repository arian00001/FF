# Device test plan

A VpnService being connected proves nothing. Each row must be confirmed on a physical device.

| # | Test | Action | Pass condition |
| --- | --- | --- | --- |
| A | VPN consent | Start monitoring | System VPN dialog appears, then Monitoring state |
| B | Internet survives | Open the selected app and load a page | App works normally while monitoring is on |
| C | DNS capture | Launch the app | diagnostics.dnsEventCount increases, dns_records rows appear |
| D | Domain attribution | Wait for a background sync | connection rows show domain from DNS, dnsConfidence DIRECT_QUERY |
| E | Background connections | Leave app idle 60 s | New rows appear without user interaction |
| F | TCP flow | Any TCP traffic that enters the tunnel | protocol TCP, state SYN_SENT then ESTABLISHED |
| G | TLS metadata | Flow to port 443 with ClientHello in tunnel | tlsSni set, contentVisible false |
| H | QUIC metadata | Flow to UDP/443 | category QUIC, quicVersion set, contentVisible false |
| I | Cleartext HTTP | Request to a local http server on port 8080 | http_metadata row with method and path |
| J | Retention | Lower retention, restart | Sessions older than the window are gone |
| K | Runtime log | Force a parse failure | runtime_logs row and recentParsingErrors entry |

Record the diagnostics counters (packetCount, parsedPacketCount, unsupportedPacketCount, dnsEventCount, droppedPacketCount) before and after each test.
