# 04. Offline functionality matrix (audit items 26 to 30)

Static, read-only audit of branch `launch-prep-and-simplify` (HEAD 70e64d0), Android code under `app/src/main/java/com/travelmate/app/`. Nothing was run: no Gradle, adb or emulator. Everything that needs a device, a real network change, a microphone, a GPS fix or a Play services module is marked NOT TESTED, never PASS.

Read first: `docs/KNOWN-LIMITS.md`, `docs/OFFLINE-MAPS.md`, `docs/OFFLINE-ROUTING-SPIKE.md`, `docs/NAVIGATION.md`, `docs/audit/00-BASELINE.md`, `docs/qa/QA-OFFLINE-2026-12-03.md`. The earlier offline QA (emulator, 2026-12-03/04) is cited as "QA row N"; it is evidence from a past run, not from this audit.

Legend: FULLY OFFLINE = no network call exists in the feature, or every network call is optional and the feature reads local data. PARTIALLY OFFLINE = core works from data already on the phone, some parts need internet or a one-time download. INTERNET-DEPENDENT = the main function needs a live connection.

Finding classes: CONFIRMED (read in code, behaviour follows from the code), UNVERIFIED RISK (plausible from code, needs a runtime or device check), PROPOSED ENHANCEMENT (works as written, could be better).

---

## 26. Airplane-mode audit (every screen)

| # | Screen / feature | Class | What the user sees offline | Evidence |
|---|---|---|---|---|
| 1 | Home (cards, Today, phrase of the day, Ready/Get ready card, Way back banner) | FULLY OFFLINE | Normal. Every tab shows a blue strip "Offline. Your data, saved languages, maps, phrases, answers and reminders all still work." Home "Set up for <country>" button (arrival card) downloads, so it fails with a plain message offline | MainActivity.kt:479-488; ui/HomeScreen.kt:415-431 (online parts only on a tap); QA row 2 |
| 2 | Translate > Speak (voice) | PARTIALLY OFFLINE | Works with Vosk, Whisper or the phone's on-device recogniser. Line "No internet, so listening is done on this phone." With none of these installed it tries Google's service as last resort, then a plain "No offline speech for this language yet. Download it in Menu > Language packs > Offline speech". Microphone path NOT TESTED | logic/ListenChoice.kt:54-67, 44, 78-80; speech/PushToTalk.kt:265-280; QA row 4 (N/T) |
| 3 | Translate > Talk / two-way | PARTIALLY OFFLINE | Same as Speak, plus translation by ML Kit pair on the phone. Missing language pack: a card "Download a language first" with a button (never silent) | ui/TalkPage.kt:113, 201, 227-230; ui/TalkHub.kt:117, 235-238 |
| 4 | Translate > Type (Chat) | PARTIALLY OFFLINE | Works for downloaded packs (curated phrase first for 8 languages). Missing pack: red line "<Language> not on this phone yet." and Send shows a message (QA row 3a, now fixed). "Better" (AI) mode falls back to the phone's translator after 8 s or at once on an error | ui/ChatPage.kt:116, 145, 254-255; logic/TranslateEngine.kt:174-203 (8 s TIMEOUT_MS, fallback with note); lang/LangManager.kt:68-78 |
| 5 | Translate > Camera | PARTIALLY OFFLINE | Latin text OCR and translation are on the phone. Japanese, Chinese, Korean and Hindi readers are Google Play services modules that need one online fetch (declared in the manifest to be pre-fetched). Missing module: "This tool is not on the phone yet. Connect to the internet once and try again". NOT TESTED on a real phone | AndroidManifest.xml:164; logic/Friendly.kt:18-28; ui/CameraScreen.kt:287-289; QA row 5a; OFF-010 |
| 6 | Phrasebook | PARTIALLY OFFLINE | Needs a downloaded pack for the chosen language, else a card "Download a language". Translated lines "…" until translated on the phone. "(no offline translation for this phrase yet)" when ML Kit returns the English back. Hand-written phrases are not used without a pack (OFF-008) | ui/PhrasebookScreen.kt:90-96, 70-77 |
| 7 | Explore > Maps | PARTIALLY OFFLINE | Saved areas draw. Outside them: card "No map is saved for this spot, so it shows blank offline" (only at zoom 6 or more). Layers Bright and Light go blank with no message (OFF-003). Search finds only saved places. New route needs internet | logic/OfflineCoverage.kt:5-13, 30-33; ui/MapScreen.kt:251-255, 550-566; OFF-003, OFF-004 |
| 8 | Explore > Nearby (Places) | PARTIALLY OFFLINE | Last saved list and the places saved with a map area. "You are offline. The saved list below is still available." Update button disabled offline. Wikipedia notes: "You are offline. Tap this while you have internet and the notes are kept for later." | ui/NearbyScreen.kt:328, 334-346, 373, 425 |
| 9 | Explore > Discover > Places (destinations) | FULLY OFFLINE | Bundled text and photos (QA row 9) | assets/destinations; QA row 9 |
| 10 | Explore > Discover > Guide | PARTIALLY OFFLINE | Country guide is bundled. Ask AI needs internet and the user's own key; offline text "You are offline. Only answers you saved earlier work right now". Photo reading falls back to on-phone text reading | ui/GuideScreen.kt:94, 215, 247, 265, 305 |
| 11 | Explore > Discover > Planner | PARTIALLY OFFLINE | Built-in curated plan works; AI plan: "You are offline. The built-in plan still works." | ui/TripPlannerScreen.kt:163 |
| 12 | Money > Expenses | FULLY OFFLINE | Local database | QA row 16 |
| 13 | Money > Split / Group | FULLY OFFLINE (Wi-Fi/Bluetooth sync is local, not internet) | Local; group sync uses the local network or Nearby, no internet | group/LanSync.kt, group/NearbySync.kt; NOT TESTED (no second phone) |
| 14 | Money > Currency | PARTIALLY OFFLINE | Converts with saved rates and a header "Rates updated N days ago"; warning card when 3+ days old, red at 7+. With no rates ever saved: "No rates saved yet" and no conversion. Refresh button message offline: "No internet right now, so the rates could not be updated. Your saved rates are kept." Opening the page when online fetches quietly | ui/CurrencyScreen.kt:88-93, 113-121; money/RateStore.kt:61-105; logic/MoneyPlus.kt:107-122; OFF-022 |
| 15 | Money > Insights | FULLY OFFLINE | Local data (rates for conversions as above) | ui/InsightsScreen.kt |
| 16 | Trip > Plan | FULLY OFFLINE | Local, reminders by WorkManager (no network constraint) | QA rows 12, 23 |
| 17 | Trip > Docs (Vault) | FULLY OFFLINE | Encrypted local store | QA row 13 |
| 18 | Trip > Packing | FULLY OFFLINE | Local | QA row 15 |
| 19 | Trip > Ready (Ready to go?, Get ready) | PARTIALLY OFFLINE | Checklist reads local state. "Get ready" button blocked offline with "No internet connection right now." Weather card: "Could not get the forecast. Try again with a connection." with last saved forecast and its age shown | logic/MoreLogic.kt:44-48; ui/GetReadyUi.kt:148-149; ui/BatchA.kt:63-70, 90-107 |
| 20 | Trip > Trips (My trips) | FULLY OFFLINE | Local | ui/MyTripsScreens.kt |
| 21 | Trip > Take me back / Way back | FULLY OFFLINE (GPS and compass only; map part needs a saved area) | "GPS only: no internet, map or signal needed"; straight line and trail, no roads. Way back banner only offline | QA row 18; docs/KNOWN-LIMITS.md:22 |
| 22 | Directions (Maps > route card) | PARTIALLY OFFLINE | A route saved ahead works with no internet, only when the phone is within 400 m of the saved start and 80 m of the saved end. Otherwise "No internet right now, and no route to X was saved ahead…" | ui/RouteCard.kt:97-105, 218-221; logic/RouteLibrary.kt:15-19, 48-50; OFF-007, OFF-024 |
| 23 | Menu > Offline Center | PARTIALLY OFFLINE | Sizes, delete, status are local; download buttons check internet and Wi-Fi first with plain text | ui/OfflineCenter.kt:147-151 |
| 24 | Menu > Language packs | PARTIALLY OFFLINE | "No internet right now, so downloads will not start. Languages already on this phone keep working." Button text "Waiting for internet… tap to cancel" mid-download | ui/TranslateScreen.kt:188-189; logic/TranslateTab.kt:81 |
| 25 | Menu > Destination facts (Intel) | PARTIALLY OFFLINE | Bundled facts show; "Get public holidays" disabled offline; "Offline: showing what is saved on the phone." | ui/IntelScreen.kt:99-100 |
| 26 | Menu > All settings, Help, Storage, Backup and security | FULLY OFFLINE | Local | QA row 19 |
| 27 | SOS | PARTIALLY OFFLINE | Numbers and phrases are local. "Tell someone where I am" needs a GPS fix, and while there is none it shows only "Looking for your position…" with no timeout and no way to text without it (OFF-001) | ui/SosScreen.kt:52, 108-110 |
| 28 | Emergency Kit (card, location, phrases, lost items) | PARTIALLY OFFLINE | Header says all works with no internet. Phrases are English until a pack is downloaded (OFF-008). Embassy details local; "Open the official page (needs internet)" is labelled | ui/EmergencyKitScreen.kt:103, 293, 385 |
| 29 | Safety | FULLY OFFLINE | Local; live trail uses GPS, text via the messages app | ui/SafetyScreen.kt:181 |
| 30 | Backup (create / restore) | FULLY OFFLINE | Encrypted file on the phone (QA row 24; restore N/T) | backup/Backup.kt |
| 31 | Compass | FULLY OFFLINE | Sensors and GPS only; "Works with no internet" | ui/CompassScreen.kt:100 |
| 32 | Tools (converter, tip, sunrise and sunset, torch) | FULLY OFFLINE | "Small helpers that work with no internet" | ui/TravelToolsScreen.kt:55 |
| 33 | Show this to a local | FULLY OFFLINE for 8 languages (ja, es, fr, de, it, pt, zh, ko hand-written); other languages need a pack | Hand-written text first, then offline translator, then English with a note | logic/ShowCards.kt:68, 79; ui/ShowLocalScreen.kt:137 |
| 34 | Widgets (next plan, currency, back, quick) | FULLY OFFLINE | Read local plan and saved rates | widget/Widgets.kt:50; widget/NextPlanWidget.kt |
| 35 | Search | FULLY OFFLINE | Local database only (no network call in SearchScreen) | ui/SearchScreen.kt |
| 36 | Notes | FULLY OFFLINE | Local | ui/NotesScreen.kt |
| 37 | Assistant ("Ask Travel Buddy") | FULLY OFFLINE | Rule-based intents, no AI tokens, replies explain what works offline | logic/Assistant.kt:42-69, 154; ui/AssistantScreen.kt:130 |
| 38 | Weather | PARTIALLY OFFLINE | Last saved forecast with "Saved N minutes/hours ago"; fetch fails to "Could not get the forecast…" | ui/BatchA.kt:63-70, 90-107 |
| 39 | Time (world clocks, trip time zone) | FULLY OFFLINE | `java.time` zones on the phone | ui/TripTools.kt:233-252; logic/WorldClock.kt |
| 40 | Compare (flights and hotels) | INTERNET-DEPENDENT | "You are offline. Prices and the travel sites need internet. Your search is kept…"; search start refuses with "No internet connection. Connect to Wi-Fi or mobile data and try again." Runs have a time budget, so no endless spinner | ui/CompareScreen.kt:155-158; compare/SearchManager.kt:94, 153, 212 |
| 41 | AI features (translate Better, Guide ask, planner, photo ask) | INTERNET-DEPENDENT (optional) | Plain messages; translation falls back to the phone | ai/Backends.kt:42-43; logic/TranslateEngine.kt:174-203 |

Result of the matrix: no screen in the list spins forever without a way out in the code read, with these exceptions: SOS "Looking for your position…" has no end (OFF-001); non-Standard map layers blank with no explanation (OFF-003); the Maps-page download of an unfinished area has no resume (OFF-005).

---

## 27. Download management

| Download | Where | Interruption | Cancel | Storage check | Corruption / size cap | Resume | Progress and errors |
|---|---|---|---|---|---|---|---|
| Language pack (ML Kit) | lang/LangManager.kt:39-58 | Pre-checks internet (41) and Wi-Fi rule (42-43). 3 tries, each with a 5 minute timeout, waits 3 s and 9 s between them (47-56); worst case about 15 min before it gives up | Coroutine cancel only. Google's downloader is not stopped by it (OFF-017) | 150 MB free required (44: 100 MB + 50 MB margin) | Done by ML Kit itself (not visible in app code) | "whatever was downloaded is kept and resumes" (57): Google's behaviour, NOT TESTED | No bytes from Google; the app watches file growth (getready/GetReadyRunner.kt:171-176, ui/TranslateScreen.kt:101-110). Plain messages for no internet, mobile data, slow |
| Get ready (worker) | getready/GetReadyRunner.kt | WorkManager, Wi-Fi or any connection constraint (219-227); a failing item never stops the rest (136-138); cancel keeps what is saved; start again continues (141-143) | Yes (229) | Pre-check of the whole plan plus 100 MB (logic/GetReady.kt:157-159). Per item: language yes; map saveAndWait no (OFF-013) | Per item rules below | Map: resumes an unfinished area of the same name (MapOffline.kt:136-137); language: ML Kit; speech: see Vosk | Percent, per-row reason, ongoing notification, finished notification (200-216). Result.failure when any item failed (160); reasons from GetReady.reasonFor (logic/GetReady.kt:142-151) |
| Offline map area | maps/MapOffline.kt | Maps screen `save()` has no watchdog; MapLibre retries on its own and `onError` sets "Download problem: …" (232-235). `saveAndWait` has a 120 s no-progress watchdog (151-159) | None on the Maps page for a running download; Get ready cancel pauses (180) | `save()` 50 MB + margin (196-198); `saveAndWait` none | 50 MB: checked on every status change, area deleted if over (165-168, 211-221). Tile limit 3,000 set (72), 2,400 chosen (MapMath.kt:18) | Only in `saveAndWait` by name; none for areas started on the Maps page (OFF-005) | Progress text and bar (MapScreen.kt:675-676), "Saved … (size)" |
| Whisper model (small 375 MB, base 160 MB) | speech/WhisperModels.kt:92-150 | Pre-checks Wi-Fi, internet, free space of the missing bytes (99-105). Part files kept | "Stop" button (ui/WhisperSettings.kt:64) | `FreeSpace.require` for the remaining bytes (104) | SHA-256 per file and exact size, pinned revision, bad file deleted (117-141). Only size re-checked at load (67-71) | Yes, HTTP Range, falls back if the server ignores Range (122-124); 416 loop avoided (118) | Percent with "Checking the download…"; messages in plain words (125, 141, 148) |
| Sherpa engine (9 MB .so) | speech/WhisperNative.kt:107-150 | Ranged download of one file inside a GitHub release, resume | Same coroutine | engine plus unpacked size (115) | SHA-256 of the unpacked file, re-hashed before `System.load` (90), inflate size cap (173) | Yes | Counted into the Whisper percent |
| Vosk model (31 to 137 MB) | speech/VoskModels.kt:66-106 | Pre-checks Wi-Fi, internet, 3x size free (69-72). Any IOException: "The download was interrupted (SocketTimeoutException). Try again." (102) | No cancel button on the Language packs page (TranslateScreen.kt:253-258); screen scope cancel stops it | 3x zip size (71) | No checksum (documented, KNOWN-LIMITS.md:5). Zip-slip guard and a 700 MB unzip cap (112-137); files `am/final.mdl` and `conf/model.conf` must exist (97) | No: every try restarts from byte 0 (78-93) (OFF-006) | Percent, "Unpacking…" (TranslateScreen.kt:245) |

Notes on messages and states:
- Free-space refusal wording is consistent: "Not enough free storage for X. It needs about N MB plus some room to work, and only M MB is free. Delete something and try again." (logic/FreeSpace.kt:16-19). Disk-full that happens after the start (ENOSPC mid-write) becomes "The download was interrupted (IOException)" in Vosk, Whisper and the engine (VoskModels.kt:102, WhisperModels.kt:148, WhisperNative.kt:149) (OFF-014).
- A wrong-size partial Whisper file is deleted and restarted (WhisperModels.kt:118). A full-size wrong-checksum file is deleted with an explicit message (141).
- Corruption of a Vosk model is only found when it fails to load; then `PushToTalk` moves to the next engine with "The offline model did not work." and does not suggest deleting the model (PushToTalk.kt:217; ListenChoice).

---

## 28. Offline maps

- Coverage: `OfflineCoverage.blankHere(online, zoom, lat, lon, saved)` is true only when offline, zoom is at least 6 (`DETAIL_ZOOM`) and the map centre is outside every complete saved box (OfflineCoverage.kt:5-13). It looks only at the centre point, not the whole screen, and ignores the saved zoom range (a 40 km area saved to zoom 13 is "covered" at zoom 17 and is shown enlarged, not blank). Message and "Go to saved map" button: OfflineCoverage.kt:30-33, MapScreen.kt:550-566.
- Start view: hotel, else last known position, else first saved area, else world (OfflineCoverage.kt:23-28; MapScreen.kt:305-317).
- 50 MB and tile rules: 3,000 tile provider limit set on the manager (MapOffline.kt:72), 2,400 safe limit used to pick the zoom (MapMath.kt:17-19, 52-60), 50 MB enforced after the fact on each status update (MapOffline.kt:165, 211), 4 parallel requests (63-65), User-Agent set by an interceptor (67). Each download is started by a tap, Wi-Fi rule applied (MapScreen.kt:431-432, 663-667).
- Cache: ambient cache fixed at 30 MB (MapOffline.kt:74, 82); there is no screen to clear it (OFF-026). Map files count under the "Offline maps" bucket (logic/Helpers.kt:93).
- Storage use per area is shown (MapScreen.kt:727, 802). The estimate is capped at 50 MB (MapMath.kt:91), which hides the real size of large areas (OFF-011).
- Outside saved area: blank-map card at zoom 6 or more. Below zoom 6 nothing is said and there is no bundled world map in `assets/` (only compare, destinations, help) (OFF-004).
- Real sizes measured on 2026-12-06 and recorded in docs/OFFLINE-MAPS.md section 9: 4 km street box 22.8 MB, 80 km wide box 25.1 MB, world zoom 0-5 over 50 MB and rejected. Those are the only measurements; NOT TESTED on other cities.

---

## 29. Offline translation, speech and voice

- ML Kit pairs: both packs are required, English needs none (ui/TranslateParts.kt:94-98). Before the packs are read, `missing()` returns empty (98), so a very fast first tap can reach `translate()` and fail to a "Could not translate… Is the pack downloaded?" message (ChatPage.kt:159, TalkPage.kt:168). Acceptable.
- Curated phrases: 80 sentences, 8 languages (ja in logic/CuratedPhrases.kt:126, es fr de it pt zh ko in logic/CuratedMore.kt:9). They run first inside `LangManager.translate` (LangManager.kt:70), but only after the screens have accepted the pair, which needs a pack. The class doc says they work "when the language pack is not downloaded" (CuratedPhrases.kt:9); only Show this to a local honours that (OFF-008). No table for Hindi, Vietnamese or Thai. Tables are not native-reviewed (OFF-009).
- Vosk: see section 27. Engine order and fallbacks are explained to the user in one line (ListenChoice.kt:78-80, 94).
- Missing text-to-speech voice: "No voice for this language on the phone. Install one in Settings > Text-to-speech." (ui/Voice.kt:27-29), "Speech is not ready yet…" while the engine starts (25), Talk page checks voices early with `rememberTtsReady` (Voice.kt:39-52, TalkPage.kt:141-142). Network-only voices and silent failures: OFF-021.
- Camera and OCR: see row 5 and OFF-010.

---

## 30. Network recovery

- `Net.online` requires INTERNET and VALIDATED (ui/Connectivity.kt:22-23). Wi-Fi with a captive portal or "no internet" counts as offline, which is the right call for portals (OFF-015, OFF-002 for the opposite risk).
- `rememberOnline` listens to the default network and updates within seconds (Connectivity.kt:31-45; QA row 22 saw it on the emulator). `onLost` sets false without re-asking (38) (OFF-019).
- `Http.call` (ai/Backends.kt:31-47): 15 s connect, 60 s read (callers use 15 to 20 s), redirects off, no retry, no overall deadline, every IOException becomes "No internet connection, or the service could not be reached." A slow network and no network read the same (OFF-014).
- Overpass (Nearby): 4 mirrors in turn, per-radius read timeout 15 to 70 s (nearby/Nearby.kt:109, 415-430). Cancel button exists (NearbyScreen.kt:329). Throttle 60 s only after success (398-402).
- Weather, holidays, rates, routing: 15 to 20 s read timeouts, single attempt, silent or plain error text, no spinner without end (BatchA.kt:65, IntelScreen.kt:68, RateStore.kt:67, RouteCard.kt:110).
- Translation Better: 8 s hard timeout then phone translator (TranslateEngine.kt:174-203).
- Background: daily rate sync (Wi-Fi when Data saver on) (docs/Sync.kt:32-44), Get ready worker (GetReadyRunner.kt:219-227).
- Intermittent connectivity during downloads: Whisper and the engine resume; Vosk restarts; language pack depends on Google; maps resume only for Get ready (see section 27).

---

## Findings

Counts: P0 0, P1 1, P2 9, P3 17 (27 total).

### P1

**OFF-001** | Audit 26 | P1 | CONFIRMED (code) | ui/SosScreen.kt:52, 108-110
- Description: In the SOS "Tell someone where I am" card the buttons that text a trusted contact exist only after a GPS fix. With no fix the card shows "Looking for your position…" forever. There is no timeout, no "turn on location / go outside" help, no way to text the contact without a position, and no mention of the last known position.
- Verify: Airplane mode, SIM-less or indoors phone with location permission granted, open SOS, wait 2 minutes. Also test with Location switched off in quick settings.
- Evidence: `else if (f == null) Text("Looking for your position…")` (line 110); the contact buttons are in the final `else` branch (113-117) so they are unreachable without `fix`. `rememberFix(active = true, stopAfterFix = true)` starts from `Where.lastKnown` (Where.kt:48-54, 118) which may be null on a fresh install. `Where.gpsEnabled` exists (Where.kt:77) but is not used here.
- Root cause: the message body is built from `f.lat/f.lon` and the card was written for the "has a fix" case only.
- Recommended fix: after about 20 s (reuse the 20 s in `Where.fresh`) show contact buttons anyway with a text that says "my position is not known yet" and offers a retry; show "Location is off" when `gpsEnabled` is false.
- Risk: low. Text changes only.

### P2

**OFF-002** | Audit 30 | P2 | UNVERIFIED RISK | ui/Connectivity.kt:22-23, 31-45; lang/LangManager.kt:41; getready/GetReadyRunner.kt:119-120; MainActivity.kt:479-488 (offline banner)
- Description: "Online" means the phone's connectivity check said VALIDATED. On networks where Android's own probe fails but the internet works (some countries block the Google check, some VPN and private-DNS set-ups, some hotel networks), every online feature in the app is disabled or refused as "No internet", and the banner says Offline.
- Verify: NOT TESTED. Use a Wi-Fi network that blocks `connectivitycheck.gstatic.com` but allows the rest, or an emulator with the validation toggled off, and try Language pack download, Nearby update and Get ready.
- Evidence: `Net.online` requires `NET_CAPABILITY_VALIDATED`; the callers throw instead of trying.
- Root cause: the validated flag is used as the only truth.
- Recommended fix: keep the check for the banner, but let the user press "Try anyway" on download and Nearby buttons (attempt the request; real failure messages already exist).
- Risk: low to medium (more failed attempts on real portals).

**OFF-003** | Audit 26/28 | P2 | CONFIRMED (code), runtime NOT TESTED | ui/MapScreen.kt:251-255, 521-528; maps/MapOffline.kt:25-29
- Description: Offline, choosing the Bright or Light layer calls `setStyle` on a style URL that was never saved (only Standard is saved in offline areas). `styleReady` is set to false and only set true by the style-loaded callback, which never comes, so the map stays blank and no overlays (pins, route, tapped mark) are installed. The only text is "Offline areas are always saved in the Standard look." shown at selection time.
- Verify: Airplane mode, Maps, Layers, Bright. Then pick Standard again.
- Evidence: `pickLayer` has no online check (251-255); the menu always lists all three (521-528).
- Root cause: layer menu ignores connectivity and has no style-load failure handler.
- Recommended fix: when offline, disable Bright and Light with "Needs internet", and on style failure fall back to Standard with a message.
- Risk: low.

**OFF-004** | Audit 28 | P2 | CONFIRMED (code and docs), runtime NOT TESTED | logic/OfflineCoverage.kt:5-6, 12-13; docs/OFFLINE-MAPS.md section 9; assets/ (compare, destinations, help only)
- Description: The coverage rule says "Below this zoom the built-in world map is enough, so no warning is needed", but the app ships no world map and Get ready deliberately does not save one (zoom 0-5 measured over the 50 MB rule). Below zoom 6, offline, the map is blank wherever no saved area or ambient cache exists, with no message. A traveller who never browsed the map online (first run in airplane mode, or a new phone after restore) sees a blank square at world view. QA row 7b saw tiles at zoom 5, but that run had saved a map area and browsed online first, so the low-zoom tiles came from those.
- Verify: Fresh install, airplane mode, Explore > Maps, no saved area. Also zoom out on a saved area and look at zoom 2 to 5.
- Evidence: no map asset in `app/src/main/assets`; `GetReady.includeWorld = false` (logic/GetReady.kt:58); doc statement "Without it the map outside the saved areas is blank offline".
- Root cause: a comment-level assumption was never true.
- Recommended fix: show the blank-map card at any zoom when offline and the centre is outside saved boxes; or measure zoom 0-3 (85 tiles) and save it in Get ready as the docs propose.
- Risk: low for the message; low to medium for the data.

**OFF-005** | Audit 27/28 | P2 | CONFIRMED (code) | ui/MapScreen.kt:794-815; maps/MapOffline.kt:190-246 (no resume path), 133-137 (resume only by name in Get ready)
- Description: A map area started from the Maps page that does not finish (app killed, long connection loss, user left) stays in the list as "Incomplete N%" with only a Delete button. `MapOffline.save()` always creates a new region; nothing sets an existing region active again; the only resume code is `saveAndWait` for names used by Get ready. There is also no cancel for a running Maps-page download.
- Verify: Start a map download, force-stop the app at about 40%, reopen Maps > Saved Maps.
- Evidence: `AreaRow` shows an icon, text and a delete button only; `STATE_ACTIVE` is set in only two places (MapOffline.kt:181, 244).
- Root cause: resume was built for Get ready only.
- Recommended fix: add "Continue" on incomplete rows (set the region active with a watchdog like `saveAndWait`) and a "Stop" button while `percent >= 0`.
- Risk: medium (MapLibre state handling; needs a device test).

**OFF-006** | Audit 27 | P2 | CONFIRMED (code) | speech/VoskModels.kt:66-106, 78-93; ui/TranslateScreen.kt:249-258; docs/KNOWN-LIMITS.md:5
- Description: Vosk models (up to 137 MB, Ukrainian; Korean 83; Arabic 100) cannot resume: each attempt downloads from the start into a cache zip, which is deleted on any failure. There is no cancel button on the Language packs page, no checksum (documented), and `total` from Content-Length is never compared with bytes received. On roaming or flaky hotel Wi-Fi a 100 MB model may never finish. The model host is a single third-party server (alphacephei.com).
- Verify: Throttle the network, start Hindi or Korean, cut the connection at 80%; compare with Whisper, which resumes.
- Evidence: `zip.outputStream()` always opened without Range (82-84); `finally { zip.delete() ... }` (104); button shows "…" only (TranslateScreen.kt:257). Whisper has Range and SHA-256 (WhisperModels.kt:117-141).
- Root cause: Vosk path predates the Whisper downloader.
- Recommended fix: reuse the Whisper downloader (Range, part file, pinned size and SHA-256 per model) and add a Stop button.
- Risk: medium (need real hashes for 22 models; resume tested on a device).

**OFF-007** | Audit 26 | P2 | UNVERIFIED RISK | ui/RouteCard.kt:93-104; ui/Where.kt:46-54
- Description: Directions take the start from `Where.lastKnown`, which is documented as "even if it is old". The age is never checked. After a flight or with GPS off, an old position (home city, hours or days old) is used to look up a saved route (within 400 m of its start) or to ask for an online route, and the answer is drawn and may be followed as if the traveller were there. The route does show off-route state while following, but only with a live fix.
- Verify: NOT TESTED. Mock an old position in another city, open Directions, press Directions.
- Evidence: `val from = Where.lastKnown(ctx)?.point` (98); `Fix.timeMillis` exists but is not read.
- Root cause: no age limit on the position used for planning.
- Recommended fix: if the fix is older than about 10 minutes, ask for a fresh one (`Where.fresh`) or show "Your position is from N hours ago" before routing.
- Risk: low.

**OFF-008** | Audit 29 | P2 | CONFIRMED (code vs doc) | ui/PhrasebookScreen.kt:90-96; ui/TranslateParts.kt:255-270; ui/ChatPage.kt:116, 145; logic/CuratedPhrases.kt:9; logic/ShowCards.kt:68
- Description: The curated phrase tables (ja, es, fr, de, it, pt, zh, ko) are documented as working without the language pack, but the Phrasebook (needs a pack to show anything), the SOS phrase sheet in the Emergency kit (shows English until a pack is downloaded) and Chat (blocks Send when a pack is missing) never reach them. Only "Show this to a local" does. In an emergency with no pack the traveller gets English, although a reviewed local sentence exists for the 8 languages.
- Verify: Remove the Spanish pack, open Emergency kit > phrases, choose Spanish.
- Evidence: `val ready = to.isNotEmpty() && choices.ready(to)` and `if (!ready) return@LaunchedEffect` (TranslateParts.kt:255-258) skip the translate call that would hit the curated table in `LangManager.translate` (LangManager.kt:70).
- Root cause: the pack gate sits above the curated lookup.
- Recommended fix: use `CuratedPhrases.lookup` before the pack check in the SOS sheet and Phrasebook for English to those 8 languages. Hindi, Vietnamese and Thai need tables.
- Risk: low.

**OFF-009** | Audit 29 | P2 | CONFIRMED (documented, still open) | logic/CuratedPhrases.kt:14-15; logic/CuratedMore.kt:5; docs/LAUNCH-CHECKLIST.md A9
- Description: The hand-written phrases (including emergency and allergy sentences) were written by the assistant and have not been reviewed by a native speaker for any of the 8 languages.
- Verify: Native speaker review.
- Root cause: process gap, already tracked as owner item A9.
- Recommended fix: complete A9 before launch, or label the phrases "unchecked" until reviewed.
- Risk: content only.

**OFF-010** | Audit 26/29 | P2 | UNVERIFIED RISK | AndroidManifest.xml:164; app/build.gradle.kts:141-144; logic/Friendly.kt:18-28; docs/qa/QA-OFFLINE-2026-12-03.md row 5a and unfixed list
- Description: Reading Japanese, Chinese, Korean and Devanagari text depends on Google Play services modules fetched by Play services. If the traveller never opened the Camera online (or the phone has no Play services), the first offline use fails with "This tool is not on the phone yet. Connect to the internet once and try again". QA says the pre-fetch "needs confirming on a real phone".
- Verify: NOT TESTED. Real phone with Play services: install, stay offline, open Camera on Japanese text. Phone without Play services: same.
- Root cause: Play services dependency for non-Latin OCR.
- Recommended fix: include a Camera readiness line in Ready to go?; confirm pre-fetch on a device.
- Risk: low.

### P3

**OFF-011** | Audit 28 | P3 | CONFIRMED | logic/MapMath.kt:91; ui/MapScreen.kt:641, 654; maps/MapOffline.kt:211-221
- The size estimate is clamped to 50 MB, so any large area just reads "up to about 50.0 MB". The 50 MB rule is enforced only after bytes are downloaded: an area that turns out bigger is deleted after up to 50 MB of data was used. The measured numbers (22.8 MB for 47 street tiles, 25.1 MB for 479 wide tiles) are one city. Verify: pick a dense city view that fits 2,400 tiles at Wi-Fi. Fix: show "may be too large" when `tiles * EST_TILE_BYTES` exceeds 50 MB and offer a lower detail level. Risk: low.

**OFF-012** | Audit 28 | P3 | CONFIRMED | ui/MapScreen.kt:405-427; nearby/Nearby.kt:398-402
- After a Maps-page download finishes, the places for the area are fetched with `Nearby.fetch`, which throws "Please wait N seconds before updating again." if a Nearby update happened in the last 60 s; the user sees "Map saved. The nearby places could not be saved: Please wait…" and the places are never retried. The step also runs in the screen's coroutine scope, so leaving the page before the download ends skips it silently. Fix: retry after the wait; run it from an app scope. Risk: low.

**OFF-013** | Audit 27/28 | P3 | CONFIRMED | maps/MapOffline.kt:133-184 vs 196-198, 175-178, 237-242
- `saveAndWait` (used by Get ready) has no free-space check, unlike `save()`. If space runs out mid-map the failure comes from MapLibre's `onError` text or after the 120 s watchdog ("The connection stopped for two minutes"), which names the wrong cause. A tile-limit error leaves the empty region in the list (not deleted), and the next Get ready run resumes that same name and fails again. Fix: `FreeSpace.require` at the start; delete on limit error. Risk: low.

**OFF-014** | Audit 30/27 | P3 | CONFIRMED | ai/Backends.kt:31-47; nearby/Nearby.kt:415-430, 109; speech/VoskModels.kt:102; speech/WhisperModels.kt:148
- `Http.call` has no overall deadline and reports every IOException, including read time-outs, as "No internet connection, or the service could not be reached." A very slow connection is described as no connection. Nearby worst case is four mirrors times (15 s connect + up to 70 s read) for a large circle, about 5 minutes, with a cancel button but no message about slowness. ENOSPC during a model download reads "The download was interrupted (IOException)". Fix: map SocketTimeoutException to "The connection is too slow", ENOSPC to the storage message, add an overall limit for Nearby. Risk: low.

**OFF-015** | Audit 30 | P3 | CONFIRMED (messages), PROPOSED ENHANCEMENT | ui/Connectivity.kt:22-23; nearby/Nearby.kt:426; money/RateStore.kt:70; ai/Backends.kt:35
- `Net.online` correctly says offline behind a captive portal, but no text anywhere mentions signing in to the Wi-Fi (grep for "captive", "portal", "sign in" finds nothing). Because redirects are off, a portal's 302 reaches callers as "The places service answered 302." and "Rate service unavailable (HTTP 302)". Fix: when the phone is on Wi-Fi but not validated, say "Sign in to the Wi-Fi (hotel page), then try again." Risk: low.

**OFF-016** | Audit 27/30 | P3 | UNVERIFIED RISK | getready/GetReadyRunner.kt:79-82, 119-120, 141-143, 155-160; ui/GetReadyUi.kt:163-165
- (a) The worker constraint (UNMETERED or CONNECTED) can be met on a portal Wi-Fi; every item then fails at once with "No internet connection." and the job ends with `Result.failure`, so it does not wait for the real connection. (b) If the constraint is lost during a run, WorkManager stops and re-runs the job, but the page says "Stopped. What was downloaded is kept; tap Get ready again to continue." even though it will continue by itself. (c) "Waiting for Wi-Fi" is shown when the job is queued even if mobile data is allowed. Verify: NOT TESTED (needs a network change). Fix: align wording; retry on "no internet" failures. Risk: low.

**OFF-017** | Audit 27 | P3 | UNVERIFIED RISK | lang/LangManager.kt:47-56; ui/TranslateScreen.kt:112, 119
- "Cancel" cancels only the app's wait on Google's task; the ML Kit download is not stopped, but the screen says "Download cancelled" and the pack may finish later over mobile data. A stalled pack can occupy "Downloading…" for 3 tries x 5 minutes plus 12 s of waiting. Verify: NOT TESTED. Fix: say "Stopped waiting" or check `RemoteModelManager.isModelDownloaded` afterwards. Risk: low.

**OFF-018** | Audit 27 | P3 | UNVERIFIED RISK | ui/WhisperSettings.kt:65-71; ui/TranslateScreen.kt:253-258; speech/WhisperModels.kt:92
- Whisper (up to 375 MB) and Vosk downloads run in the screen's coroutine scope, not in WorkManager or a foreground service. Leaving the page or the process being cleared stops them; Whisper resumes from the part file, Vosk restarts. Verify: NOT TESTED (screen off mid-download). Fix: move to the same foreground worker as Get ready. Risk: medium.

**OFF-019** | Audit 30 | P3 | UNVERIFIED RISK | ui/Connectivity.kt:38
- `onLost` sets offline without re-reading the active network. If the old network's `onLost` arrives after the new network's `onAvailable` (documented for some callback types), the banner can say Offline until the next capability change. Verify: NOT TESTED (Wi-Fi to mobile data switch). Fix: in `onLost` call `Net.online` after confirming the lost network is the active one. Risk: low.

**OFF-020** | Audit 28/30 | P3 | UNVERIFIED RISK | maps/MapOffline.kt:67; nearby/Wiki.kt:58, 80; ui/BatchA.kt:65; ui/RouteCard.kt:110
- User-Agent strings carry fixed old versions ("TravelMate/0.1", "0.7", "0.8") and no contact address; the app is now 0.23.0 and is named Travel Buddy. Wikipedia's API policy asks for a contact in the User-Agent; Open-Meteo is called with no User-Agent. Verify: read each provider's current policy (not done here; no internet use). Fix: one shared UA built from BuildConfig with a contact URL. Risk: low.

**OFF-021** | Audit 29 | P3 | UNVERIFIED RISK | ui/Voice.kt:22-33; ui/TranslateScreen.kt:55-66
- `setLanguage` can succeed for a voice whose data needs the network, and `speak` is fired with no `UtteranceProgressListener`, so a synthesis failure offline is silent. `TranslateScreen.speak` returns silently if the engine is not ready and ignores the init status. Verify: NOT TESTED (phone with Google TTS and an un-downloaded voice, airplane mode). Fix: add a listener and an error line. Risk: low.

**OFF-022** | Audit 26/27 | P3 | CONFIRMED | docs/Sync.kt:44; logic/GetReady.kt:27; data/ReadyGather.kt:65-74
- The daily rate sync calls `refresh()`, which never throws (it returns a message), so `Result.retry()` can never happen and a failed run waits a day; it also needs Wi-Fi and a not-low battery with Data saver on (default). Get ready has no "rates" item (kinds: LANGUAGE, MAP_CORE, MAP_WIDE, MAP_WORLD, SPEECH) although Ready to go? counts rates. A traveller who never opened Currency online has no rates offline. Fix: add a rates step to Get ready and let the worker retry on failure. Risk: low.

**OFF-023** | Audit 26/27 | P3 | CONFIRMED | ui/HomeScreen.kt:424; lang/LangManager.kt:41-43
- Arrival setup says "Downloading … (waits for Wi-Fi)…" but `LangManager.download` throws at once when the phone is offline or on mobile data with Wi-Fi only on; it does not wait. Fix: wording. Risk: none.

**OFF-024** | Audit 26/28 | P3 | CONFIRMED (limit), UNVERIFIED RISK (storage) | logic/RouteLibrary.kt:15-19; ui/RouteCard.kt:65-68; docs/KNOWN-LIMITS.md (no entry)
- Saved routes work only from within 400 m of a saved start and for a destination within 80 m of a saved end, at most 30 routes, mainly hotel to saved place and back. "Directions then works with no internet" (commit text) is true only there; the KNOWN-LIMITS file does not say so. All routes are one SharedPreferences string (up to 30 x 1,500 points, around 1 to 2 MB of JSON), read and rewritten on the main thread on each save. Fix: add a limit note; move to a file. Risk: low.

**OFF-025** | Audit 27 | P3 | UNVERIFIED RISK | ui/TranslateScreen.kt:253-258; speech/VoskModels.kt:74-75, 103-105
- The Vosk "Get" button catches only `SpeechException`; any other exception leaves the button on "…" until the page is left. If the process dies mid-download the cache zip and `vosk/<code>.tmp` staging folder (up to about 3x the zip) remain until the next attempt (the `finally` does not run). Verify: NOT TESTED. Fix: catch Exception, sweep leftovers at start. Risk: low.

**OFF-026** | Audit 28 | P3 | PROPOSED ENHANCEMENT | maps/MapOffline.kt:74-82; logic/Helpers.kt:93
- The 30 MB ambient map cache cannot be cleared or inspected by the user (it is counted inside "Offline maps"), so the Storage page can show map bytes that no saved area explains. Fix: "Clear browsing cache" button using the MapLibre cache clear. Risk: low.

**OFF-027** | Audit 27 | P3 | UNVERIFIED RISK | speech/VoskModels.kt:25
- All Vosk models come from one volunteer-run host (`alphacephei.com/vosk/models`); if it is down or changes a file name the user gets "The speech model server answered 404/503" and no alternative. Whisper and the engine are pinned to a revision and a checksum, Vosk is not. Verify: not checkable offline. Fix: mirror on the project's own storage with hashes, as docs/OFFLINE-MAPS.md proposes for map data. Risk: low.

---

## NOT TESTED in this audit (needs a device or live network)

Everything about speech by microphone (Vosk, Whisper, Google), GPS and compass behaviour (SOS fix time, Way back), text-to-speech voices, Play services OCR modules, real network transitions (Wi-Fi to mobile, portal sign-in, airplane toggled mid-download), the real size of a map download in cities other than Hanoi, language pack resume behaviour inside Google's downloader, WorkManager constraint stop and restart, Nearby sync, backup restore, manufacturer battery restrictions on the Get ready worker, and any iPhone behaviour.

## Things that checked out in code (not PASS, just read as consistent)

- Net check before every download entry point (LangManager.kt:41, VoskModels.kt:70, WhisperModels.kt:100, WhisperNative.kt:111, GetReadyRunner.kt:119-120, MapScreen.kt:431-432, 663-667).
- Whisper and engine integrity: SHA-256 and sizes pinned, resume with Range, bad files removed.
- Zip-slip and size cap for Vosk unpack.
- Offline wording on screens that need the internet (Nearby, Guide, Planner, Intel, Compare, Currency, language packs).
- 8 s translation time-out with an offline fallback and a visible note.
- QA rows 3a, 7a, 8a, 17, 21 and 21a (fixed on this branch) are consistent with the code read here.
