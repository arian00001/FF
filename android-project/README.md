# FF Network Analyzer (Android Native)

Non-root Android 10+ network metadata analyzer built with Kotlin, Jetpack Compose (White Minimalism + Glassmorphism with optional Dark Mode), `VpnService`, Room SQLite (v3), and a translucent floating HUD overlay.

## Technical Scope & Privacy Guarantee

- **No Root Required**: Uses Android's `VpnService` with `Builder.addAllowedApplication(packageName)` for per-app routing.
- **No TLS Decryption**: HTTPS/TLS payloads stay encrypted. The app never installs user CA certificates, never bypasses certificate pinning, and never extracts tokens or private request bodies.
- **Observed Metadata Only**: Captures L3/L4 headers (destination IP, destination port, TCP/UDP protocol, TCP state, upload/download byte counts, timestamps), unencrypted UDP/53 DNS answers + RCODE status, cleartext HTTP metadata strictly on unencrypted non-TLS test traffic, and user-created Action Timeline bookmarks.
- **Local-First Storage**: Room v3 (`ff_network_analyzer.db`) with `MIGRATION_1_2` and `MIGRATION_2_3` preserving existing sessions, connections, DNS records, bookmarks, watchlist items, and cleartext HTTP metadata.

## Project Structure

- `app/src/main/java/com/ffanalyzer/database/` — Room v3 database, entities (`SessionEntity`, `ConnectionEntity`, `DnsEntity`, `BookmarkEntity`, `WatchlistEntity`, `HttpMetadataEntity`), DAOs, indexes, and migrations
- `app/src/main/java/com/ffanalyzer/network/` — `NetworkMonitorService` (`VpnService`), `PacketProcessor` (IPv4/IPv6/fragmented packet parser), `DnsObserver`, `ConnectionTracker` (bounded `Channel`, duplicate suppression, `CaptureDiagnostics`)
- `app/src/main/java/com/ffanalyzer/overlay/` — `FloatingOverlayService`, `OverlayController` (White glassmorphism Compose `WindowManager` HUD)
- `app/src/main/java/com/ffanalyzer/export/` — `JsonExporter`, `CsvExporter`, and `FileProvider` sharing
- `app/src/main/java/com/ffanalyzer/ui/` — Jetpack Compose screens (`DashboardScreen`, `AppSelectorSheet`, `MonitorScreen`, `EndpointExplorerScreen`, `ConnectionDetailSheet`, `SessionsScreen`, `AnalyticsScreen`, `SettingsScreen`) and reusable `GlassComponents.kt`

## Building the Debug APK

1. Open the `android-project/` folder in **Android Studio Ladybug (or newer)** with **JDK 17** and **Android SDK 35** installed.
2. Let Gradle sync using `gradle/libs.versions.toml`.
3. Connect an Android 10+ (API 29+) device with USB debugging enabled, or run from terminal:
   ```bash
   ./gradlew assembleDebug
   ```
4. Install the generated APK from `app/build/outputs/apk/debug/app-debug.apk`:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
5. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
