# 06. Performance report, static inspection only (audits 31 to 35)

Read-only, 2026-12-29, HEAD `70e64d0`. Nothing was run, built or measured. Every number marked NOT MEASURED has no measurement in `docs/SIZE-AND-SPEED.md`. Numbers quoted from that document were measured on this PC's x86_64 Android 16 emulator, so only the relative change means anything.

Severity: P0 critical, P1 high, P2 medium, P3 low. Summary: P0 0, P1 0, P2 2, P3 8 (10 in total).

## Documented measurements (not re-measured here)
- Release APK arm64: 69.4 MB; native libs 56.5 MB; dex 12.5 MB raw. PSS on Home 53.8 MB. Cold start median of 9: 1264 ms (emulator, before the Baseline Profile can have been compiled). The benefit of `baseline-prof.txt` is documented as "unproven".
- Everything else (battery drain, real-phone startup, jank, memory on a low-RAM phone, GPS cost): NOT MEASURED. No real phone is available.

## What was inspected and found fine (CONFIRMED by reading)
- Startup. `TravelMateApp.onCreate` (`diag/CrashLog.kt:79-86`) only installs the crash reporter, an app-visibility observer and sets one lambda. The encrypted database is opened on `Dispatchers.IO` behind a loading screen (`MainActivity.kt:285-300`, `AppDb.probe`), and `AppDb` is a process-wide singleton. The startup job block (`MainActivity.kt:371-380`: transcript purge, AI tidy, `Travels.autoLog`, `Snapshots`, scheduling, `EventReminders.rescheduleAll`) runs inside `withContext(Dispatchers.IO)`. `docs/SIZE-AND-SPEED.md` says it runs on the main dispatcher; that text is out of date (see CQ-010 in `02b`).
- Database key. There is no password-based key derivation at startup; the SQLCipher key comes from `data/KeyStore.kt` / `DbKey` (Android Keystore sealed). PBKDF2 is used only for the PIN (120,000 rounds, `security/PinStore.kt:12`) and backup files (210,000 rounds, `backup/Backup.kt:52-64`).
- Wake locks: none. `grep -rn WakeLock` returns nothing. The only lock is a Wi-Fi `MulticastLock` for group LAN sync (`group/LanSync.kt:58`), set non-reference-counted; confirm it is released when sync stops (not traced).
- Location listeners are removed on service destroy (`track/GuidanceService.kt:144-150`, `track/LiveShareService.kt:105-111`) and on `DisposableEffect` dispose (`ui/Where.kt:127`). The one-shot fix has a 20 second timeout (`ui/Where.kt:73`). Foreground services are started only by a user tap and are time-limited (Keep my trail: `LiveShare.INTERVAL_MS = 30 s`, `MIN_DISTANCE_M = 10`; guidance stops after 10 minutes still or 3 minutes off route, `GuidanceService.kt` `tick`).
- Trail data is bounded: `crumbs().trim(Trail.MAX_POINTS)` after every insert (`Entities.kt:331`). The route library is capped at 30 entries (`logic/RouteLibrary.kt:15,55`).
- Images. Destination photos load through an LRU cache sized to 1/10 of the heap clamped to 4 to 24 MB, RGB_565, down-sampled, off the main thread (`ui/DestinationsScreen.kt:164-185`). Receipt, document and pickup-card imports decode bounds first and use `inSampleSize` (`money/ReceiptStore.kt:22-26`, `data/DocStore.kt:107-114`, `ui/PickupCardScreen.kt:77-81`, `ocr/LiveScan.kt:125-129`). The camera screens recycle bitmaps (`ui/CameraScreen.kt:249,299`).
- WorkManager: `doc_expiry` daily, `daily_sync` daily with network and battery-not-low constraints (`docs/Sync.kt:36-38`), one-time reminder jobs per plan/task/check-in, and the Get ready download as one foreground job with network constraint (`getready/GetReadyRunner.kt:221-226`). `EventReminders.rescheduleAll` runs at every launch but uses `ExistingWorkPolicy.KEEP` unless asked to replace (`docs/EventReminders.kt:74`).
- Lists: `PlanScreen` rows are keyed (`PlanScreen.kt:447`), route chips are keyed (`RouteCard.kt:182`). The app has 167 Lazy list references.
- Network: `LanSync` limits to 4 clients and 8 MB frames (documented in KNOWN-LIMITS).

## Findings

**PERF-001 | audit 31/32 | P3 | UNVERIFIED RISK | `MainActivity.kt` `submitPin` (about line 219), `security/PinStore.kt:12,19,66-70`**
The PIN check runs two PBKDF2-SHA256 derivations of 120,000 rounds (main PIN and decoy PIN, both always computed on purpose so timing does not leak which exists) inside the button's `onClick`, i.e. on the main thread. On a fast phone this is a few tens of milliseconds; on a cheap phone it could be several hundred milliseconds of frozen UI per attempt. NOT MEASURED.
Fix: run `pins.check` on `Dispatchers.Default` and disable the button meanwhile. Keep both derivations. Risk: low; keep the wrong-PIN counters in one place so a double tap cannot count twice.

**PERF-002 | audit 31/33 | P2 | UNVERIFIED RISK | `MainActivity.kt:375`, `backup/Snapshots.kt:27,36-46`**
On the first launch after install (and then weekly, `due()` is true when there is no snapshot or the newest is over 7 days old) the startup job calls `Snapshots.take`, which runs a full encrypted `Backup.export` including document photos (`Backup.export(db, pw, DocStore(...), c)`) and holds the result as one `ByteArray` plus a second `ByteBuffer` copy (`Snapshots.kt:39`). For a user with many scanned documents that is a large transient allocation (roughly twice the backup size) and CPU (PBKDF2 210,000 rounds plus AES) during the busiest moment of the session, though off the main thread. It can also trigger out-of-memory on a low-RAM phone, which `runCatching` turns into a silent "no snapshot", and the next launch would try again. NOT MEASURED.
Fix: delay the snapshot to when the phone is idle and charging (a WorkManager job with `setRequiresDeviceIdle`/`requiresCharging`), and stream to the file rather than building two arrays. Risk: medium (backup format must stay identical); add TST-002 first.

**PERF-003 | audit 35 | P2 | UNVERIFIED RISK | `backup/Snapshots.kt:23,43` and `ui/SafetyScreen.kt:266`**
Storage growth: up to 4 full backup copies (each includes document photos) are kept in `filesDir/snapshots`, plus every "Restore" and every manual "Save a copy" press takes another copy first. There is no size cap and these files are not shown in the Storage screen total as a separate item (not checked). A user with 200 MB of document photos could hold about 800 MB. This also makes the oldest weekly copy disappear after four manual presses. NOT MEASURED.
Fix: cap by total bytes, show the size next to the list, keep manual copies separate from the weekly ones. Risk: low.

**PERF-004 | audit 32/33 | P3 | CONFIRMED | `MainActivity.kt:385,382,337`**
Main-thread work inside the `Shell` composition. `val rateMap = remember(g, s) { rateStore.rates() }` parses the saved JSON rate table on the main thread at every tab or sub-tab change. `lang.currentCountry()` (a `TelephonyManager` binder call plus `Locale`) and `com.travelmate.app.ui.TripState(this).mode` (a SharedPreferences read when `ModeBus` is empty) execute on every recomposition of `Shell`. Each is small, but `Shell` recomposes whenever any of its many `mutableStateOf` values changes. NOT MEASURED.
Fix: `produceState` on IO for the rates, `remember(g)` for the country, and read trip mode once into state. Risk: low.

**PERF-005 | audit 32/33 | P3 | CONFIRMED | `ui/RouteCard.kt:90,95,101,115,206`, `logic/RouteLibrary.kt:58-71`**
The saved-route library (up to 30 routes with full geometry, stored as one JSON string in SharedPreferences `tm_routes`) is decoded in composition (`hasSaved` at line 95 runs on every recomposition while a destination is chosen) and, in the save-ahead loop, loaded and re-saved on every iteration on the main thread (lines 199-206). The size per route is NOT MEASURED (`overview=full` geometry), so the cost is UNVERIFIED; it grows with trip length. The whole string also stays in the SharedPreferences map in memory.
Fix: cache the decoded list in a `remember`, move load/save to IO, or store routes as files. Risk: low.

**PERF-006 | audit 33 | P3 | UNVERIFIED RISK | `ui/SearchScreen.kt:85,96`, `ui/IntelScreen.kt:103`, `ui/AssistantScreen.kt:144`, `ui/HelpScreen.kt:86`**
Lazy `items(...)` without a `key` (also `items(turns.size)` in the assistant). Without keys, state inside rows (expanded cards) can jump when the list changes, and Compose cannot skip rows. Lists are probably short (search results, help blocks), so the effect is small. NOT MEASURED. Fix: add `key = { ... }` where an id exists. Risk: none.

**PERF-007 | audit 33 | P3 | UNVERIFIED RISK | `ui/DocumentsScreen.kt:440`, `data/DocStore.kt:90-95`**
Viewing a document decodes the stored image with `BitmapFactory.decodeByteArray(bytes, 0, size)` with no `inSampleSize`, and PDFs are rendered up to 6 pages at 1100 px wide in ARGB_8888 (each page about 1100 x 1550 x 4 bytes, about 6.8 MB, so about 40 MB for 6 pages) and all held at once. Stored photos were down-sampled when imported (`DocStore.kt:107-114`), which keeps the image case modest; the PDF case is the larger one. Risk is memory pressure on a low-RAM phone. NOT MEASURED.
Fix: render PDF pages lazily as the user scrolls, and use RGB_565 or a lower width for preview. Risk: low.

**PERF-008 | audit 34 | P3 | UNVERIFIED RISK | `ui/Where.kt:123`, `track/GuidanceService.kt:93`, `track/LiveShareService.kt:80`**
GPS frequency. `rememberFix` asks for updates every 2000 ms with 0 m minimum distance from both GPS and network providers at once (callers that only need one fix pass `stopAfterFix`, which is good). Directions guidance asks every 3 s or 5 m from both providers; Keep my trail every 30 s or 10 m from both. Requesting both providers doubles the radio work compared with GPS first and network only as a fallback (the comment in `LiveShareService.kt` even says "GPS first; network is a fallback" but the code registers both). The guidance and trail services are user started, visible, and stop on their own, and there are no wake locks, so the battery effect is bounded; the actual drain is NOT MEASURED (no real phone).
Fix: register network only when GPS is disabled or has not fixed within N seconds; relax the 2 s default on pages that do not animate. Risk: low to medium (the first fix indoors may come later); needs a real-device walk test.

**PERF-009 | audit 35 | P3 | CONFIRMED | `ui/BatchB.kt:105`, `ui/InsightsScreen.kt:104`, `ui/MyTripsScreens.kt:223`, `ui/ReadyToGoScreen.kt:186`, `ui/Screens.kt:653`, `ui/TripPlannerScreen.kt:217`, `ui/GroupScreens.kt:416`; only cleaner `ui/StorageScreen.kt:141`**
Cache growth and privacy. Generated PDFs and group files are written to `cacheDir/reports/` (trip sheets, expense reports, insights, group files) and are never deleted automatically; the only cleanup is the manual "Free up" button in `StorageScreen.kt:141` (and Erase all data, `AppDb.kt:259`). They contain personal data (expenses, trip details) on shared storage-visible cache until the OS evicts them. By contrast `camera` and `guidecam` caches are removed on dispose (`CameraScreen.kt:229`, `GuideScreen.kt:135`) and `pdfview_*` temp files are deleted in a `finally` (`DocStore.kt`). Growth is small per file; NOT MEASURED in total.
Fix: delete `reports/` files older than a day at startup (inside the existing IO job). Risk: none, but make sure a share intent that is still open does not lose its file (use a 1 day age limit).

**PERF-010 | audit 34 | P3 | UNVERIFIED RISK | `track/GuidanceService.kt` `onFix` (about line 118)**
The guidance notification is rebuilt and posted on every accepted fix (every 3 s or 5 m) even when title and text are unchanged. Android rate limits notification updates, so this is mainly wasted work; it is also unclear whether `setOnlyAlertOnce(true)` is set (not checked). NOT MEASURED. Fix: post only when the line changes. Risk: low.

## Not measured, and why
| Item | Status |
|---|---|
| Cold start on a real phone, with Baseline Profile compiled | NOT MEASURED (documented as unproven) |
| Frame time / jank on Home, Map, Translate | NOT MEASURED |
| Battery cost of Directions, Keep my trail, Conversation mode | NOT MEASURED (no real phone) |
| Memory on a low-RAM phone | NOT MEASURED (emulator PSS 53.8 MB documented only) |
| Size of `tm_routes` with 30 saved routes | NOT MEASURED |
| Time of PBKDF2 120,000 rounds on a cheap phone | NOT MEASURED |
| Size of a weekly snapshot for a heavy user | NOT MEASURED |
| Recomposition counts (no Layout Inspector / compiler metrics were run) | NOT MEASURED |
