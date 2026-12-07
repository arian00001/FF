# Source audit (pre-change state)

Repository: arian00001/FF, module android-project, package com.ffanalyzer.

## What existed and was real

| Area | File | Verdict |
| --- | --- | --- |
| VpnService | network/NetworkMonitorService.kt | Real VpnService, addAllowedApplication, DNS-split routing, UDP relay through protect() |
| Packet parsing | network/PacketProcessor.kt | Real IPv4/IPv6, TCP/UDP header parsing, fragmentation flags, cleartext HTTP request-line parse |
| DNS | network/DnsObserver.kt | Real DNS message parse, A/AAAA/CNAME, TTL cache, rcode |
| Flow store | network/ConnectionTracker.kt | Real Room inserts, per-flow byte counters, UID attribution via ConnectivityManager |
| Database | database/ | Room v3, sessions/connections/dns/bookmarks/watchlist/http_metadata |
| Export | export/CsvExporter.kt, JsonExporter.kt | Real serializers over stored rows |
| Overlay | overlay/FloatingOverlayService.kt | Real foreground overlay bound to live metrics |

## Defects found

1. Full-tunnel routing dropped every TCP packet. The tunnel routed 0.0.0.0/0 while only UDP was forwarded, so the selected app lost connectivity. Fixed in 1.0.1 by routing only the resolvers.
2. No TLS inspection at all: TLS flows were labelled TCP with no SNI, ALPN or version.
3. No QUIC handling: UDP/443 was labelled plain UDP.
4. No classification or confidence model, so encrypted traffic could be read as if it were analysed.
5. No retention policy: sessions accumulated forever.
6. Runtime errors lived only in memory (recentParsingErrors) and disappeared on process death.
7. No automated protocol tests beyond a few packet fixtures.

## Not defects, but limits of non-root capture

A VPN without a userspace TCP/IP stack cannot terminate TCP connections. Forwarding TCP requires either a full stack (tun2socks class) or a proxy the app connects to voluntarily. This build therefore captures DNS for the selected app, and TCP/TLS/QUIC metadata for any traffic that enters the tunnel.
