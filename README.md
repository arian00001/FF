# FF Network Analyzer

Non-root Android 10+ network metadata analyzer (Kotlin + Jetpack Compose + `VpnService` + Room SQLite v3 + Floating HUD Overlay) with a web companion session workbench and automated GitHub Actions APK CI/CD.

## Repository Layout

- `android-project/` — Native Android Studio Gradle project (`com.ffanalyzer`, AGP `8.7.2`, Kotlin `2.0.21`, JDK `17`, Android `compileSdk 35`, `minSdk 29`)
- `.github/workflows/android-build.yml` — Automated GitHub Actions workflow that validates Gradle, compiles Kotlin, runs unit tests & Android Lint, builds `app-debug.apk`, uploads downloadable artifacts, and builds signed release APKs when signing secrets are configured
- `src/` & `server.ts` — Web companion inspection workbench and Android Studio project browser/downloader

## Automated APK Builds (GitHub Actions)

Every push to `main` or `master`, pull request, or manual `workflow_dispatch` automatically:

1. Sets up **JDK 17 (Temurin)** and **Android SDK 35** (with licenses accepted)
2. Configures **Gradle 8.9** with build caching
3. Runs `:app:compileDebugKotlin`, `:app:processDebugManifest`, `:app:processDebugResources`
4. Runs `:app:testDebugUnitTest` and `:app:lintDebug`
5. Builds `app/build/outputs/apk/debug/app-debug.apk`
6. Uploads **`FF-Network-Analyzer-debug`** (retained for 14 days) under **GitHub Repository → Actions → Workflow Run → Artifacts**

### Optional Signed Release Builds

Configure these four GitHub Repository Secrets (**Settings → Secrets and variables → Actions**):

- `ANDROID_KEYSTORE_BASE64` — Base64-encoded `.jks` keystore (`base64 -w 0 release.jks`)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

When all four secrets are set, `build-release` generates and signs `FF-Network-Analyzer-release`. Otherwise, release signing is skipped cleanly while `FF-Network-Analyzer-debug` still builds.

## Local Android Build

```bash
cd android-project
./gradlew testDebugUnitTest lintDebug assembleDebug
```
