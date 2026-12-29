# 02a. Reliability audit: money, maps and safety, crashes, data integrity, lifecycle, sync

Static, read-only audit. Branch `launch-prep-and-simplify`, HEAD `70e64d0`. Audit numbers 14, 15, 36, 37, 38, 39.
Paths are under `app/src/main/java/com/travelmate/app/` unless they start with `app/` or `docs/`.
Status words: CONFIRMED = the code path was read and the defect follows from it; UNVERIFIED RISK = plausible from the code, needs a device or a test to prove; PROPOSED ENHANCEMENT = not a defect today.
Nothing here was run. Every runtime behaviour is NOT TESTED unless a unit test is named as the way to check it.
Shared-logic note: items that would change `GroupLogic`, `Splitter`, `Insights.freeze`, `GroupSanitize` or the group file format say so; the iPhone vectors (`docs/ios/*-vectors.json`, `docs/GROUP_FORMAT.md`) must change with them.

## Summary

| Severity | Count |
|---|---|
| P0 | 0 |
| P1 | 4 (REL-001, 002, 013, 023) |
| P2 | 10 (REL-003, 004, 005, 014, 015, 016, 017, 018, 030, 031) |
| P3 | 21 |
| Total | 35 |

Top five: REL-001 (group item counter goes backwards, so a new expense silently overwrites an old one), REL-002 (a sync export can reset the same counter while an expense is being added), REL-013 ("Keep my trail" shows ON after the service has died), REL-023 (manual backup, restore and safety copy run on the main thread with all photos in memory), REL-030 (a reminder that is more than 10 minutes late, or missed while the phone was off, is dropped with no trace).

Areas read and found sound (analysis only, NOT TESTED at runtime): `Splitter.balances` and `GroupSplit.personBalances` use whole `Long` minor units, hand out the remainder deterministically and sum to exactly zero (Splitter.kt:17-33, GroupLogic.kt:200-210); `parseMinor` caps at 12 digits and rejects zero and negatives (Splitter.kt:83-91); group file crypto uses AES-GCM with the group id and magic as AAD, an 8 MiB cap checked before decrypt, and field-by-field cleaning plus owner checks in merge (GroupLogic.kt:109-188, GroupPacket.kt:263-337); group import is one Room transaction (GroupRepo.kt:307); LAN frames never allocate the claimed size up front and have a total read deadline (LanExchange.kt:35-44); no `fallbackToDestructiveMigration`, migrations 1 to 14 all present (AppDb.kt:162-164, 185-189); damaged JSON in SharedPreferences is caught almost everywhere (Routing.decode, RouteLibrary.decode, Budgets.decode, PlannerStore.decode and others use `runCatching`/try); restore replaces the database inside one transaction and writes new photos before deleting old ones (Backup.kt:249-286); foreground services call `startForeground` first thing in `onStartCommand`, catch refusals, and use `FLAG_IMMUTABLE` on every PendingIntent.

---

## 14. Money, groups, reports

### REL-001 | audit 14, 39 | P1 | CONFIRMED | Group item counter (`nextSeq`) goes backwards, so a new expense overwrites an old one
- Where: `group/GroupRepo.kt:172` (`join` creates the group with `nextSeq = 1L`), `:301-321` (`import` never raises `nextSeq`), `backup/Backup.kt:229-230` and `:272` (restore writes the saved `nextSeq` back), `backup/Snapshots.kt:55` (safety-copy restore does the same). Item ids are `<myUserId>/<n>` (GroupLogic.kt:36); the profile and user id survive leaving a group (GroupRepo.kt:183 deletes only group rows).
- Scenario A: leave a group, join again with the same invitation, friends send their copy back (it contains my old items `me/1`..`me/k`), then add an expense: `addExpense` takes `nextSeq = 1` and builds id `me/1`.
- Scenario B: restore an older backup or safety copy (or a backup on a new phone while friends already hold newer items): `nextSeq` is the old value.
- Result: `dao.putExpenses` uses `OnConflictStrategy.REPLACE` on `(groupId, id)` (GroupEntities.kt:58), so the old expense is replaced locally. On friends' phones the merge sees the same id with the same owner and keeps the larger `updatedAt`, so the old expense is replaced there too. No error, no count in the import result. Balances change for everyone.
- Verify: unit test on `GroupRepo` with an in-memory Room database. Create group, `addExpense` twice, `export`; `leave`; `join(invite)`; `import(file)`; `addExpense`; assert the new id is not `me/1` and that all three expenses exist. Same test with `Backup.export` of a database, two more expenses, then `Backup.restore` of the older export.
- Root cause: the counter is stored per phone and trusted, but the data it numbers can be restored or re-received from elsewhere.
- Fix: after every `import`, `join`, `restore` and snapshot restore set `nextSeq = max(nextSeq, 1 + highest n of any item whose owner is me)`; on restore add a gap (for example +1000) because friends may hold items this phone never saw. Optionally refuse an incoming packet entry that would not change when the sender's `updatedAt` is lower. No file-format change needed. Also see REL-028 (backup reads are not one snapshot).
- Risk: low; the change only ever moves the counter forward. Note in `GROUP_FORMAT.md` that the counter is a floor, not an exact value.

### REL-002 | audit 14, 36, 39 | P1 | CONFIRMED | `export` and `updateMe` write a stale copy of the group row, which can reset `nextSeq`
- Where: `group/GroupRepo.kt:291-297` (`export`: reads `g` at line 292, builds the file, then `dao.putGroup(g.copy(lastExportAt = now))` at 296, outside any transaction); `:230-238` (`updateMe`: `g` read outside the transaction, written inside it with `g.copy(sharePhone = ...)`).
- Evidence: `addExpense` and `postNotice` increment `nextSeq` in their own transaction (GroupRepo.kt:193-205). `export` is called from Wi-Fi sync worker threads (`LanSync.kt:132` and `:154`, pool of up to 4 connections plus `connect`), from Nearby (`NearbySync.kt:133`) and from the share button (GroupScreens.kt:417). Nothing serialises these with a user adding an expense.
- Sequence: export reads `nextSeq = 5`; the user saves an expense (`me/5`, `nextSeq` becomes 6); export finishes and writes the row back with `nextSeq = 5`; the next expense gets id `me/5` and overwrites the previous one (same result as REL-001).
- Verify: unit test with a fake clock and a DAO wrapper that suspends inside `export` after reading `g`, run `addExpense` in between, then `addExpense` again; assert distinct ids.
- Root cause: read-modify-write of a whole row with a stale object, no transaction, no mutex.
- Fix: replace the whole-row write by a targeted query (`UPDATE tgroup SET lastExportAt = :t WHERE groupId = :id`), and the same for `sharePhone` in `updateMe`; or do the read and write inside `db.withTransaction`. Add a repo-level `Mutex` for import, export and own edits as defence in depth.
- Risk: low.

### REL-003 | audit 14 | P2 | CONFIRMED | "Mark paid" can be tapped twice and records the repayment twice
- Where: `ui/Screens.kt:547-554` (button inserts a new `Settlement` expense inside `scope.launch`, no guard, nothing disables the button). The list is recomputed only after the database flow emits.
- Result: two repayment rows; the payer is now over-credited and the list shows a reverse payment owed the other way. The only fix for the user is to find and delete the row in History.
- Verify: NOT TESTED on device. Unit-testable part: `Splitter.settle` after two identical settlement rows returns a reverse transfer.
- Fix: keep a `Set` of `(from,to,amount,currency)` pressed this composition and ignore repeats, or disable the button until the flow has emitted a state without that transfer.
- Risk: low.

### REL-004 | audit 14 | P2 | CONFIRMED | Split a bill: two people with the same name give a wrong "N people, X each" line
- Where: `logic/MoneyFast.kt:35-50` (`transfers` and `message`) with `logic/Splitter.kt:19-23` and `:23` (names matched ignoring case and merged with `distinct()`).
- Evidence: `message` prints `named.size` people and `share(named)` = total / `named.size`, but `Splitter.settle` merges "Raj" and "raj" into one person, so the payments are worked out for one fewer person. The message can say "3 people, 33.33 each" while the payments settle for 2.
- Verify: unit test `SplitBill.message("t", [Person("Raj",3000),Person("raj",0),Person("Sam",0)], "USD")`; the transfers sum to 1500 each for two people while the headline says 1000 each.
- Fix: in `SplitBill`, merge duplicate names (case-insensitive) first and use that count in the text, or reject duplicates in the card with a plain message.
- Risk: low. Not shared with iPhone unless `ledgers-vectors` covers `SplitBill`; check before changing.

### REL-005 | audit 14 | P2 | CONFIRMED | Totals differ between screens, and "frozen" home values are not always frozen
- Where: `logic/Insights.kt:233-237` (`homeValue`: falls back to today's rates when no frozen value exists or the frozen value is in another home currency) against `logic/ExpenseReport.kt:68-72` (`homeAmount`: no fallback, the expense goes to "not included"). `ui/Screens.kt:394` and `logic/MoneyPlus.kt:196` store `homeMinor = null` when no rate was known at entry (`Insights.freeze` returns null, Insights.kt:240-241).
- Result 1: an expense entered before any rates were downloaded shows in the app totals, charts and budget (converted at today's rate, so it drifts) but is excluded from the PDF/CSV total and listed as "not included". Same expense, two answers.
- Result 2: changing the home currency re-values the whole history at today's rates in every screen (`homeCurrency != home` falls through to `convert`), although `Expense.homeMinor` is documented as "so later rate changes never alter old totals" (Entities.kt:26) and the report says "rate of the day each expense was entered" (ExpenseReport.kt:129). The report instead drops them.
- Result 3 (smaller): budgets are converted at today's rate (`Budgets.inHome`, MoneyPlus.kt:61-62) but spending uses frozen values, so a budget in a foreign currency compares two different rates.
- Verify: unit tests `Insights.summarize` vs `ExpenseReport.build` on an expense with `homeMinor = null` and rates present, and on an expense frozen in EUR with home switched to USD.
- Fix (decide by owner): either make `homeValue` return null when no frozen value exists and show "no rate known" everywhere, or make the report use the same fallback and label such lines "at today's rate". Keep the text honest in the report note.
- Risk: medium (visible numbers move). `freeze` and `homeValue` are shared with iPhone; update `ledgers-vectors.json` if the rule changes.

### REL-006 | audit 14 | P3 | CONFIRMED | Fee field accepts cents for currencies with no cents
- Where: `ui/Screens.kt:369-373` runs `Splitter.noCentsMessage` on the amount only; the fee goes through `Splitter.parseMinor(fee)` (line 368) and is saved by `Fees.expenseFor` (MoneyPlus.kt:193-197). A JPY fee "2.50" is stored as 250 minor units (shown as 2.50 JPY, "kept as hundredths").
- Verify: unit test `noCentsMessage("2.50","JPY")` is not applied to the fee path (review of `doSave`).
- Fix: apply `noCentsMessage(fee, currency)` in the same `when`.
- Risk: none.

### REL-007 | audit 14 | P3 | UNVERIFIED RISK | Very large amounts can saturate `freeze` and overflow the report sums
- Where: `logic/Insights.kt:241` (`Math.round(it * 100.0)` clamps at `Long.MAX_VALUE`); `logic/ExpenseReport.kt:82` (`total += h` as `Long`, no overflow check). `Splitter.parseMinor` allows 12 digits before the point (about 10^14 minor units).
- Scenario: a 12-digit slip in KWD converted to VND gives about 8e18 minor units, then a second such expense wraps the total negative. Realistic only after a typing slip, but a PDF handed to an employer with a negative total is a bad failure.
- Verify: unit test `freeze(99_999_999_999_999L, "KWD", "VND", rates)` and `ExpenseReport.build` with two such lines.
- Fix: cap an expense at a sensible limit (for example 10^9 units) in the form, or use `Math.addExact` and show "too large".
- Risk: low.

### REL-008 | audit 14 | P3 | UNVERIFIED RISK | Rates are frozen into expenses with no age or sanity check
- Where: `money/RateStore.kt:74-75` (new table accepted when it has 50 or more entries and USD is 1.0; no per-rate bound against the previous table); `ui/Screens.kt:394` (freeze at whatever is saved); `docs/Sync.kt:36-41` plus `DataSaver.on` default `true` (background refresh only on unmetered Wi-Fi). On mobile data abroad the table can be weeks old. The Money tab does show the age (Screens.kt:298), the freeze does not use it.
- Risk: one bad value in a feed (for example 0.00001 for a currency) would be frozen permanently into every expense in that currency.
- Verify: unit test `parseRates` with an outlier plus a new `RateStore.accept(old, new)` rule.
- Fix (PROPOSED): reject a new table when any rate moves more than about 40 percent against the previous table (keep the old one and say so), and show "rates are N days old" next to Save when older than 3 days.
- Risk: low.

### REL-009 | audit 14 | P3 | CONFIRMED | Editing an old expense after changing the home currency silently re-values it
- Where: `logic/ExpenseEdit.kt:15-21`. `sameMoney` also requires `old.homeCurrency == home`; after a home change a title-only edit re-freezes at today's rate.
- Fix: keep `homeMinor` when amount and currency are unchanged, whatever the home currency.
- Risk: low.

### REL-010 | audit 14, 39 | P3 | CONFIRMED | Deleting or editing a personal expense does not touch its group copy, and the dialog does not say so
- Where: `ui/Screens.kt:245-248` (delete removes the link only), `:400` (edit updates the personal row only). The group copy stays in the group and in settle-up.
- Fix: add one sentence to the delete and edit confirmations ("The copy sent to the group is not changed"), or offer to update it.
- Risk: none.

### REL-011 | audit 14, 36 | P3 | UNVERIFIED RISK | Saving an expense runs in the screen's coroutine scope and is not one transaction
- Where: `ui/Screens.kt:411-415` (`scope.launch { dao.insert(saved); ReceiptStore.attach; dao.insert(fee) }` from `rememberCoroutineScope`), message "Saved" is set at line 421 before the insert runs.
- Risk: leaving the tab immediately cancels the scope; a cancelled suspend insert may not run, or the main expense is saved without its fee. Window is tiny; consequence is a lost expense after "Saved" was shown.
- Verify: instrumented test that saves and navigates away in the same frame (NOT TESTED).
- Fix: run saves in an application-level scope, insert main and fee in one `@Transaction` DAO method.
- Risk: low.

### REL-012 | audit 14, 39 | P3 | CONFIRMED | Group text cleaning joins lines without a space; unknown members show as raw ids
- Where: `logic/GroupLogic.kt:91` (`GroupSanitize.text` removes control characters including newline, so "Meet at 5\nBring water" becomes "Meet at 5Bring water" in notices); `GroupLogic.kt:197` (`unitLabel` returns the raw `TM-XXXX-...` id when the member row is missing, for example before the first sync).
- Shared: changing `text` changes the group vectors (`docs/GROUP_FORMAT.md` section 5, `test-vectors.json`); do it on both platforms or not at all.
- Fix: replace line breaks by a space before removing other control characters; show "a friend" for an unknown id in settle-up lines.
- Risk: low on Android, needs iPhone parity.

---

## 15. Maps and safety

### REL-013 | audit 15, 38 | P1 | CONFIRMED | "Keep my trail" says ON after the service has stopped
- Where: `track/LiveShareService.kt:122-123` (`until` and `isOn` come only from SharedPreferences), `:63` and `:61-62` (`START_NOT_STICKY`, stop timer is a Handler), `ui/SosScreen.kt:129-137` (shows "On. 1 h 40 min left ... Your phone is saving where you go" from that value). `docs/BootReceiver.kt:17-34` does not clear it. `data/WipeList.kt:9` lists `tm_liveshare` only for erase.
- Evidence: if Android kills the service (battery manager, force stop, swipe from recents on some phones, reboot, low memory), the notification disappears and nothing records, but `until` stays in the future. The page keeps promising a trail and shows a growing point count that no longer grows.
- Reproduction (NOT TESTED): start a trail, `adb shell am force-stop`, reopen the SOS page: still "On".
- Verify (unit): extract a `TrailState` that needs both `until > now` and a heartbeat (last crumb or service-alive timestamp within 2 x `INTERVAL_MS`); test that a missing heartbeat gives "stopped".
- Fix: the service writes a heartbeat (for example in `record` and on each stop/start); the page treats "On" as `until > now && heartbeat fresh`, otherwise shows "The trail stopped when Android closed the app. Start it again." and offers restart (only from a tap while the app is visible, as now). Clear `until` in `BootReceiver`. Also show the time of the last point.
- Risk: low.

### REL-014 | audit 15 | P2 | CONFIRMED | An old "last known" position is recorded as a breadcrumb stamped "now" and used as a route start
- Where: `ui/Where.kt:36-42` (`lastKnown` returns a fix "even if it is old", no age limit); `ui/Where.kt` `rememberFix` starts `fix` from it; `ui/TakeMeBackScreen.kt:104-109` and `ui/WayBackUi.kt:178-183` insert `Crumb(..., timeMillis = System.currentTimeMillis())` for whatever `fix` holds once accuracy passes `Trail.shouldRecord` (accuracy only, Nav.kt:79-82); `ui/RouteCard.kt:84-85` and `:98-101` use `lastKnown` as the route start and for the saved-route match (400 m).
- Result: open Take me back in a new city with recording on: the first crumb is the position from hours or days ago (another city), stamped as the newest crumb. Retrace and the exported GPX then point at it. A route request starts from where the phone last was, not where it is; the app does not say how old the start is (Take me back does warn after 10 minutes, Directions does not).
- Verify: unit test around a new `CrumbPolicy.accept(fix, now)` (reject fix older than about 2 minutes, store the fix time, not "now").
- Fix: ignore fixes older than 2 minutes for crumbs and store `fix.timeMillis`; in Directions, wait for a fresh fix (`Where.fresh`) or show "using a position from N minutes ago" before asking for a route.
- Risk: low.

### REL-015 | audit 15 | P2 | CONFIRMED | Retrace follows every crumb ever saved, across different walks and days
- Where: `logic/Nav.kt:89-95` (`retraceTarget` takes `LatLon` only, finds the nearest crumb, then steps back to the first one at least 25 m away down to index 0); `ui/TakeMeBackScreen.kt:90` and `data/Entities.kt:320-325` (all crumbs, oldest first, trimmed only by count 3,000).
- Result: after reaching the start of today's walk the next target is the last crumb of an earlier walk (another day, another city). "When you reach the start it returns the very first crumb" (Nav.kt:87) is the oldest crumb in the database, which can be 1,000 km away. Nothing tells the user.
- Verify: unit test two walks 50 km apart in one list: standing at the first point of walk 2, the target must be that point (done), not walk 1's end.
- Fix: store crumb time in the retrace input and split the list at gaps (for example more than 30 minutes or more than 1 km between consecutive crumbs); retrace only the last segment; say "start of this walk reached".
- Risk: low.

### REL-016 | audit 15, 36 | P2 | CONFIRMED | Turn-by-turn service never ends and never warns when GPS is lost or switched off
- Where: `track/GuidanceService.kt:81-95` (`listen`; `onProviderDisabled`/`onProviderEnabled` empty, lines 88-89; if neither provider is enabled no update is requested and no message is given), `:117-124` (`tick` ends the service only through `StillWatch.isStill`, which needs a first fix: `logic/FollowGuard.kt:21` `anchor != null`, or `offSince`, which is set only in `onFix`).
- Result: with GPS off, in a tunnel, or after the user turns Location off, the notification keeps showing the first step and "Starting", nothing is spoken, and the foreground service holds the location type until the user finds the Stop button. With no fix ever, neither stop rule can fire. After a gap, the notification still shows the last turn as if current.
- Verify: unit test a `GuidanceWatchdog(nowMs, lastFixMs)` rule: no fix for 60 s gives "GPS signal lost" once; no fix for 10 minutes ends. Device behaviour NOT TESTED.
- Fix: track `lastFixAt`; in `tick` speak and notify "Lost the GPS signal" after about 60 s, end after 10 minutes without a fix; handle `onProviderDisabled` with the same message.
- Risk: low.

### REL-017 | audit 15, 36 | P2 | UNVERIFIED RISK | Saved-route library (up to about 1 MB of JSON) is decoded on the main thread during composition
- Where: `ui/RouteCard.kt:94-95` (`hasSaved` calls `RouteLibraryStore.load` which runs `RouteLibrary.decode`, a full JSON parse and a `Routing.decode` of every route), called without `remember` at `:217` inside the card body; `:67-68` (load/save of the whole library in one SharedPreferences string); `logic/Routing.kt:109` (1,500 points per route, up to 30 routes, `RouteLibrary.MAX_ENTRIES`). Estimated 20-40 k points, a 0.8-1.5 MB string, parsed on every recomposition and again in each loop step of "Save routes between my places" (lines 203-206).
- Risk: jank or an ANR on low-end phones while typing or while location updates recompose the card. Timing NOT TESTED.
- Fix: load once into `remember`/`produceState` on `Dispatchers.Default`, cache the parsed library in memory, store routes as files (one per route) instead of one preference string.
- Risk: low.

### REL-018 | audit 15 | P2 | UNVERIFIED RISK | A walker can be given a saved car route (and the reverse) with no mode warning
- Where: `logic/RouteLibrary.kt:44-50` (`find` uses a route of the other mode when the asked mode has none), `ui/RouteCard.kt:101-102` (note says only "saved ahead of time").
- Risk: pedestrian following a driving route (motorway slip roads, no footpaths, one-way streets) or a driver following a walking route (stairs, pedestrian zones). Safety-relevant. Whether the card header shows the route's own mode was not confirmed in this read.
- Verify: UI test that the card shows "Driving route" or "Walking route" from `route.mode` after a fallback.
- Fix: show the mode of the loaded route and, on a mismatch with the chosen mode, say it and ask before following.
- Risk: low.

### REL-019 | audit 15 | P3 | UNVERIFIED RISK | Progress snaps to the nearest segment anywhere on the line
- Where: `logic/Routing.kt:179-205` (`snap` picks the global minimum, no forward-only rule; arrival is `remaining < 25.0`).
- Risk: loops, out-and-back and routes whose end is near the start can show a wrong "remaining" or an early "You have arrived" when the phone passes near the other part of the line.
- Verify: unit test a U-shaped route whose ends are 40 m apart, with the position on the return leg's start.
- Fix: restrict the search to a window around the last known `along` (and allow a jump only after being off-route).
- Risk: medium (change in guidance maths); needs new tests.

### REL-020 | audit 15 | P3 | UNVERIFIED RISK | Spoken directions fail silently when English speech data is missing
- Where: `track/GuidanceService.kt:70-73` (`tts?.language = Locale.ENGLISH`, result ignored; `ttsReady` stays true even for `LANG_MISSING_DATA`).
- Result: no voice, the notification and vibration still work, nothing says voice is off.
- Fix: check the return code and put "Voice is not available on this phone" in the notification text once.
- Risk: none.

### REL-021 | audit 15 | P3 | CONFIRMED | Take me back arrow ignores compass accuracy
- Where: `ui/TakeMeBackScreen.kt` uses `rememberHeading` (`ui/Where.kt:129-160`) with no accuracy callback (`onAccuracyChanged` empty, Where.kt:134); only `ui/CompassScreen.kt:115` asks for calibration.
- Risk: a phone with an uncalibrated magnetometer points the safety arrow in a wrong direction with full confidence.
- Fix: pass the sensor accuracy into the screen and show "Move the phone in a figure 8" when `CompassLogic.needsCalibration`.
- Risk: none.

### REL-022 | audit 15 | P3 | CONFIRMED | Trail writes fail silently and `last` is advanced before the write
- Where: `track/LiveShareService.kt:84-97` (`last = p` set first, the insert is inside `runCatching` with nothing reported; `trim` after every insert).
- Result: a locked or closed database drops points with no trace; the next point is compared with a position that was never saved.
- Fix: set `last` after a successful insert; keep a failure counter shown on the SOS card ("N points could not be saved").
- Risk: none.

---

## 36. Crash and ANR risks

### REL-023 | audit 36, 37 | P1 | CONFIRMED | Manual backup, restore and safety copy run on the main thread and hold every photo in memory
- Where: `ui/SafetyScreen.kt:93-96` (`scope.launch` from `rememberCoroutineScope`, main dispatcher, calls `Backup.export` then writes the file), `:136-138` (`Snapshots.take` then `Backup.restore`), `:266` and `:281` (manual safety copy and restore). `backup/Backup.kt:102-181` has no `withContext`: it reads every document photo (`DocStore.load` = file read + AES-GCM decrypt, DocStore.kt:41-49), Base64-encodes it into one `JSONObject`, then `j.toString().toByteArray()` and `BackupCrypto.encrypt`, which runs PBKDF2 with 210,000 rounds (Backup.kt:60-66). `restore` does the reverse (JSON parse, Base64 decode, PBKDF2) at `:187-292`. Only the automatic weekly copy is moved to IO (`MainActivity.kt:371-375`).
- Result: seconds of frozen UI with many photos (ANR dialog after 5 s), and 3 to 4 copies of the data in memory (decrypted bytes, Base64 text, JSON string, UTF-8 bytes, ciphertext). `OutOfMemoryError` is not an `Exception`, so the `catch (e: Exception)` in `SafetyScreen.kt:143-145` does not catch it and the app crashes during a restore (the database transaction is atomic, so data stays safe; photos written first are cleaned only by the exception paths).
- Verify: instrumented test with 40 document photos of 3 MB and a measured main-thread block; also a unit test that runs `Backup.export` under `StrictMode`-like main checks (NOT TESTED).
- Fix: wrap export and restore in `withContext(Dispatchers.Default/IO)`; stream photos (write them into a zip entry per photo, or encrypt each photo separately) and add a size check with a plain message; catch `Throwable` (OutOfMemoryError) and show "Too big to back up. Remove some photos or back up without photos."
- Risk: medium (format change if photos are streamed; keep version 7 reading for old files, and the iPhone reader described in `GROUP_FORMAT.md` section 8 needs the same).

### REL-024 | audit 36 | P3 | UNVERIFIED RISK | `dataSync` foreground services have no `onTimeout` (Android 15, targetSdk 35)
- Where: `compare/KeepAliveService.kt:44-111`; manifest `androidx.work.impl.foreground.SystemForegroundService` with `dataSync` (AndroidManifest.xml:146-149). No `onTimeout` in the codebase (grep).
- Risk: Android 15 caps `dataSync` at about 6 hours a day and calls `onTimeout`; a service that does not stop in time crashes the app. The price search runs up to about 8 minutes and Get Ready is a one-off download, so this is unlikely in normal use.
- Fix: add `onTimeout(startId, fgsType)` that stops the service and ends the search or hands the job back to WorkManager.
- Risk: none.

### REL-025 | audit 36, 37 | P3 | CONFIRMED | Database and photo keys are saved with `apply()`
- Where: `data/KeyStore.kt:25` (`prefs.edit().putString(entry, ...).apply()`), the same file serves the document-photo key (`DocStore.REAL_KEY`).
- Result: the key is created and used immediately but written to disk asynchronously. If the process dies in that moment (first run), the next launch finds no stored key, generates another one and the first database or photo set can never be opened. Only data written in the first moments is at risk, so the window is tiny; the failure is a permanent "could not be opened".
- Fix: `commit()` on the first key write (it runs once).
- Risk: none.

### REL-026 | audit 36, 38 | P3 | UNVERIFIED RISK | Workers retry without a limit; boot receiver has no time guard
- Where: `docs/EventReminders.kt:156-161` and `docs/Sync.kt` (`catch (e: Exception) { Result.retry() }` for any error, including a database that cannot be opened); `docs/BootReceiver.kt:22-33` (`goAsync` then database open and several reschedules, `finish` only in `finally`).
- Risk: a permanently failing worker is retried with growing back-off forever (battery, noise); a slow cold boot can run past the broadcast limit.
- Fix: `runAttemptCount >= 5` then `Result.failure()`; wrap the receiver's work in `withTimeout(8_000)`.
- Risk: none.

---

## 37. Data integrity

### REL-027 | audit 37 | P3 | UNVERIFIED RISK | Schema export is off, so migrations cannot be checked against Room's own schema
- Where: `data/AppDb.kt:14` (`exportSchema = false`); migrations are hand-written SQL (AppDb.kt:47-160). If a table or column differs from what the entities expect, Room throws at first open; `probe` (AppDb.kt:196-205) turns that into the "Your data could not be opened" page whose only action besides "Try again" is "Start fresh" (erase) (MainActivity.kt:267-281).
- Risk: a bad migration in a future release looks like corruption and invites the user to erase their data.
- Verify: set `exportSchema = true`, commit the JSON per version and add a `MigrationTestHelper` test for every step (androidTest, NOT RUN on this PC); the existing upgrade test uses `allMigrations`.
- Fix: the above, and make the recovery page say "Do not erase. Update the app or contact support" when the error is a schema mismatch.
- Risk: none.

### REL-028 | audit 37 | P3 | CONFIRMED | Backup reads are not one snapshot; restore is atomic only for the database
- Where: `backup/Backup.kt:102-177` (each table read by its own query, no `db.withTransaction`; `groupsNow()` is read before `allExpensesNow()`, so an expense added in between has a number at or above the saved `nextSeq`, which feeds REL-001); `:287-290` (settings, reminders and notes are applied after the database commit; a failure leaves new data with old settings).
- Fix: export inside `db.withTransaction { }`; apply settings first into temporary values or accept the order and report a partial restore.
- Risk: low.

### REL-029 | audit 37 | P3 | CONFIRMED | A few writes are not atomic and one temp file is never cleaned
- Where: `nearby/AreaPlaces.kt:60` and `compare/SearchManager.kt:269` (`writeText` straight onto the target; an interrupted write leaves a half file that then fails to parse and is silently treated as empty); `backup/Snapshots.kt:24` and `:42` (`snap-<t>.tmp` left behind by a crash is never listed or deleted). The other stores use `SafeFile.writeTextAtomic` (data/SafeFile.kt:11).
- Fix: use `SafeFile.writeTextAtomic`; delete `*.tmp` older than a day in `Snapshots.list`.
- Risk: none.

---

## 38. Lifecycle and recovery

### REL-030 | audit 38 | P2 | CONFIRMED | Plan reminders are dropped when late by more than 10 minutes or missed while the phone was off
- Where: `docs/EventReminders.kt:136` (`if (start < now - 10 * 60_000L) ... return false`), `logic/PlanLogic.kt:207-216` (`allowImmediate = false` for a restart or re-check returns no reminder), `docs/EventReminders.kt:98-105` and `docs/BootReceiver.kt:26` (reschedule after reboot uses `replace = false`, so `allowImmediate` is false).
- Result: Doze, a dead battery or an off phone that delays a job past 10 minutes means the notification is never shown and nothing records it. After a reboot a reminder whose moment passed while the phone was off is not shown, even when the event has not started yet. `docs/KNOWN-LIMITS.md` says reminders "can be a few minutes late"; it does not say they can vanish.
- Verify: unit tests on `EventReminders.fire` with `now = start + 11 min` (returns false today) and on `reminderTimes(start, leads, now, allowImmediate = false)` when the lead has passed but the start is still ahead.
- Fix: for an event that has not started, post a late reminder ("Starts in 12 min") instead of dropping it, and mark which reminders already fired (set of job names in preferences) so a reboot can tell "already shown" from "missed". Add one line to `KNOWN-LIMITS.md`.
- Risk: low. Same applies to `CheckIn` (below).

Related note (not a separate finding): the safety check-in uses the same WorkManager path (`docs/CheckIn.kt:102-112`, `fire` returns false when notifications are off and the worker still reports success, :145-150). The screen states the limit (SosScreen.kt, "Do not rely on it as your only safety step") and shows "time has passed" when opened; reliability on real phones with battery savers is NOT TESTED.

What survives (by reading): reminders and check-in deadline survive a restart through WorkManager's own store plus `BootReceiver` (`docs/BootReceiver.kt:19-31`); `GuidanceService` and `LiveShareService` do not (both `START_NOT_STICKY`, by design); `ConversationService` does not; the saved route, route library, trail points and settings are on disk; the unsaved expense form, the Settle list and open dialogs are not.

---

## 39. Synchronization

### REL-031 | audit 39 | P2 | CONFIRMED | A forged removal is permanent, and removed members can still add expenses
- Where: `logic/GroupLogic.kt:162-167` (a removal is accepted when its `removedBy` equals the leader id; the leader id is public in every invitation; once removed, `have.removed -> continue` ignores every later change, including the leader's own correction), `:172-178` (expenses are merged with no check of the owner's membership or removed state), `GroupRepo.kt:259-268` (removal by the leader only changes a flag).
- Evidence: all group members share one key (docs/KNOWN-LIMITS.md says any member can write changes that look like they came from someone else). The known limit covers forging edits; it does not say that one forged entry `{u: X, r: true, rb: <leader>, t: big}` removes X (or the leader) for everyone with no way back except a new group code.
- Result: a malicious or buggy member can remove anyone, permanently. A removed member (whose key still works) can keep adding expenses and being listed as payer or sharer; settle-up includes them (GroupLogic.kt:196-197).
- Verify: unit test `GroupMerge.merge` with a forged removal of the leader; second test an expense by a removed owner is accepted (it is today).
- Fix: do not treat a removal as final unless it is newer than the member's own latest entry only when the member is the leader or the removal is made by the leader on this phone (record local origin), or let the leader undo a removal with a larger `t`; reject expenses whose owner is removed (rule change, needs the same change in `GROUP_FORMAT.md` section 6 and the merge vectors). Advise "New group code" in the removal dialog.
- Risk: medium (shared merge rules; vectors must change on both platforms).

### REL-032 | audit 39, 36 | P3 | CONFIRMED | Export has no size limit, importers refuse files over 8 MiB, and imports decode on the main thread
- Where: `logic/GroupLogic.kt` `GroupCrypto.encrypt` (no cap; GroupPacket.kt:263-270) against `peekGroup` (`blob.size > MAX_FILE_BYTES` returns null, :274). 20,000 expenses with 50 people in each `sharedWith` is about 24 MB. `ui/GroupScreens.kt:318-321` calls `repo.import` from the screen scope: the Room transaction moves to the database executor, but decrypt, JSON parse, sanitising and merge (a regex per field, `toSortedMap`, one SHA-256 per tie) run on the main thread.
- Result: a very large group quietly stops syncing ("not a Travel Buddy group file") and a large import can freeze the screen.
- Verify: unit test export of 25,000 synthetic expenses then `peekGroup`.
- Fix: refuse to export (or split) above the cap with a plain message; run `import` in `Dispatchers.Default`.
- Risk: low. Limits live in the format doc.

### REL-033 | audit 39 | P3 | UNVERIFIED RISK | Nearby sync accepts every connection from a matching group tag and exports for each
- Where: `group/NearbySync.kt:96-102` (`onConnectionInitiated` accepts after the tag check, no authentication-token comparison), `:104-107` and `:128-138` (each success runs `repo.export` and sends a file), no cap on connections (LAN has `MAX_CONNECTIONS = 4`, LanExchange.kt:19).
- Result: a stranger who learns the group id (it is in every file name header, GROUP_FORMAT.md section 3) can connect repeatedly; they only receive ciphertext, but each connection costs a full export and a file in `cacheDir/nearby`.
- Fix: cap concurrent connections and total sends per session; compare the Nearby authentication token on both screens (PROPOSED).
- Risk: low.

### REL-034 | audit 39 | P3 | UNVERIFIED RISK | "Stay close and it will try again" is not backed by code
- Where: `group/NearbySync.kt:117-122` (failure only pushes a message), `:96-107`/`:88-93` (a new connection is started only from `onEndpointFound`, which does not fire again for an endpoint that stays in range), `:117-120` (`incoming` entry for a failed payload is not removed).
- Result: an interrupted transfer may need the user to stop and start sync again; the text suggests it is automatic.
- Fix: on failure, drop the peer from `peers/sent/got` and call `requestConnection` again after a short delay (limit 3 tries), or change the text.
- Risk: none.

### REL-035 | audit 39 | P3 | PROPOSED ENHANCEMENT | Per-member signing keys for group entries
- Why: with a shared key every authenticity rule (owner of an expense, leader-only removal and notices) depends on a field the sender writes. A per-member signing key (public key announced in the member entry, signature over each expense and over each removal) would make REL-031 and the "looks like someone else" limit go away.
- Cost: format version 2, new vectors on Android and iPhone, migration of existing groups, key storage in `GroupMemberRow`. Not for launch; list for the owner.

Replay and repeated imports (by analysis, NOT TESTED): applying the same packet twice changes nothing (last-writer-wins with a deterministic tie-break, GroupLogic.kt:133-137, 172-188), an old packet cannot overwrite a newer edit, deletes are tombstones, the 20,000 and 200 caps cut the same entries on every phone because entries are processed in id order (GroupLogic.kt:158, 172, 180). Old and new versions: a packet with `v` other than 1 is refused with "from a newer version" (GroupPacket.kt:313); there is no tolerance for a future `v: 2` reader on this side, which is acceptable now.

## Not tested (needs a device, a second phone, or measurement)
Foreground-service behaviour after force-stop, reboot and OEM battery managers; Android 12 to 15 start restrictions; location accuracy and staleness in real use; ANR timing for REL-017 and REL-023; Nearby, Bluetooth and Wi-Fi sync between two phones; WorkManager timing under Doze; backup of real photo sets; iPhone parity of any shared rule.
