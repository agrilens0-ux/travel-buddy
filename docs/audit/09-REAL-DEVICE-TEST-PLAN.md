# 09. Real-device beta test plan and final acceptance (audit 50)

Written 2026-12-29 for Travel Buddy 0.23.0 (build 35), branch `launch-prep-and-simplify`. Companion to `10-RELEASE-READINESS.md`.
Nothing in the app has run on a physical phone yet (`docs/audit/00-BASELINE.md`, `docs/LAUNCH-CHECKLIST.md`). This plan is written, not executed.

**Safety rules for every test.** Use synthetic data only: invented names ("Test Traveller"), invented passport numbers (for example `X0000000`), fake medical card ("Blood type: test"), fake contacts (numbers you own or that are reserved test numbers), fake allergies. Never dial or text a real emergency number: SOS tests use your own second phone as the "contact" and the emergency kit is opened, not used. Emergency phrases are only read on screen or spoken in a quiet room. Do not enter a real AI key or real bank, card or password data. Use a throwaway Google account on test phones. Test builds must be the **release** build (R8 on) from a Play internal-testing link or `assembleRelease` signed with the real key; debug builds do not count for acceptance.

## 1. Device matrix

Cover each row at least once; the "must" rows are required before the first public release.

| # | Device class | Android | RAM | Why | Must |
|---|---|---|---|---|---|
| 1 | Google Pixel (6 to 9) | 14, 15 or 16 | 8 GB | reference behaviour, 16 KB developer toggle on Pixel 8/9 (https://developer.android.com/guide/practices/page-sizes, accessed 2026-12-29) | yes |
| 2 | Samsung Galaxy A-series (A14/A15/A25) | 13 or 14 | 4 GB | most common cheap phone; Samsung battery "sleeping apps" | yes |
| 3 | Samsung Galaxy S-series | 15 or 16 | 8 GB+ | One UI lock screen, edge-to-edge | yes |
| 4 | Xiaomi, Redmi or Poco (HyperOS/MIUI) | 13 to 15 | 4 GB | aggressive background killing, autostart permission, foreground service kill | yes |
| 5 | OnePlus (OxygenOS) | 13 or 14 | 8 GB | battery optimisation, notification timing | |
| 6 | Vivo or iQOO (Funtouch/OriginOS) | 12 to 14 | 4 GB | background restrictions, permission pop-ups | yes (one of Vivo/Oppo) |
| 7 | Oppo or Realme (ColorOS) | 12 to 14 | 4 GB | same family of restrictions, auto-launch | |
| 8 | Motorola Moto G | 13 or 14 | 4 GB | near-stock, common in Latin America and Europe | |
| 9 | Low-RAM phone, 3 GB | 10 or 11 | 3 GB | memory pressure, cold start, large downloads (maps, models) | yes |
| 10 | Oldest supported | 8.0 or 8.1 (API 26, minSdk) | 2 to 3 GB | foreground service and notification channel rules of Android 8, no `POST_NOTIFICATIONS` | yes |
| 11 | Newest | 16 (API 36) | any | target 36 behaviours: predictive back, edge-to-edge, tablet layouts (https://developer.android.com/about/versions/16/behavior-changes-16) | yes |
| 12 | Tablet or foldable | 14 to 16 | any | screens of 600 dp or wider ignore locked orientation when targeting 36 | |
| 13 | 16 KB page-size device or emulator image | 15 or 16 | any | Play rule from 2027-02-01 (see CMP-002) | yes |
| 14 | A second phone of any make | any | any | Sync nearby, Wi-Fi sync, group, backup restore, SOS contact | yes |

Version spread to reach: 8, 10 or 11, 12 or 13, 14, 15, 16. 32-bit-only phones are not supported by the default build (arm64 only, `RLS-002`); verify the Play listing excludes them cleanly.

Per phone, record: model, Android version, build, RAM, battery saver setting, language, font scale, who tested, date.

## 2. Test scenarios (international travel)

Each scenario: preconditions, steps, expected result, and what to record. Run on at least the "must" devices; items marked [2P] need two phones.

### S1. Arrive abroad with no internet (day 1)
Pre: fresh install on Wi-Fi at home; do "Where are you going?" for a synthetic trip (say Tokyo, hotel pin set), tap "Get me ready" over Wi-Fi so packs and maps download; then switch to airplane mode, clear recent apps.
Steps: cold start; open Home, Translate (English to Japanese, type "Where is the toilet?"), Phrases, Maps (hotel area), Documents, Money (add 3 expenses), Nearby, SOS.
Expect: all open with no network error screens; messages say plainly what needs internet; translation works from the downloaded pack; map shows the saved area; nothing crashes; time to first usable screen under 3 s on the cheap phone.
Record: any screen that spins forever, any English text cut off, download size and time.

### S2. Medical emergency phrase
Pre: synthetic medical card filled, Emergency kit lock-screen card switched on, language pack for the destination installed.
Steps: Phrases > Emergency > "I need a doctor", "I am allergic to penicillin"; show the full-screen phrase; play it aloud (quiet room); open the translated medical card; the contact's number is your own second phone.
Expect: the phrase is large, correct, in the local script and with a reading line if offered; the curated phrases (80 sentences, Japanese and seven other languages) show instead of machine output where curated; a note says machine translation applies elsewhere. A native speaker confirms the Japanese lines (checklist A9) and the other seven languages.
Record: wrong or unnatural phrase, time from home to phrase in taps (target 3 taps or fewer).

### S3. Follow a saved route with the screen off
Pre: online at the hotel; Directions > "Save routes between my places"; then airplane mode.
Steps: start guidance to a saved place; lock the screen; walk (or ride) 10 minutes; also test a driving route by car as a passenger; observe voice and vibration at turns; unlock and check progress; arrive; confirm the service stops.
Expect: foreground notification visible, each turn spoken and buzzed on time, next turn in the notification, stops on arrival; no crash on screen off; works on Xiaomi/Vivo/Oppo background restrictions (note if the OS kills it).
Record: missed turns, GPS drift, battery drop per hour (section 4), whether the OS killed the service and the exact setting that fixed it.

### S4. Hotel return offline ("Take me back" and "Way back")
Pre: hotel set as home; airplane mode; walk 1 to 2 km away.
Steps: open Take me back; compass arrow and distance; the Way back banner appears when the app is open, offline and farther than the chosen distance; use a saved route back.
Expect: arrow tracks real direction within 20 degrees after compass calibration; trail drawn only while a recording runs; the banner does not claim road routing it cannot do.
Record: compass accuracy on each phone (cheap phones often lack a calibrated magnetometer).

### S5. Phone restarts mid-trip
Steps: reminders set for the next hour; Keep my trail running; switch the phone off and on; do not open the app; wait.
Expect: reminders still fire (BootReceiver re-creates them); the trail service does not restart on its own (by design) and no ghost notification remains; opening the app shows the trail up to the restart; no crash dialog; after the PIN/lock prompt the data is all there.
Record: reminder lateness in minutes with battery saver on and off.

### S6. App killed during trail recording
Steps: Keep my trail on, walk 5 minutes; swipe the app from recents; force stop in Settings; kill from a manufacturer "clean memory" button; reboot another time.
Expect: trail up to the kill is kept in the encrypted store; the notification disappears with the service; reopening the app shows no corrupted database message; the "idle app cleared from memory is not a crash" logic holds (commit `cc4e163`): no false crash report.
Record: points lost, whether the OS killed it silently while the screen was off.

### S7. Corrupted or incomplete language model
Steps: start a Vosk or ML Kit pack download and cut the network at 50 percent; also kill the app during unzip; with a file manager (or `run-as` on a debug device only) truncate a model file; try to speak/translate in that language.
Expect: no half-installed model is used; a plain message appears; the retry works; the app falls back to the phone's own speech service; other languages unaffected; free-space check refuses when the phone is full ("Not enough free space"). KNOWN-LIMITS notes that Vosk models have no checksum, so a truncated model may only fail at load: record exactly what the user sees.
Record: message text, recovery steps needed.

### S8. Group expense edited offline on two phones [2P]
Steps: phones A and B join one group (QR or invitation); both go offline; A adds "Taxi 40.00 USD paid by A split A,B,C"; B adds "Dinner 90.00 split A,B,C" and edits the Taxi amount to 45.00; reconnect Wi-Fi sync or Sync nearby; compare "who pays whom" on both phones.
Expect: both phones show the same totals after exchange; the conflicting Taxi edit resolves in a documented, visible way (check `docs/KNOWN-LIMITS.md`: all members share one key and can write as anyone); settle list matches by hand calculation; amounts keep 2 decimals; JPY and KWD refusal message appears for 3-decimal currencies.
Record: which edit won, whether anything was lost, sync time.

### S9. Backup restored on another device [2P]
Steps: phone A: create an encrypted backup with a password; copy the file by a messaging app (not cloud sync); phone B (fresh install, ideally different make and Android version): restore; try a wrong password first; erase all data on A and confirm the welcome page; decoy PIN test.
Expect: wrong password fails safely with no data change; correct restore brings plans, expenses, documents with photos, places, packing, groups, contacts, medical card, passwords, notes; items that KNOWN-LIMITS says are not carried (receipt photos, saved phrases, hearts, conversations, language and map packs) are absent and the app says so; also restore a backup made by an older build once builds exist (RLS-004).
Record: restore time, any missing field not listed in KNOWN-LIMITS.

### S10. Permission denials
For each of Location, Camera, Microphone, Notifications, Nearby devices (Bluetooth/Wi-Fi): deny once, deny with "don't ask again", then allow in Settings.
Expect: no crash; the screen explains and offers the Settings route; features that do not need the permission still work; denying notifications still lets the safety check-in explain it may not alert; Android 13+ asks POST_NOTIFICATIONS at the right moment, Android 12 and lower never asks; with location denied, "Take me back" says why.
Also: revoke the permission while a foreground service is running (Keep my trail with location revoked) and check the service stops cleanly; "approximate location only" choice on Android 12+.

### S11. Emergency opened while locked
Pre: Emergency kit card on (needs notifications allowed); phone locked with the phone's own PIN or fingerprint; synthetic medical card with only the ticked fields.
Steps: from the lock screen pull the notification, tap it; also with a PIN-locked app (app PIN set) and with the decoy PIN.
Expect: the card shows only the fields ticked and nothing else; no other app data is reachable without unlock; lock-screen notification text is generic (`KNOWN-LIMITS`); each manufacturer shows it differently (record the screenshot per make); after use the app is still locked when opened normally.
Record: per phone, whether the card appears over the lock screen (showWhenLocked) and how many taps.

### S12. Flight across the date line
Pre: set trip "Sydney to Los Angeles" departing 2026-06-10 21:00 local, arriving 2026-06-10 15:00 local (crosses the date line: arrival "before" departure). Use phone clock/timezone changes in Settings to simulate.
Steps: add flight plan items, reminders 1 h and 1 day before, a document expiry date, an expense dated on arrival day; change timezone and date manually mid-trip; check the Trip timeline, reminders, home-currency conversion date, "next plan" widget.
Expect: items stay on the correct local day; reminders fire once at the intended instant; no duplicate or lost reminders after automatic timezone change; expense totals per day match; no crash on negative durations.
Record: any date shown a day early or late.

### S13. Additional scenarios (smaller)
- Lock and PIN: lock delay 2 minutes default; wrong PIN delays 30 s, 1, 5, 15, 30 min and survive app kill and clock change; erase after N wrong tries; decoy.
- Camera translate in poor light and with Japanese, Chinese, Korean and Devanagari menus (those OCR models arrive via Google Play services: test offline after first online use).
- Two-way conversation mode with the screen off for 5 minutes (microphone foreground service, notification, battery).
- Live price comparison on mobile data while leaving the app (dataSync foreground service; see LIC-003 and CMP-004).
- Weather: forecast shows "Weather data by Open-Meteo.com" next to it (LIC-002).
- Currency: rates attribution visible, offline cached rates age shown.
- Widgets (Take me back, Quick buttons, Next plan, Currency) after reboot and after app update.
- Update test: install build N from the direct APK, add data, install build N+1 over it (and from Play internal track): data and PIN intact (RLS-003, RLS-004).
- Large text 1.3 and 2.0, dark mode, TalkBack on the main path, Arabic or Hebrew right-to-left in Translate, edge-to-edge with 3-button and gesture navigation, rotation on a tablet.
- Storage nearly full during a map download and during saving a document photo.
- Language: the whole UI is English only; confirm a phone set to another language does not show half-translated library text (resourceConfigurations is `en`).
- Share to the app: send an image from Gallery to Docs; open a `travelbuddy://trip?code=` link and a shared trip file; open a malformed link (must not crash).
- 16 KB device: full smoke test (S1 to S3) on a 16 KB image.
- Android 16 local-network test for Wi-Fi sync with Nearby devices permission denied (CMP-014).

## 3. Beta process

1. Internal testing track (up to 100 testers, no review wait): the owner and two helpers, the "must" devices.
2. Closed test: at least 12 real people, opted in for at least 14 days if the Play account is a personal account created after 2023-11-13 (https://support.google.com/googleplay/android-developer/answer/14151465, accessed 2026-12-29). Ask testers to cover the scenarios above at home, not in a real emergency. Give them the 12-step tester guide (added in commit `70e64d0`, local only, not yet pushed).
3. Collect: the in-app crash report, screenshots, device model, Android version, one line per scenario (pass, fail, not tried).
4. Triage rule: any data loss, crash on launch, wrong emergency phrase, or privacy leak is a release stopper; others are fixed or documented in KNOWN-LIMITS.
5. iPhone: TestFlight with 3 to 5 people on a Mac-built build (checklist B). Android criteria below apply to iOS where measurable; iOS has no screen-off guidance (CMP-025).

## 4. Objective launch acceptance criteria

These are proposed targets for the owner to approve. "Play threshold" numbers are what I remember of Android vitals bad-behaviour limits and are UNVERIFIED in this session; read https://developer.android.com/topic/performance/vitals before relying on them. Targets set here are stricter than Play's.

| Area | Criterion | How measured |
|---|---|---|
| Stability | crash-free sessions at least 99.5 percent over the closed test (at least 500 sessions); zero launch crashes on any "must" device | Play Console vitals plus in-app reports |
| ANR | ANR-free sessions at least 99.8 percent; zero ANRs in S1 to S6 on the 3 GB phone | vitals, logcat on the test phones |
| Data safety | zero data-loss reports; every migration and backup restore test passes; upgrade from the previous build keeps all data and the PIN | S9, update test |
| Cold start (release build) | median 2.0 s or less on the 3 GB phone, 1.5 s or less on a Pixel; 95th percentile under 4 s; emulator median was 1.3 s (not real) | `adb shell am start -W` 10 runs, or screen recording |
| Memory | home screen PSS 150 MB or less on the 3 GB phone (emulator measured 54 MB); no out-of-memory kill during a 30-minute walk through S1 | Android Studio profiler or `dumpsys meminfo` |
| Battery | idle with screen off over 8 hours: 1 percent per hour or less; Keep my trail or screen-off guidance: 6 percent per hour or less on a Pixel/Samsung, with GPS only, screen off; Conversation mode screen off: 10 percent per hour or less | `adb shell dumpsys batterystats` or settings battery page; record phone, brightness |
| Foreground services | notification visible within 2 s of the tap; Stop button works; service ends at the chosen time; no service left after a kill, reboot or arrival | S3, S5, S6 |
| Downloads | Get ready completes on Wi-Fi for a 40 km region within the size shown on a 4 GB phone; interrupted download resumes or restarts cleanly | S1, S7 |
| Offline | all items on the airplane-mode checklist (checklist B) pass | S1 |
| Size and install | AAB installs on the cheapest test phone with 1 GB free; installed size within 10 percent of docs (about 72 MB APK, plus packs) | Play internal install |
| Permissions | every denial path in S10 passes; no permission asked before the feature that needs it | S10 |
| Accessibility | main path passes with TalkBack; text at 1.3 and 2.0 scale readable; touch targets at least 48 dp | S13 |
| Emergency | emergency phrase reached in 3 taps or fewer; lock-screen card appears on at least the Pixel and Samsung test phones; correct Japanese and other curated languages signed off by native speakers | S2, S11 |
| Privacy | no network request other than the documented ones (check with a proxy or Android's network log on a test phone during S1 to S13); no location or personal text in any request except route start and end, nearby area, weather coordinates and optional AI text | proxy capture, compared with the final privacy policy |
| Store compliance | all P0 and P1 items in `10-RELEASE-READINESS.md` closed or accepted in writing by the owner | the report |
| Release build | ELF 16 KB check passes; `zipalign -c -P 16 4` passes; `apksigner verify` shows the SHA-256 in `docs/SIGNING.md`; applicationId `com.travelbuddy.app`; `bundleRelease` signed with the real key | commands in the release script |
| Rollout | staged 5, 20, 100 percent; stop and roll back if crash-free falls below 99 percent or any data-loss report arrives | Play Console |

## 5. Unresolved release blockers (copy from the audit, status 2026-12-29)

1. CMP-001 target SDK 35 must become 36 (Play rule since 2026-08-31).
2. CMP-002 `libsqlcipher.so` and CameraX `libimage_processing_util_jni.so` are 4 KB aligned (Play stops accepting updates without 16 KB support on 2027-02-01).
3. CMP-003 the Whisper engine `.so` is downloaded at run time (Play forbids downloading `.so` files from outside Google Play).
4. RLS-001 AGP 8.5.2 and Gradle 8.7 with compile SDK 36 suppressed warning; toolchain upgrade needed.
5. RLS-002 no AAB ever built or tested; arm64-only exclusion accepted?
6. RLS-003 signing continuity for people who already have a directly handed-out APK.
7. RLS-004 migration tests and schema export missing, SQLCipher upgrade needs an existing-database test.
8. CMP-004 no `onTimeout` for dataSync services on target 35 and up.
9. CMP-005, CMP-006, CMP-012 owner tasks: foreground-service videos, privacy policy text and URL, 12-tester closed test.
10. LIC-001, LIC-002, LIC-003 owner and lawyer decisions on routing server use, weather free-tier and credit, and price-comparison scraping.
11. iPhone only: CMP-020, CMP-021 (Xcode 26 build never done; export compliance answer).
12. Every scenario in section 2 is NOT TESTED on a real device.

## 6. Test record template

| Scenario | Device | Android | Build | Result (pass, fail, not tried) | Notes, screenshot name |
|---|---|---|---|---|---|
