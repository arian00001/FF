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

Result: 56 passed, 0 failed, 0 not executed.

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
| test_termux_export.py | 7 | pass |
| test_health.py | 7 | pass |
| test_analysis.py | 4 | pass |
| test_api.py | 11 | pass |

The whole suite now runs: installing SQLAlchemy[asyncio] brings the greenlet bridge, so the
database-backed API tests execute instead of being skipped.

Two real defects were found by the earlier run and fixed:

1. SNI decoding used the idna codec together with errors="replace", which that codec rejects, so a valid ClientHello raised UnicodeError. The parser now falls back to latin-1.
2. SQLAlchemy's asyncio extension needs the greenlet bridge, but the manifest listed SQLAlchemy without the asyncio extra, so every database-backed test failed at import. Both requirement files now use SQLAlchemy[asyncio].

Additional check: all 16 modules that do not touch the database import cleanly (parsers, analyzers, redaction, authorization, secret manager, prompt builder, Gemini engine, packet ingestion).

What the API suite now covers: the authorization gate, the full capture flow, metadata-only
enforcement, the Gemini 503 path, the 409 for a session with no plaintext, the 401 for a
non-local caller, the health payload, HAR import (success and junk rejection) and the Termux
export endpoint (all six files, path templating, 404 for an unknown session).

Run it with:

    cd python_backend && pip install -r requirements-test.txt && python -m pytest -q

## New coverage added for the Termux hand-off

- test_termux_export.py: the six files are all produced, endpoints collapse to a path
  template, HAR keeps only exchanges that really have a response, DNS and connections stay
  separate, an unlabelled session exports an empty event list plus an explicit limitation,
  redaction counts reach the summary, and the zip round-trips.
- test_health.py: a probe against a local HTTP server reports DNS/TCP/HTTP and JSON
  validity; a host outside the allow-list is refused before any check runs; a run with no
  allow-list exits with code 2; the inventory file supplies both URLs and hosts; secrets in
  query strings are scrubbed from reports.
- test_analysis.py: inventory totals, latency/error-rate flags, DNS domain grouping and the
  CLI guards.

Still not covered by automated tests: the Android VPN lifecycle, per-app routing, internet
survival with Free Fire MAX and Room persistence across process death. All of them need a
physical device; see docs/DEVICE_TEST_PLAN.md.



## Android 1.3.0 build (Termux export on device)

- Source: commit c84d9ba, workflow run 47768329092 on 2026-12-07.
- Steps green: Validate Gradle config, Compile Kotlin + validate manifest/resources, Run Unit Tests,
  Run Android Lint, Build Debug APK, Verify Debug APK & inspect metadata.
- APK: 58,085,560 bytes, published as the v1.3.0 release asset `FF-Analyzer-debug.apk`.
- New in this build: Settings > Export Termux Bundle writes one zip containing
  api_inventory.json, dns_records.json, connections.json, events.json,
  authorized_requests.har and capture_summary.json, read straight from Room for the newest session.
- Not verified: the export flow has not been run on a physical device, so the share sheet and the
  zip contents are only compile- and lint-verified here. That is stated in capture_summary.json too.
