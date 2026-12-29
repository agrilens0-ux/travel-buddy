# 03b. Privacy and data-protection audit (audits 21 to 25)

Date: 2026-12-29. Branch `launch-prep-and-simplify`, HEAD `70e64d0`. Version 0.23.0 (build 35).
Method: read-only static analysis of Android source (`app/src/main/java/com/travelmate/app/`), the release merged manifest found in `app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml`, `app/build.gradle.kts`, `docs/*.md` and the `ios/` plist files. Nothing was built or run. Anything that needs a running app, a network capture or a device is marked NOT TESTED.

Stated stance checked against: `docs/PRIVACY-POLICY.md` (draft): "local-first", "no accounts, no ads, no trackers, no analytics", "Nothing else leaves your phone unless you share or back it up yourself", "Your location is used on the phone only".

## Summary

| Severity | Count |
|---|---|
| P0 critical | 0 |
| P1 high | 2 |
| P2 medium | 8 |
| P3 low | 9 |

Good news first (verified in code): no analytics, ads, crash-reporting or attribution SDK is declared in `app/build.gradle.kts:116-175`; no advertising ID or device ID is read anywhere (`grep` for ANDROID_ID, AdvertisingIdClient, getDeviceId found only `TelephonyManager.networkCountryIso` for the home-country check, `lang/LangManager.kt:24`, `ui/GetReadyUi.kt:258`); `allowBackup="false"` and `data_extraction_rules.xml` exclude every domain from cloud backup and device transfer (`AndroidManifest.xml:54`); the only exported app component is the launcher activity (`AndroidManifest.xml:66`); every notification goes through `PrivateNotif` with a generic lock-screen version (`docs/PrivateNotif.kt:44-54`, `KeepAliveService.kt:72`); `FLAG_SECURE` is on in `MainActivity.kt:119` and `EmergencyInfoActivity.kt:37` for release builds; all HTTP calls carry a fixed `TravelMate/x.y` user agent and no install ID; no cleartext HTTP is allowed (targetSdk 35, no `networkSecurityConfig`, `usesCleartextTraffic` not set, `AiSettings`/`Provider.validBase` allows `http` only for localhost, `ai/Provider.kt:30-34`). The weaknesses are mainly (a) the policy and permission/usage texts under-describe what is sent, (b) a few automatic network calls, (c) Google ML Kit telemetry, (d) plaintext side stores, and (e) Erase all leaving map data.

---

## 21. Network traffic

### Full endpoint inventory (Android)

Legend for "When": USER = started by a button or an action the user took on that screen; AUTO = no button press; CONSENT = automatic after a one-time consent.

| # | Destination | Code | Data sent | When | Why | Matches policy? |
|---|---|---|---|---|---|---|
| E1 | `open.er-api.com/v6/latest/USD` | `money/RateStore.kt:66,97` | Nothing but IP, UA `TravelMate/0.1 (Android)` | AUTO daily (WorkManager `docs/Sync.kt:33-41`, scheduled `MainActivity.kt:377`, `docs/BootReceiver.kt:28`) and AUTO when Currency page opens with rates over a day old (`ui/CurrencyScreen.kt:89-93`); USER via buttons (`CurrencyScreen.kt:87,199`, `HomeScreen.kt:431`) | Exchange rates | Partly. Policy says "only when you use that feature"; the daily job runs for every user (PRV-005) |
| E2 | `routing.openstreetmap.de` (routed-foot / routed-car) | `logic/Routing.kt:28-29`, `ui/RouteCard.kt:110,199` | Start and end coordinates to 6 decimals (about 0.1 m). Start is the live GPS fix or `lastKnown`; batch "Save routes" sends the hotel, every saved place and the current position, one request per second | USER (Directions; "Save routes between my places") | Road route | Mismatch: policy "the area or place you asked about" (PRV-001) |
| E3 | Overpass servers, tried in order: `overpass.openstreetmap.fr`, `overpass.private.coffee`, `overpass-api.de`, `overpass.kumi.systems` | `nearby/Nearby.kt:76-77,94,128,420` | Centre latitude/longitude to 5 decimals (about 1 m) and radius, in the POST body. On a failure the same position goes to the next operator | USER (Update list, More, save map area `ui/MapScreen.kt:409`, Get ready via `AreaPlaces`) | Nearby places | Mismatch (PRV-001). Up to four unrelated operators can receive it |
| E4 | `<lang>.wikipedia.org` (`en` default) | `nearby/Wiki.kt:23,58,66,80` | Coordinates rounded to 3 decimals (about 100 m), radius; or an article title | USER (button `ui/NearbyScreen.kt:411-416`, `627`) | Facts about sights | Roughly yes ("Wikipedia facts"); rounding is not stated |
| E5 | `api.open-meteo.com/v1/forecast` | `logic/WeatherLogic.kt:15`, `ui/BatchA.kt:65,96` | Latitude/longitude to 2 decimals (about 1 km) | USER button, and AUTO when the Weather card is shown, forecast is stale and location permission is already granted (`BatchA.kt:96`) | Forecast | Partly (PRV-003) |
| E6 | `date.nager.at/api/v3/PublicHolidays/{year}/{cc}` | `ui/IntelScreen.kt:68,99` | Year and 2-letter country code | USER button | Public holidays | Not named in policy |
| E7 | `tiles.openfreemap.org` (styles liberty, bright, positron, plus the vector tiles, sprites and glyphs that the style references) | `maps/MapOffline.kt:21-28`, `ui/MapScreen.kt:238,254`, `ui/NearbyScreen.kt:551`, `ui/WayBackUi.kt` map | Tile x/y/z requests (reveals the area on screen), IP, UA `TravelMate/0.1 (Android offline maps)` | AUTO whenever a map is shown online (viewing is the action); offline area download is USER (`MapOffline`, "Get ready") | Map display and offline areas | Partly: policy mentions only downloading "map areas". Browsing online also reveals the viewed area |
| E8 | ML Kit translation language packs (Google, via `RemoteModelManager`) | `lang/LangManager.kt:17,45-49` | Pack id. Google Play services adds its own device and app identifiers (platform behaviour) | USER (download), also Get ready | Offline translation | Policy: "pack host", not named |
| E9 | ML Kit OCR models `ocr_chinese,ocr_japanese,ocr_korean,ocr_devanagari` | `AndroidManifest.xml:163-164` | Done by Google Play services, not by app code | AUTO "as soon as the phone is online" after install | Camera translate for these scripts | Mismatch (PRV-006) |
| E10 | Google telemetry from ML Kit common (`com.google.android.datatransport` with `CctBackendFactory`) | Merged release manifest lines near `TransportBackendDiscovery` | Usage and performance events (what is sent is not visible in this repo) | AUTO in the background if ML Kit sends it | SDK diagnostics | Mismatch with "no analytics" (PRV-007). Runtime NOT TESTED |
| E11 | `alphacephei.com/vosk/models/<model>.zip` | `speech/VoskModels.kt:25,78` | None beyond IP | USER (Translate, Offline Center, Get ready) | Offline speech model | Policy: "pack host"; no checksum (PRV-016) |
| E12 | `huggingface.co/csukuangfj/sherpa-onnx-whisper-*/resolve/<pinned revision>/...` | `speech/WhisperModels.kt:28,120` | None beyond IP | USER | Optional Whisper models (SHA-256 pinned) | Not named |
| E13 | `github.com/k2-fsa/sherpa-onnx/releases/...2.0.3.aar` (ranged download, then GitHub redirect targets) | `speech/WhisperNative.kt:37,120` | None beyond IP | USER (switch on High accuracy listening); SHA-256 pinned | Native speech engine | Not named |
| E14 | Anthropic `api.anthropic.com` (via `anthropic-java` SDK and via `Http.call` `/v1/messages`) | `ai/ClaudeClient.kt:46,83`, `ai/Backends.kt:226,246` | API key (header), prompt text, model, plus whatever the Anthropic SDK adds (X-Stainless platform headers: not verified here) | USER, or AUTO per translation in "Auto" translate mode (PRV-008) | Optional AI | Partly (PRV-008) |
| E15 | OpenAI `api.openai.com/v1` | `ai/Provider.kt:13`, `ai/Backends.kt:92-127` | Key, prompt | USER / AUTO as E14 | Optional AI | Partly |
| E16 | Gemini `generativelanguage.googleapis.com/v1beta` | `ai/Provider.kt:14`, `ai/Backends.kt:135-207` | Key (header `x-goog-api-key`, never the URL), prompt, optional JPEG photo (Guide camera, `ui/GuideScreen.kt:169`), optional WAV recording (Gemini listening, `speech/ListenPrefs.kt:88`) | USER / AUTO as E14 (listening: every phrase once chosen) | Optional AI | Partly: photos and audio are not mentioned in the policy (PRV-008) |
| E17 | Custom "OpenAI-compatible" base URL chosen by the user | `ai/Provider.kt:15,30-34`, `ai/Backends.kt:92` | Key and prompt to any https address the user types | USER | Groq, DeepSeek, own server | Policy names "the AI company whose key you entered"; a custom host is a third party the app cannot vouch for |
| E18 | About 20 airline, hotel and meta-search sites inside an off-screen WebView (Google Flights/Hotels, Skiplagged, Booking, Happyfares, Cleartrip, eDreams, Trip.com, OYO, FabHotels, Treebo, Airbnb, Kayak, Momondo, and the Unlock list: Skyscanner, ixigo, Yatra, EaseMyTrip, Goibibo, MakeMyTrip, Agoda) | `compare/SiteReader.kt:83-151`, `compare/Sources.kt:96-108`, `compare/UnlockSources.kt:23-24`, `compare/UnlockStore.kt:25-35` | From/to airports or cities, dates, number of adults, currency. IP, a desktop Chrome user agent, whatever cookies the site sets (third-party cookies accepted, `SiteReader.kt:96`) | CONSENT: starts by itself 900 ms after the Compare screen is filled in once the first-use dialog was accepted (`ui/CompareLiveUi.kt:125-131`); button "Check prices now" | Live price comparison | Not in policy (PRV-002, PRV-004) |
| E19 | Visible WebView on the same travel sites ("Unlock") | `ui/UnlockScreen.kt:91-116` | Whatever the person does on the site | USER | Pass a robot check once | Not in policy |
| E20 | Google Play services: Nearby Connections (Bluetooth, Wi-Fi) and `ModuleInstall` code scanner | `group/NearbySync.kt:44-69`, `ui/GroupScreens.kt` scanner | Group tag and user ID in the advertised endpoint name (PRV-012); data is app-encrypted | USER (screen open, stops after 5 minutes) | Group sync, QR scan | Manifest says "Nothing goes through the internet": UNVERIFIED for Play services (PRV-013) |
| E21 | Local Wi-Fi: mDNS `_travelmate._tcp` plus a TCP port on the LAN | `group/LanSync.kt:30-81`, `logic/GroupLan.kt:9-16` | Group tag (4 bytes of SHA-256) and user ID in the TXT record; encrypted update file | USER (screen open, 5 minutes) | Group sync | Yes (local network only) |
| E22 | Android `SpeechRecognizer` (phone's own Google speech service; may use the cloud when the on-device step is not chosen) | `speech/PushToTalk.kt:226-251`, `talk/ConversationService.kt:214-245`, `ui/Voice.kt:68` | Microphone audio, handled by the Google speech service, not by the app | USER (microphone buttons) | Dictation | Not described in the policy; the app comment says "online Google: explicitly NOT offline" |
| E23 | Hand-offs to other apps (nothing sent by this app): Google Translate app or `translate.google.com/?...&text=` (up to 4,000 characters) `logic/TranslateEngine.kt:198-203`, `lang/Translations.kt:83`; `duckduckgo.com/?q=` `ui/DestinationsScreen.kt:420`; `wa.me`, Google Maps and OpenStreetMap links; `maps.google.com/?q=lat,lon` `logic/EmergencyKit.kt:69`; `openstreetmap.org/?mlat..` in the SOS text `logic/Modes.kt:90-95` | as stated | The text or position the user chose | USER taps | Share / open | Policy: "Sharing ... only what you choose": yes |

Not found: any Firebase, Crashlytics, Sentry, AdMob, Facebook, AppsFlyer or similar call in app code; no server owned by the developer; no Wi-Fi/Bluetooth identifier read.

### iPhone endpoints (static)
`grep` over `ios/TravelMate/*.swift` shows the same hosts: openfreemap, routing.openstreetmap.de, openstreetmap.org, google.com (links), the compare sites, gov.uk/who.int links. iOS has `SiteReader.swift` (WKWebView) and `AiService.swift`. No iOS analytics SDK in `ios/project.yml` (dependencies: TravelMateCore, MapLibre). iOS has no image/audio AI path (`AiService.swift` has no jpeg/base64): Android parity gap, not a privacy risk.

### Findings

**PRV-001** | Audit 21, 22 | **P1** | CONFIRMED | `nearby/Nearby.kt:94,128,420`; `logic/Routing.kt:28-29`; `ui/RouteCard.kt:110,199`; `AndroidManifest.xml:11`; `docs/PRIVACY-POLICY.md` (table and "What we do not collect"); `ios/project.yml:49`
- Description: The policy, the manifest comment and the iPhone permission string say position "stays on the phone" / "the area or place you asked about". In fact exact coordinates leave the phone: the live GPS fix (6 decimals) goes to routing.openstreetmap.de, and the user's position (5 decimals) goes to up to four independent Overpass operators. "Save routes between my places" sends the hotel, every saved pin and the current position, one request per second. The policy sentence "Your location is used on the phone only (for maps and Take Me Back)" is false as written, even though "not sent to us" is true.
- How to verify: Capture traffic on Directions, Nearby > Update list, Weather. Static: read the URL builders above.
- Evidence: `Routing.url` formats `"%.6f,%.6f;%.6f,%.6f"` from `from` (the GPS fix) and `to`; `Nearby.query` uses `"%.5f"` in `around:`; `Nearby.servers` lists four hosts; `AndroidManifest.xml:11` "Your position stays on the phone."; iOS string "It stays on your phone."
- Root cause: Texts written when the features were "offline-first" and not updated when online lookups were added.
- Fix: Rewrite the policy table and the three permission/usage texts to say exactly: "Nearby places: your position (to about 1 m) goes to public OpenStreetMap (Overpass) servers. Directions: your start and end point go to the OpenStreetMap routing service. Weather: position rounded to about 1 km. Wikipedia: rounded to about 100 m." Optionally round Overpass and routing-start to 4 decimals, and offer one Overpass operator only (user choice) so fewer parties see the position.
- Risk of fix: Rounding can move the "around" circle by about 10 m (harmless). Wording change has no code risk. Rounding the routing start would make the first step less precise (keep full precision for routing if directions accuracy matters; the disclosure then carries the weight).

**PRV-002** | Audit 21 | **P1** | CONFIRMED | `docs/PRIVACY-POLICY.md` (whole table); `docs/LAUNCH-CHECKLIST.md` A2
- Description: The policy table omits destinations that the code contacts: live price comparison (about 20 third-party sites, E18), Google ML Kit/Play services (model downloads and telemetry, E8-E10), GitHub and Hugging Face downloads (E12-E13), alphacephei (E11), OpenFreeMap tile servers while simply viewing a map (E7), date.nager.at (E6), the Google speech service (E22), a user-chosen custom AI host (E17), AI photos and voice recordings (E16). It states "no trackers"; the ML Kit telemetry (PRV-007) needs a careful statement. The checklist already lists part of this as A2; the policy text is a publication blocker for both stores and for the Data safety / App Privacy forms.
- How to verify: Compare the inventory above with the table.
- Root cause: Policy drafted before the features existed.
- Fix: Replace the table with the inventory table of this report (feature, data, recipient, when), name the recipients, and add the "viewing a map online fetches tiles" line.
- Risk of fix: None for the app. Legal review still needed (policy says not legal advice).

**PRV-003** | Audit 21, 22 | **P2** | CONFIRMED | `ui/BatchA.kt:96`, `ui/ReadyToGoScreen.kt:143`
- Description: `LaunchedEffect(Unit) { if (WeatherLogic.isStale(...) && Where.hasPermission(ctx)) load() }` sends the rounded position to Open-Meteo as soon as the Ready-to-go page shows the Weather card, with no button press. Stance says "nothing is sent until the user presses a button".
- How to verify: Grant location, open Trip > Ready to go, capture traffic (NOT TESTED).
- Root cause: Convenience refresh.
- Fix: Remove the auto call and keep "Update forecast", or show "Forecast is old. Update?" once. Alternatively keep the auto refresh but state it in the policy and add a Settings switch.
- Risk of fix: Forecast may be older when the user looks; low.

**PRV-004** | Audit 21 | **P2** | CONFIRMED | `ui/CompareLiveUi.kt:125-131,165-181`; `compare/SiteReader.kt:83-104`
- Description: After a one-time dialog ("The app opens these websites ... Nothing is sent to us"), every later visit to Compare with a filled-in search starts the reads by itself after 900 ms ("The app starts the check by itself as soon as the search is filled in"). The dialog does not say that the destination, dates and passenger count go to about 20 named companies, that those sites see the phone's IP and set cookies, or that the page identifies as a desktop Chrome. Mitigations that are in place and good: private session with cookie and storage wipe at the end (`SiteReader.kt:116-123`), ad and tracker hosts blocked (`SiteReader.kt:47-52`), images blocked, WebView never attached, Wi-Fi only by default, unlock cookies limited to each site's own domains and erased by Erase all (`WipeList.kt`).
- How to verify: NOT TESTED at runtime. Read the dialog text and the effect above.
- Root cause: Consent was written for "reading", not for "sending a search to named third parties".
- Fix: Name the sites and say "your search (from, to, dates) is sent to them and they can see your internet address" in the dialog; require a tap on "Check prices now" each time (remove the auto start), or add a visible "Check automatically" switch that is off by default.
- Risk of fix: One extra tap per comparison; changes tested behaviour (unit tests on `autoTried` flow may need updating).

**PRV-005** | Audit 21 | **P3** | CONFIRMED | `docs/Sync.kt:33-45`, `MainActivity.kt:377`, `docs/BootReceiver.kt:28`
- Description: A daily background job downloads exchange rates for every user, whether or not the Money/Currency feature was ever used. No personal data is sent, but the source learns "this IP runs Travel Buddy" (UA `TravelMate/0.1`) once a day, with the app closed. The policy says rates are fetched "only when you use that feature".
- Fix: Schedule the job only after the user first opens Currency or sets a home currency, or add "Keep rates fresh in the background" to Settings (on after first use) and say so in the policy.
- Risk: Rates are older on first use; widget shows older rates.

**PRV-006** | Audit 21, 23 | **P3** | CONFIRMED | `AndroidManifest.xml:162-164`
- Description: `com.google.mlkit.vision.DEPENDENCIES=ocr_chinese,ocr_japanese,ocr_korean,ocr_devanagari` makes Google Play services download four OCR models "as soon as the phone is online" after install, without any user action. This is Google's download, not data from the app, but it is automatic network activity that the user never asked for and it can use mobile data (Play services decides).
- Fix: Remove the meta-data and download the script model when the user first opens Camera translate for that script (Get ready already has this per trip), or state it in the policy and the first-run screen.
- Risk: First use of CJK/Hindi camera translate needs a connection; this is the stated offline-first trade-off.

**PRV-007** | Audit 23 | **P2** | UNVERIFIED RISK (presence CONFIRMED, traffic NOT TESTED) | `app/build.gradle.kts:135-151,173-175`; merged release manifest (`TransportBackendDiscovery` with `CctBackendFactory`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`)
- Description: `com.google.mlkit:translate`, `text-recognition` and `language-id` pull in `com.google.android.datatransport` (Google's event pipeline). ML Kit's terms allow Google to collect API usage and performance metrics from apps that include it. Google documents this and offers no switch for the bundled (thick) models. If it is active, the app sends telemetry to Google without any user action, which conflicts with "no analytics, no trackers" in the policy and with the Play Data safety form.
- How to verify: Run the release build behind a capture proxy, use Translate and Camera translate, look for `play.googleapis.com/log` or `firebaselogging`. Check `adb shell dumpsys jobscheduler` for datatransport jobs. NOT TESTED.
- Fix: Disclose it ("Google's language tools may send anonymous usage statistics to Google") in the policy and the Data safety form; or replace ML Kit with fully open components (Bergamot/Marian for translation, Tesseract/PaddleOCR) at large size and effort cost; or exclude the transport components in Gradle and test that ML Kit still works.
- Risk of fix: Excluding transport classes can crash ML Kit init; needs a release-build test on a device.

**PRV-008** | Audit 21 | **P2** | CONFIRMED | `lang/Translations.kt:22-41`, `logic/TranslateEngine.kt:58-62,177-193`; `ai/Scrubber.kt`; callers of `Scrubber.scrub`: `ui/ConversationEnd.kt:97`, `ui/GuideScreen.kt:209`, `ui/InsightDialog.kt:49`, `ui/TripPlannerScreen.kt:157` only; `ai/Backends.kt:175,184`; `ui/GuideScreen.kt:169`; `speech/ListenPrefs.kt:88`
- Description: The policy says AI text is sent "after personal details are removed". That holds for Guide, Insight, Planner and conversation summaries (which also show a preview). It does not hold for: (1) "Auto" translate mode, where every translation and the last few conversation lines go to the AI provider with no scrubbing and no per-request preview (consent is the one-time notice, `Translations.kt:35-38`, which is honest about the content); (2) Guide camera photos (JPEG, re-encoded so EXIF/GPS is dropped, `GuideScreen.kt:78-81`, but the picture itself can show faces, documents or street names); (3) Gemini listening, which uploads each spoken phrase as WAV. The Guide photo question also includes the traveller's city and country (`GuidePhoto.question(where)`, `GuideScreen.kt:128`).
- How to verify: Read the call sites; in Auto mode with a fake provider URL (localhost allowed) capture the body. NOT TESTED.
- Fix: Policy and the AI settings page: list text, translations, photos and recordings separately and say scrubbing applies to typed prompts only. Add the same one-line "this goes to <provider>" caption under the Translate result badge (exists as "Better translation (provider)") and a first-use notice for photos and recordings (the listening one exists, `GeminiListen.notice`).
- Risk: Text only.

**PRV-009** | Audit 22, 24 | **P2** | CONFIRMED | `data/NotesStore.kt:62-63,92`; `data/ConversationStore.kt:62-63,88`; `data/TripStore.kt:28-31` (`PrefsKeyValue`); `ui/RouteCard.kt:58-69`; `data/KitStore.kt:37-62`; `ui/BatchA.kt:53-72` (weather JSON); `compare/UnlockStore.kt:75-120`; `data/WipeList.kt:9-33` (list of settings files)
- Description: The policy says expenses, documents, passwords, notes, maps, translations and chats are "in an encrypted store". Documents, receipts and the SQLCipher database are encrypted. But saved notes (`filesDir/notes.json`), saved conversations (`conversations.json`), trips, the saved route and the route library (`tm_route`, `tm_routes`: hotel and place coordinates and full route geometry), the emergency kit copy (`tm_ekit`: last position and the medical card lines), companion names (`tm_people`), the cached weather JSON (holds the grid latitude/longitude) and the travel-site login/robot-check cookies (`tm_compare_unlock`) are plain files or plain SharedPreferences under the app's private folder. Android's app sandbox protects them from other apps, and `allowBackup=false` keeps them out of cloud backup, but a rooted phone, a forensic extraction, or an `adb` run on a debuggable build reads them. The cookies are credentials for sessions on those sites.
- How to verify: On an emulator with root, `cat /data/data/com.travelbuddy.app/files/conversations.json` after saving a conversation; list `shared_prefs/`. NOT TESTED here.
- Root cause: Only the DB and documents were put behind the Keystore-wrapped key.
- Fix: Either change the policy and Known limits to say what is and is not encrypted, or move these stores onto the existing `DbKey`/AES-GCM helper used by `DocStore` (a wrapper around `SafeFile.writeTextAtomic` and `PrefsKeyValue` that encrypts values). Priority order: conversations and notes, unlock cookies, route library, emergency kit position.
- Risk: Migration of existing plain files must be one-time and crash-safe; the emergency card copy must stay readable without the app lock (it is shown on the lock screen by design), so keep it plain but say so.

**PRV-010** | Audit 22 | **P2** | CONFIRMED | `data/AppDb.kt:235-259`; `data/WipeList.kt:37`; `security/EraseAll.kt:24-33`; `docs/KNOWN-LIMITS.md` ("downloaded language and map packs (no personal data)")
- Description: Erase all data, and the wrong-PIN erase, remove the database, documents, settings and the app cache, but never call MapLibre `OfflineManager` (delete regions, `clearAmbientCache`) and never delete `filesDir/area_places`. The offline map regions are centred on the active trip's hotel (about 2 km street map, `getready/GetReadyRunner.kt:110-128`), the region name is stored in metadata, the ambient cache (up to 30 MB, `maps/MapOffline.kt:74-82`) holds tiles of every place viewed, and `area_places` holds nearby-place sets by area name. After "erase everything" these still tell a person who unlocks the phone where the traveller stayed and looked. The Known limits claim "no personal data" is not accurate for the bounding boxes and names. The decoy PIN scenario makes this matter more.
- How to verify: Save an area, run Erase all, open Menu > Offline maps (areas still listed). NOT TESTED.
- Fix: In `wipeReal`: list and delete all regions, call `OfflineManager.clearAmbientCache` and `resetDatabase`, delete `area_places`. Keep language packs (no personal data).
- Risk: Re-downloading maps costs data (the point of the erase); calling OfflineManager on a background thread needs `MapLibre.getInstance` first.

**PRV-011** | Audit 22 | **P3** | CONFIRMED | `ui/WayBackUi.kt:97-130`, `logic/WayBack.kt:15` (DEFAULT_KM = 5), `data/PackageStore.kt:50-54`; `ui/Where.kt:48-52`
- Description: With the default of 5 km (on), while the app is on screen and the phone is offline, the "Way back" banner reads last-known location every minute and requests a fresh fix every 8 minutes (`Where.fresh`), compares it with the hotel and shows a banner. Needs location permission already granted for another feature; no extra indicator beyond the system location dot; the manifest and policy only list location use for Take me back, compass, trail and "Go to my area". Nothing leaves the phone. Documented in Known limits ("opens by itself only as a banner while the app is open").
- Fix: Mention it in the permission rationale and policy ("while the app is open and offline, it compares your position with your hotel"), and make the first-run or Get-ready step ask once ("Warn me when I am far from my hotel?") instead of on by default.
- Risk: Fewer users get the safety banner unless they opt in.

**PRV-012** | Audit 22, 23 | **P3** | CONFIRMED (broadcast), tracking effect UNVERIFIED | `logic/GroupNearby.kt:16-19`, `group/NearbySync.kt:66-67`, `logic/GroupLan.kt:9-12`, `group/LanSync.kt:58-72`
- Description: While "Sync nearby" or Wi-Fi sync runs, the phone advertises `<4-byte group tag>|<user id>` (Nearby, over Bluetooth/Wi-Fi) or the same in an mDNS TXT record. The user ID is a stable per-group identifier, so anyone nearby with a scanner who sees it on two days could link the phone. It runs only while the screen is open and for at most 5 minutes (`NearbySync.kt:74`). No name or key is sent.
- Fix: Advertise a random rotating token and send the real ID only inside the encrypted handshake; or document it in Known limits.
- Risk: Handshake change needs both Android and iPhone clients updated together (shared test vectors).

**PRV-013** | Audit 21, 23 | **P3** | UNVERIFIED RISK | `AndroidManifest.xml:16-17` comments; `app/build.gradle.kts:175`
- Description: The manifest and docs say sync "Nothing goes through the internet". Nearby Connections is a Google Play services component; its mediums can include internet-assisted ones and Play services may contact Google. The app code only sets a strategy and mediums are chosen by Play services. Also `play-services-nearby` merges an exported, permission-guarded `WakeUpService` (exposure-notification) that the app does not use.
- How to verify: Capture traffic with Wi-Fi sync in airplane mode plus Wi-Fi only. NOT TESTED.
- Fix: Soften the wording to "your group's data is sent between phones, encrypted, and does not go to our servers", or use only the LAN sync.
- Risk: None.

**PRV-014** | Audit 24 | **P3** | CONFIRMED | `ui/BatchB.kt:101-108`, `ui/Screens.kt:653`, `ui/InsightsScreen.kt:104`, `ui/MyTripsScreens.kt:223`, `ui/ReadyToGoScreen.kt:186`, `ui/TripPlannerScreen.kt:217`, `ui/GroupScreens.kt:416`, `res/xml/file_paths.xml`, `ui/StorageScreen.kt:141`
- Description: Shared PDF, CSV, GPX and vCard files are written to `cacheDir/reports` as plain files and are not deleted after sharing; only the `camera` and `guidecam` folders are deleted on screen close. They stay until the user taps clear in Storage, uses Erase all, or Android trims cache. Expense reports, trip sheets (may hold booking and passport lines) and GPX walks (location trail) are sensitive. The FileProvider is not exported and grants per-share read only (good).
- Fix: Delete the file when the share sheet returns, and sweep `reports/` at app start and when the app locks.
- Risk: Some target apps read the URI after the result; use a short delay or sweep at next start instead of on return.

**PRV-015** | Audit 24 | **P3** | CONFIRMED | `ui/GroupScreens.kt:102-104,149,188-191,362`; `ui/MyTripsScreens.kt:132-138,255-262`; contrast `ui/BatchB.kt:76-95`, `ui/DocumentsScreen.kt:78-90`
- Description: Document numbers and passwords use `ClipboardGuard`/`copySecret` with the sensitive flag and a clear after 30 s (good). The group invitation, which embeds the group's shared key (`logic/GroupLogic.kt:73-74`, field `k`), is copied with a plain clip, never flagged and never cleared. The Group screen reads the clipboard silently when it opens (`GroupScreens.kt:188`; Android 12+ shows its own "pasted" notice) to offer a pasted invitation, and the trip import reads it on Paste tap (user action).
- Fix: Use `ClipboardGuard.copySecret` for the invitation. Keep the auto-read but only after a "Paste invitation" tap.
- Risk: Auto-clear after 30 s could clear a code the friend has not pasted yet; use 2 minutes for invitations.

**PRV-016** | Audit 22, 23 | **P3** | CONFIRMED | `speech/VoskModels.kt:66-90`, `docs/KNOWN-LIMITS.md` first bullet; `speech/WhisperNative.kt:120-130`
- Description: Vosk models are fetched with no checksum (documented), and the Whisper engine download follows redirects (`instanceFollowRedirects = true`) but is SHA-256 checked before it is loaded (good). Privacy-wise the risk is a tampered model (the speech model sees the microphone audio, which stays local). The sherpa AAR in the build is checksum-pinned (`build.gradle.kts:100-108`).
- Fix: Pin SHA-256 for each Vosk model as is done for Whisper.
- Risk: Needs the maintainer to compute and keep hashes up to date.

**PRV-017** | Audit 22 | **P3** | PROPOSED ENHANCEMENT | `data/Entities.kt:320-332`, `logic/Nav.kt:75` (MAX_POINTS 3000), `ui/TakeMeBackScreen.kt:219`, `ui/WayBackUi.kt:168-180`, `track/LiveShareService.kt`
- Description: The trail (breadcrumbs) is kept in the encrypted DB with a count limit (3,000) but no age limit, so it can hold weeks of past walks; there is a "Clear trail" button and Erase all deletes it. It also feeds the encrypted backup and the GPX export. The service class is named `LiveShareService` but nothing is shared live, which could confuse reviewers.
- Fix: Offer "Forget trail older than 7 days" (default on) and rename the class or add a comment in the Play declaration (checklist A10).
- Risk: Retrace for an old walk no longer works after 7 days (acceptable).

### Location (audit 22) explicit verification

- GPS access: `Where.kt:97-130` (`rememberFix`) starts updates only while a screen that needs it is composed and removes them on dispose; SOS, Nearby and travel tools use `stopAfterFix` (one good fix then stop). `track/LiveShareService.kt:44-60,77-92` and `track/GuidanceService.kt` run location updates only as foreground services.
- Explicit initiation: both services are started by a tap (`LiveShareService.start` doc says "Call only from a tap while the app is visible"; same for `GuidanceService.start`); `START_NOT_STICKY` in both, so no restart after kill.
- Visible indicator: both build an ongoing notification with a Stop action (`LiveShareService.kt:136-144`, `GuidanceService.kt:166-173`), the lock-screen version is generic text. Android also shows its own location dot.
- Stop conditions: Keep my trail ends at the chosen time (`LiveShareService.kt:49-51`, `endNow` on the handler; choices in `logic/LiveShare.kt`), on Stop, and when the permission is missing. Guidance ends on arrival, after 10 minutes still, after 3 minutes off the route (`GuidanceService.kt:107-114`), or Stop. Note: `StillWatch` is evaluated every 30 s by `tick`, but its state is updated only when a fix arrives; if GPS stops delivering fixes the "still for ten minutes" test may not fire (UNVERIFIED, NOT TESTED).
- What is stored and where: trail points in the SQLCipher table `crumb` (lat, lon, time), 3,000 max; route and route library in plain SharedPreferences (PRV-009); `tm_ekit` last position only if "remember my position" is on (`ui/EmergencyKitScreen.kt:207,255`); `tm_liveshare` stores the end time only.
- Route fetching: see E2 and PRV-001.
- SOS: no SMS permission. The messages app opens with the text ready and the user presses send (`ui/SosScreen.kt:70-82`, `ui/HomeScreen.kt:621`). Text includes an OpenStreetMap link with 5-decimal position and the user's name if set (`logic/Modes.kt:90-95`). Safety check-in and SOS never send by themselves.
- Widgets: no widget reads location or the database except Next plan (off by default, `widget/NextPlanWidget.kt:25-31`), which shows plan title and time only when switched on. Back, Quick and Currency widgets show no private data (the Currency widget shows the first saved currency pair).
- Not tested: real GPS, battery use, lock-screen text on real phones, Android 14+ foreground-service-type behaviour on devices.

---

## 23. Third-party SDK review (`app/build.gradle.kts`)

| Dependency | Own network calls? | Notes |
|---|---|---|
| `com.google.mlkit:translate` 17.0.3, `language-id` 17.0.6, `text-recognition` 16.0.1 and the four play-services script modules | Yes: model download (user-triggered for translation, automatic for the four OCR modules, PRV-006), telemetry pipeline `datatransport` present (PRV-007) | Translation and OCR run on the phone |
| `com.google.android.gms:play-services-code-scanner` 16.1.0 | Module download via Play services on first use; scanning happens in a Google-provided activity, no camera permission needed by the app | `GmsBarcodeScanningDelegateActivity` not exported |
| `com.google.android.gms:play-services-nearby` 19.3.0 | Play services component; may contact Google (PRV-013). Merges an exported, permission-guarded exposure-notification `WakeUpService` | Not used by the app |
| `kotlinx-coroutines-play-services` | No | Glue |
| `org.maplibre.gl:android-sdk` 11.13.5 | Yes: fetches style, tiles, sprites and glyphs from the style URL (OpenFreeMap); app sets its own OkHttp client and User-Agent (`maps/MapOffline.kt:63-71`). No Mapbox telemetry in the MapLibre build | The ambient cache keeps viewed tiles (PRV-010) |
| `com.squareup.okhttp3:okhttp` 4.12.0 | Only as MapLibre's HTTP client | |
| `com.anthropic:anthropic-java` 3.13.0 | Only when the user chose Claude and sent something | SDK adds its own platform headers (X-Stainless-*, not verified here). `maxRetries(1)` means one automatic repeat of the same prompt |
| `com.alphacephei:vosk-android` 0.3.75 | None (local recognition) | Models downloaded by app code |
| sherpa-onnx 2.0.3 (classes jar plus pinned-checksum native lib fetched on demand) | None | `build.gradle.kts:100-114` checks SHA-256 of the AAR at build time |
| `androidx.work:work-runtime-ktx` 2.9.1 | No (local scheduler); runs the daily rates job (PRV-005) | |
| `androidx.camera:*` 1.3.4, `biometric` 1.1.0, `room` 2.6.1, SQLCipher `net.zetetic:sqlcipher-android` 4.5.6, `zxing core` 3.5.3, `exifinterface`, `profileinstaller`, `jna` | No | Profile installer receiver is exported but permission-guarded (`android.permission.DUMP`) |

No analytics, crash-reporting, advertising or attribution SDK is declared. Crash reports are local only (`diag/CrashLog.kt`): the stack trace is stored in `filesDir/last_crash.txt` with non-structural error messages withheld and API keys redacted, and is shared only by the user. NOT TESTED: whether any transitive library (ML Kit, Play services) sends anything in the background; this needs a network capture with a release build.

---

## 24. Screen and notification privacy

| Item | Status | Evidence |
|---|---|---|
| `FLAG_SECURE` on main window (blocks screenshots and blanks the recent-apps card) | OK in release; deliberately off in debug | `MainActivity.kt:119` |
| `FLAG_SECURE` on the lock-screen emergency card | OK in release | `ui/EmergencyInfoActivity.kt:37` |
| Compose dialogs and the visible unlock WebView | Inherit the window flag (default `SecureFlagPolicy.Inherit`) | `ui/UnlockScreen.kt:84` (default properties); NOT TESTED on a device |
| `RestartActivity` | Translucent, no content, excluded from recents | `AndroidManifest.xml` (RestartActivity) |
| Emergency card visible without unlocking the phone | By design and opt-in: shows only the fields the traveller ticked from a plain copy (`KitStore.card`), never the database. Name, blood group, allergies, medication, insurance and embassy are readable by anyone holding the locked phone while the card is on. Warned on the page ("shown without unlocking the phone") | `EmergencyInfoActivity.kt:41-56`, `docs/KitNotifier.kt:31-37` |
| Notifications | All built through `PrivateNotif`: private channel, private notification, generic public version | `docs/PrivateNotif.kt`; the only direct builders are in that file. Known limit: Android decides what shows on a locked screen on some phones (NOT TESTED) |
| Widgets | Safe by default (see audit 22 section) | `widget/Widgets.kt`, `widget/NextPlanWidget.kt` |
| Shared and exported files | PDF, CSV, GPX, vCard in `cacheDir/reports` through a non-exported FileProvider, kept after sharing | PRV-014 |
| Clipboard | Secrets guarded; group invitation not | PRV-015 |
| Logs | `Log.*` only in compare (source names, status, byte counts, `compare/SiteReader.kt:205`, no URLs with dates) and camera frame counts (`ui/CameraScreen.kt:196,265`); no PIN, key, coordinates or text in logs found | `grep Log\.` |
| Recents on iPhone | No equivalent of FLAG_SECURE or app-switcher blur found | PRV-019 |
| Debug builds | `FLAG_SECURE` is skipped in `BuildConfig.DEBUG` only; no debug switch is reachable in release (`tm_debug` read is guarded by `BuildConfig.DEBUG`, `getready/GetReadyRunner.kt:56`) | |

**PRV-018** | Audit 25 | **P2** | UNVERIFIED RISK (owner and legal decision) | `ios/TravelMate/PrivacyInfo.xcprivacy` (`NSPrivacyCollectedDataTypes` is an empty array); `ios/project.yml:45-50`; `ios/TravelMate/Info.plist`
- Description: (a) The privacy manifest declares no collected data, yet the app sends location to third parties (PRV-001) and optional user content to AI providers; whether Apple treats real-time lookups to public services as "collection" depends on Apple's definition and the owner's answer in App Store Connect. (b) `NSLocationWhenInUseUsageDescription` says position "stays on your phone". (c) `NSPhotoLibraryUsageDescription` says "Nothing is sent anywhere" (true on iPhone today, since there is no AI photo path; Android has one: keep the strings in step if parity is added). (d) The required-reason API list covers UserDefaults CA92.1, SystemBootTime 35F9.1, DiskSpace E174.1; whether file-timestamp APIs are also used was not checked (NOT TESTED; run the Xcode privacy report). (e) No `NSLocationAlwaysUsage`, no background location, no `UIBackgroundModes`: matches "no background tracking"; there is no iOS equivalent of the Android trail service. (f) `NSLocalNetworkUsageDescription` and `NSBonjourServices` match the LAN sync.
- Fix: Change (b) to "Your position is used on the phone and sent, rounded or exact as listed in the privacy policy, to public map, weather and Wikipedia services when you press a button"; decide on declared data types (precise/coarse location, user content to AI) with a lawyer; generate the Xcode privacy report from the archive.
- Risk: A stricter declaration changes the App Store privacy label; no code risk.

**PRV-019** | Audit 24 | **P2** | UNVERIFIED RISK | `ios/TravelMate` (grep for blur, redacted, privacySensitive, scenePhase finds only `PickupCardView.swift:11`)
- Description: Android hides screen content in the recent-apps card and blocks screenshots. No equivalent was found on iPhone: iOS takes a snapshot of the last screen when the app goes to the background, so an open Documents or Money page can show in the app switcher. The documents wallet has Face ID, but the snapshot is taken regardless.
- How to verify: On a Mac or iPhone, open Money or Documents, swipe up to the app switcher. NOT TESTED (no Mac).
- Fix: Cover the root view with a blank or blurred overlay when `scenePhase != .active` (and while locked).
- Risk: Needs a device test of the unlock flow so the overlay is not left on screen.

---

## 25. Permission audit

### Permission by feature matrix (Android)

Declared in `AndroidManifest.xml`; merged release manifest also adds `USE_BIOMETRIC`, `USE_FINGERPRINT`, `WAKE_LOCK` and `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (library-added, normal permissions).

| Permission | Used by | Runtime? | When requested | If denied | Needed? |
|---|---|---|---|---|---|
| `INTERNET` | all network features (E1-E19) | Normal | install | No online features; offline core still works | Yes |
| `ACCESS_NETWORK_STATE` | `Net.online`/`unmetered` checks, Wi-Fi-only downloads | Normal | install | n/a | Yes |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Take me back, Compass, SOS, Nearby, Weather, Maps "my position", Directions, Way back, Keep my trail, Guidance, Emergency kit | Dangerous | On the screen that needs it (`Where.kt:103-129`, `MapScreen.kt:332-338`); both requested together so the user may choose "approximate" | Screens show a denied note and a settings shortcut (`LocationDeniedNote`, `PermHelp.blocked`); services refuse to start (`LiveShareService.kt:52`, `GuidanceService.kt:60`) | Yes. Fine location is needed for walking-accuracy features; coarse alone gives a weaker experience but works. Background location is NOT requested (`grep ACCESS_BACKGROUND` finds nothing): correct |
| `FOREGROUND_SERVICE_LOCATION` | Keep my trail, Directions guidance | Normal | install | n/a | Yes (Play declaration A10) |
| `CAMERA` | Camera translate, Guide photo, QR scan fallbacks, price photo | Dangerous | When the Camera page opens (`CameraScreen.kt:307`, auto-prompt because the page is the camera) | Page says "The camera is off. You can still choose a photo from the gallery." (`CameraScreen.kt:304-306`) | Yes |
| `RECORD_AUDIO` | Talk, Conversation, Speak (dictation) | Dangerous | On tapping a mic button (`TalkHub.kt:155-163`, `TalkPage.kt:191-203`, `ChatPage.kt:180-189`) | Mic note and settings shortcut, `PermHelp.blocked` | Yes |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Conversation mode with permanent notification | Normal | install | n/a | Yes |
| `FOREGROUND_SERVICE_DATA_SYNC` | Price comparison keep-alive, Get-ready downloads (WorkManager) | Normal | install | n/a | Yes |
| `POST_NOTIFICATIONS` | Reminders, check-in, document alerts, emergency card, foreground notices | Dangerous (API 33+) | In context before first reminder (`Checks.kt:44-48`, `PlanScreen.kt:273`, `DocumentsScreen.kt:374`, `TalkHub.kt:178`, `EmergencyKitScreen.kt:145`, `CompareLiveUi.kt:109-120`) | Saves still work, reminders may not show; Reliability page says so (`logic/Modes.kt` `Reliability`) | Yes |
| `RECEIVE_BOOT_COMPLETED` | Re-creates reminders and the daily rates job (`docs/BootReceiver.kt`) | Normal | install | Reminders lost after reboot | Yes |
| `VIBRATE` | Guidance turn buzz, alerts | Normal | install | n/a | Yes |
| `BLUETOOTH` / `BLUETOOTH_ADMIN` (max SDK 31) | Sync nearby on Android 11 and older | Normal | install | n/a | Yes, limited to old Android |
| `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` | Sync nearby (API 31+) | Dangerous (Nearby group) | When Sync nearby is tapped (`GroupScreens.kt:337`, list from `logic/GroupNearby.kt:34-38`) | Screen explains and offers the Wi-Fi sync | Yes. `BLUETOOTH_SCAN` has no `neverForLocation` flag (`AndroidManifest.xml:25`); the Nearby API on API 31+ does not need location, so add the flag if lint allows it (P3, no finding id) |
| `NEARBY_WIFI_DEVICES` (flag `neverForLocation`) | Sync nearby (API 33+) | Dangerous | as above | as above | Yes; flag is correct |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Wi-Fi LAN sync (`group/LanSync.kt:55` multicast lock) and Nearby | Normal | install | n/a | Yes |
| (Android 11 and older) `ACCESS_FINE_LOCATION` for Bluetooth scanning | Sync nearby | Dangerous | as above | as above | Required by the platform, not used to read position (manifest comment) |

Not requested at all, correctly: contacts, SMS, calls, phone state, storage, background location, microphone in the background (conversation uses a visible foreground service), account or advertising ID.

Permissions asked for in the wrong place: none found. The camera permission prompt appears automatically when the Camera page opens (acceptable because the user opened a camera page); no permission is asked at first launch.

Denial handling spot checks: location (`Where.kt:103-129`), camera (`CameraScreen.kt:302-306`), microphone (`TalkHub.kt:155-165`) all handle denial and "don't ask again" through `PermHelp.blocked`. Runtime behaviour on real phones: NOT TESTED.

### iPhone Info.plist and privacy manifest versus Android (accuracy)

| iOS key | Text | Accurate? |
|---|---|---|
| `NSMicrophoneUsageDescription` | "listens only between your two taps in Talk" | Yes. Android Conversation mode keeps the microphone on with a permanent notification; the iOS text should mention it if iOS gets the same mode |
| `NSSpeechRecognitionUsageDescription` | "stays on the phone when the phone can do it" | Honest: Apple may use servers otherwise (same as Android E22) |
| `NSPhotoLibraryUsageDescription` | "Nothing is sent anywhere" | True today on iPhone; false on Android if the Guide photo is chosen (Android uses the system photo picker, no permission) |
| `NSCameraUsageDescription` | "never saved or sent" | True for Camera translate; Android Guide camera photos are saved briefly in cache and sent when the user taps Send |
| `NSLocationWhenInUseUsageDescription` | "... It stays on your phone." | Not accurate (PRV-001, PRV-018) |
| `NSFaceIDUsageDescription` | "Nothing is sent anywhere" | Yes |
| `NSLocalNetworkUsageDescription`, `NSBonjourServices` | LAN sync | Yes |
| `PrivacyInfo.xcprivacy` | tracking false, no tracking domains, no collected data, three required-reason APIs | See PRV-018 |

---

## Policy text versus code, line by line (`docs/PRIVACY-POLICY.md`)

| Policy statement | Verdict |
|---|---|
| "no accounts, no cloud sync, no advertising, no trackers and no analytics" | No such SDK in the build and no developer server. ML Kit telemetry (PRV-007) may be seen as analytics by Google: UNVERIFIED |
| "expenses, documents, passwords, notes, maps, translations and chats stay on your phone, in an encrypted store" | Partly false for notes, conversations, routes and cookies (PRV-009); maps are not encrypted either |
| Exchange rates: "no personal detail" | True; but also fetched daily in the background (PRV-005) |
| "Language packs and map areas: a download request" | Incomplete (PRV-002, E7) |
| "Nearby places, routes, Wikipedia facts, weather: the area or place you asked about" | Understated: exact position (PRV-001) |
| "AI assistant (optional, off until you add your own key): the text you ask, after personal details are removed" | Not true for translations in Auto mode, photos and voice (PRV-008) |
| "Nothing else leaves your phone unless you share or back it up yourself" | Not true: price comparison, ML Kit telemetry/model downloads, speech services, GitHub/Hugging Face/alphacephei downloads, tiles, holidays |
| "Your location is used on the phone only (for maps and Take Me Back) and is not sent to us" | The second half is true; the first half is not (PRV-001) |
| "you can export or delete it in the app" | Erase all exists, but leaves map data (PRV-010) |
| Placeholders `[OWNER NAME]`, `[CONTACT EMAIL]` | Still open (checklist A1) |

## Checks marked NOT TESTED (need a device or network capture)
- Actual outbound traffic of a release build (ML Kit telemetry, Nearby Connections, WebView compare sessions).
- Cookie jar contents after a compare search and after Unlock.
- Lock-screen rendering of notifications on real phones; recents preview on real phones; Compose dialog `FLAG_SECURE` inheritance.
- Guidance `StillWatch` behaviour with GPS lost.
- File contents of `notes.json`, `conversations.json`, `shared_prefs/` on a rooted device.
- iPhone: everything (no Mac): app-switcher snapshot, privacy report, location string display.

## Prioritised fix list
1. Rewrite the policy table and the three location/permission texts from the inventory (PRV-001, PRV-002, PRV-018). Text only, unblocks store submission.
2. Decide the ML Kit telemetry question with a capture on a release build and update policy and Data safety (PRV-007).
3. Make Weather and Compare ask first (PRV-003, PRV-004); tell users about the daily rates job (PRV-005).
4. Fix Erase all to remove map regions, ambient cache and `area_places` (PRV-010).
5. Encrypt or disclose the plain stores (PRV-009); delete shared reports after use (PRV-014); guard the group invitation on the clipboard (PRV-015).
6. iPhone snapshot overlay (PRV-019).
