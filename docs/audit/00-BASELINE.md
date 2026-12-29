# 00. Baseline (recorded 2026-12-29)

## Repository state
- Repo: agrilens0-ux/travel-buddy. Branch: `launch-prep-and-simplify` (not merged to `main`). HEAD at start of audit: `70e64d0`. Pushed head on GitHub: `40e2baa` (the tester guide commit `70e64d0` is local only).
- Working directory: one file shows as modified, `gradle/wrapper/gradle-wrapper.properties`. This is the VS Code Gradle extension rewriting the wrapper to 9.7.1; the committed value is 8.7 and must stay 8.7. Nothing else is modified.
- Version 0.23.0, versionCode 35. applicationId `com.travelbuddy.app`, package `com.travelmate.app`. minSdk 26, targetSdk 35, compileSdk 36. Gradle 8.7, JDK 17.

## Size of the project
- Android: 297 Kotlin source files in `app/src/main` (86 in `ui/`), 151 unit-test files, 26 instrumented test files (`androidTest`, not run on this PC).
- iPhone: 243 Swift files in `ios/` (cannot be built or tested on Windows).
- Docs: `docs/` holds launch checklist, navigation, known limits, parity, credits, policies, design notes and screenshots.

## Build and test status at baseline
- Unit tests: 1,274 run, 0 failures, 2 skipped (last full run on this branch, 2026-12-29).
- Debug and release (R8) builds: succeed. A release APK is about 72 MB (arm64 only).
- Emulator: Android 16 (API 36.1) AVD `tm`, x86_64. One emulator at a time. It needs software graphics (`-gpu swiftshader_indirect`) to render reliably on this PC.

## Manifest facts
- Permissions (22): INTERNET, ACCESS_NETWORK_STATE, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION, BLUETOOTH, BLUETOOTH_ADMIN, ACCESS_WIFI_STATE, CHANGE_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE, BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, BLUETOOTH_SCAN, NEARBY_WIFI_DEVICES, RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE, FOREGROUND_SERVICE_DATA_SYNC, FOREGROUND_SERVICE_LOCATION, VIBRATE, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, CAMERA.
- `allowBackup="false"`. One exported component (the launcher activity, line 66 of the manifest).
- Foreground services: conversation (microphone), compare (data sync), Keep my trail (location), directions guidance (location).

## Environments available
- Available: Windows 11 PC, one Android emulator, Gradle, adb, unit tests.
- NOT available: a real Android phone, a Mac or iPhone, a second phone for sync tests, a cheap low-RAM phone, manufacturer ROMs (Samsung, Xiaomi, etc.).
- Consequence: anything needing a microphone, camera, real GPS, Bluetooth or Wi-Fi sync, battery measurement, iOS, or manufacturer behaviour is marked NOT TESTED or BLOCKED in the audit reports.

## Known limits already documented
See `docs/KNOWN-LIMITS.md` and `docs/LAUNCH-CHECKLIST.md` (owner items A1 to A10).
