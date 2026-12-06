# Simplicity audit, Android, 2026-12 (read-only)

Branch `android/simplicity-audit`, reset to `ios-integration` (v0.21.1, build 33). No app code was changed.
Method: read the code (MainActivity.kt, MoreMenu.kt, HomeScreen.kt, Shortcuts.kt, HomeCards.kt and the screens named below),
the existing screenshots (`docs/screens-android-final`, `docs/screens-android-v2`, `docs/qa/online`, `docs/qa/offline`) and the two
QA reports of 2026-12-03. Persona: a first-time business traveller, not technical, in a hurry at an airport.

**Honesty note on measurements.** A private headless AVD (`tm_sa`, port 5680, debug `.sa` build) was built and installed.
The PC then ran out of memory (429 MB free of 16 GB with three emulators and gradle running), the guest load average reached 38 and
the launcher and System UI stopped responding, so cold-start and 5-minute memory numbers from it would be meaningless. They are
marked "not measured" below and the nearest earlier clean measurement (docs/SIZE-AND-SPEED.md) is quoted instead. Tap counts are
counted from the code (what each tile and row opens), not with a stopwatch. Time-to-find is an estimate. A copied `tm` AVD also
keeps the screen PIN of the original: the app's activity cannot start until `locksettings clear --old 1234` is run (it shows
"Activity class does not exist" otherwise).

## 1. The 12 jobs, counted from Home

"Default Home" is the Holiday/Solo suggestion of `Shortcuts.defaults`; Business, Family and Senior differ.

| # | Job | Taps from Home | Time to find (est.) | Problems |
|---|---|---|---|---|
| 1 | Translate a sentence | 1 (tile "Translate speech" opens Speak), then the mic. Typing: Translate tab > Chat = 2 | 5 s speak, 15 s type | Three near-identical modes under Translate: Speak, Talk, Chat; Phrases and History hide inside Chat. Tile "Translate speech" vs tab "Speak" vs "Talk" is not explained. Needs a language pack first and the Download button can be below the fold (QA 12-03). Talk page jargon: "Two-Way Conversation", "(You)", "(Other Person)", "Tell them I use a translator", "SOS translation" |
| 2 | Translate a menu with the camera | 1 (tile "Camera translate"; not in Business or Family defaults), else Translate tab > Camera = 2; plus camera permission = 3-4 | 5-20 s | Business default has no camera tile. First open shows a permission card. Screen carries many options for "point and read": Auto detect, Better translation, Place for notes, Save to Notes, price conversion, "Type or paste text instead" |
| 3 | Find my way back to the hotel | 1 (tile "Take me back"; also a gold button at the top of Trip) | 3 s | First use: "Save your hotel first" card, then "Location needed" card, two set-up steps before it works. When working it adds "Where I am", "Breadcrumb trail", "Save my car here", "Save as safe place", "Get Organic Maps": too much for a lost person. "Breadcrumb trail" and "Retrace" are jargon. Second tile "Show address" (taxi) forces a choice |
| 4 | Call for help | 2 (red SOS pill in the top bar, then Call). Home also has a Safety card with Call buttons | 2 s | Good. The same help has four entrances: SOS pill, SOS tile, locked Safety card on Home, Menu > SOS |
| 5 | Add an expense | 1 (tile "Add expense") then the form | 10 s | Long form: Amount, Currency, What for, Category, Paid with, ATM or exchange fee, Which heading?, "New heading, e.g. Group: Goa trip", "Also send it to a group?", Save (Screens.kt about L303-428). "Heading" is jargon. Voice entry ("Speak it") is good |
| 6 | Split with a friend | Money tab (1) > Group (2) > your name > create group > invite > send file in WhatsApp: about 8-12 taps, and the friend must install the app. A shorter path exists inside Add expense ("split with Raj") but is not signposted | 60 s or more | Biggest dead end. Group needs a name, size "Small/Large", leader, QR or pasted invitation, "Send my update", "Sync nearby", "Sync on Wi-Fi", "Open a friend's update (file)", "Start a new group code". Money has 4 sub-tabs, Expenses has 5 more (Add, History, Who pays, Summary, Report), Insights overlaps Summary and Report |
| 7 | See today's plan | 0 with an active trip (Home "Today" and "Next up"); else Trip > My plan = 2 | 0-5 s | Today, Next up and the Trip hero show nearly the same thing. With no trip "Nothing planned yet" appears twice |
| 8 | Find a document | Business tile "Documents" = 1; others Trip tab > Documents = 2; plus the unlock prompt. The search icon also finds it | 10 s | Not in the Holiday, Solo or Family default tiles. Wallet shows "Your wallet is locked" then a system prompt (two screens). Inside: Passport and this trip, Visa wallet, Privacy and lock, Trash |
| 9a | Check the weather | No tile. Home "Today" shows weather only if a forecast was fetched earlier. Fetching: Trip > Ready to go? > Weather card > Update = 3-4 taps | 30-60 s, usually not found | Weather is buried inside a readiness checklist (ReadyToGoScreen.kt L141, WeatherCard in BatchA.kt). Home line is blank by default |
| 9b | Check currency | 1 (tile "Currency") | 5 s | Six cards (Convert, Rates, Saved pairs, Quick prices, Tip calculator, "Card, ATM or exchange desk?"); the answer card is first, fine |
| 10 | Save a map for offline | Maps tile (1), scroll to "Offline Map (works with no signal)", zoom to the city, "Download this area": 3-4 taps plus zooming. Alternative: Menu > Offline Center = 3, which only suggests then sends you to Maps | 40 s | Two places. Size estimate low (QA: 8.9 MB shown, 19.7 MB real). The easiest button, "Save area around <hotel>", is far down. Explore has 5 sub-tabs |
| 11 | Compare flight prices | No tile. Trip tab > "Flights and hotels" = 2, then From, To, dates, passengers (6-8 taps) then open sites | 30 s to find | Missing from `Shortcuts.all`, so it cannot be put on Home. With `CompareFlags.LIVE_PRICES` on and no engine attached the card shows "being tested" and a disabled "Compare prices here" button: a dead end. Wording such as "A link that opens only the home page means that site cannot be filled in" is technical |
| 12 | Get ready for a trip | Home trip hero "Start a trip" (1) then the form. Readiness lives in 4 more places: Trip > Ready to go? (2), Home cards "Offline readiness" and "Ready to go", Menu > Offline Center (3), Trip > Packing (2), Menu > Language packs | 2-3 min, scattered | The same question "am I ready?" is answered four times with different numbers. No single checklist that does the downloads |

Summary: 8 of 12 jobs are 1-2 taps. Three fail the owner rule: **split with a friend (6)**, **weather (9a)**, **get ready (12)**. **Compare flights (11)** and **save a map (10)** are findable but need heavy typing or scrolling.

## 2. Structure numbers (counted in code)

| Measure | Count | Where |
|---|---|---|
| Bottom tabs | 5 (Home, Translate, Explore, Trip, Money) | NavData.tabNames |
| Second-level tabs | Translate 4, Explore 5, Money 4, Trip 1 = 14. Inside pages: Chat 3 (Type, Phrases, History), Expenses 5, Group about 5 | NavData, ChatTab, Screens.kt `modes`, GTab |
| Pages in the `when (page)` router | 47 | MainActivity.kt about L478-550 |
| Menu | 5 sections, 15 rows, plus 6 pages under Help | MoreMenuData.sections |
| Trip hub rows | 7 (+2 in Business) | TripHubData |
| Home cards | 12 plus header: Trip, Do it now, Today, Next up, Money today, Offline readiness, Around you now, Ready to go, Safety, Kind of trip, This month, Tips and battery saver | HomeCards.Card |
| Home tiles | 8 shown, 32 in the catalogue | Shortcuts.all |
| Settings | "All settings" has 8 cards (AI, Listening and translation quality, Home country and currency, Units, Notifications, Text size, App language, Lock); AI settings page has 6 more; plus Backup and security, Privacy and storage, Offline Center (Wi-Fi only), Home "Kind of trip" and "Battery saver". 24 `Switch` and 93 `FilterChip` controls in the whole UI | SettingsHub.kt, SettingsScreen.kt |
| Read-only cards that are not settings | 2 ("Units: fixed", "App language: English") | SettingsHub.kt |

## 3. Performance and background work

| Measure | Result |
|---|---|
| Cold start | **Not measured here** (host out of memory: first start 3.9 s wait, later 50 s once the PC swapped). Earlier clean measurement: 1264 ms median of 9, x86_64 emulator (docs/SIZE-AND-SPEED.md) |
| Memory after 5 min | **Not measured here**, same reason. Earlier: 53.8 MB PSS on Home (docs/SIZE-AND-SPEED.md). Re-take on a quiet PC: `dumpsys meminfo com.travelbuddy.app.sa` after 5 min over Home, Translate, Maps, Trip |
| Release APK `TravelBuddy-64bit.apk` | 71.5 MB file (68.0 MB compressed content) |
| By part (uncompressed bytes inside) | native libs 54.9 MB (libtranslate_jni 16.4, libmaplibre 13.1, ML Kit OCR 11.1, Vosk 10.0, SQLCipher 5.8, language-id 1.0); dex 14.7 MB; destination photos and data 5.3 MB; OCR models 1.4 MB; font 1.1 MB; compare assets 0.1 MB. Weight is the offline engines, no junk |
| Debug APK (never handed out) | 164.6 MB |
| Foreground services | 2: ConversationService (microphone, only during a conversation) and KeepAliveService (dataSync, only during a price search started while the app was visible) |
| Workers | `doc_expiry` daily; `daily_sync` daily (network and battery-not-low); one-time reminders only when the user saves a plan item or check-in. No exact alarms, no wake locks |
| Receivers | BootReceiver (re-creates reminders); 2 widgets (Take me back never refreshes, Currency hourly from saved rates). Battery receiver registered only while Home is composed |
| Location listeners | Only while a screen needs them (Nearby, SOS, Take me back live GPS, Follow me), removed in `onDispose`. Nothing runs with the app closed |
| Sensors | Rotation vector only on Take me back with live GPS |

## 4. Ranked recommendations

### 4.1 Hide, merge or cut (nothing removed: move to Menu or progressive disclosure)

1. **Merge the three translate modes into one clear front door.** `NavData.translateSubs` = Speak, Talk, Chat, Camera. Keep the pages, rename with a one-line meaning: "Speak (one sentence)", "Talk (two people)", "Type", "Camera". Move Phrases and History out of the Chat inner tabs into one "Phrases and history" row. Files: MoreMenu.kt (NavData), TalkHub.kt (ChatTab), TalkPage.kt wording.
2. **Home: 12 cards down to 5 by default.** Keep Trip hero, Do it now, Today (absorb Next up), Safety (keep the SOS pill, shrink the card to one "Call emergency" line) and one "Get ready" card (absorbs Offline readiness, Ready to go, Money today). Put Around you now, Kind of trip, This month, Tips and battery saver under "More on Home" (add a `defaultHidden` flag in HomeCards.Card; the saved-order format already supports hidden cards). Files: HomeCards.kt, HomeScreen.kt L440-640.
3. **One "Get ready" page** replacing Trip > Ready to go?, Offline Center "Suggested for my trip", Packing entry and the weather card, with one percentage and one "Download what is missing" button. Offline Center stays in Menu for sizes and deleting. Files: ReadyToGoScreen.kt, OfflineCenter.kt, PackingTodoScreen.kt, BatchA.kt.
4. **Group costs: lead with the simple path.** Money > Group opens on "Split a bill" (names, amounts, who pays whom, no setup); "Start a group / Join / Sync nearby / Sync on Wi-Fi / new code" go behind "Share with friends who also have the app". Files: GroupScreens.kt L180-240, Screens.kt "Who pays".
5. **Take me back: three things first** (direction and distance, show hotel address, call hotel); Breadcrumb trail, Where I am, Save my car, Safe place, Organic Maps under "More". File: TakeMeBackScreen.kt L159-240.
6. **Expense form: collapse optional fields.** Amount, What for, Save first; Category, Paid with, ATM fee, Heading, Send to group under "More details". File: Screens.kt L303-428.
7. **Menu tidy.** Merge Backup and security, Privacy and storage, Passwords under one "Privacy and backup" row; rename the section "Offline Center" (which holds Language packs, Country essentials, Time and calls, Destination facts) to "Travel tools"; fold the read-only "Units" and "App language" cards into About. Files: MoreMenu.kt, SettingsHub.kt.
8. **Explore 5 tabs to 3:** Maps, Nearby, Discover (Places, Guide, Planner inside). Files: NavData.exploreSubs, PlacesPage.kt.

### 4.2 Quick wins

1. Add **Flights and hotels**, **Weather** and **Documents** to `Shortcuts.all` (Compare is missing today, so it can never be on Home).
2. Put **Camera translate** into every default set (Business and Family lack it) and **Documents** into Holiday and Solo.
3. Rename: "Heading" to "Folder"; "Breadcrumb trail" to "Steps I walked"; "Kind of trip" to "Trip style"; "Two-Way Conversation" to "Talk to someone"; "(Other Person)" to "(Them)"; "SOS translation" to "Emergency phrases"; "Tell them I use a translator" to "Say I am using a translator"; "Around you now" to "Near me".
4. Weather: a one-line "Weather: tap to load" on Today when a trip country is known; fetch only on the tap (keeps "nothing is sent until you press").
5. Phrasebook opens on Basics when nothing is saved (offline QA item 6).
6. Missing language pack: button above the explanation, never under the fold (online QA).
7. Maps: "Save area around my hotel" first in the Offline Map card; fix the size estimate (online QA item 5).
8. Compare: hide the live-price card when the engine is not attached instead of a disabled button saying "being tested".
9. Welcome: Continue and Skip visible without scrolling (online QA).
10. Buttons: tile label 12 sp, 2 lines (HomeParts.kt ShortcutTile): use 13-14 sp at normal font scale. Keep Save, Call, Take me back at 56 dp.

### 4.3 Proposed ideal Home, at most 8 tiles per situation

Same grid and catalogue; the set follows the trip state automatically, no new screen. Header, SOS pill, search and menu stay.

**Before the trip** (no trip, or starts in more than 1 day)
1. Start or open my trip  2. Get ready (merged)  3. Flights and hotels  4. Documents  5. Save a map for offline  6. Language packs  7. Packing  8. Currency

**On the trip** (active)
1. Translate speech  2. Camera translate  3. Take me back  4. Show address  5. Add expense  6. Currency  7. Food near me  8. Today's plan (Maps if no plan)

Business swaps Food near me for Documents and Maps for Meetings; Senior keeps its current set.

**After the trip** (ended)
1. Expenses and report  2. Split with a friend  3. Documents  4. My trips  5. Notes  6. Backup  7. Start a new trip  8. Flights and hotels

Implementation: add a `TripPhase` next to `TravelMode` and `Shortcuts.defaults(mode, phase)`; sets the user edited stay untouched.

### 4.4 Risks for performance and battery

1. **Home does a lot on open:** three Room flows (events, expenses, documents), pins, agenda, weather cache, readiness check, hotel route probe (HomeScreen.kt L283-330). Fewer default cards also means less work (hidden cards are skipped, for example `if (Card.TODAY !in order) return@produceState`).
2. **Nearby and SOS hold GPS and network location every 2 s while open** (`rememberFix(active = true)`, Where.kt L119). SOS needs one fix (`Where.fresh`); Nearby needs one fix then a slow interval; stop after the first usable fix.
3. **Take me back / Follow me** are bounded by the 10-minute stillness guard and low-power mode (good). The compass listener in `rememberHeading` is tied to composition, so confirm it is unregistered when the app is backgrounded.
4. **KeepAliveService (dataSync)** runs a web-reading price search for minutes, only on user action. Keep it opt-in; Android 15 caps dataSync at about 6 hours a day.
5. **Two daily workers** are cheap; keep `daily_sync` skipped when no rates are shown.
6. **APK 71.5 MB:** the offline engines are the product. Vosk (10 MB) could download on demand like Whisper if size matters.
7. **Memory and start numbers are unmeasured here.** Re-measure on a quiet PC or a real phone before and after the Home cut.

## 5. Top 10 recommendations

1. Cut Home cards from 12 to 5 by default (HomeCards.kt, HomeScreen.kt).
2. One "Get ready" page replacing four readiness places, including weather and downloads.
3. Make "Split with a friend" a no-setup path first (GroupScreens.kt, Screens.kt).
4. Add Flights and hotels, Weather and Documents to `Shortcuts.all` and the defaults.
5. Camera translate in every default tile set.
6. Take me back: three things first, the rest under "More".
7. Expense form: Amount, What for, Save first; rest under "More details"; rename "Heading".
8. Rename the jargon (Heading, Breadcrumb trail, Two-Way Conversation, SOS translation, Kind of trip).
9. Phase-aware Home tiles: before, on, after the trip.
10. One-fix location for SOS and Nearby; hide the disabled "Compare prices here" card.

## 6. Screenshots

Relied on: `docs/screens-android-v2/13-home-dashboard-top.png` (Home, 8 tiles, Next up, Around you now) and `docs/qa/online/13-home-compare.png` (Home with trip card and compare chip), plus screens named in the 12-03 QA reports. No new screenshots are stored: the audit AVD became unresponsive (see the honesty note).
