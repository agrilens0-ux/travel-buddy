# Android and iPhone: same to same

Rule: the two apps must behave the same. The way we keep that true:
1. The rules live in plain logic on both sides (Kotlin and Swift).
2. Android generates golden examples (`docs/ios/*-vectors.json`); the Swift code must reproduce every one on a cloud Mac.
3. For groups it also works the other way: Swift generates `docs/ios/swift-vectors.json`; the Android tests must open and reproduce it.

Status as of 2026-11-28. "Same" means proven by the shared examples. "Screens" means the iPhone screen exists but was only compiled and unit-tested on a simulator, never tapped through or run on a real iPhone.

| Feature | Android | iPhone | Same behaviour proven by |
|---|---|---|---|
| Group: IDs, invitation, encrypted update file, merge, who pays whom | yes | yes + screens | both directions (test-vectors.json and swift-vectors.json) |
| Group: share by file (WhatsApp, AirDrop...) between Android and iPhone | yes | yes | both directions |
| Group: QR scan | yes | yes (compiled only: the simulator has no camera) | |
| Group: Sync nearby (no internet) | yes (Google Nearby) | no | **cannot be the same across platforms**, see below |
| My details, unique ID | yes | yes + screens | tests on each side |
| Personal expenses, split, settle, report, CSV | yes | yes + screens | money-vectors.json |
| Currency conversion and saved rates | yes | yes + screens | money-vectors.json |
| Documents, expiry reminders, trash, encrypted photos | yes | yes + screens | docs-vectors.json |
| Plan, reminders, calendar file | yes | yes + screens | plan-vectors.json |
| SOS numbers, help phrases, check-in, lost-phone list | yes | yes + screens | safety-vectors.json (lost-phone wording is platform specific) |
| Time, world clock, packing, allowance, medical card, trip modes | yes | yes (allowance screen added) | essentials-vectors.json |
| Home dashboard | yes | partly: clocks, next plan, spending, documents, tips, emergency, what works now (only for features that exist on iPhone) | home-vectors.json |
| Take me back (compass to the hotel, retrace steps, walking trail, GPX) | yes | yes + screens | maps-vectors.json |
| Saved places (hotel, airport, safe place) | yes | yes + screens, travel in backups both ways | maps-vectors.json, swift-vectors.json |
| Directions (free OpenStreetMap routing, saved route, turn-by-turn from GPS) | yes | yes + screens (list view, no map drawing yet) | maps-vectors.json |
| Map with saved places, route and trail, and offline map areas (3,000 tiles / 50 MB rules) | yes | yes + screens (compiled only; never shown on a real map) | offline-plan rules tested in Swift; map drawing untested |
| Nearby places (food, clubs, bars, vegetarian marks, details, open now, own stars and notes, Wikipedia summary) | yes | yes + screens (compiled and unit-tested; never run on a real iPhone) | nearby-vectors.json |
| Phrasebook (80 phrases, stars, own phrases, large display) | yes | yes + screens | translate-vectors.json (phrase lists and rules identical) |
| Saved conversation (search ignoring accents, export, keep-for-days) | yes | yes + screens | translate-vectors.json |
| Notes (save summary or camera text, search, share, delete), Speak and Talk each with their own conversation and "End conversation" with summary (plain, or optional AI), past conversations, notes in backups both ways | yes | yes + screens (compiled only; Speak is push to talk on iPhone) | convsummary-vectors.json (summary texts, note rules, list rules identical) |
| Translate text and camera text | yes (Google offline translator, ~59 languages) | yes + screens (Apple translator, iOS 18+, 19 languages; compiled only) | **cannot be identical**, see below |
| Talk: push to talk, speak the translation | yes (Vosk offline speech) | yes + screens (Apple speech; compiled only) | **cannot be identical** |
| Talk: continuous listening | yes | no | **iPhone limit** |
| AI: ask the guide, what might they mean, plan my day (your own key; privacy preview; economy mode; monthly limit; saved answers) | yes | yes + screens (tested with a fake internet, never with a real key) | ai-vectors.json (scrubber, prompts, plan reader, prices, reply reading identical) |
| Backup and restore (same encrypted file both ways) | yes | yes + screens | security-vectors.json and swift-vectors.json (Android's own reader opens the iPhone backup) |
| PIN lock, duress PIN with empty decoy, erase after wrong PINs | yes | yes + screens | security-vectors.json (PIN hashes identical both ways) |
| Erase all data button (Menu > Backup and security: red button, dialog, type ERASE, Make a backup first; removes PINs; restarts at the welcome page; absent in the decoy) | yes (process restart) | yes + screens (no restart possible: in-memory state is dropped and the welcome page shows) | EraseAllTest / EraseAllTests (same word rule, same decoy rule); identifiers erase-all-button, erase-all-confirm-field; WipeCoverage tests on both; the iPhone screens are **UNVERIFIED on a device** |
| Fingerprint/face unlock | check Android | no | |
| Widgets | yes | no | |

## Differences that the platforms force (will not be identical)
- **Sync nearby between an Android phone and an iPhone is not possible with Google Nearby or Apple Multipeer.** Android-to-Android and iPhone-to-iPhone can be done; across platforms we can only share the update file (works today) or later build our own same-Wi-Fi sync on both sides.
- The lost-phone wording names Find My Device on Android and Find My on iPhone.
- Continuous background listening (Talk) is restricted on iPhone; it will work while the app is open.
- iPhone "time-sensitive" notifications need a signed app (Apple Developer account).
- Reminders: Android uses WorkManager, iPhone uses system-scheduled notifications (at most 64 waiting; the app keeps the nearest 60).

## What is not verified anywhere
Real iPhone behaviour (no Apple account, no device): notifications, Keychain, photo picker, location, SMS, share sheet, file import.

## Map provider rules that differ on iPhone
Android limits offline downloads to 4 parallel requests and sends its own name in the User-Agent (the free map provider asks for both). The iPhone map library does not expose either setting, so the iPhone app follows the other rules (user-started, under 3,000 tiles and 50 MB) but not these two. Before publishing the iPhone app, check the provider's terms again.

## Translation differences the platforms force
- Android translates offline with Google's translator (about 59 languages) and listens with Vosk speech models. iPhone uses Apple's translator (iOS 18 or later, 19 languages at the moment) and Apple's speech recognition. The same sentence can read differently, and some languages (for example Bengali, Tamil, Telugu, Marathi, Gujarati, Urdu, Malay, Czech, Swedish) are available on Android but not on iPhone yet.
- Continuous listening (the phone translating a conversation hands-free) is not available on iPhone because iOS limits microphone use in the background; it is push to talk there.
- Language names, the phrase lists, phrase rules, the listening filter and the saved conversation are identical, because they are shared logic.

## AI differences
- Claude on Android goes through Anthropic's official library, which also sets the thinking effort and a server-side "fallback" option. On iPhone Claude is called directly with the plain request, without those two extras. Answers can differ slightly; the privacy preview, limits, saved answers and cost counting are the same.
- Keys live in the Android Keystore on Android and in the iPhone Keychain on iPhone, and are never put in a backup on either.

## Settle-up wording (iPhone team, please match)
Android no longer says 'the fewest payments' because the greedy algorithm is not proven minimal. Use the sentences in app/src/main/java/com/travelmate/app/logic/SettleText.kt: 'A short list of payments that settles everything.', the group sentence, and the message suffix '(a short list of payments)'. Also new on Android: lock-screen notifications hide details (title 'Travel Buddy' plus 'A reminder' / 'A document alert'), and a PIN delay after 5 wrong tries (see docs/KNOWN-LIMITS.md).


## Money, Home and Menu differences the platforms force (iPhone)
- Receipt and price reading uses Apple's Vision text recogniser on a picture from the camera or the photo picker (Android uses ML Kit). Results can differ slightly. There is no live camera preview that reads continuously; the person takes one picture. Receipt photos are kept in the app's private folder (excluded from backups and from Photos), deleted with the expense and by Erase all data, never in the backup file, never kept in the decoy.
- "Speak it" (voice add of an expense) and "Also send to a group" in the add form are not on iPhone yet.
- Wi-Fi only (`tm_offline.wifi_only`, default on) is checked with NWPathMonitor (a connection that is expensive or in Low Data Mode counts as not Wi-Fi). It guards the iPhone downloads that exist: offline map areas and Nearby place lists. Language models are downloaded by iOS itself (Apple Translation), so the app cannot size, delete or hold them back; the Offline Center says so and links to iOS Settings. Offline speech models and Whisper (clearer listening) do not exist on iPhone.
- Home "Today" uses the Plan items in time order (no repeat expansion or finished state yet), and the My trip hero reads the active trip through `ActiveTripBridge` (filled by the Trip area). Until a source is plugged in, Home shows "NO TRIP YET".
- Language pack chip on Home only opens the Languages page (iOS does not tell the app which languages are downloaded).
- Help texts are the Android `assets/help` files, shown from the app bundle. Report a problem has no saved crash report on iPhone (iOS does not hand the app a stop reason); the note holds version, build, model, iOS version and storage sizes only.
## Explore differences the platforms force (iPhone, branch ios/parity-explore)
- **Maps search by voice**: the Android search box has a microphone (phone speech dialog). The iPhone search box is typing only.
- **Follow me with voice**: Android can follow your live position with spoken steps, off-route and battery guards. The iPhone Maps page shows the route, the first step and all steps, and "Open in Apple Maps" for turn-by-turn. In-app following with voice is not built on iPhone.
- **Allow mobile data for downloads**: Android has a switch. iOS decides this itself for the map library, so the iPhone page only says so.
- **"From other countries" cleanup card** in Saved Maps is Android-only for now.
- **Directions from a Nearby row** open Apple Maps (walking), not the in-app route preview.
- **Map tools**: Google Maps opens through its web link, Organic Maps through its om:// link (the page says so when it is not installed), and Apple Maps replaces "any maps app".
- **Camera guide** (Guide > Ask AI) does not exist on iPhone. Camera translation is under Translate > Camera.
- **Photos in Places**: the iPhone keeps the JPEG photos of Places (Android ships WebP copies of the same pictures).
## Trip area differences the platforms force
- The trip model, storage keys (`tm_trips`, `tm_plan`, `tm_tready`), JSON, exports (text, PDF, .ics, trip file) and the 16 Ready-to-go checks are the same shared logic as Android, so a backup restores on either phone.
- Ready to go: on iPhone speech uses the phone's own service, so "Offline speech" is always "not needed"; an offline map counts when any finished area is saved (the iPhone map library does not say which country an area is in); the language pack check uses Apple's translator (iOS 18 or later).
- My plan: linked files are not offered (an iPhone file link stops working after a restart); linked Documents are. Reminders are local notifications (the soonest 60, iPhone allows 64). The country-zone menu for trips whose country has several zones is not on iPhone yet: the trip's own time zone, else the phone's.
- Documents wallet: Face ID, Touch ID or the phone passcode (LocalAuthentication). A phone with no passcode cannot authenticate, so the lock does nothing there, the same rule as Android.
- Pickup name card: the second-language lines are typed by the traveller (Apple's translator only runs inside its own sheet, so it cannot fill them in), and the card turns with the phone (no forced portrait or landscape). The logo comes from the photo library, shrunk to 512 px and kept in the app's private folder.
- Take me back to my hotel: the hotel card is the same; the offline translator button for the local-language address is not offered on iPhone (typed or imported only). The offline TURN-BY-TURN line says honestly that the app has no turn-by-turn.
## Translate pages (Speak, Talk, Chat, Camera) on iPhone
- No Whisper "clearer listening" on iPhone. The HQ microphone opens a sheet that says so, with the Listening quality (Auto / Online / Offline) and Translation quality (Offline / Better / Auto) controls, which do exist. Listening engines on iPhone: Apple online recognition (shown "Online (Apple)"), Apple on-device recognition, and optional Gemini audio listening with the user's own Gemini key (one-time notice). Auto Detect Language works only with Gemini listening (Apple's recogniser must be told the language); the page says so.
- Listening is one phrase per tap (tap, speak, tap again) on Speak, Talk and Chat. Android listens continuously.
- Translation is Apple's on-device translator (iOS 18 and later, a fixed list of 19 languages, each downloaded by iOS the first time). Android's offline packs cover about 59 languages. "Better" translation (the user's AI key, with up to 4 earlier lines as context, 8 s timeout then the phone's translator) is the same as Android; translated text is kept in memory only.
- Live camera translation uses Apple's text reader (Vision) and Apple's on-device translator only; live frames are never sent to an AI. Photos (capture, gallery) may use the AI key when Better or Auto is on. Vision reads fewer scripts than ML Kit; Devanagari and some others may not be read on every iOS version (not verified). The overlay is per recognised line, not per paragraph block.
- "Open in Google Translate" opens the web page (there is no Google Translate app link). Android's language-pack download screens do not exist; iOS asks for a download itself.

## Privacy hardening on iPhone (matches Android)
- Lock-screen notifications: every local notification (Plan and task reminders, document alerts, check-in) is built by one helper (`LocalNotify`). The title is "Travel Buddy" and the body is generic ("A reminder", "A document alert", "A safety check-in", "A backup reminder"), also set as the hidden-previews placeholder of each category. The real text is kept in `userInfo` only. iOS cannot show the full text once unlocked for a local notification, so unlike Android the details are only inside the app. The backup reminder text exists, but the iPhone app has no backup nudger yet.
- PIN wait after wrong tries: 5 wrong tries in a row, then 30 s, 1, 5, 15 and 30 min (cap), kept across restarts and shown on the lock screen (`PinDelay`, same tests as Android PinDelayTest). A wait never counts as a wrong try; the erase-after-N-tries counter works as before.
- Erase all data: Core `WipeList` lists every settings key, Keychain service and folder; `WipeCoverageTests` fails when the app starts using a new key that is neither erased nor on the keep list. Kept on purpose: the PIN and its guard counters, the AI-free Translate choices, the welcome flag and the decoy folder. Offline map areas downloaded by MapLibre are not part of the app folder and are not erased (the same as Android's kept map data).
- Offline map size estimate: 3 MB plus 200 KB per tile, never above 50 MB, as on Android.

## Flights and hotels on iPhone (branch ios/compare)
Same to same with the Android "Flights and hotels" page: the form (airports and cities from the shared `assets/compare` files, prefill from the active trip, a flight in Plan, a Place or the Trip planner), the folded "Open websites yourself" links (same link builders and site list), the automatic live price reading, and the one-time Unlock. The shared logic lives in `TravelMateCore/Compare/` and is proven by the same fixtures as Android: the real page texts in `app/src/test/resources/compare/pages` (read in place by the Swift tests, not copied) must give the same rows, counts and values as the Android tests (`CompareRealPagesTests`, `CompareLinksTests`, `CompareLiveRulesTests`), and the COMPARE reference fixtures `parsers.json` (10 apply) and `merge.json` (7) run on both sides.

| Part | Android | iPhone | Proven by |
|---|---|---|---|
| Form, pickers, prefill, links page, recent searches | yes | yes + screen | link, search and prefill tests on both sides (same expectations) |
| Parsers (Google Flights, Skiplagged, Booking.com Flights, HappyFares, Trip.com, Cleartrip, eDreams, Kayak, Momondo; OYO, FabHotels, Treebo, Booking.com, Airbnb, Google Hotels), guards, merge, sort and filters | yes | yes | real page text and shared fixtures, same counts and values |
| Politeness (3 requests per site per hour, 30 minutes after a block, no retry, 1.5 s between starts), consent, Wi-Fi only default, source switches, 30 minute memory | yes | yes | rules tests on both sides |
| Hidden reader (a web view per site, desktop page, images/fonts/media blocked, text read every 500 ms, scroll and "load more") | Android WebView | WKWebView | **UNVERIFIED on iPhone**: compiled in CI, never run against a live site (no simulator access, no device) |
| One-time Unlock (visible browser, that site's own cookies only, Forget unlock, erased by Erase all, never in decoy) | yes | yes | store rules tested (own domains only, a foreign or look-alike domain is never kept or given back); the visible browser and its cookie capture are **UNVERIFIED on iPhone** |
| Search survives tab changes | yes | yes | the manager is an app-wide singleton; not exercised on a device |
| Chip "Comparing prices, 3 of 5" on Home and Trip | yes | yes | not exercised on a device |

Differences the platforms force:
- **Background**: Android keeps a foreground service ("Comparing prices") running, so a search finishes with the screen off. iOS suspends the app and its web views shortly after the person leaves. The iPhone search runs while the app is in front; when the app goes to the background it asks iOS for a short grace (`beginBackgroundTask`, about 30 seconds, decided by iOS) so a running site can finish, then iOS pauses everything. When the person comes back the search carries on; a site that ran out of its time says "took longer than the time limit". It is best effort and the page says so.
- **Done note**: "Prices are ready" (generic, no route or price) only when the app is not in front and the person switched "Tell me when a search is done" on; iOS asks for notification permission at that moment.
- **Engines**: Android reads with Chrome's WebView and a Chrome user agent; iPhone reads with WebKit and a Safari (Mac) user agent, because that is what the engine really is. Page text of the same site can differ between engines, so a parser that works on Android may need its own fixture for WebKit once someone can read live pages on an iPhone.
- **Private reading**: a non-persistent WebKit data store per read (nothing kept, nothing shared between sites). Only an unlocked site gets its own kept cookies back.
- Downloaded megabytes are not measured on iPhone (iOS gives an app no traffic counter), so the "MB used" figure of a search is not shown.
- Not in the iPhone backup: the recent searches of this page (Android keeps them in the backup file). Consent and unlocks are never in a backup on either side.
- Not in the iPhone screen tour yet (the tour file is being fixed on another branch).

## Android online QA fixes (2026-12-03), for iPhone to copy

| Change on Android | What iPhone should do |
|---|---|
| Maps search box says "Search saved places" and, when nothing matches, "No saved place has that name. To find new places, open the Nearby tab or Places above." (it used to promise hotels and airports and say "not built in yet") | Same words |
| My location asks the phone for a fresh position (up to 20 s) when none is remembered, with "Finding your position..." | Request one fix instead of failing |
| Expense auto-category now knows ramen, sushi, udon, burger, pasta, curry, kebab, taco, dumpling, bread, dessert, ice cream, wine, cocktail, juice, izakaya, supper (Food) and cab, tram, shinkansen, ride (Transport) | Add the same words to the shared keyword list |
| Reminder text: "Starts at 4:15 AM Tokyo time (in 14 min)" (no double brackets) | Same text |
| Flight airport list adds NRT, NGO, OKA, ORY, EWR (`assets/compare/airports.json`) | Add the same rows to the iPhone copy |
| Back button description is "Back" (not "Back to Back") | Same |

## Get ready, Way back, Free up storage (Android branch android/getready), for iPhone to copy

Pure rules to port (Android: `logic/GetReady.kt`, `logic/WayBack.kt`, `logic/FreeUp.kt`, tests in `GetReadyWayBackFreeUpTest.kt`). Wording, numbers and the order of rules must match.

| Feature | What iPhone needs |
|---|---|
| **Get ready for this trip** (Trip tab card, Home card while the active trip is not ready, Offline Center button) | One button. Downloads for the ACTIVE trip: the trip country's language packs, a street-detail map (about 2 km) around the hotel, a wide coarse map (40 km, or the Way back distance + 10 km, never less than 40) around the hotel, the airport map when it is more than 4 km from the hotel. Optional speech packs only when the person ticks them. Honest total size before ("About N MB in total (3 map downloads...)"), Wi-Fi only switch (same switch as the Offline Center), one overall progress bar with a row per item (check / ... / cross with the reason), real bytes for maps, "downloading, pack N of M" for language packs when the OS gives no bytes, Cancel (keeps what was saved, the next press continues), Try again, finish note "Ready for your trip" (generic on the lock screen: "Downloads finished"). Each map download stays within 3,000 tiles and 50 MB. Not saved: the world overview (zoom 0-5 measured over 50 MB). Sizes: language pack 45 MB (measured 43.6 MB for Vietnamese), map sizes from `MapMath` (calibrated, see docs/OFFLINE-MAPS.md). |
| **Way back** (page opened by the banner, the Trip tab button "Way back on the map") | Offline map is the main view, fitted to show the GPS dot and the hotel pin, dashed line me-hotel, blue trail of where you came from, distance and bearing arrow on top, one honest line about map coverage, "Go to hotel on the map" when the position is outside the saved maps, one Done button. GPS only while the page is open, every 5 s, stops when within 300 m of the hotel. Plain dark drawing (dots, line, trail) when no map can be drawn at all. No road routing, no time estimate, no turn-by-turn. |
| **Way back banner** | Shown on every screen only when OFFLINE, a hotel with a position is saved, and the last known position is further than the chosen distance (position error added to the distance, position older than 30 min ignored). One free look at the last known position a minute, one fresh fix at most every 8 minutes, only while the app is open and offline. "Later" = quiet for 1 hour. Words: "You are 30 km from your hotel. Open the way back". Setting (All settings > Way back): Off / 2 / 5 / 10 / 30 km, default 5, in the backup (`tm_wayback`). No background notification on Android either (it would need always-on location). |
| **Free up storage** | One calm Home card "Welcome home. Free up N MB" with "Delete the Vietnam package (language packs, offline maps, route data)?", the list with sizes, one Delete (after a confirm) and one Later (quiet for 7 days). Same action in the Offline Center ("Delete the packages of past trips"). One generic notification per trip ("A storage suggestion") from the existing daily job. Rules in `FreeUp`: only what Get ready itself downloaded; nothing used by another active or upcoming trip (same-country language, shared map, a map that covers its hotel); never the home language, English, the home country's languages or maps, the world overview; never the trip, notes, expenses, documents, plan or places. Record of what each trip's Get ready downloaded: file `tm_packages` (not in the backup, erased by Erase all data), per-trip "Later" memory `tm_freeup`. |
| Not verified on iPhone | everything above; offline map tiles on iPhone need the iPhone map engine's own offline-region API. |

## Emergency kit (Android, branch android/emergency-kit), for iPhone to copy

One page, Menu > Safety and backup > Emergency kit (also a button on the SOS page), four big buttons. Pure rules: `logic/EmergencyKit.kt`; tests `EmergencyKitTest`. Facts: `docs/factcheck/emergency.md`.

| Part | iPhone needs |
|---|---|
| My emergency card (off by default) | A lock-screen way in without the app PIN. Android: a quiet notification "Tap for emergency information" opens an activity shown over the lock screen with ONLY the ticked fields (copy in its own settings file, never the database). iOS cannot show app text on a locked screen the same way: use the in-app page plus a pointer to Apple's Medical ID, and say honestly what it cannot do. Same field list and defaults (name, blood group, allergies, medicines, contacts on; conditions, language, hotel off), same privacy explanation, same generic text. Switching off removes the copy. |
| Send my location | Open the Messages composer with the body prefilled (user presses send) and a share sheet fallback. Same text (`EmergencyKit.locationMessage`: Google Maps link, 5-decimal coordinates, time, "last known place ... N h ago", hotel). Optional "Remember my last position" switch (off by default, ONE fix, only while location is open, erased when switched off). |
| Say it in local language | Same 8 phrases, "I am allergic to ..." from the medical card, "Please call this number" with the first contact's number, full-screen big text, Speak, "Turn around" (text rotated 180 degrees). Translated by the downloaded pack; English shown until a pack exists. |
| If something is lost | Same 7 situations and steps (copy the strings from `EmergencyKit.steps`), country numbers, embassy block from the same table (`IndiaMissions.all`, each entry with its source URL), "My saved details" with numbers only on tap. |
| Ready to go | New check `safety.kit` "Emergency kit set up" = medical card + a contact + insurance (saved doc or ticked). Safety group has 5 checks, 17 in all. |
| Erase all data | `tm_ekit` (card copy, language, last position) is in `WipeList.prefs`; the notification is cancelled. Never in a backup. |
| Decoy | Decoy mode gets an empty in-memory kit store: no card, no position, no notification. |

## Android simplification pass (branch `android/simplify`, 2026-12): what the iPhone must copy

The iPhone was not edited. Each item names the Android file and the Swift place that must change.

1. **Home: 5 default cards, the rest under "More on Home".** `HomeCards.Card` has a new `defaultHidden` flag (Next up, Money today, Offline readiness, Near me, Trip style, This month, Tips and battery saver). Visible by default: Trip, Do it now, Today, Ready to go, Safety. Rules (`HomeCards.decode/visible/more`): with no saved text the `defaultHidden` cards are hidden and listed by `more()`; with any saved text nothing changes (a card the text does not mention is shown, as before). Home draws a "More on Home" button after the cards that expands the `more()` cards; "Edit home" can switch any card back on. Swift: `HomeCards.swift`, `HomeView.swift`.
2. **Shortcuts.** New catalogue keys: `compare` (Trip/Compare, "Flights and hotels"), `weather` (Trip/Ready, "Weather"), `trips` ("My trips"), `newtrip` ("Start a trip", opens the Trips page with the start form), `languages` (More/Languages), `backup` (More/Safety, "Backup"), `expenses` ("Expenses and report", Money/Expenses). `docs` already existed. New `enum TripPhase { BEFORE, ON, AFTER }` with `TripPhase.of(trip, today)` (no trip, no dates, or start more than 1 day away = BEFORE; day before start to last day = ON; later = AFTER) and `Shortcuts.defaults(mode, phase, hasPlan)`, at most 8 tiles:
   - BEFORE: newtrip, ready, compare, docs, maps, languages, packing, currency
   - ON (Holiday, Solo, Family): speak, camera, back, taxi, expense, currency, food, plan (maps when there is no plan). Business: speak, camera, back, taxi, expense, currency, docs, meetings. Senior: its own set `defaults(mode)`.
   - AFTER: expenses, group, docs, trips, notes, backup, newtrip, compare
   - Mode-only `defaults(mode)` now has camera in every set and docs in Holiday, Solo, Family (Senior lost "ask" for camera).
   - `Shortcuts.current/shown` take the phase; saved tile text still wins. Swift: `Shortcuts.swift`, `HomeView.swift`, the shortcut icon mapping.
3. **Wording** (Android strings changed; Swift strings that must change):
   - `HomeView.swift` "Around you now" -> "Near me"; `HomeCards.swift` titles "Around you now" -> "Near me", "Kind of trip" -> "Trip style"
   - `TripFormView.swift` Picker "Kind of trip" -> "Trip style"
   - `ConversationViews.swift` "(Other Person)" -> "(Them)", "Two-Way Conversation" -> "Talk to someone", and the "SOS translation" chip -> "Emergency phrases", "Tell them I use a translator" -> "Say I am using a translator" (look in `ConversationViews.swift` and `TranslateChatView.swift`)
   - Take me back "Breadcrumb trail" -> "Steps I walked" (Android `TakeMeBackScreen.kt`; find the same card title in the Swift Take me back view)
   - Expense "heading" -> "folder" in visible text: "Which heading?" -> "Which folder?", "New heading, e.g. Group: Goa trip" -> "New folder, e.g. Group: Goa trip", "Add heading" -> "Add folder", "By heading" -> "By folder", "All headings" -> "All folders", "this heading" -> "this folder", "Rename/Delete this heading" -> "... this folder", "built-in heading" -> "built-in folder" (`ExpensesView.swift`, `InsightsView.swift`, `MoneyOverviewCard.swift`, `PeopleBridge.swift`, trip pages). Code names, the stored key "All headings" for the decoy budget, and the CSV column header `heading` are unchanged on purpose (saved data and file format).
   - **Golden vector regenerated:** `docs/ios/ledgers-vectors.json`: the report summary line is now `Folder: <name>` and `Folder: All folders` (was `Heading: ...` and `All headings`). Swift `Money.swift` line 265 must build `"Folder: \(r.ledger ?? "All folders")"`, and `LedgersAndPairsTests.swift` line 62 must expect `Folder: goa TRIP`.
4. **Compare tab.** The live-price card is not drawn unless the live engine is attached (Android: `CompareLiveSlot.content != null`); the disabled "Compare prices here / being tested" button is gone. Header subtitle -> "Open travel sites with your trip filled in"; ready hint -> "Ready. Tap Open websites yourself to see prices."; footer hint -> "Some sites open on their home page. Type your trip there." Swift: `CompareView.swift` lines 31, 137, 227 (and hide the card in `CompareLiveViews.swift` when no engine is attached).
5. **Weather.** A "Weather" tile in the Trip page grid and a `weather` shortcut both open the existing "Ready to go?" page, where the Weather card sits. No new screen.
6. **One location fix for SOS and Nearby.** `rememberFix(active, intervalMs, stopAfterFix)`: with `stopAfterFix` the listeners are removed after the first reading with accuracy 150 m or better (`FixPolicy.settled`); a vague reading keeps listening. SOS and Nearby use it. On iPhone use one `requestLocation()` (or stop updates after the first fix of 150 m or better) for the SOS and Nearby screens.

## iPhone catch-up (branch `ios/catchup`, 2026-12-07): what is ported and what is UNVERIFIED

Pure rules and their tests run on the macOS runner ("iOS core tests"). Everything that draws on an iPhone was only compiled by CI, never run: **all iPhone UI below is UNVERIFIED**.

| Area | Ported | iPhone difference / not ported |
|---|---|---|
| Wording, Folder summary line | Money.swift `Folder: ...`, renames (Near me, Trip style, Talk to someone, Them, Emergency phrases, Steps I walked, folder in Money pages). Golden vector test green. | "Tell them I use a translator" chip does not exist on iPhone. |
| Simplify | 5 default Home cards + "More on Home", new shortcut catalogue, `TripPhase`, `Shortcuts.defaults(mode, phase)` (8 tiles), Weather tile, "Start a trip" shortcut opens the form, one location fix for Nearby (`FixPolicy`, 150 m); SOS already used one `requestLocation()`. Tests in SimplifyTests. | Compare tab: the iPhone live-price engine is real, so no "being tested" card existed to hide; subtitle and footer reworded, ready hint says "Prices appear below, or tap Open websites yourself." |
| Get ready | Core `GetReady` + tests (same numbers, map estimate now 450 KB per tile like Android). Screen: Trip tab card, Offline Center card. Maps use MapLibre offline packs with real bytes. | Languages go through Apple's translator in its own system window: no progress, no deletion by the app. Only languages Apple has are offered. Nothing runs in the background: the screen must stay open, leaving cancels, pressing again resumes. No speech packs (Apple speech). |
| Way back | Core `WayBack` + tests, setting Off/2/5/10/30 km default 5 (All settings, in backup as `tm_wayback`), map-first page, banner on every screen, "Later" 1 hour, plain drawing when no map can be drawn. | Position = last known fix plus at most one fresh fix every 8 min, only while the app is open and offline. Line to hotel is solid, not dashed. No background alert. |
| Free up storage | Core `FreeUp` + `TripPackage` + tests, Home card, Offline Center list, `tm_packages`, `tm_freeup` (in real folder, erased with it). | Only map areas can be deleted (iOS keeps translation languages). "Back home" uses end date or archive only (no mobile-network country). No notification (no daily job on iOS). |
| Emergency kit | Core `EmergencyKit`, `KitStore`, `IndiaMissions` (48 entries, same table) + tests; Menu > Safety and backup > Emergency kit and a link on the SOS page; four big buttons; Messages composer with share-sheet fallback; `safety.kit` Ready check (17 checks, Safety group 5); `tm_ekit` in the real folder (erased on Erase all, never in a backup); decoy gets an in-memory store. | iOS cannot show app text on the lock screen: the card is an in-app page and the page points to Apple's Medical ID. "Remember my last position" saves one fix only when Send my location is used. One trusted contact (the check-in contact). |

## Translate tab pass (Android branch `android/tab-translate`, 2026-12-08): copy this on iPhone

Details and screenshots: `docs/tabs/TRANSLATE.md`. iOS files were NOT touched.

1. **Language picker** (Speak, Talk, Chat, Emergency phrases): tapping a language opens a list with a search box, the last 4 languages you used first ("Recent"), then English, then the packs already on the phone, then the rest by name; every row says "Works offline" or "Needs download". Under the pair, one line: "Works offline" or "Needs download: Hindi". Rule is pure (`LangPick` in `logic/TranslateTab.kt`: `order`, `rememberUse`, `encode`/`decode`, max 4 recent, stored in `tm_pairs` key `recent`). Test: `TranslateTabTest`.
2. **Chat Send with a missing pack** is no longer a silent dead button: it stays enabled and says "Download Hindi first (tap Download), then send again. After that it works with no internet." (`ChatRules.needPackMessage`). Quick-phrase chips do the same.
3. **Phrasebook** opens on the first ready-made group (Basics) when nothing is saved; the Saved tab opens first only when a phrase is saved (`PhrasebookStart.category`).
4. **"Open in Google Translate"** is not drawn while the phone is offline (it opens a web page).
5. **Language pack download** shows "Downloading Japanese 40%… tap to cancel" (percent from `PackProgress.percent`, about 30 MB when the phone gives no total; never shows 100 before done; "Waiting for internet… tap to cancel" when offline).
6. **Speak and Talk**: the "Download <language>" button is the first thing on the page when a pack is missing (it was under the fold). Talk: "Start Conversation" moved up, directly under the two mics. Speak: new round button "Big" (full-screen text, 28 sp) after Share. Chat: a full-screen button on the gold (translation) bubble, 40 sp.
7. **Plain listening words** (Swift strings that must change):
   - `ListenChoice.name` VOSK: "Offline model" -> "On this phone, works offline"; WHISPER: "Offline model (clearer listening)" -> "On this phone, clearer listening". The "Understanding English: ..." line follows. Swift `ListenChoice.swift` `iphoneName`/`name` and the Android tests `ListenChoiceTest`, `TalkLogicTest` changed. If the shared vectors in `docs/ios` contain these two names, regenerate them (none found in the JSON files).
   - Listening block title "Listening quality" -> "Listening"; buttons "Auto / Online / Offline" -> "Automatic / Online / On this phone"; "Online engine" -> "Online listening by"; hints `modeHelp` reworded ("Automatic uses...", "On this phone never uses the internet...").
   - Translation block "Translation quality" -> "Translation"; "Offline / Better / Auto" -> "On this phone / Better (AI) / Automatic".
   - Whisper card title "Clearer listening (high accuracy, Whisper)" -> "Clearer listening (on this phone)"; Speak link "Choose Gemini or Whisper listening" -> "Choose clearer listening".
   - Chat: the mic button "Speak" -> "Voice" (it fills the message box; the tab "Speak" is the hands-free page); menu items "Auto/Online/Offline" -> "Listening: Automatic / Online / On this phone".
8. **Speed (no visible change)**: the live microphone level is read only inside the orb (Chat dictation, Talk mics), so the whole page no longer redraws many times a second while listening; Chat quick-phrase chips are read once, not on every redraw.
9. **Language packs page**: a first card "Needed for Speak, Talk and Chat" lists the languages the three saved pairs need (defaults English to Hindi count when never changed) that are not downloaded, so "Download Hindi" on those pages lands on a page that offers Hindi. Rule `LangPick.neededCodes` (tested). Phrasebook empty-state button now reads "Download a language".
10. **Chat history "Clear all"** asks first: "Clear all history?" ("Delete everything" / "Keep it").
11. **Connectivity (Android only, FYI)**: the online watcher treats "default network lost" as offline without asking `activeNetwork` (it could still name the lost network). iPhone's `NWPathMonitor` does not have this problem.
12. Chat: the Voice (dictate) button is wider so its label fits at large text sizes; the full-screen button sits beside the time line of the translation bubble.

## Explore tab pass (Android branch `android/tab-explore`, 2026-12-08): copy this on iPhone

Details and screenshots: `docs/tabs/EXPLORE.md`. iOS files were NOT touched.

1. **Nearby quick buttons**: six big buttons first (Food, Pharmacy, ATM, Hospital, Toilet, Taxi); the other tiles open under "More places: hotels, sights, veg food, bars...". New keys: `TOILET` (extra kind, Overpass `[amenity=toilets]`, cap 100, label "Toilets", tile "Toilet", fallback name "Public toilet", description "public toilet", classify `amenity=toilets`) and `TAXI` (view of TRANSPORT places with kind `taxi`, tile "Taxi"). `docs/ios/nearby-vectors.json` was regenerated (tiles, moreLabels, caps): the Swift test must reproduce it.
2. **Maps start view** (`OfflineCoverage.startView`): hotel (zoom 12), else last known position (12), else centre of the first complete saved area (11), else world view. A map left earlier reopens where it was.
3. **Offline Map panel**: "Save area around <hotel>" is the first (gold) button, hint "One tap, about 4 km wide. Or choose another area below."
4. **Confirmations**: deleting a saved map area ("Delete this map?" with size) and a saved Planner plan ("Delete this plan?"); buttons "Delete it" / "Keep it".
5. **Back from Flights and hotels** opened from a Place or the Planner returns to that Place or the Planner (stay on the Explore tab), not to the Trip tab.
6. **Places**: with an active trip, places of the trip's country are listed first (only when nothing is typed or filtered; `Destinations.countryFirst`, order kept). The duplicate "+ Add to my trip planner" button was removed (same action as the gold button).
7. **Offline / online lines**: Places "Works offline. Photos and text are on your phone."; Guide "Works offline. Already on your phone." (Country guide) / "Needs internet and your own AI key." (Ask AI; "Needs internet. You are offline now." when offline); Planner "Works offline. The AI plan note is the only part that needs internet."
8. **Nearby place sheet offline**: "See reviews on Google Maps", "Read the Wikipedia summary", "Public transport there" are disabled and end with "(needs internet)".
9. **Nearby empty state**: online "Tap "Update places" above. The list is then saved on your phone and works with no internet."; offline "Connect to the internet, then tap "Update places". The list is then saved and works offline."

## Proposals round 1 (Android branch `android/proposals-1`, 2026-12-08): copy this on iPhone

Owner-approved from `docs/tabs/TRANSLATE.md` and `docs/tabs/EXPLORE.md` (Proposals). iOS files were NOT touched. Pure logic is in `CountryAt.kt`, `FirstPair.kt`, `TranslateTab.kt` (LangPackLayout), tests in `ProposalsOneTest.kt`.

**Golden vectors (`docs/ios/*.json`) that changed: none.** The renames below touch only names that no vector holds (checked: `convsummary-vectors.json`, `essentials-vectors.json`, `translate-vectors.json` regenerate byte for byte). The Swift tests that hold the old names DO change (list below).

Translate
1. The second-level tabs are `Speak | Talk | Type | Camera` (was `Chat`). Under them ONE fixed row on every Translate tab: `Phrases | History | Emergency` (three equal buttons). The per-page chips Phrases, History, SOS / Emergency phrases are gone from Speak, Talk and Type. Phrases opens the phrasebook sheet, Emergency the emergency phrases sheet, History one dialog with the history of all three tabs (the tab you are on first). Nothing was removed.
2. Swift strings and names to change:
   - `Navigation.swift`: `translateSubs` = `["Speak", "Talk", "Type", "Camera"]`; `resolve`: `"Phrases", "Chat"` both become `"Type"`; comment `Translate > Type`.
   - `NavigationShortcutsTests.swift`: the `translateSubs` expectation, the old pair list (add `("Translate", "Type")`, keep `("Translate", "Chat")`), and `resolve("Translate", "Phrases")` is now `.tab("Translate", "Type")`.
   - `Shortcuts.swift`: `Shortcut("chat", "Chat", "Translate", "Chat")` becomes `Shortcut("chat", "Type", "Translate", "Type")` (the key `chat` stays, so saved Home shortcuts keep working).
   - `Notes.swift` `kindName`: `.chat` returns `"Type"` (history titles "Type history", "Delete all Type history?").
   - `RootView.swift`: `case "Chat": ChatView()` becomes `case "Type"`; its comment; `ScreenTourUITests.swift`: tab list and `sub-Chat` identifier become `Type`; the chat-phrases and SOS chips move to the shared row.
   - Search results for saved conversations are labelled `Type` and open Translate > Type. Language packs text "Needed for Speak, Talk and Type". Clear-all text "the saved history of Speak, Talk and Type".
3. First-run language pair (`FirstPair.kt`): a new install is asked once, when Translate first opens, "Which language will you hear most?" (one picker, "Use it" / "Skip"; start value = trip country language, else phone country language, else Hindi). With an active trip whose country has a language (`LangData.suggest`, English-speaking countries excluded) the pair is set to English to that language with no question. A saved pair of Speak, Talk or Type, or an app updated more than 60 s after install, is never asked. Answer or skip sets `first.done`; the three pages share one pair after the answer (English to the chosen language).
4. One permission moment: the first mic tap on Speak asks for the microphone only. The notification permission (Android 13+) is asked once, the first time the app returns to the front after it was left while Speak was listening (`ListenPermissions.askNotificationsNow`). iPhone has no equivalent notification need; the rule to copy is only: never ask for two things at the first tap.
5. Language packs page order: `On this phone` (every installed pack, name order, "about 30 MB", Delete, plus "Not needed in this country. Keep it for your trip, or delete to free space." when unused; replaces "Other packs on this phone"), Downloads, Needed for Speak, Talk and Type, Suggested for this country, Prepare another language, a folded `Listening` card (tap to open the offline speech and clearer listening cards), the Translate test card. (iPhone has no pack screens, so this is only for the wording if a similar page exists.)

Explore
6. Maps tile row: `Save Place | Offline Map | More`. More opens a menu: My Places, divider, Import GPX or KML, Export GPX, Export KML, Open this spot in Google Maps / Organic Maps / any maps app, Get Organic Maps (all the old Map Tools, unchanged). The fourth tile "Map Tools" is gone as a tile.
7. A gold full-width bar `Take me back to <hotel name>` at the top of Maps (under the page header) ONLY when a hotel is saved; it opens the existing Take me back page.
8. Places page: the `All places | This month` switch is removed, the header is `Places` (was `Destinations`), and the one `This month` chip stays (Filters has the 12 month picker). Home's "This month, See all" (and the old Seasons link) opens Places with the This month chip already on. The old "Where to go" month-chips screen is no longer reachable (the Filters sheet picks any month).
9. A saved map is tagged with the country of its CENTRE: nearest of about 190 bundled cities within 300 km (`CountryAt`, an approximation that can name the neighbour near a border; no network, no permission), else what was known before. Older saved maps are corrected when the list is read (nothing rewritten). iPhone: use the same city table (copy the `TABLE` text from `CountryAt.kt`) for the country label of a saved map or area.

## Trip tab pass (Android branch `android/tab-trip`, 2026-12-08): copy this on iPhone

Details and screenshots: `docs/tabs/TRIP.md`. iOS files were NOT touched. No golden vector (`docs/ios/*.json`) changed.

1. **One obvious next action on the Trip dashboard, by phase** (same phase rule as Home, `TripPhase.of`: no dates or start more than a day away = before; day before the start to the last day = on; later = after). Before: gold "Get ready for this trip" (opens the Ready page), then two outline buttons "Take me back" and "Way back (map)". On the trip: gold "Take me back to my hotel", outline "Way back on the map", then "Next up today" and "Today's plan" (the Day by day card titled so, opened on today) ABOVE the tiles. After: the free-up card (existing `FreeUpCard`), gold "Start a new trip", then the two outline buttons. No trip: gold "Start a trip" (existing card); "Take me back" becomes an outline button.
2. **"Am I ready?" answered in one place**: the separate "Get ready for <trip>" download card was removed from the Trip dashboard; the same card now sits at the top of the Ready to go? page (under the percentage, above the checklist groups, shown only when something is missing). Dashboard hero, Ready tile and Ready page all read the same check list (no second computation: the dashboard no longer gathers its own input).
3. **Plan form start time**: the Starts and Ends boxes select their text when tapped (typing replaces the suggested time instead of being appended to it). Four typed digits become a time ("1430" gives 14:30; `PlanLogic.autoColon`). Default start for a new activity = the next full hour on the clock the form shows (destination clock when the trip has a time zone, else the phone's; `PlanLogic.defaultStart(now, zone, wantedDay)`): rolls to the next date after 23:00; another day than today starts at 09:00. New line under the time boxes: "Times are on the clock of your destination (Ho Chi Minh) / your phone (...)".
4. **Passport wording**: when a passport is saved but has no expiry date the Ready check says "Your passport is saved, but it has no expiry date. Open it in Documents and add the date." instead of "No passport saved." (`ReadyFacts.hasPassportDoc`, `ReadyGo.passport(..., hasDoc)`). The Documents page shows a card "Passport needs its expiry date" with "Add the date". The Home readiness list text ("No passport saved...", `RealLife.kt`) is unchanged.
5. **Documents expiry field**: label "<Expiry>, year-month-day, e.g. 2029-03-15" and the line "You get a reminder before it runs out. Leave it empty if there is no date."
6. **Take me back page order**: arrow and distance card first, then the hotel card (map, call, taxi card, share), then a "More: steps I walked, where I am, turn off" button that opens the breadcrumb card, Where I am and the on/off switch. The OFF card still shows at the top when the page is turned off.
7. **Dashboard time zone**: the Trip dashboard (Next up, Today's plan / Day by day, which activities belong to a day) uses the trip's own zone, else the single zone of the trip's country (`PlanLogic.destinationZone`, the same rule as My plan), not the phone's. "Next up" adds " (Ho Chi Minh time)" when that zone shows a different clock than the phone.
8. **Hero card**: label "ACTIVE TRIP . STARTS IN 12 DAYS" before the start (status for every dated trip), "FINISHED TRIP . ENDED" after the last day, and no readiness box once the trip is over. "Next up" card on the trip shows only when something is planned (Today's plan already says "Nothing planned for this day").
9. **Flights and hotels offline**: first line "You are offline. Prices and the travel sites need internet. Your search is kept, so you can fill it in now and open the sites when you are back online."
10. **Take me back wording** (`HotelBack.NAV_STATUS`): "...the compass arrow and the straight-line distance at the top of this page, or open Organic Maps..." (was "below"). Check the Swift copy of this text.
11. **Time box typing (Plan form)**: the Starts and Ends boxes are selected on tap and the first typed characters replace the suggestion (`PlanLogic.typedOverSuggestion`); the text must always come from the form's own state (a second copy of the text lost fast keystrokes on Android).

## Money tab pass (Android branch `android/tab-money`, 2026-12-08): copy this on iPhone

1. **Expense form**: Amount (keypad) with currency chips, What for (optional; blank saves as "Expense"), Save. Return on the What for box saves. Everything else under one button "More details: who paid, folder, receipt, date" (receipt scan, When Today/Yesterday, another currency, category, paid with, fee, paid by, shared by, folder, new folder, business, also send to group). Closed, show a one-line summary of non-default values. After save show "Saved: <title>, <amount> <cur>[ in <folder>][ (yesterday)]." and clear it when typing starts. "Yesterday" sets the date to now minus 24 h.
2. **Starting currency** (`CurrencyPick.initial(trip, lastUsed, phone, home)`, `MoneyFast.kt`, test `MoneyFastTest`): trip currency, else last saved expense's currency, else phone country, else home, else USD (candidates upper-cased, must be 3 letters A-Z). Store last currency next to the last folder (`tm_ledgers` key `last_currency`, not in the backup whitelist).
3. **Totals strip** (Today, This trip / folder name / All folders, budget percent, unconverted amounts) on Add, History, Who pays, Report; full overview card only on Summary. No page header on the Expenses pages; "Speak it" sits beside the amount (from other modes it switches to Add first).
4. **Split a bill** (`SplitBill`, `MoneyFast.kt`): sub-tab "Group" is labelled **Split** (`NavData.tabLabel`; route name unchanged). First card: What for, currency, rows Name + Paid (start Me, Friend 2, Friend 3; add up to 12), equal shares of the total, payments by `Splitter.settle` of one synthetic expense per payer (paid by that person, shared by everyone). Names: commas removed, trimmed, max 24. Message text: `Splitting <what for or "our bill">: <total> <CUR> between <n> people, <share> <CUR> each.` then `- A pays B 40.00 USD` lines (or `Everyone is even. Nothing to pay.`) then `Sent from Travel Buddy.` Share through the share sheet; nothing saved. Groups stay under the heading "Share with friends who have the app". Who pays page: link "Friends without the app? Split a bill". Home tile "Group costs" is now "Split a bill".
5. **Converter**: answer lines directly under the amount in a fixed-height area (the pad must not move); last 3 pairs as chips (`RecentPairs`, stored `tm_rates` key `recent_pairs`, none in the decoy); the To currency does NOT change the home currency, a button "Make XXX my home currency" does; no rates: "No exchange rates are saved on this phone yet. Tap Update rates once while online. After that it works offline." with the Update button; rates 3+ days old: button "Update rates (needs internet)"; start pair = trip currency to home (never the same currency twice).
6. **Wording**: `RateAge.text` is now "Rates from today", "Rates from yesterday", "Rates from N days ago" (was "Rates updated ..."). Tip line says "Total in XXX". History row: `title · business · cash · Folder` (was brackets and braces). Delete asks "Delete "<title>"? <amount> <cur>. This cannot be undone." with Keep it / Delete.
7. **GOLDEN VECTOR CHANGED**: `docs/ios/ledgers-vectors.json`, every `csvHeading` now ends its header with `,folder` instead of `,heading` (`ExpenseReport.csv(withHeading = true)`). Regenerated by deleting the file and running `LedgersVectorsTest`. Swift: change the string `",heading"` to `",folder"` in the CSV header. Nothing else in the file changed.

## Proposals pass 2 (Android branch `android/proposals-2`, 2026-12-08): copy this on iPhone

iOS files were NOT touched. No golden vector (`docs/ios/*.json`) changed. Details: `docs/tabs/TRIP.md` and `docs/tabs/MONEY.md` section 5.

1. **One Ready page.** The Ready to go? page = readiness percent card, then the Get ready part (what will be saved with sizes, optional speech packs, Wi-Fi only switch, ONE download button, progress "Saved so far: N%", finished view with Try again/Done), then the checklist groups. There is no separate Get ready page: every old link (notification tap, Home card, shortcuts, More menu) opens Ready to go?. The Offline Center drops its "Suggested for my trip" block and the "Get ready for this trip (one button)" row; in their place one short card "Ready for my trip" with the button "Open Ready to go?" (no trip: the hint "Add a trip with a country ... Nothing downloads by itself."). Everything else in the Offline Center (storage, per-kind lists, buttons to get more) is unchanged.
2. **Country picker** (`CountryChoices`): a dialog with a text box "Type a country". Search folds case and accents (`Destinations.fold`) and matches the country name or the 2-letter code; names that start with the text come first. Empty search: recent picks (max 5, newest first, kept in `tm_country_pick` key `recent`, comma separated) then these common ones that exist in the list: us gb fr de it es jp th in ae au ca mx tr sg, a divider, then all others A to Z. "No country with that name." when empty.
3. **Plan form**: short part = Type chips, What, Day chips + Other date, Starts/Ends, Length buttons, clock line and zone chips, Place (saved places, hotel, "Use ... as the place", Pin a place). Then one outline button "More options: repeat, reminders, booking, notes" (open: "Hide more options") holding Repeat, Reminders and custom reminder, "Remind me when to leave", Booking (confirmation, link a document, attach a file) and Notes. Folded and something set: line "Set in More options: repeats, reminders, leave alert, booking, notes" (only the ones set). The fold starts open when editing an activity with any of those set (`PlanLogic.hasMoreOptions`: repeats, reminders other than exactly the 15 minute default, confirmation, documents or files, notes, leave alert). New activity: closed. Save and Cancel stay at the bottom.
4. **Edit a saved expense**: tapping a History row fills the Add form (amount, currency, what for, category, paid with, paid by, shared by, folder, business) and switches to Add; heading "Changing a saved expense"; buttons "Save changes", "Delete" (same confirm) and "Cancel". Keeps id, date, receipt photo and group links. While editing hide the fee, the When chips and the "also send to group" row. `ExpenseEdit.updated`: title trimmed, empty becomes "Expense"; paid by empty becomes "Me"; the saved home value (`homeMinor`, `homeCurrency`) is kept when amount, currency and home currency are all unchanged, else recomputed with `Insights.freeze` at today's rates; a settlement keeps its "Settlement" category (`ExpenseEdit.keepCategory`), any other expense with no category picked is guessed again from the title. After saving show "Changed: <title>, <amount> <cur>." and go to History. Deleting the expense being edited clears the form. Also works in the decoy.
5. **Rates auto-update**: on opening the Currency page, if online (validated internet) and the saved rates are missing or older than 24 hours (`RateAge.shouldAutoUpdate(fetchedAt, now, online)`: online && (fetchedAt <= 0 || now - fetchedAt > 86 400 000 ms)), run the normal rates refresh once, silently (no spinner, no message, no blocked keypad, errors ignored); the refresh keeps its existing once-a-source-update limit.

## Home tab pass (Android branch `android/tab-home`, 2026-12-08): copy this on iPhone

Details and screenshots: `docs/tabs/HOME.md`. iOS files were NOT touched. No golden vector (`docs/ios/*.json`) changed.

1. **Trip hero with ONE gold button by phase** (`HomeCards.primaryLabel(phase, summary)`, phase = `TripPhase.of`): before the trip "Get ready for this trip" (opens Ready; none at 100%), on the trip "Take me back to my hotel" (opens Take me back), after "Start a new trip", no trip "Start a trip". No readiness bar after the trip. Hero text with no trip: "Add where you are going and when. Home then shows your day and your plan."
2. **Home "Get ready" download card removed** (owner approved). The Ready page keeps the card. Free-up card sits under the hero.
3. **Tile sets** (`Shortcuts.defaults(mode, phase, hasPlan, hasTrip)`): no trip = speak, camera, phrases, currency, maps, docs, compare, languages. Before (trip exists) = ready, languages, packing, docs, compare, currency, maps, speak. After = expenses, group, docs, trips, notes, backup, currency, compare. On the trip unchanged. `current` and `shown` take `hasTrip`. Saved tile choices are untouched.
4. **Today card** only with an active or coming trip (not with no trip, not after the trip).
5. **Clocks**: unsaved home clock reads "HOME TIME / Add / time back home"; the gap text (`HomeClock.difference`, unchanged) is shown under HERE, the date under HOME. Greeting and date line may wrap to two lines.
6. **Ready to go card**: show at most 3 problems (with fix button), "N more to check" opens Ready, the fine items in one grey line starting "Fine:".
7. **Search**: keyboard opens at once; empty-box hint; pages by what you want to do (`PageSearch.find`, words per tile in `PageSearch.words`; every result is a Home tile page); saved trips are searched (not in decoy mode).
8. Startup: crash log and exit-reason checks run once off the main thread.

## Home proposals applied (Android branch `android/polish-1`, 2026-12-09): copy this on iPhone

iOS files were NOT touched. No golden vector changed.

1. **One "Edit home" entry.** The header icon next to the greeting is gone. The text button "Edit home: reorder or hide cards" at the bottom of Home stays. ("Edit shortcuts" beside "Do it now" is a different thing and stays.)
2. **Weather is a default tile on the trip** (`Shortcuts.byPhase`, phase ON): holiday, family and solo set = speak, camera, back, taxi, expense, currency, weather, plan (Weather took the place of "Food near me"); business = speak, camera, back, taxi, expense, weather, docs, meetings (Weather took Currency). Senior set unchanged. Before/after/no-trip sets unchanged. A saved tile choice is never touched. Weather opens the Ready page (the forecast card lives there).
3. **"Money today" as one line under the trip hero**, on the trip only (`HomeCards.showMoneyLine(phase, hasTrip, moneyCardVisible)`): the text from `HomeCards.moneyLine` ("Spent today 45.00 EUR · 755.00 EUR left of 1,000.00 EUR") or "Nothing spent yet" when the trip heading has no expense; one tap opens Money > Expenses. Not shown if the full Money card is already on Home (a saved layout that shows it). The full card is still under "More on Home".
