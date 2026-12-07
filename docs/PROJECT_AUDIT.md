# PROJECT_AUDIT

Repository arian00001/FF, audited at commit before this report. Android module: android-project.

## Toolchain (measured from files, not assumed)

| Item | Value | Source |
| --- | --- | --- |
| Language | Kotlin 2.0.21, Java 17 target | gradle/libs.versions.toml, app/build.gradle.kts |
| AGP / Gradle | 8.7.2 / 8.9 wrapper | libs.versions.toml, workflow |
| compileSdk / targetSdk / minSdk | 35 / 35 / 29 | app/build.gradle.kts |
| UI | Jetpack Compose, Material3 | build.gradle.kts |
| DB | Room 2.6.1, now version 4 | database/AppDatabase.kt |
| KSP | 2.0.21-1.0.27 | libs.versions.toml |

## Inventory

Activities: MainActivity (Compose host, VPN consent launcher at lines 89-136).
Services: network/NetworkMonitorService (VpnService, foreground specialUse), overlay/FloatingOverlayService.
ViewModels: ui/MainViewModel (single VM, StateFlow from repositories).
Repositories: data/ConnectionRepository, data/SessionRepository.
Network: PacketProcessor, DnsObserver, ConnectionTracker, NetworkMonitorService, TlsHelloParser, QuicInspector, TrafficClassifier.
Database: 7 entities, 7 DAOs, 4 migrations.
Export: CsvExporter, JsonExporter.
UI screens: dashboard, monitor, explorer, sessions, analytics, settings, selector.

## Backend, Python, Gemini

No python_backend directory, no requirements.txt, no .py file, no Gemini client, no HTTP client dependency in the Android module. Phases 6 and 7 of the PRD therefore have nothing to audit: they are absent, not broken.

## Manifest review

- INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, POST_NOTIFICATIONS, SYSTEM_ALERT_WINDOW, QUERY_ALL_PACKAGES declared.
- VpnService declared with BIND_VPN_SERVICE and the android.net.VpnService intent filter: correct per the official guide.
- Foreground service type specialUse with subtype property: correct for API 34+.
- Missing: no android:usesCleartextTraffic handling (not required), no network security config (not required).

## Existing behaviour that is genuinely real

VpnService lifecycle with prepare() consent, per-app addAllowedApplication, DNS-split routing, protected UDP relay socket, real DNS message parsing, IPv4/IPv6/TCP/UDP header parsing, Room persistence, UID attribution through ConnectivityManager.getConnectionOwnerUid, CSV/JSON export of stored rows.

## Existing behaviour that is not real or not present

- HTTPS request paths, headers and bodies: not captured, by design and by platform limit.
- Python backend, Gemini analysis, root adapter, authorized API debugging mode: absent.
- Historical capture log fixture referenced by the PRD: not present in the repository.

## Conclusion

The capture core exists and is not mock. The gaps are IPv6 DNS relay, duplicate DNS rows, OTHER-protocol row pollution, stale session totals, and four entirely missing subsystems (Python, Gemini, root, API debug).
