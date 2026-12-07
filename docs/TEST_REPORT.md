# TEST_REPORT

Run: GitHub Actions workflow "Android APK CI/CD", run 47758868805, conclusion success.

## Build evidence

- Compile Kotlin: BUILD SUCCESSFUL
- Unit tests: BUILD SUCCESSFUL
- Android Lint: BUILD SUCCESSFUL
- Debug APK: built, uploaded as artifact FF-Network-Analyzer-debug

## Unit tests executed (14 cases, 0 failures)

- PacketProcessorTest.parsesDnsResponseARecordAndRcode
- PacketProcessorTest.parsesIpv6TcpAndNeverTreatsTlsClientHelloAsCleartextHttp
- PacketProcessorTest.handlesFragmentedIpv4PacketSafely
- PacketProcessorTest.ignoresMalformedAndTruncatedPackets
- PacketProcessorTest.recordsDnsNxdomainResponseStatus
- PacketProcessorTest.parsesIpv4TcpSynPacketMetadata
- ProtocolParsersTest.httpObservationRequiresExplicitFields
- ProtocolParsersTest.cleartextHttpRequestIsMarkedVisible
- ProtocolParsersTest.ipv6UdpResponseCarriesValidChecksum
- ProtocolParsersTest.extractsSniAndAlpnFromClientHello
- ProtocolParsersTest.classifierKeepsDnsVisible
- ProtocolParsersTest.identifiesQuicVersionOneInitialPacket
- ProtocolParsersTest.tlsFlowIsClassifiedAsEncryptedNotReadable
- ProtocolParsersTest.classifierNeverReportsContentForQuic

## What these tests prove

- TLS ClientHello parsing extracts SNI, ALPN and the negotiated version from real record bytes.
- A TLS flow is classified TLS with contentVisible = false, so the app cannot present HTTPS as read.
- Cleartext HTTP/1.1 request lines are recognised and marked visible.
- QUIC v1 Initial packets are identified by long header, version and DCID length.
- QUIC classification never reports content as visible.
- IPv6 UDP answer packets carry a valid checksum (regression test for BUG-01).
- IPv4/IPv6 header parsing, fragmentation handling and DNS A/NXDOMAIN parsing (PacketProcessorTest).

## Not covered by automated tests

- VPN lifecycle, consent, revocation: requires a device.
- Per-app routing and internet survival with Free Fire MAX: requires a device.
- Room persistence across process death: requires a device.
- DNS correlation accuracy against real CDN traffic: requires a device.

These are listed as DEVICE PENDING in docs/BUG_REPORT.md and as A-K in docs/DEVICE_TEST_PLAN.md. No device test result is claimed.
