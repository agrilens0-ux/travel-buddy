# 02b. Code quality, technical debt and dependencies (audits 41, 42, 43)

Read-only audit, 2026-12-29, branch `launch-prep-and-simplify`, HEAD `70e64d0`. Nothing was edited, built or run. Evidence is from reading source and from grep. Line numbers are as of this HEAD.

Severity: P0 critical, P1 high, P2 medium, P3 low. Status: CONFIRMED (read in code), UNVERIFIED RISK (plausible, not proven here), PROPOSED ENHANCEMENT.

Summary of findings in this file: P0 0, P1 0, P2 6, P3 11 (17 in total).

## Audit 41: Architecture

### The 10 largest source files (lines)

| # | File | Lines |
|---|---|---|
| 1 | `app/src/main/java/com/travelmate/app/ui/MapScreen.kt` | 820 |
| 2 | `.../ui/HomeScreen.kt` | 804 |
| 3 | `.../ui/Screens.kt` | 789 |
| 4 | `.../ui/GroupScreens.kt` | 735 |
| 5 | `.../ui/NearbyScreen.kt` | 678 |
| 6 | `.../ui/DestinationsScreen.kt` | 646 |
| 7 | `ios/TravelMateCore/Sources/TravelMateCore/Tools.swift` | 632 |
| 8 | `.../MainActivity.kt` | 616 |
| 9 | `.../ui/CameraScreen.kt` | 607 |
| 10 | `.../ui/MyTripsScreens.kt` | 606 |

(Android and iOS source combined. The largest Android logic file is `logic/CuratedMore.kt`, 593 lines, mostly data. No file is above 820 lines, so file size itself is not a problem. The pressure is in function size and in what the files mix. Test files are excluded; the largest is `ScenariosTest.kt`, 362 lines.)

Approximate largest functions (distance to the next `fun` at the same indent, so nested helpers inflate it): `Shell()` in MainActivity.kt about 325 lines, `SafetyScreen` about 297, `DocumentsScreen` `startEdit` region about 279, `TripPlannerScreen` `exportPdf` region about 255. These are estimates, not exact method lengths.

### Findings

**CQ-001 | audit 41 | P2 | CONFIRMED | `security/LockSession.kt:17`, `ui/HomeScreen.kt:80`, `ui/HomeParts.kt:88`, `ui/CompareState.kt:23`, `ui/NearbyScreen.kt:110`, `ui/RouteCard.kt:55`**
State management is ad hoc. The only `ViewModel` in the app is `LockSession`. Screen state lives in `remember { mutableStateOf }` inside 5xx-line composables, and cross-screen communication goes through global mutable singletons (`ModeBus`, `ExpenseBus`, `CompareBus`, `NearbyBus`, `RouteBus`, `OpenRequest`, `SharedIn`, `QuickView`, `TripUi`, `ClipboardGuard`). The code base has 285 top-level `object`s. Evidence: `grep -rn ViewModel` returns one class; `grep -rnE "^object "` count 285.
Effect: state is lost on process death except what `rememberSaveable` holds, singletons carry state across the decoy/real switch (the app guards some by hand, for example `SessionChat.clear()`), and screens cannot be unit tested.
Fix: introduce ViewModels for the 4 tabs first (Money, Trip, Explore, Translate), keep the buses only as one-shot events. Do it screen by screen.
Risk: medium to high regression risk in a 297-file app with no Compose UI tests (see TST-014). Do after launch, not before.

**CQ-002 | audit 41 | P2 | CONFIRMED | `ui/RouteCard.kt:97-120`, `ui/RouteCard.kt:187-215`, `ui/RouteCard.kt:65-69`**
UI doing business logic. The Directions composable builds the HTTP request, calls the routing service, parses, persists the route library (`RouteLibraryStore`, a SharedPreferences store defined inside the UI file) and runs the 1 request per second "save routes ahead" loop in a `rememberCoroutineScope`. Leaving the screen cancels that loop silently. The same pattern appears for DAO calls: 8 UI files call DAOs directly (`HomeScreen.kt` 13 call sites, `TakeMeBackScreen.kt` 7, `SearchScreen.kt` 7, `BusinessScreens.kt` 6, `NearbyScreen.kt` 5, `EmergencyKitScreen.kt` 5, `TripDashboard.kt` 4, `DocumentsScreen.kt` 4).
Fix: move the fetch-and-save loop to a small `RouteLibraryRepo` (or a WorkManager job with a progress notification, the same approach as Get ready) so it survives leaving the screen. Keep `RouteLibrary` (pure logic, already tested).
Risk: low for the repo extraction; the WorkManager variant needs a device test.

**CQ-003 | audit 41 | P2 | CONFIRMED | `MainActivity.kt:290-616`**
`Shell()` is a single composable of about 325 lines holding: database opening and recovery, welcome flow, tab model for real and decoy, navigation stack encoded as a comma-joined string (`stackText`, line ~335), widget and share intent handling, startup jobs, and the bottom bar. Back handling and `open()` routing are closures inside it, so they cannot be tested (the pure parts, `NavData.resolve`, are tested in `NavTest`).
Fix: split into `ShellState` (a class holding `g`, `s`, `stack`, `open`) plus `Shell` UI. Move the startup job block (line 371) to `StartupTasks.run(ctx, db, gateway, lang)`.
Risk: medium; mechanical but touches the app's single entry point.

**CQ-004 | audit 41 | P2 | CONFIRMED | `data/ReadyGather.kt`, `docs/FreeUpNotifier.kt:13-14`, `docs/KitNotifier.kt:11`**
Package cycles. `data` and `docs` import from `ui` (`ReadyGather` imports `ui.*`; `FreeUpNotifier` imports `ui.FreeUpLoader` and `ui.TripState`; `KitNotifier` imports `ui.EmergencyInfoActivity`), while `ui` imports `data` and `docs` everywhere. Several non-UI stores also live in the `ui` package: `WeatherStore` (`ui/BatchA.kt:53`), `TripPdf` (`ui/BatchB.kt:11`), `RouteLibraryStore` (`ui/RouteCard.kt:65`), `TripState`, `FreeUpLoader`, `KitSync`. The `logic` package is clean: only 2 files import `android.*` (`FreeSpace.kt`, `TalkLogic.kt`) and none import `ui`. That purity is why 1,274 JVM tests are possible.
Fix: move the stores and `TripState` to `data/` (or a `state/` package), so dependencies only point one way: ui -> data/docs -> logic.
Risk: low (package moves), but the iOS port mirrors names, so keep class names unchanged.

**CQ-005 | audit 41 | P2 | CONFIRMED | `backup/Snapshots.kt:49-52` (called from `ui/SafetyScreen.kt:281`)**
Restoring the oldest safety copy fails and destroys it. `restore()` first calls `take(c, db)`; `take` keeps `KEEP = 4` snapshots and deletes the rest (`list(c).drop(KEEP)`, line 43). With 4 copies present, taking a fifth deletes the oldest, and then `item.file.readBytes()` (line 51) reads a file that was just deleted. The call is wrapped in `runCatching` at `SafetyScreen.kt:281`, so the user sees a failure message rather than a crash, but that safety copy is gone. Found by reading; not run.
Fix: read the item bytes before calling `take`, or have `take` exclude the item being restored from pruning.
Risk: low. Add a test (TST-002).

**CQ-006 | audit 41 | P3 | CONFIRMED | `ui/Screens.kt` (789), `ui/BatchA.kt` (245), `ui/BatchB.kt` (118)**
Grab-bag file names. `Screens.kt` holds `ExpensesScreen`, `ScheduleScreen` and `VaultScreen`. `BatchA.kt` holds `WeatherStore`, `WeatherCard`, `TaxiCard`, `TravelsScreen`. `BatchB.kt` holds `TripPdf`, `OpenRequest`, `SharedIn`, `ClipboardGuard`, `ShareFile`. The names are batch labels from the build history, not content.
Fix: rename/split by content (git mv keeps history). Risk: none functionally.

**CQ-007 | audit 41/42 | P3 | CONFIRMED | `ui/Where.kt:70`, `ui/Where.kt:123`, `track/GuidanceService.kt:93`, `track/LiveShareService.kt:80`**
The "register GPS and network listener, remove on stop" code is repeated in 4 places with slightly different intervals. Fix: one `LocationFeed` helper. Risk: low, but must be device-tested.

**CQ-008 | audit 42 | P3 | CONFIRMED | `money/RateStore.kt:68`, `maps/MapOffline.kt:67`, `nearby/Wiki.kt:58,80`, `ui/RouteCard.kt:110,199`**
Five different hard-coded User-Agent strings (`TravelMate/0.1`, `0.7`, `0.8`), none matching the app version 0.23.0. There are also two HTTP stacks: `HttpURLConnection` in 5 files, the `Http.call` helper, and OkHttp used in one file (`MapOffline.kt`). Public services (OSM Nominatim/Overpass/routing) ask for an identifying User-Agent; a stale version is harmless but confusing in their logs.
Fix: one `Http.USER_AGENT` built from `BuildConfig.VERSION_NAME`. Risk: none.

**CQ-009 | audit 42 | P3 | CONFIRMED | `logic/TranslateEngine.kt:140`**
`AiException2` duplicates the purpose of `ai/ClaudeClient.kt:25` `AiException`; the call site checks both (`TranslateEngine.kt:190`). Fix: rename to `TranslateException`. Risk: none.

**CQ-010 | audit 42 | P3 | CONFIRMED | `docs/SIZE-AND-SPEED.md` ("Startup and memory", "Background audit")**
Stale documentation. (a) It says the first `LaunchedEffect(Unit)` in MainActivity "runs on the main dispatcher" and suggests wrapping it in `withContext(Dispatchers.IO)`. The code already does that (`MainActivity.kt:371`). (b) It says "the only foreground service is the Conversation mode" and "no always-on service"; the manifest now declares 4 foreground services (Conversation, Compare keep-alive, Keep my trail `LiveShareService`, Directions `GuidanceService`) plus WorkManager's `SystemForegroundService` for Get ready. (c) `docs/audit/00-BASELINE.md` lists the same 4 correctly. Fix: update the doc. Risk: none.

**CQ-011 | audit 42 | P3 | CONFIRMED | `docs/compare/TravelBuddy-sitelab-debug.apk` (2.1 MB), `.git` 159 MB, `docs/screens-android-v2` 32 MB, `docs/screens-android-final` 16 MB**
A debug APK is tracked in git although `*.apk` is in `.gitignore` (force-added; `git ls-files` shows it). Screenshots add about 50 MB. Not a risk to users; it slows clones. Fix: remove the APK from the index (do not rewrite history) and consider moving screenshots to a release asset. Risk: low.

**CQ-012 | audit 41 | P3 | CONFIRMED | `data/AppDb.kt:14-15`**
`exportSchema = false` with 13 hand-written migrations. Room cannot then generate or verify schema JSON, so migration correctness depends on the two upgrade device tests (see TST-007). Good: there is no `fallbackToDestructiveMigration` (grep found none), so a failed migration does not silently erase data. Fix: set `exportSchema = true` with `room.schemaLocation` and commit the schemas. Risk: low (build config only); needs a Gradle run, which was not allowed here.

### Positives found (so they are not "fixed" by mistake)
- Database opening is off the main thread with a loading screen and a recovery screen (`MainActivity.kt:285-300`).
- `logic/` is pure Kotlin and carries the shared test vectors.
- `allowBackup="false"`, one exported component, `FLAG_SECURE` on release builds (`MainActivity.kt:107`).
- The only `runBlocking` uses are on IO threads or in LAN sync worker threads (`ReadyGather.kt` callers use `Dispatchers.IO`; `LanSync.kt:132-165` runs in a `pool.execute`). `speech/ListenPrefs.kt:88` `GeminiEngine.transcribe` uses `runBlocking` for a network call; it is called from the Whisper session worker thread (not verified which thread), so UNVERIFIED RISK only.

## Audit 42: Technical debt

- TODO / FIXME / HACK in `app/src` and `ios`: none. The only grep hits are the currency code `XXX` in tests and vectors (not comments).
- Unused files: none confirmed. A scripted search of 297 main files (does any declared name appear in another main file or the manifest) flagged only `docs/BootReceiver.kt` (referenced from `AndroidManifest.xml:116`) and `ui/CountryGuideView.kt` (`countryGuideItems` is called at `ui/GuideScreen.kt:248`). Both are false positives and were ruled out by grep. Types used only inside their own file are listed by the same script but are normal (private-to-file data classes and `Worker` classes registered by class literal).
- Unused resources: `res/` holds 5 drawables, one `themes.xml`, fonts, layouts and xml. Both drawables flagged by the script (`ic_launcher_background`, `ic_launcher_mono`) are used from `res/mipmap-anydpi-v26`. There are no string resources at all (about 1,370 user-visible strings are in code, documented in `docs/KNOWN-LIMITS.md`), so "unused strings" does not apply.
- `@Suppress` count: 15. `Log.d/v`: 2. Both low.
- Obsolete implementations: `TripReadiness.useLegacy` flag (`data/ReadyGather.kt:41`) says the new checks "cover the old eight"; the legacy path may be dead. UNVERIFIED RISK, P3, not worth a separate ID: grep `useLegacy` before removing.
- Duplicates: see CQ-007 (GPS), CQ-008 (HTTP/User-Agent), CQ-009 (exception).

## Audit 43: Dependencies

`app/build.gradle.kts`. Build tooling is pinned and must not move: Gradle 8.7, AGP 8.5.2, Kotlin 2.0.20, KSP 2.0.20-1.0.25 (root `build.gradle.kts`). `compileSdk = 36` runs on AGP 8.5.2 only through `android.suppressUnsupportedCompileSdk=36` in `gradle.properties`. The working copy of `gradle/wrapper/gradle-wrapper.properties` currently reads 8.7 (git shows only a line-ending warning).

Licence and status columns are from general knowledge of each project unless a source is cited; they were not all re-verified. "Size" is only given where `docs/SIZE-AND-SPEED.md` measured it; otherwise NOT MEASURED.

| Dependency | Version | Licence | Maintenance (as known) | Advisories found | Size impact |
|---|---|---|---|---|---|
| Compose BOM (ui, material3, material-icons-extended) | 2024.09.00 | Apache-2.0 | Active; this BOM is about 15 months old | None found (UNVERIFIED, not searched) | Icons removed by R8 (documented) |
| androidx.activity:activity-compose | 1.9.2 | Apache-2.0 | Active | None found | Small, NOT MEASURED |
| androidx.core:core-splashscreen | 1.0.1 | Apache-2.0 | Active | None found | Small |
| androidx.fragment:fragment-ktx | 1.8.3 | Apache-2.0 | Active | None found | Small |
| androidx.profileinstaller | 1.3.1 | Apache-2.0 | Active | None found | Small |
| androidx.room runtime/ktx/compiler | 2.6.1 | Apache-2.0 | Active (newer 2.7+ exist) | None found | Small |
| net.zetetic:sqlcipher-android | 4.5.6 | BSD-style (SQLCipher Community Edition) | Active; 4.5.6 is Jan 2024, current line is 4.19.0 (Sept 2026) | See CQ-013 | About 0.6 MB more than 4.9.0 compressed (doc) |
| androidx.sqlite | 2.4.0 | Apache-2.0 | Active | None found | Small |
| com.google.mlkit:translate | 17.0.3 | ML Kit terms (proprietary, free) | Google-maintained | None found | libtranslate_jni 16.4 MB |
| mlkit text-recognition (Latin, bundled) | 16.0.1 | ML Kit terms | Google-maintained | None found | libmlkit_google_ocr_pipeline 11.1 MB + 1.3 MB assets |
| play-services-mlkit-text-recognition chinese/japanese/korean/devanagari | 16.0.1 each | ML Kit / Play services terms | Google-maintained | None found | Small (models download on demand) |
| mlkit language-id | 17.0.6 | ML Kit terms | Google-maintained | None found | NOT MEASURED |
| kotlinx-coroutines-play-services | 1.8.1 | Apache-2.0 | Active | None found | Small |
| androidx.camera core/camera2/lifecycle/view | 1.3.4 | Apache-2.0 | Active | None found | NOT MEASURED |
| androidx.exifinterface | 1.3.7 | Apache-2.0 | Active | None found | Small |
| net.java.dev.jna:jna | 5.13.0 @aar | Apache-2.0 / LGPL-2.1 dual | Active upstream; 5.13.0 is 2023 | None found (UNVERIFIED) | NOT MEASURED |
| com.alphacephei:vosk-android | 0.3.75 | Apache-2.0 | Slow, maintainer-driven; NOT VERIFIED (search returned nothing relevant) | None found | libvosk 10.0 MB |
| org.maplibre.gl:android-sdk | 11.13.5 | BSD-2-Clause | Active (13.x line exists). Project security policy says it does not automatically monitor its own dependencies ([SECURITY.md](https://github.com/maplibre/maplibre-native/blob/main/SECURITY.md)) | No advisory seen in search | libmaplibre 13.1 MB |
| com.squareup.okhttp3:okhttp | 4.12.0 | Apache-2.0 | Maintained; 5.x line exists | Older CVEs (CVE-2021-0341 affects `<4.9.2`; okio CVE-2023-3635 fixed in okio 3.4+) do not affect 4.12.0 per [Snyk package page](https://security.snyk.io/package/maven/com.squareup.okhttp3%3Aokhttp) and the search results; not independently confirmed on NVD | Pulled in by MapLibre anyway |
| com.anthropic:anthropic-java | 3.13.0 | MIT | Active ([releases](https://github.com/anthropics/anthropic-sdk-java/releases)); could not confirm 3.13.0 against the official listing (search results conflicted) | None found | dex 5.1 MB total after R8 |
| androidx.work:work-runtime-ktx | 2.9.1 | Apache-2.0 | Active | None found | Small |
| androidx.biometric | 1.1.0 | Apache-2.0 | Stable release; 1.2 is alpha only | None found | Small |
| com.google.zxing:core | 3.5.3 | Apache-2.0 | Maintenance mode, releases a few per year | None found (UNVERIFIED) | Small |
| play-services-code-scanner | 16.1.0 | Play services terms | Google-maintained | None found | Small |
| play-services-nearby | 19.3.0 | Play services terms | Google-maintained | None found | Small |
| sherpa-onnx classes jar (`app/libs`, from AAR) | 2.0.3 | Apache-2.0 | Active | None found | 260 KB jar; 25 MB native engine is downloaded on demand with pinned SHA-256 |
| junit (test) | 4.13.2 | EPL-1.0 | Stable, old | None | Test only |
| org.json:json (test) | 20240303 | "JSON" licence (not OSI; includes "used for Good, not Evil") | Active | See CQ-014 | Test only |
| androidx.test ext/runner/rules (androidTest) | 1.2.1 / 1.6.2 / 1.6.1 | Apache-2.0 | Active | None | Test only |

### Findings

**CQ-013 | audit 43 | P2 | UNVERIFIED RISK | `app/build.gradle.kts` (`net.zetetic:sqlcipher-android:4.5.6@aar`)**
SQLCipher 4.5.6 (Jan 2024, SQLite 3.44.2) is the encryption engine for all personal data and is far behind. Zetetic published a [4.9.0 "Security Update"](https://www.zetetic.net/blog/2025/05/15/sqlcipher-4.9.0-release-security-update/) (May 2025), [4.15.0](https://www.zetetic.net/blog/2026/04/28/sqlcipher-4.15.0-release/) (April 2026, includes a defensive-mode bypass fix in `sqlcipher_export`) and [4.19.0](https://www.zetetic.net/blog/2026/09/08/sqlcipher-4.19.0-release/) (Sept 2026, two low-risk core issues). Zetetic's own [CVE-2024-0232 note](https://discuss.zetetic.net/t/vulnerability-in-sqlite3-39-2-cve-2024-0232/6239/2) says 4.5.6 was not affected by that one. I did not read the individual advisories in full, so exposure of this app (local-only database, no untrusted SQL) is UNVERIFIED; it is probably low because the app does not run attacker-supplied SQL.
Fix: plan an upgrade to the newest 4.x release as a separate, device-tested change. `docs/SIZE-AND-SPEED.md` already chose not to move it for size reasons.
Risk: high if rushed. This is the encrypted database file format; test with `EncryptedDbTest`, `UpgradeDeviceTest`, `UpgradesDeviceTest` and a real upgrade from a 0.23.0 install with data, and keep `AppDb.probe`/`recover` behaviour. Do not combine with a Room or AGP change.

**CQ-014 | audit 43 | P3 | CONFIRMED (test scope only) | `app/build.gradle.kts` (`org.json:json:20240303`)**
Per [Mend](https://www.mend.io/vulnerability-database/CVE-2026-59171/) (as summarised in search results) CVE-2026-59171 (numeric-string resource exhaustion in JSONTokener) affects versions before 20260719; earlier stack-overflow CVE-2023-5072 was fixed in 20231013, so 20240303 is past that one. The library is `testImplementation` only and is not in the APK. Fix: bump when convenient. Risk: tests only; JSON formatting differences could change golden-vector output text, so run the vector tests after bumping.

**CQ-015 | audit 43 | P3 | PROPOSED ENHANCEMENT | Compose BOM 2024.09.00, activity 1.9.2, fragment 1.8.3, camera 1.3.4, work 2.9.1, room 2.6.1**
All AndroidX pins are about 12 to 15 months old. No advisory was found, but staying current matters for a security-sensitive app. Constraint: AGP 8.5.2 and Kotlin 2.0.20 must stay, which caps how far AndroidX can go (newer AndroidX often requires a newer AGP/`compileSdk` toolchain). Fix: upgrade only within what AGP 8.5.2 accepts, one library family at a time. Risk: Compose and CameraX upgrades change behaviour; needs the device suite.

**CQ-016 | audit 43 | P3 | UNVERIFIED RISK | `vosk-android:0.3.75`, `jna:5.13.0`**
Vosk is the offline speech fallback on every phone and has a slow release cadence; JNA 5.13.0 is a 2023 release. No advisory was found, but I could not confirm Vosk's current maintenance state from an official source. Fix: record a fallback plan (Whisper on-demand engine already exists). Risk: none until a real issue appears.

**CQ-017 | audit 43 | P3 | UNVERIFIED RISK | `com.anthropic:anthropic-java:3.13.0`**
The web results conflicted on the latest official version (a releases page showing 2.57.0 and docs showing 2.73.0), so I could not confirm that 3.13.0 is the current official artifact. It builds and ships today, so this is only a check to do on Maven Central before launch. Risk: none known.

## Not covered / limits
- No Gradle `dependencies` or `dependencyInsight` run (not allowed), so transitive versions (for example the okio version under okhttp 4.12.0) are not listed.
- No OSV/NVD query for every library; only SQLCipher, org.json, okhttp, MapLibre, Vosk and the Anthropic SDK were searched, and several results were search-engine summaries, not the advisories themselves.
