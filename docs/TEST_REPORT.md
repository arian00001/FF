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

## Python backend suite

Run on 2026-12-07 with Python 3.11 and the dependencies from python_backend/requirements-test.txt.

Result: 27 passed, 0 failed, 9 not executed.

| Module | Tests | Result |
| --- | --- | --- |
| test_http.py | 4 | pass |
| test_http2.py | 2 | pass |
| test_tls.py | 3 | pass |
| test_json.py | 4 | pass |
| test_websocket.py | 4 | pass |
| test_protobuf.py | 2 | pass |
| test_redaction.py | 3 | pass |
| test_har.py | 5 | pass |
| test_api.py | 9 | not executed in this environment |

Two real defects were found by this run and fixed:

1. SNI decoding used the idna codec together with errors="replace", which that codec rejects, so a valid ClientHello raised UnicodeError. The parser now falls back to latin-1.
2. SQLAlchemy's asyncio extension needs the greenlet bridge, but the manifest listed SQLAlchemy without the asyncio extra, so every database-backed test failed at import. Both requirement files now use SQLAlchemy[asyncio].

Additional check: all 16 modules that do not touch the database import cleanly (parsers, analyzers, redaction, authorization, secret manager, prompt builder, Gemini engine, packet ingestion).

Not executed: tests/test_api.py covers the authorization gate, the full capture flow, metadata-only enforcement, the Gemini 503 path, the 409 for a session with no plaintext, the 401 for a non-local caller, the health payload and the HAR import endpoint (success plus junk rejection). The build sandbox refuses package installation, so the greenlet wheel could not be added there. They run with:

    cd python_backend && pip install -r requirements-test.txt && python -m pytest -q

No result is claimed for them until they run.

