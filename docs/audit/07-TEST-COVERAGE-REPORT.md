# 07. Automated test coverage report (audit 44)

Read-only, 2026-12-29, HEAD `70e64d0`. Gradle was not run; no test was executed by this audit. Counts come from `grep` and from the baseline (`docs/audit/00-BASELINE.md`: 1,274 unit tests, 0 failures, 2 skipped on the last run).

Severity: P0 critical, P1 high, P2 medium, P3 low. Summary: P0 0, P1 2, P2 5, P3 8 (15 in total).

## Inventory
- `app/src/test`: 151 Kotlin files, about 14,000 lines, 1,274 `@Test` methods (grep count matches the baseline). Pure JVM tests only: no Robolectric, no Compose UI tests, no mocking library (hand-written fakes such as `MemoryWishlistStorage`).
- `app/src/androidTest`: 26 files, 101 `@Test` methods. Not run on this PC. Their pass state is therefore UNVERIFIED in this audit (the baseline records them as run on the emulator in earlier work, `docs/SIZE-AND-SPEED.md` "How R8 was tested").
- 17 golden-vector tests (`*VectorsTest.kt`) write or read `docs/ios/*-vectors.json`, which the Swift tests also read (`ios/TravelMateCore/Tests/...`).
- iPhone tests (about 70 Swift test files in `ios/TravelMateCore/Tests` and 19 in `ios/Tests`) are NOT TESTED / BLOCKED here (no Mac).
- 2 skipped tests: `LanCrossTest.kt:41,53` use `assumeTrue(dir != null)` and only run when `TM_LAN_DIR` is set, which only `.github/workflows/lan-cross.yml` does.

## Weak-assertion scan (heuristic, verified by hand)
- `assertTrue(true)`: 2 hits, `test/.../SecurityVectorsTest.kt:76` and `androidTest/.../BusinessDeviceTest.kt:43`.
- `@Test` bodies with no assertion keyword: 10 flagged by script; after reading, 6 are false positives (helper such as `checkAll(...)` asserts inside, or they are set-up steps for a two-step device test: `ReminderSurvivalTest.zzScheduleAndLeave`, `DecoyAuditDeviceTest.seed`/`fingerprint`, `WhisperBenchTest.bench` prints timings). Real no-assert tests: `RecognitionQualityTest.garbledJunkNeverCrashes` (`RecognitionQualityTest.kt:61`, a crash-only test, acceptable), the two `RealServiceTest` "RejectsInvalidKey" tests (live-service tests, device only).
- `assertNotNull`: 100 uses in unit tests; the sampled ones also assert the value in the same test (for example `AssistantBatchATest.kt:26`, `CameraOverlayTest.kt:146` is the exception: it only checks non-null). No test was found that consists only of a non-null check.

## Critical-path coverage matrix
"JVM" = unit tests that name the symbol (grep, word match). "Device" = androidTest. A name match is not a proof of good coverage.

| Path | Main code | JVM tests | Device tests | Assessment |
|---|---|---|---|---|
| Money: split, settle, convert, report, ledgers | `Splitter`, `Ledgers`, `CurrencyLogic`, `ExpenseReport`, `SettleText` | Strong: 9 files name `Splitter`, `MoneyAuditTest`, `MoneyVectorsTest`, `LedgersVectorsTest`, `ThreeDecimalAmountTest` | `DocsMoneyDeviceTest` | Good. Gap: `SettleText` wording has no Android test and no vector (TST-012). `RateStore.refresh` (network) has 1 file. |
| Group sync (merge, packet, invite) | `GroupLogic`, `GroupPacket`, `GroupLan`, `GroupNearby` | `GroupLogicTest`, `GroupNearbyTest`, `LanVectorsTest`, `LanExchangeTest`, `LanHostileTest`, `LanCrossTest` | `GroupDeviceTest` | Logic good. Persistence and transport are weak (TST-003, TST-004). |
| Group repository (Room layer) | `group/GroupRepo.kt` (join, leave, export, import, removeMember, newCode) | 0 | 1 file | Gap TST-003 |
| LAN / Nearby transport | `group/LanSync.kt`, `group/NearbySync.kt` | 0 (the frame protocol `LanExchange` is tested) | 0 | Gap TST-004 |
| Backup crypto | `BackupCrypto` | 3 files, wrong password refused (`SecurityVectorsTest.kt:76`) | `RoundTripDeviceTest`, `BusinessDeviceTest` | Good |
| Backup export and restore | `Backup.export/restore` | 2 files (`BackupSettingsTest`, vectors) | 7 device files | Device-only; acceptable, but not in CI (TST-001) |
| Weekly safety copies | `backup/Snapshots.kt` | 0 | 0 | Gap and a confirmed bug (TST-002, CQ-005) |
| Guidance (route progress, voice) | `Guidance`, `GuidanceVoice`, `StillWatch`, `FollowGuard` | 5 files on `Guidance`, `GuidanceVoiceTest`, `NudgeAndGuardTest` | 0 | Logic good; service lifecycle untested (TST-005) |
| Background guidance service | `track/GuidanceService.kt` | 0 | 0 | Gap TST-005 |
| Keep my trail | `LiveShare`, `track/LiveShareService.kt` | `LiveShareTest` (logic) | 0 | Service untested (TST-005) |
| Route library (saved routes) | `logic/RouteLibrary.kt`, `RouteLibraryStore` | `RouteLibraryTest` (logic) | `RouteStore` in 1 device file | Store and the save-ahead loop untested |
| PIN lock | `PinLogic`, `PinDelay`, `LockSession`, `LockGrace` | `PinDelayTest`, `LockSessionTest`, `LockGraceTest`, `LockGraceChoiceTest`, `SecurityVectorsTest` | `PinStore` in 2 device files | Logic good; `PinStore` and `submitPin` glue untested on JVM (TST-006) |
| Wipe and erase | `EraseAll`, `WipeList`, `AppDb.wipeReal` | `EraseAllTest`, `WipeCoverageTest` (checks the wipe list covers preference files) | `AppDb.wipeReal` in 3 device files | Good |
| Room migrations 1 to 14 | `AppDb.kt` | 0 | `UpgradeDeviceTest` (from v10), `UpgradesDeviceTest` | Partial (TST-007) |
| Compass | `CompassLogic`, `LiveCompassIcon` | `CompassLogicTest` | 0 | Logic only; icon is UI |
| Show this to a local | `ShowCards` | `ShowCardsTest` | 0 | Logic only |
| Curated phrases | `CuratedPhrases` | `CuratedPhrasesTest` | 0 | Logic only |
| Widgets | `widget/*` | 0 | `WidgetDeviceTest` | Device only |
| Crash log, disk full, exit reasons | `CrashLog`, `DiskFull` | `CrashLogTest`, `DiskFullTest`, `ExitReasonsTest` | `ResilienceDeviceTest` | Good |

## Findings

**TST-001 | audit 44 | P1 | CONFIRMED | `.github/workflows/` (`ios-app.yml`, `ios-core.yml`, `ios-tour.yml`, `lan-cross.yml`)**
There is no Android CI. No workflow runs `testDebugUnitTest`; `lan-cross.yml` only runs `:app:compileDebugUnitTestKotlin` and the two cross tests. The 1,274 tests run only when someone runs Gradle by hand on this PC, so a regression on any branch can be pushed unnoticed. The androidTest suite is not run anywhere automatically.
Fix: add a workflow with `./gradlew testDebugUnitTest` (pin Gradle 8.7 wrapper, JDK 17, upload the test report). Keep the androidTest suite manual or on a nightly emulator job.
Risk: none for users. Watch that vector tests write files into `docs/ios/` when a file is missing (TST-011), so the job should fail on `git diff --exit-code docs/ios`.

**TST-002 | audit 44 | P1 | CONFIRMED | `backup/Snapshots.kt` (no test file names `Snapshots`)**
The automatic weekly safety copy and its restore path have no test of any kind, and reading the code shows a real bug (CQ-005: restoring the oldest of 4 copies deletes it first). This is the data-loss safety net the user relies on after a mistake.
Proposed tests (JVM, using a temp dir and a fake `Backup` seam, or device):
1. `take()` four times, then `restore(oldest)` returns a count and the file still exists afterwards.
2. `take()` six times keeps exactly `KEEP` files, newest first.
3. `due()` is true with no snapshots, false at 6 days, true at 7 days (`Snapshots.WEEK`).
4. A snapshot written by `take` can be read by `restore` after a simulated process restart (key sealed with `DbKey`).
5. `restore` on a corrupt file returns failure and leaves current data untouched.

**TST-003 | audit 44 | P2 | CONFIRMED | `group/GroupRepo.kt:74-240`**
The group repository (create, join by invite, leave, add/edit/delete expense, post notice, remove member, new code, `export`, `import`) has no JVM test and one device test file. It is the glue between the tested merge logic and the database, and group sync is the one feature that moves money data between phones.
Proposed tests (device, or JVM with an in-memory Room fake): import a blob for a different group is rejected; import of the same blob twice is idempotent; two phones' edits to the same expense converge to the same state in either order; a removed member cannot re-add expenses; `newCode` invalidates the old key (old blob no longer imports); expense with `sharedWith` containing an unknown id is handled; export of an empty group round-trips.

**TST-004 | audit 44 | P2 | CONFIRMED | `group/LanSync.kt`, `group/NearbySync.kt`**
No test names either class. The frame protocol (`LanExchange`, `GroupLan`) is well covered including hostile input (`LanHostileTest`, `LanExchangeTest`), but peer discovery, the 4-client limit, the `recentlySynced` back-off (`LanSync.kt:124`) and the Nearby file hand-off (`NearbySync.kt:131`, cache dir `nearby`) are not.
Proposed tests: refactor the decision functions into pure logic (`shouldInitiate` exists in `GroupLan`), then test: fifth client is refused; same peer within `AGAIN_AFTER_MS` is skipped; a stranger's connection gets no answer; the `cacheDir/nearby` copy is deleted after send.

**TST-005 | audit 44 | P2 | CONFIRMED | `track/GuidanceService.kt`, `track/LiveShareService.kt`**
Neither foreground service has a test. The pure logic is tested, but these behaviours are not: stop on arrival after 8 s, stop after 10 minutes still, stop after 3 minutes off route, Keep my trail ending at its deadline and clearing `tm_liveshare`, a service started without location permission ends itself, and the notification text hiding details on a locked screen.
Proposed tests: extract the `tick` decision into a pure `GuidanceWatchdog` (time in, action out) and unit test it; add one device test per service with the debug `still_ms` setting (`RouteCard.kt:140` already supports a short still time for tests) to prove the service stops and removes its notification.

**TST-006 | audit 44 | P2 | CONFIRMED | `security/PinStore.kt:66-110`, `MainActivity.kt` `submitPin`**
`PinLogic` hashing and `PinDelay` are tested, but `PinStore` (the stored `failures` counter, `wipeLimit`, `registerDelayFailure`, `resetFailures`) and the wrong-PIN wipe branch in `submitPin` have no JVM test, only device-test mentions. The duress PIN resetting counters "so nothing seems odd" is a security-relevant rule with no assertion.
Proposed tests: wrap SharedPreferences in an in-memory fake; check that 5 wrong PINs start the delay, that `wipeLimit = 3` returns true on the third failure, that the decoy PIN resets the counters, that removing the main PIN removes the decoy PIN (`PinStore.kt:62`), and that a PIN equal to the other PIN is refused in both orders.

**TST-007 | audit 44 | P2 | CONFIRMED | `data/AppDb.kt:14-15`, `androidTest/.../UpgradeDeviceTest.kt`**
Thirteen migrations, `exportSchema = false`, only one upgrade test (from version 10) plus `UpgradesDeviceTest`. Versions 1 to 9 and the 11 to 14 steps are not each tested, and without schema JSON Room's own `MigrationTestHelper` cannot be used.
Proposed tests: turn on schema export; add a `MigrationTestHelper` test that creates each version from its JSON and migrates to 14, checking row counts for tables with data (`expense`, `event`, `document_item`, `pin`).

**TST-008 | audit 44 | P3 | CONFIRMED | `SecurityVectorsTest.kt:76`, `BusinessDeviceTest.kt:43`, `RecognitionQualityTest.kt:61`**
Vacuous assertions. `SecurityVectorsTest.kt:76`: `try { decrypt(bad, ...); assertTrue("should refuse", false) } catch (e: BackupException) { assertTrue(true) }` works because the failing assert throws a different type, but `assertTrue(true)` adds nothing; use `assertThrows`. `BusinessDeviceTest.kt:43` ends with `assertTrue(true)`; delete it. `garbledJunkNeverCrashes` only proves no exception; add assertions that the parsers return empty results for junk. Risk: none.

**TST-009 | audit 44 | P3 | CONFIRMED | `NearbyNetworkTest.kt:73-76`, `TranslateEngineTest.kt:143-146,215-218`, `LanExchangeTest.kt:83,86,93`**
Wall-clock assertions and sleeps can fail on a loaded machine: a 2 s slow server with an assertion `< 1_900` ms (`NearbyNetworkTest.kt:76`, margin only 100 ms), 2000 ms and 2500 ms bounds in `TranslateEngineTest`, and 200 to 600 ms sleeps in `LanExchangeTest`. Fix: inject a fake clock or use `runTest` virtual time; at least widen margins. Risk: none.

**TST-010 | audit 44 | P3 | CONFIRMED | `TripReadyPackTest.kt:158`, `HomeCardsTest.kt:117`, `LocaleSafetyTest.kt:19`**
Environment dependence. `TripReadyPackTest.kt:158` uses `ZoneId.systemDefault()`, so results can differ on a CI runner in another time zone; `HomeCardsTest.kt:117` uses `LocalDate.now()` (harmless there because the input is empty). Locale tests restore the default correctly (`@Before`/`@After`). Fix: pass `ZoneOffset.UTC`. Risk: none.

**TST-011 | audit 44 | P3 | CONFIRMED | `MoneyVectorsTest.kt:83` and the other 16 `*VectorsTest.kt` (each has `if (!file.exists()) ... writeText(generate())`)**
The golden-vector tests generate the expected file from the same Android code and compare against it. If the JSON is missing the test writes it and passes. If a developer changes behaviour and regenerates the file, the test also passes. So the file protects against accidental drift and gives the Swift side a fixed target, but it does not prove the Android behaviour is correct, and a deleted file hides a regression. Fix: in CI fail when a vector file is missing (`git diff --exit-code docs/ios` after the run), and review vector diffs like code. Risk: none.

**TST-012 | audit 44 | P3 | CONFIRMED | `logic/SettleText.kt`, `docs/KNOWN-LIMITS.md` ("Settle-up wording")**
The settle-up sentences must be identical on both platforms, but no Android test or shared vector holds them (`grep -rn SettleText app/src/test` is empty; iOS tests it in `MoneyPlusTests.swift`). Fix: add the three constants to `money-vectors.json` and a test on each side. Risk: none.

**TST-013 | audit 44/45 | P3 | CONFIRMED | `docs/ios/*.json`**
No shared vector exists for the new features: compass (`CompassLogic`), Show this to a local (`ShowCards`), curated phrases (`CuratedPhrases`), directions guidance voice (`GuidanceVoice`), route library (`RouteLibrary`), Keep my trail (`LiveShare`). Android has JVM tests for all six, but iOS has none of these to be checked against (see `08-ANDROID-IOS-PARITY.md`). Fix: add vectors as the iOS ports are written. Risk: none.

**TST-014 | audit 44 | P3 | PROPOSED ENHANCEMENT | `app/src/androidTest` (no Compose test rule)**
There are no Compose UI tests. The 86 files in `ui/` (the 4 tabs, Menu, lock screen) are only exercised by `NavDeviceTest`, `ScenarioDeviceTest` and similar instrumented flows that were not run here. Large composables with state in closures (CQ-003) cannot be unit tested. Proposed first tests: lock screen shows PIN field only when a PIN exists; wrong PIN shows the wait text; decoy tab list contains no Trip tab; Back from a page returns to the tab, then Home.

**TST-015 | audit 44 | P3 | CONFIRMED | `androidTest/.../ConversationTest.kt:46,56`, `CheckInDeviceTest.kt:30`, `BackupNudgeDeviceTest.kt:29`**
Device tests use fixed `Thread.sleep(4000)` / `Thread.sleep(1500)` and bounded polling loops (20 x 100 ms). On a slow emulator these will flake. Fix: use `waitUntil` with a longer ceiling everywhere. Risk: none.

## Proposed new test list (priority order)
1. Android unit-test CI workflow (TST-001).
2. `SnapshotsTest` (5 cases above, TST-002) together with the CQ-005 fix.
3. `GroupRepoDeviceTest`: converge, idempotent import, wrong-group blob, key rotation (TST-003).
4. `PinStoreTest` with fake preferences (TST-006).
5. `MigrationTestHelper` tests after enabling schema export (TST-007).
6. `GuidanceWatchdogTest` after extracting the tick logic (TST-005).
7. `RouteLibraryStore` round trip with 30 entries and a corrupt string (decode returns empty, does not crash; `RouteLibrary.decode` already uses `runCatching`).
8. Vectors for `SettleText`, `ShowCards`, `CuratedPhrases`, `CompassLogic`, `GuidanceVoice`, `RouteLibrary` (TST-012, TST-013).
9. Backup restore with truncated and bit-flipped files (decrypt must fail with `BackupException`, never crash, never partially restore). Check `Backup.restore` is transactional (not verified here; UNVERIFIED RISK).
10. Wipe test: after `AppDb.wipeReal`, `cacheDir/reports`, `filesDir/snapshots` and `tm_routes` are empty (`WipeCoverageTest` checks preference files against `WipeList`; extend it to directories).

## Not covered
- No test was run; pass/fail state is as recorded in the baseline.
- iPhone tests: NOT TESTED / BLOCKED (no Mac).
- Code coverage percentage: NOT MEASURED (no JaCoCo configuration in `app/build.gradle.kts`).
