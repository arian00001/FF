# BUILD AND INSTALL

## Build locally

    cd android-project
    ./gradlew :app:assembleDebug

APK output: android-project/app/build/outputs/apk/debug/app-debug.apk

## Build in CI

Push to main or run the workflow manually: Actions -> Android APK CI/CD -> Run workflow.
The workflow validates the SDK, compiles Kotlin, runs unit tests, runs lint and uploads the APK.

## Install

    adb install -r app-debug.apk

Debug builds use the applicationIdSuffix .debug, so the debug APK installs alongside a release build.

## First run checklist

1. Open the app, pick an application in the selector.
2. Accept the system VPN consent dialog (VpnService.prepare).
3. Allow notifications on Android 13+ so the capture notification is visible.
4. Start capture and confirm the diagnostics counters increase.
5. Verify the selected app still has internet access.

## Version

1.2.0, versionCode 3, minSdk 29, targetSdk 35, compileSdk 35.
