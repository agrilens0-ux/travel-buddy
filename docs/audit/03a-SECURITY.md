# 03a. Security audit (static, Android only)

Date: 2026-12-29. Branch `launch-prep-and-simplify`, HEAD `70e64d0` (version 0.23.0, build 35).
Method: read-only static code review against OWASP MASVS v2 / MASTG. Nothing was run: no Gradle, no adb, no emulator, no fuzzing. Every item that needs a running phone is marked NOT TESTED.
Scope: Android app under `app/src/main/java/com/travelmate/app/`, `AndroidManifest.xml`, `res/xml`, `app/build.gradle.kts`, `proguard-rules.pro`, and the docs named in the brief. The merged release manifest in `app/build/intermediates/merged_manifests/release/` (built 2026-12-29 22:19) was read to check library components; it is a build artifact and may differ from a clean build. iPhone (Swift) code was not reviewed.
Secrets: `keystore.properties` and `local.properties` were not opened. `git ls-files` shows neither is tracked, and `.gitignore` lists both plus `*.jks`, `*.keystore`.

Severity: P0 critical, P1 high, P2 medium, P3 low. Status: CONFIRMED (verified in code), UNVERIFIED RISK (plausible, needs runtime or more evidence), PROPOSED ENHANCEMENT (no flaw today, would raise the bar).

## 0. What was checked and found sound

These were verified and are not findings. They are listed so nobody re-audits them.

- Database: Room over SQLCipher (`data/AppDb.kt:184` `SupportOpenHelperFactory(DbKey.get(...))`), random 32-byte passphrase per database, wrapped by an AES-256-GCM Android Keystore key (`data/KeyStore.kt:30-31,43-51`). Real, decoy and document keys are separate (`DbKey.REAL/DECOY`, `DocStore.REAL_KEY/DECOY_KEY`). Tables include expenses, plans, vault passwords, documents, contacts, medical card, groups (with group keys), crumbs (trail), AI cache, transcripts.
- Document photos and PDFs: AES-256-GCM, random 96-bit IV, atomic write (`data/DocStore.kt:28-38`), names without path separators (`DocStore.kt:42,54`).
- Android backup: `allowBackup="false"`, `fullBackupContent="false"`, and `data_extraction_rules.xml` excludes root, file, database and sharedpref for both cloud backup and device transfer. Keystore keys are not transferable, so a transferred `tm_keys` would be useless anyway.
- Backup file `.tmb`: PBKDF2-HMAC-SHA256 (210,000), 16-byte random salt, AES-256-GCM, magic as AAD (`backup/Backup.kt:56-93`). Wrong password and tampering are both rejected by the GCM tag. Restore is one transaction and old photo files are removed only after it succeeds (`Backup.kt:249-286`). Restored settings go through a type-checked allow-list (`backup/BackupSettings.kt:15-77`).
- Safety copies (`backup/Snapshots.kt`): random 32-character password, sealed by the Keystore key, so the files are unreadable off the phone.
- Manifest: the only app component with `exported="true"` is `MainActivity` (`AndroidManifest.xml:66`). All services, the boot receiver, widget receivers, `RestartActivity`, `EmergencyInfoActivity` and the `FileProvider` are `exported="false"`. Library components that are exported (`SystemJobService`, `DiagnosticsReceiver`, `ProfileInstallReceiver`, Nearby `WakeUpService`) are protected by system permissions (merged manifest lines 309, 355, 426, 450). No `debuggable`, no `usesCleartextTraffic`, no `networkSecurityConfig`: with targetSdk 35 cleartext is blocked by the platform default.
- PendingIntents: every one found uses `FLAG_IMMUTABLE` with an explicit component (grep of all `PendingIntent.get*` calls; `KitNotifier.kt:32`, `Widgets.kt:17`, `NextPlanWidget.kt:47`, services).
- FileProvider paths are limited to `cache/camera/`, `cache/guidecam/`, `cache/reports/` (`res/xml/file_paths.xml`).
- FLAG_SECURE on `MainActivity` and `EmergencyInfoActivity` in non-debug builds (`MainActivity.kt:119`, `EmergencyInfoActivity.kt:37`). Compose dialogs inherit it by default; no `SecureFlagPolicy.SecureOff` anywhere.
- Debug lock bypass `tm_skip_lock` is guarded by `BuildConfig.DEBUG` (`MainActivity.kt:121`).
- PIN: PBKDF2-HMAC-SHA256 120,000, 16-byte salt, constant-time compare, both hashes always computed (`security/PinStore.kt:12,66-70`). Delay schedule 30 s, 1, 5, 15, 30 min after 5 wrong tries, persisted, uses uptime clock with wall-clock fallback and never shortens when the clock moves back (`security/PinDelay.kt:16,33-40`). "Erase after N" counter is separate and still works. Duress PIN and real PIN cannot be equal (`PinStore.kt:53-54`). The decoy session cannot open any page except its own four tabs (`MainActivity.kt:345-352` `open()` returns early in decoy; widget and shared-image requests are ignored in decoy at lines 392-401).
- Imports: trip file/link is size-capped and parsed by `org.json` (`logic/TripFile.kt:56-61,75-99`); GPX/KML are parsed by a linear hand-written scanner with a 2 MB cap and no XML parser, so there is no XXE (`logic/PlaceFile.kt:45-110`; GPX export only elsewhere); group files are capped at 8 MB, GCM-authenticated, and every field is re-validated by `GroupSanitize` (`logic/GroupPacket.kt:20-36,70-96`, `logic/GroupLogic.kt:90-120`); LAN frames never allocate the claimed size up front (`logic/LanExchange.kt:34-45`); QR text goes through `GroupInvite.decode` regex checks; Vosk zip extraction is zip-slip and size guarded (`speech/VoskModels.kt:94-124`).
- Downloaded native code: the Whisper engine `.so` is pinned by SHA-256, re-hashed immediately before `System.load`, and set read-only (`speech/WhisperNative.kt:40-42,89-97`). The sherpa AAR is checksum-checked in the Gradle script. Whisper model files are hash-checked (`speech/WhisperModels.kt:117,139`).
- WebViews (compare feature): `allowFileAccess=false`, `allowContentAccess=false`, no `addJavascriptInterface`, no `setWebContentsDebugging`, hidden reader is never attached to a window, cookie jar wiped after each search, travel sites only (`compare/SiteReader.kt:83-110`, `ui/UnlockScreen.kt:91-116`). `shouldOverrideUrlLoading` restricts the visible browser to http(s) and the site's own domains.
- Logging: only 8 `Log.*` calls, none with user content; crash reports keep structural exception messages only and redact keys (`diag/CrashLog.kt:37-60`).
- AI: key is sent in a header only, redirects are not followed (`ai/Backends.kt:35`), Gemini key is in `x-goog-api-key` not the URL, provider errors are scrubbed of keys, `Scrubber` removes cards, emails, phones, IDs before text goes out and the user sees a preview. AI is off by default.
- Dependencies are bundled; no remote code loading other than the hash-pinned engine above.

## 1. Findings

### SEC-001 | Audit 16 (also 20) | P1 | CONFIRMED
**Notes, saved conversations, trip plans, imported trip files, receipt photos, live-price results and many settings files are plaintext on disk, while the privacy text says everything is in an "encrypted store".**
Files: `data/NotesStore.kt:63`, `data/ConversationStore.kt:63`, `ui/TripPlannerScreen.kt:86`, `data/TripFileStore.kt:24`, `money/ReceiptStore.kt:18,28`, `compare/SearchManager.kt:76-78,269`, `docs/PRIVACY-POLICY.md:8,32`, `app/src/main/assets/help/privacy.md:8,32` (same text shown in the app), `data/WipeList.kt:9-26`.
Description: Only the SQLCipher database, document photos (AES-GCM), safety copies and the AI key are encrypted. These are written as ordinary files or SharedPreferences in the app-private area with no encryption:
- `files/notes.json` (notes saved from Speak, Talk, Camera), `files/conversations.json` (finished conversations), `files/trip_plans.json`.
- `files/trips/*` (imported agent trip files: hotel address and phone, driver phone, booking confirmation numbers, traveller names).
- `files/receipts/e<id>.jpg` (receipt photos), `files/pickup/logo_*.png`, `files/compare_live` (routes and dates searched).
- SharedPreferences: `tm_trips` (trip names, dates, links), `tm_trip` (home country, budget), `tm_people` (companions' names), `tm_place_notes`, `tm_routes` and `tm_route` (saved routes with coordinates), `tm_ekit` (lock-screen emergency card text and last position; by design, see SEC-003 note), `tm_compare` (last 5 searches), `tm_tready` (pickup name, hotel text), `tm_ledgers`, `tm_checkin` (contact id), `tm_ai` (see SEC-007).
Reproduction / verify: on a debuggable build or rooted device, `adb shell run-as <id> cat files/notes.json`. NOT TESTED at runtime; the code path is unambiguous (`f.writeText`, `SafeFile.writeTextAtomic(file, json)`).
Evidence: `class NotesStore(private val file: File, ...)` with `File(ctx.applicationContext.filesDir, "notes.json")` and `SafeFile.writeTextAtomic(file, NotesLogic.toJson(list).toString(), writer)`; privacy text: "Your expenses, documents, passwords, notes, maps, translations and chats stay on your phone, in an encrypted store" and "Data on your phone is encrypted".
Root cause: these stores predate or sit outside the SQLCipher database; protection relies on the Android app sandbox only.
Impact: anyone who can read the app's private storage (rooted phone, forensic extraction of an unlocked phone, malware with root, a debuggable build) reads conversations and notes with no key. The public wording is then inaccurate, which matters because owner item A1/A2 publishes it to the stores.
Recommended fix: (a) minimum, before launch: change the policy and help text to say exactly what is encrypted (database, document photos, backups, AI key) and what is only protected by the phone's app sandbox (notes, conversations, trip files, receipts, settings). (b) better: move notes and conversations into the SQLCipher database (a new Room table plus a one-time migration that imports the JSON and deletes the file), and encrypt receipt photos with the same `DocStore` AES-GCM scheme; for the small settings files use `DbKey.seal` on the sensitive values.
Risk of fix: (a) none. (b) migration bugs could lose notes; needs a tested migration, backup support (notes are already in the backup JSON), and iPhone parity (`docs/PARITY`).

### SEC-002 | Audit 19 | P2 | CONFIRMED
**A web link or any app can make Travel Buddy import an attacker-written trip, replacing "my hotel" and adding plan items, with no confirmation and no signature.**
Files: `AndroidManifest.xml:69-80`, `ui/TripLink.kt` (`take`), `MainActivity.kt:515-525`, `ui/MyTripsScreens.kt:108-119`, `data/TripFileStore.kt:80-110`, `logic/TripFile.kt:54`.
Description: The launcher activity is exported with a BROWSABLE `travelbuddy://trip?code=...` filter and a VIEW filter for `content://` + `application/json`. After the user unlocks, `LaunchedEffect` imports the text immediately. `TripImporter.import` inserts plan events and schedules reminders, inserts the hotel as a Pin, and when the trip has not ended calls `pins.clearHome()` and marks the new pin as home, so "Take me back" / Way back / Directions now point to attacker-chosen coordinates. `TripActions.adopt` also makes it the active trip when none is active. The result is shown in a dialog only after the data is saved. Hotel and "driver" phone numbers get call/WhatsApp buttons. The trip file format has no signature ("any trailing signature part is ignored").
Reproduction: from another app or a web page open `travelbuddy://trip?code=<trip JSON or XPT1- code with a future end date and a hotel lat/lon>`; unlock the app; check Menu > Trips and Take me back. NOT TESTED.
Evidence: `LaunchedEffect(incomingTrip) { ... TripLink.note = importTripText(this@MainActivity, db, text) }`; `if (!finished) pins.clearHome()` then `Pin(... home = !finished, kind = "hotel")`.
Root cause: the feature was designed for trusted agents sending files; a deep link is an untrusted input channel and the import has no consent step.
Impact: integrity of safety-relevant data (home hotel, plan reminders, contact numbers); a social-engineering vector (fake driver or hotel number). It needs the victim to tap a link and unlock, and the user does see a "Trip added" dialog afterwards, so P2 rather than P1.
Recommended fix: show a confirmation screen first ("Add this trip from an outside source? Title, dates, hotel name shown") and import only on tap; for the hotel, do not take over the home pin automatically, ask "Use as my hotel?". Optionally: accept the `travelbuddy://` link only as "open the import screen with this text", never as an import.
Risk of fix: one extra tap for agents' clients; the iPhone app should behave the same (shared test vectors).

### SEC-003 | Audit 17 | P2 | CONFIRMED
**While the decoy PIN session is open, real plan titles still appear in notifications (and, if switched on, on the home-screen widget).**
Files: `docs/EventReminders.kt:124-146`, `widget/NextPlanWidget.kt:56-69`, `docs/PrivateNotif.kt` (lock-screen only), `data/AppDb.kt:177-180`.
Description: Reminder workers and the widget call `AppDb.get(app)` (the REAL database) regardless of which session is open. `PrivateNotif` hides details only on a locked screen (public version). A coercer holding an unlocked phone that is running the decoy sees a heads-up notification with the real event title, e.g. `setContentTitle(if (leave) "Time to leave: ${e.title}" else e.title)`. The widget is off by default and states its trade-off (`NextPlanWidget.kt:57`), but it also reads the real plan while the app is locked or in decoy. Document-expiry and check-in notifications are generic ("Document reminder"), so plan reminders are the leak.
Reproduction: set a decoy PIN, create a plan item for 5 minutes ahead, log in with the decoy PIN, wait for the reminder, pull down the shade. NOT TESTED.
Root cause: background components are not decoy-aware; the decoy design covers only the in-app session.
Recommended fix: when a duress PIN is set, make plan reminders generic ("A reminder" for title and text) in the shade as well as on the lock screen, or add a switch "Hide details in notifications even when the phone is unlocked" that defaults on when a decoy PIN exists. Do not shorten any lock delay. Tell users in the decoy help text that notifications and widgets are not covered.
Risk of fix: reminders become less informative; users must open the app to see what the reminder is. Needs iPhone parity.

### SEC-004 | Audit 20 | P2 | CONFIRMED (file location UNVERIFIED)
**"Erase all data" and the wrong-PIN wipe leave the offline map database (regions and cache) and the saved area places on the phone, and these reveal where the hotel is and where the person has been.**
Files: `data/WipeList.kt:9-37`, `data/AppDb.kt:236-261`, `maps/MapOffline.kt:136-145,199-205`, `logic/Helpers.kt:93`, `nearby/AreaPlaces.kt:53-57`, `docs/KNOWN-LIMITS.md` (Erase all data bullet).
Description: Get-ready and Maps create MapLibre offline regions around the hotel (about 2 km street map plus a wide map) and the region metadata holds a name, country and bounding box. MapLibre also keeps an ambient tile cache of areas the person viewed. `wipeReal` does not call `OfflineManager`/`region.delete` or clear the cache, and `WipeList` has no entry for MapLibre's database (`mbgl-offline.db` family; `StorageLogic` classifies paths containing "mbgl", `Helpers.kt:93`, proving the files exist in app storage). `files/area_places` (Overpass places for each saved area, file name derived from the area name) is on `keptFiles`. `docs/KNOWN-LIMITS.md` says downloaded map packs hold "no personal data", which is not true for a map built around a hotel. `WipeCoverageTest` cannot see this: it only matches `File(...filesDir..."name")` patterns in source (`WipeCoverageTest.kt:23-24`).
Reproduction / how to verify: save a hotel, run Get ready, run Erase all data, then open Maps > saved areas or check `files/` and `databases/` for the MapLibre database (NOT TESTED; the exact folder depends on the MapLibre 11.13 path, which was not confirmed).
Root cause: map data was classified as public data; the wipe list only covers files the app writes itself.
Impact: after a duress or wrong-PIN wipe, a forensic reader still learns the hotel area and viewed areas. The duress scenario is exactly where the wipe is meant to remove location history.
Recommended fix: on wipe, delete every `OfflineRegion` (list then `delete`), call `OfflineManager.clearAmbientCache()` and `resetDatabase()`, and delete `area_places`. Add them to `EraseAll`/`wipeReal`. Update `KNOWN-LIMITS.md`. Extend `WipeCoverageTest` (or an instrumented test) to assert that no `mbgl*` file remains.
Risk of fix: the traveller loses saved maps after a wipe (that is the intent). MapLibre calls must run on the main thread and be awaited before the process is killed by `EraseAll.restart`.

### SEC-005 | Audit 17 (and 16) | P3 | CONFIRMED
**None of the 10 password-style fields (app PIN, decoy PIN, lock-screen PIN, backup password, restore password, vault password, AI key) sets a password keyboard type.**
Files: `MainActivity.kt` (LockScreen `OutlinedTextField(pin ...)`), `ui/SafetyScreen.kt:188,289-330`, `ui/Screens.kt:759`, `ui/SettingsScreen.kt`, `ui/Checks.kt:132`.
Evidence: `PasswordVisualTransformation()` used 10 times in 5 files; `KeyboardType.Password` and `NumberPassword` appear zero times (grep).
Description: `PasswordVisualTransformation` only masks the characters on screen. Without `KeyboardOptions(keyboardType = Password / NumberPassword)` the keyboard may offer suggestions, learn typed words and show a full text keyboard for a numeric PIN (also an extra tap-pattern clue). MASTG-TEST: keyboard cache of sensitive input.
Recommended fix: `keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)` for all PIN fields, `Password` for backup, restore, vault and AI key fields; `autoCorrectEnabled = false`.
Risk of fix: none; check on one device that the number pad appears.

### SEC-006 | Audit 17 | P3 | CONFIRMED
**Change PIN and Remove PIN check the current PIN with no delay and no failure counter.**
Files: `ui/SafetyScreen.kt:304,312`; compare `MainActivity.kt:196-216`.
Description: `pins.check(curPin)` is called directly. It does not call `registerDelayFailure`, `recordFailure` or `delayRemainingMs`. Someone using the phone inside the unlock grace window (30 s to 15 min) can guess the current PIN without limit to learn it, change it (locking the owner out) or remove it. The decoy session never shows this card (`SafetyScreen.kt:255`), so the decoy is safe.
Reproduction: unlock, open Menu > Backup and security, enter wrong "Current app PIN" repeatedly. NOT TESTED.
Recommended fix: route both buttons through the same delay and wrong-try counter as the lock screen (do not loosen anything), and require the current PIN for "Change PIN" with the same erase-after-N rule as the lock screen if that option is on.
Risk of fix: a wrong guess in Settings could now trigger the "erase after N" wipe; say so in the card text.

### SEC-007 | Audit 16/18 | P3 | CONFIRMED
**If the Keystore refuses, an AI API key is silently stored as base64 plaintext in `tm_ai`.**
File: `ai/AiSettings.kt:55-57,64-68`.
Evidence: `catch (e: Exception) { PLAIN + Base64.encodeToString(bytes, Base64.NO_WRAP) }`.
Description: the fallback exists so Save always works. The settings screen does tell the user (`ui/SettingsScreen.kt:116`), so it is disclosed. The key is wiped by `AiSettings.wipe()` and excluded from backups. It stays readable to anyone with access to the app's private storage on those phones.
Recommended fix: keep the fallback only after an explicit "Save anyway" confirmation, or refuse to save and show the reason. Show a warning colour for the "kept in private storage" line.
Risk of fix: some phones with broken Keystores cannot use the AI feature (which is optional and off by default).

### SEC-008 | Audit 18 | P3 | PROPOSED ENHANCEMENT
**The Keystore wrapping key has no hardening options, "hardware-backed" is claimed but not checked, and the PIN is not a cryptographic factor.**
Files: `data/KeyStore.kt:8-18,43-51`, `ai/AiSettings.kt:8`, `security/PinStore.kt:12-26`.
Description: `KeyGenParameterSpec` sets AES-256-GCM only: no `setIsStrongBoxBacked`, no `setUnlockedDeviceRequired`, no user-authentication binding, no `KeyInfo.isInsideSecureHardware` check. The PIN and biometrics are UI gates: the DB key is unwrapped for any code running as the app UID, with or without the PIN. So the PIN protects against an unrooted person using the phone, but not against file/Keystore access in the app's own process (root, instrumentation, debuggable build). The PIN hash itself (PBKDF2 120k, 4 to 12 digits) can be brute-forced quickly offline by someone who can read `tm_pin`, but that does not unlock data either. This is a valid design for a no-server app that must open widgets and reminders while locked; it should be stated plainly.
Recommended fix: (1) try StrongBox with fallback to TEE (`setIsStrongBoxBacked(true)` inside try/catch). (2) For the AI key only, `setUnlockedDeviceRequired(true)` (the key is only needed in the foreground). (3) Add one sentence to Help/KNOWN-LIMITS: "The PIN stops people using the app; it does not encrypt the data by itself." Do NOT bind the database key to biometrics (would break reminders, widget, trail service and cause data loss on biometric changes).
Risk of fix: StrongBox key creation is slower and fails on some devices (hence fallback); an existing key cannot be migrated in place, so only new installs benefit unless the wrapped blobs are re-wrapped.

### SEC-009 | Audit 18 | P3 | UNVERIFIED RISK
**First-run key generation is not synchronised and is persisted with `apply()`, so a race or a process kill right after first use can orphan an encrypted file.**
File: `data/KeyStore.kt:25-33` (`DbKey.get`), used by `AppDb.build` (synchronised on AppDb only) and `DocStore.key()` (not synchronised).
Description: two threads asking for a not-yet-existing key (for example the first two document photos saved from different coroutines, or a worker and the UI on first run) can each generate a key; the last `apply()` wins, and a file written with the other key becomes unreadable. If the process is killed between the SQLCipher open and the asynchronous flush of `apply()`, the database is created with a key that was never saved, and the next start shows the "Your data could not be opened" recovery page. Both cases lose data, not secrets. Probability is low and was not reproduced.
Recommended fix: make `get` `@Synchronized` and persist with `commit()` before returning a fresh key.
Risk of fix: none (one extra small disk write at first run).

### SEC-010 | Audit 18 | P3 | PROPOSED ENHANCEMENT
**KDF cost is below current OWASP guidance and the backup header carries no KDF parameters.**
Files: `backup/Backup.kt:57-61`, `security/PinStore.kt:12`.
Description: backup uses PBKDF2-HMAC-SHA256 with 210,000 iterations (OWASP 2023 guidance for this PRF is 600,000), and a minimum password length of 8 with no strength check. The file format has only the 4-byte magic `TMB1`, so changing the iteration count needs a new magic. The salt (16 bytes) and AES-GCM IV (12 bytes, random) are correct. The PIN uses 120,000 iterations.
Recommended fix: introduce `TMB2` with a stored iteration count (for example 600,000) while still reading `TMB1`; add a simple strength hint (length 12+ or a passphrase suggestion). Update the iPhone code and test vectors together.
Risk of fix: older apps cannot open `TMB2` files; backup time grows (about 3x, still a second or two on a modern phone, noticeable on cheap phones).

### SEC-011 | Audit 19 | P3 | CONFIRMED
**Share-to-app accepts any URI scheme, including `file://` addresses that point into the app's own private storage.**
Files: `ui/BatchB.kt:69-74` (`SharedIn.take`), `ui/DocumentsScreen.kt:208-210`, `data/DocStore.kt:72,102-119`, manifest filter `AndroidManifest.xml:85-90`.
Description: another app can send `ACTION_SEND` with `image/png` and `EXTRA_STREAM = file:///data/data/com.travelbuddy.app/files/receipts/e1.jpg`. The Docs form opens it with the app's own permissions. If the user taps Save, the file is copied into the encrypted document store. `TripLink` already blocks `file://` for exactly this reason (`TripLink.kt` comment), but `SharedIn` does not. Impact is small: the data is not returned to the sender, the user must press Save, and only images (or PDFs of up to 8 MB) can be read. It could expose plaintext receipt photos or report PDFs inside the app's own UI.
Recommended fix: accept only `content://` in `SharedIn.take`; ignore `file://` and any URI whose authority is this app's.
Risk of fix: none.

### SEC-012 | Audit 16 | P3 | CONFIRMED
**One-time "unlock" cookies for travel sites are stored as plaintext JSON in `tm_compare_unlock`, scoped to whole domains.**
Files: `compare/UnlockStore.kt:12-34` (site list, e.g. `UnlockSite("gh", ..., listOf("google.com"))`), `:90-99` (`capture`), `:102-117` (`restore`).
Description: `capture` stores the entire cookie header of the site's own hosts for 30 days. Normally these are robot-check cookies, but if the person logs in during the visible browser step, session cookies (including HttpOnly ones, which `CookieManager.getCookie` returns) are stored in clear. The "Google Hotels" entry covers all of `google.com`. The file is on the wipe list and not in backups.
Recommended fix: encrypt the stored JSON with `DbKey.seal`; or keep only cookies named like known challenge cookies; or warn "do not log in here". Prefer encryption.
Risk of fix: none; the pass can be re-earned.

### SEC-013 | Audit 20 | P3 | CONFIRMED
**After a wipe, the "Next plan" widget keeps showing the last plan until Android redraws it (up to 30 minutes), and nothing calls a refresh.**
Files: `data/AppDb.kt:236-261` (no `refreshAll`), `security/EraseAll.kt:29-37`, `res/xml/widget_next_info.xml` (`updatePeriodMillis=1800000`), `widget/NextPlanWidget.kt:26-29,56-69`, `data/WipeList.kt:28` (`tm_widget` kept).
Description: the widget is opt-in (default off). When on, the launcher keeps the last drawn text (plan title and time). `wipeReal` and `EraseAll` do not trigger an update, and the app process is killed right after. For the wrong-PIN auto-wipe there is no restart and no update either. `tm_widget` stays `show_plan=true`, so a later redraw reads the new empty database, which is fine.
Recommended fix: in `wipeReal`, set `tm_widget.show_plan=false` and call `NextPlanWidget.refreshAll`, `CurrencyWidget.refreshAll` before the process ends (`commit` the preference first).
Risk of fix: none.

### SEC-014 | Audit 20 | P3 | UNVERIFIED RISK
**`wipeReal` is a long chain of steps with only some wrapped in `runCatching`; one exception skips the rest, and there is no check afterwards.**
File: `data/AppDb.kt:236-261`.
Description: `Snapshots.deleteAll`, `ReceiptStore.deleteAll`, `DocStore.deleteAll`, `AiSettings.wipe` and the preference loop are not wrapped. A throwing step (for example a `SecurityException` or an I/O error on a failing flash) would leave later items, including the preference files and cache, in place while the caller still reports success or kills the process. The database is deleted and its key forgotten first (`:241-243`), so the main data is protected cryptographically even then; plaintext files and receipts are not. Not reproduced.
Recommended fix: wrap each step individually, run all of them, then re-check (list remaining files and non-empty prefs) and return a result that `EraseAll` shows ("Erased, 1 item could not be removed").
Risk of fix: none.

### SEC-015 | Audit 17 | P3 | CONFIRMED (tightening only)
**The 5-minute "external app" lock grace is never cleared when the person comes back, so it can apply to a later, unrelated absence.**
Files: `security/LockGrace.kt:13,33-40`, `security/LockSession.kt:31-45`.
Description: `expectExternal()` sets `externalUntil = now + 5 min`. Nothing resets it on return (`onResume` clears only the session timer). If the person taps "Attach photo", cancels, then presses Home within those 5 minutes, `externalActive` is true at `onStop` and the app waits 5 minutes instead of the chosen 30 s / 2 min. Callers also invoke it for plain links (`CountryGuideView.kt:76`, `IntelScreen.kt:119`, `Checks.kt:75,79`, `CompareScreen.kt:77`, `Where.kt:166-193`).
Recommended fix: clear `externalUntil` in `LockSession.onResume` (tighter, does not loosen any default).
Risk of fix: a slow camera app that returns after the picker finishes still works, because the flag is set again on each launch.

### SEC-016 | Audit 16/20 | P3 | CONFIRMED
**Expense reports, trip sheets, insights PDFs, contact and calendar exports stay in `cache/reports` as plaintext until the cache is cleared.**
Files: `ui/BatchB.kt:105-107`, `ui/MyTripsScreens.kt:223`, `ui/ReadyToGoScreen.kt:186`, `ui/Screens.kt:653`, `ui/InsightsScreen.kt:104`, `ui/GroupScreens.kt:416`, `ui/StorageScreen.kt:141`.
Description: files are created for the share sheet and never deleted after sharing. They hold expense detail, hotel and booking text or group update files. They are removed by "Erase all data" (`AppDb.kt:259`), by the manual storage clear, or by the OS under storage pressure. Android may also keep a URI grant for the chosen app.
Recommended fix: delete `cache/reports` on app start (`TravelMateApp.onCreate`) and when the app locks; or delete the file 10 minutes after sharing.
Risk of fix: a receiving app that is slow to read the file could find it gone; use a longer delay or cleanup on next cold start only.

### SEC-017 | Audit 19 | P3 | CONFIRMED
**The group invitation, which contains the group's secret key, is copied to the clipboard without the sensitive flag and is never cleared.**
Files: `ui/GroupScreens.kt:102-104,362`; contrast `ui/BatchB.kt:77-93` (`ClipboardGuard`, used for vault and documents).
Description: `copyText(ctx, "Invitation", invite)` calls `setPrimaryClip(ClipData.newPlainText(...))`. On Android 13+ the clipboard preview shows it and other foreground apps with clipboard access can read it. Anyone with the invitation can read and forge group updates (see the known limit on shared keys). The trip-text copy in `MyTripsScreens.kt:136` also shows "Copied: $text" in a Toast.
Recommended fix: use `ClipboardGuard.copySecret` (sensitive flag, 30 s clear) for the invitation. Keep "send by messaging app" as the primary action.
Risk of fix: the invitation disappears from the clipboard after 30 s; say so in the confirmation text.

### SEC-018 | Audit 19 | P3 | CONFIRMED
**Backup and restore read the whole file into memory with no size limit.**
Files: `ui/SafetyScreen.kt:105`, `ui/Checks.kt:124-126`, `backup/Backup.kt:180,188` (whole JSON, with document photos in Base64, built as one String).
Description: a huge or hostile `.tmb` makes the app run out of memory (runCatching catches it and shows "Could not read that file"; no corruption). Creating a backup of many document photos can also run out of memory. A wrong file is rejected only after the whole file is read. No code execution risk was found.
Recommended fix: cap at, for example, 256 MB with a clear message, check the 4-byte magic before reading the rest, stream the photos in the backup format in a later version.
Risk of fix: none for the cap.

### SEC-019 | Audit 19 | P3 | CONFIRMED (disclosure)
**The app sends exact coordinates to third-party servers, while the manifest comment says "No other data is sent" and the privacy tables are generic.**
Files: `logic/Routing.kt:27-29` (start and end to `routing.openstreetmap.de`, 6 decimals), `nearby/Nearby.kt:63,75-78` (centre point to four public Overpass servers, 5 decimals), `nearby/Wiki.kt:23` (position to Wikipedia), `logic/WeatherLogic.kt:15` (2 decimals to Open-Meteo), `AndroidManifest.xml:5-7` comment, `docs/PRIVACY-POLICY.md:23`.
Description: all calls are made after a user action and over HTTPS. The in-app privacy table says "The area or place you asked about". Precision (about 1 m) and the specific third parties (including community Overpass mirrors) are not named. `docs/LAUNCH-CHECKLIST.md` A2 already lists missing providers but not these.
Recommended fix: add one table row naming OpenStreetMap routing, Overpass, Wikipedia and Open-Meteo with "your position or the places you picked", and correct the manifest comment. Optionally round Overpass and Wikipedia positions to 3 decimals (about 100 m), which is enough for "nearby".
Risk of fix: rounding slightly changes which places are returned.

### SEC-020 | Audit 19 | P3 | CONFIRMED (not reachable today)
**The custom AI address check uses a prefix match, so `http://localhost.evil.com` passes validation.**
File: `ai/Provider.kt:30-34`.
Evidence: `u.startsWith("http://127.0.0.1") || u.startsWith("http://localhost")`.
Description: with a custom base the user-typed address receives the API key as a Bearer header. A cleartext address would normally be refused by the platform (targetSdk 35, no `usesCleartextTraffic`, no network security config), so the key would not leave the phone in clear; but the validator should not rely on that. The address is typed by the user, so exploitation needs social engineering.
Recommended fix: parse with `URI`, require scheme `https`, or host exactly `localhost`/`127.0.0.1` for debug builds only.
Risk of fix: none.

### SEC-021 | Audit 19 | P3 | UNVERIFIED RISK (known limit)
**Vosk speech models are loaded by native code after a download with no integrity check.**
File: `speech/VoskModels.kt:68-93` (also stated in `docs/KNOWN-LIMITS.md`).
Description: HTTPS protects the transfer, and unzip is safe against zip-slip and size bombs, but a compromised host or CDN could serve a model that the native Kaldi loader parses. Whisper models and the engine already have SHA-256 pins. `instanceFollowRedirects = true` follows only same-protocol redirects.
Recommended fix: pin SHA-256 per model in the catalogue like Whisper.
Risk of fix: the catalogue must be updated if the vendor re-publishes a model.

### SEC-022 | Audit 19 | P3 | CONFIRMED
**Release builds fall back to the debug key without the keystore file, and class and member names are deliberately kept.**
Files: `app/build.gradle.kts:62-72`, `app/proguard-rules.pro` (`-keepnames class com.travelmate.app.**`, `-keepclassmembernames class com.travelmate.app.** { *; }`).
Description: a release APK built without `keystore.properties` is signed with the debug key and only prints a warning (the Play bundle task is refused, which is good). The tester guide hands APKs to real people; one signed with a debug key can never be updated by the real key. Obfuscation is intentionally off for the app's own code (readable crash reports), so R8 gives shrinking but no reverse-engineering resistance. This is acceptable for an open-feature app with no embedded secrets.
Recommended fix: make `assembleRelease` fail without a key unless `-PallowDebugSigning` is given; keep a mapping file for each release if names are later obfuscated.
Risk of fix: builds for the owner's own phone need the flag.

### SEC-023 | Audit 19 | P3 | PROPOSED ENHANCEMENT
**Wi-Fi and Nearby sync announce a stable per-person ID and group tag to everyone on the network, and Nearby auto-accepts connections without comparing the authentication token.**
Files: `group/LanSync.kt:62-65` and `logic/GroupLan.kt:137` (mDNS TXT `u=<userId>`, `t=<4-byte group tag>`), `logic/GroupNearby.kt:21` (endpoint name `tag|userId`), `group/NearbySync.kt:105` (`acceptConnection` with no token check), `group/LanSync.kt:59,141-160`.
Description: the user ID (`TM-XXXX-XXXX-XXXX`) never changes, so someone on a hotel Wi-Fi can recognise the same traveller on later networks while a sync screen is open (up to 5 minutes). The responder to a stranger sends nothing (good), but a stranger who knows the 4-byte group tag can connect over Nearby; the first frame of this phone's own update is then sent to them, encrypted with the group key (unreadable without the key). Group content is protected by AES-256-GCM with a shared key (a documented limit).
Recommended fix: announce a per-session random ID instead of the real one (the real ID is inside the encrypted file anyway); in Nearby, send nothing until the other side's first payload has decrypted with the group key.
Risk of fix: protocol change shared with iPhone; both apps must change together.

### SEC-024 | Audit 17 | P3 | PROPOSED ENHANCEMENT
**The vault password list has no extra authentication, and the document-wallet prompt opens automatically on phones without a screen lock.**
Files: `ui/Screens.kt:745-783` (reveal toggle, no `DocLock`), `security/DocLock.kt:57-59` (`if (act == null || !canAuthenticate(ctx)) { onResult(true); return }`), `ui/DocumentsScreen.kt:99-120`.
Description: Documents use `DocLock` (biometric or device PIN, 2 min window, 30 s for revealing a number); the Vault does not, so within the unlock grace window someone sees every saved password. `DocLock.prompt` succeeds silently when the phone cannot authenticate (no screen lock); the app itself refuses to start without a screen lock only when no app PIN exists (`MainActivity.kt:172-178`). The prompt has no `CryptoObject`, so on a rooted phone a hooking tool can force success (normal for a UI gate).
Recommended fix: use the existing `DocLock.needsReveal` check before showing a vault password. Do not weaken any default.
Risk of fix: one more prompt when revealing a password.

### SEC-025 | Audit 19 | P3 | UNVERIFIED RISK
**No dependency vulnerability scan was possible, and several libraries are old.**
File: `app/build.gradle.kts:126-185`.
Description: Compose BOM 2024.09.00, sqlcipher-android 4.5.6, vosk-android 0.3.75 (bundles an old Kaldi and JNA 5.13.0), androidx.biometric 1.1.0, OkHttp 4.12.0, work-runtime 2.9.1, ZXing 3.5.3, anthropic-java 3.13.0, MapLibre 11.13.5. No advisory lookup was done (offline, read-only). Older native components (Vosk, SQLCipher, MapLibre) parse untrusted data (models, tiles).
Recommended fix: run `./gradlew dependencyCheckAnalyze` or OSV-Scanner/Dependabot in CI before launch; update SQLCipher and the Compose BOM at least once per release.
Risk of fix: library upgrades need a full regression run (SQLCipher upgrades can need a database format check).

### SEC-026 | Audit 17 | P3 | PROPOSED ENHANCEMENT
**A forensic reader can tell that a decoy PIN exists and was used.**
Files: `security/PinStore.kt:35-36` (`duress_hash` in `tm_pin`), `data/AppDb.kt:34-35,167-175` (`decoy.db` with fixed seed rows and "Hotel Wi-Fi" password), `data/DocStore.kt:23` (`docs_decoy`), `data/KeyStore.kt:23` (`decoy_key`), `data/WipeList.kt:25` (`tm_*_decoy`).
Description: the decoy is convincing on screen but its files, keys and the fixed seed ("Airport taxi 12.00 USD", "Lunch 18.50 USD", "Hotel Wi-Fi / guest / welcome2024") are identical on every phone. The code comments and KNOWN-LIMITS already promise only "nothing on screen shows that it is a decoy". Against a phone-extraction tool the existence of `decoy.db` is evidence. Not testable here.
Recommended fix: document it honestly in the Backup and security text; create the decoy database lazily (already the case) and name the files neutrally; randomise the seed per install.
Risk of fix: low; the decoy must still look like normal use.

## 2. Audit-by-audit notes (not findings)

### 16 Encryption: what is encrypted
| Data | At rest | Where |
|---|---|---|
| Expenses, plans, vault passwords, contacts, medical card, documents records, places, crumbs (trail), groups and their keys, transcripts, AI cache | Encrypted (SQLCipher) | `travelmate.db`, `decoy.db` |
| Document photos / PDFs | Encrypted (AES-GCM) | `files/docs`, `files/docs_decoy` |
| Safety copies | Encrypted (backup format, random password sealed by Keystore) | `files/snapshots` |
| Backup file `.tmb`, group file `.tmgroup` | Encrypted (PBKDF2+AES-GCM / group key AES-GCM) | user-chosen location, `cache/reports` |
| AI API key | Keystore-sealed (plaintext fallback, SEC-007) | `tm_ai` |
| Notes, conversations, trip plans, imported trips, receipts, route data, many settings, cookies | Plaintext (SEC-001, SEC-012) | `files/`, `shared_prefs/` |
| Temp files | Plaintext in `cache/` (camera photos deleted on screen close; reports linger, SEC-016) | `cache/camera`, `cache/guidecam`, `cache/reports`, `cache/nearby` (deleted on stop, `NearbySync.kt:81`), `cache/pdfview_*.pdf` (deleted in `finally`, `DocStore.kt:98`) |
| Logs | No sensitive logging; crash file redacted (`files/last_crash.txt`) | |

### 17 Authentication
- PIN, duress PIN, delay, erase-after-N and lock grace were checked as listed in section 0. Defaults are unchanged and none of the recommendations loosen them (SEC-015 and SEC-006 tighten).
- Lock model: `LockSession` (ViewModel) holds `mode`; process death means locked; `onStop` records `elapsedRealtime`, `onStart` locks after the chosen grace (`MainActivity.kt:149-165`). Default 2 minutes, choices 30 s / 2 / 5 / 15 min (`LockGrace.kt:18-23`). Recents preview is hidden by FLAG_SECURE (release only).
- With no app PIN the app uses `BiometricPrompt` with `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` and refuses to open when the phone has no screen lock (`MainActivity.kt:172-178`).
- NOT TESTED at runtime: PIN keypad behaviour, countdown across reboot, biometric enrolment change, behaviour of the lock-screen emergency card notification (whether tapping it asks the phone to unlock first is controlled by the system; the card shows only the fields the owner ticked and is opt-in).

### 18 Key management
- Wrapping key: Keystore alias `travelmate_db_wrap`, AES-256-GCM, no auth binding (SEC-008). Passphrases: 32 random bytes from `SecureRandom`. Recovery: none by design; "Start fresh" after confirmation deletes the unreadable file and forgets the key (`AppDb.recover`); the backup file is the only recovery.
- AI keys: `tm_ai`, one per provider, `DbKey.seal`, never in backups or logs, removed on wipe (SEC-007 for the fallback).
- Backup key: PBKDF2-HMAC-SHA256 210,000 iterations, 16-byte salt, 12-byte IV, GCM, 256-bit key (SEC-010).
- Group key: 32 random bytes per group, stored in the encrypted database, shared in the invitation (SEC-017), replaceable by the leader ("new code", `GroupRepo.kt:193-205`).

### 19 Mobile security: extras
- Deep links: `travelbuddy://trip` only (SEC-002). No app links with `autoVerify`.
- Imports reviewed: backup, group, trip, places GPX/KML, shared image, QR, PDF attachment (system `PdfRenderer` on a stored 8 MB PDF, at most 6 pages; in-process but it is the platform renderer). Findings above.
- Network: HTTPS everywhere in code; the only `http://` strings are XML namespaces and the local AI exception (SEC-020). No certificate pinning (not needed for public services; NOT assessed for AI providers).
- R8: `isMinifyEnabled = true`, `isShrinkResources = true` for release (SEC-022 on obfuscation).

### 20 Data deletion: coverage matrix
Verified against `WipeList.kt`, `AppDb.wipeReal` (`AppDb.kt:236-261`) and `EraseAll.run` (`EraseAll.kt:29-37`).
| Item | Erased by "Erase all data" and wrong-PIN wipe? |
|---|---|
| `travelmate.db` (+wal/shm) and its key | Yes (`deleteDatabase`, `DbKey.forget(REAL)`) |
| `decoy.db`, decoy keys, `docs_decoy`, `tm_*_decoy` | Decoy DB and docs are kept on purpose; the three `_decoy` prefs are erased |
| Document photos and key | Yes (`DocStore.deleteAll`, `forget(REAL_KEY)`) |
| Receipts, snapshots, pickup logos, `trips/`, notes, conversations, trip plans, last crash, compare results | Yes (`AppDb.kt:244-257`, `WipeList.files`) |
| 30 listed SharedPreferences incl. `tm_routes`, `tm_liveshare`, `tm_ekit`, `tm_compare_unlock` | Yes (`WipeList.prefs`, cleared with `commit`) |
| AI key and settings (`tm_ai`) | Yes (`AiSettings.wipe`) |
| Cache directory, notifications, WorkManager jobs | Yes (`AppDb.kt:242,259-260`) |
| WebView cookies and storage | Manual erase only (`EraseAll.kt:24-26`); not in the wrong-PIN path (`MainActivity.kt:205-209` calls `wipeReal` only) |
| PIN, duress PIN, `tm_welcome` | Manual erase only; kept after the wrong-PIN wipe on purpose |
| `tm_widget`, `tm_lock`, `tm_doclock`, `tm_back`, `tm_pairs`, `tm_translate`, `tm_speech`, `tm_diag`, `tm_compare_polite` | Kept; reviewed: they hold switches and counters only, no names, places or text |
| `tm_widget` plus the widget's rendered text | Preference kept; rendered text not refreshed (SEC-013) |
| MapLibre offline regions and ambient cache, `files/area_places` | NOT erased (SEC-004) |
| WorkManager database (`androidx.work.workdb`: job ids, times) | Not deleted; holds no titles or names (inputs are ids and times only, `EventReminders.kt:53`) |
| Backup files saved elsewhere, downloaded language, speech and map packs | Not deleted (stated in KNOWN-LIMITS; map packs see SEC-004) |

Wrong-PIN path note: the manual erase also clears WebView cookies and the welcome flag; the auto-erase does not clear WebView cookies (`UnlockStore` cookies are cleared via `tm_compare_unlock`, but the WebView cookie jar itself is not). Low impact (the jar is wiped after each search, `SiteReader.kt:112-124`).

## 3. Summary table

| ID | Audit | Sev | Status | One line |
|---|---|---|---|---|
| SEC-001 | 16/20 | P1 | CONFIRMED | Notes, conversations, trips, receipts, many settings are plaintext; policy says encrypted store |
| SEC-002 | 19 | P2 | CONFIRMED | Deep link or file imports an unsigned trip with no confirmation and replaces "my hotel" |
| SEC-003 | 17 | P2 | CONFIRMED | Decoy session still shows real plan titles in notifications (and widget when on) |
| SEC-004 | 20 | P2 | CONFIRMED | Offline map database and area places survive Erase all data |
| SEC-005 | 17/16 | P3 | CONFIRMED | No password keyboard type on 10 secret fields |
| SEC-006 | 17 | P3 | CONFIRMED | Change/Remove PIN is unthrottled and uncounted |
| SEC-007 | 16/18 | P3 | CONFIRMED | AI key plaintext fallback when the Keystore refuses |
| SEC-008 | 18 | P3 | PROPOSED | Keystore key hardening; PIN is a UI gate, not a cryptographic factor |
| SEC-009 | 18 | P3 | UNVERIFIED | Key generation race and `apply()` can orphan encrypted files |
| SEC-010 | 18 | P3 | PROPOSED | PBKDF2 210k below OWASP 600k, no KDF parameters in the file |
| SEC-011 | 19 | P3 | CONFIRMED | `file://` accepted from shared images |
| SEC-012 | 16 | P3 | CONFIRMED | Site unlock cookies stored plaintext |
| SEC-013 | 20 | P3 | CONFIRMED | Widget shows stale plan after a wipe |
| SEC-014 | 20 | P3 | UNVERIFIED | Wipe steps not isolated or verified |
| SEC-015 | 17 | P3 | CONFIRMED | 5-minute external-app grace is never cleared |
| SEC-016 | 16/20 | P3 | CONFIRMED | Shared report files linger in cache |
| SEC-017 | 19 | P3 | CONFIRMED | Group invitation with key copied to clipboard without protection |
| SEC-018 | 19 | P3 | CONFIRMED | Backup read and build have no size limit |
| SEC-019 | 19 | P3 | CONFIRMED | Exact coordinates go to third parties; disclosure is generic |
| SEC-020 | 19 | P3 | CONFIRMED | Local AI address check is a prefix match (not reachable) |
| SEC-021 | 19 | P3 | UNVERIFIED | Vosk models have no hash pin |
| SEC-022 | 19 | P3 | CONFIRMED | Debug-key fallback for release APK; names not obfuscated |
| SEC-023 | 19 | P3 | PROPOSED | Stable user ID announced on LAN; Nearby accepts without token check |
| SEC-024 | 17 | P3 | PROPOSED | Vault has no extra prompt; DocLock passes when no screen lock |
| SEC-025 | 19 | P3 | UNVERIFIED | Dependencies not scanned; several are old |
| SEC-026 | 17 | P3 | PROPOSED | Decoy leaves forensic traces |

Counts: P0 0, P1 1, P2 3, P3 22. Total 26.

## 4. Areas not assessed

- iPhone (Swift) app and its parity with every item above.
- Anything at runtime: the app was not installed, no traffic captured, no file listing taken on a device, no PIN or biometric flow exercised, no notification or lock-screen behaviour seen. In particular the real location of MapLibre files (SEC-004), the lock-screen emergency card, mDNS contents and Nearby connection behaviour are NOT TESTED.
- Third-party code and services: SQLCipher, Google Play services, ML Kit, MapLibre, Vosk/Kaldi and sherpa-onnx internals; TLS and data handling of Anthropic, OpenAI, Google, Groq, Open-Meteo, OSM, Overpass, Wikipedia, Exchange Rate API, and the travel sites read by the hidden WebView.
- Dependency vulnerability databases (SEC-025); licence review.
- Git history for secrets (only tracked file names were checked, no `git log -p` scan); signing key handling beyond `.gitignore`.
- Fuzzing of the importers (backup, group, trip, GPX/KML, PDF, image decoders) and of the LAN protocol; denial-of-service limits at scale.
- Memory handling (PINs and passwords live in Kotlin `String`s and Compose state; secrets cannot be wiped from memory on the JVM), root and tamper detection (none exists, none was required), reverse-engineering of the release APK.
- Play Store data-safety and App Store privacy answers (owner items A1 to A3).
