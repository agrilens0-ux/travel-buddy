# TravelMate: master feature list

Principles: private, on the phone, works offline, light (APK stays small), no accounts, no cloud, every status honest.
Status: HAVE = built and tested on the emulator. IMPROVE = exists, needs work. NEW = not built.
Priority: P1 = do first (high value, low effort), P2 = next, P3 = later.
Also checked: the GitHub topic travel-management (travel-agency back-office systems, CRM and student booking sites; no traveller features, only a prompt to add per-diem allowances for business trips).
Also checked: the GitHub topic travel-platform (booking sites, property listings and social-blog platforms with 0 to 5 stars; it added only the "price notebook" idea, from a tour platform that complains about unclear prices).
Also checked: the GitHub topic travel-planner (mostly AI agent skills and server web apps; Travel-Mate, Yuntu, TravelMore and jianhao-travel-planner gave the Taxi card, world clock, "plan from real places" and PDF-notes ideas).
Also checked: the GitHub topics travel-app and travel-application (mostly student projects and design demos; they added only the two small ideas marked "by trip type" and "short note for each place").
Ideas come from reading the public READMEs of TREK, AdventureLog, TRIP, RoamRadar, Roamarr, PappusTravelPlanner,
japan-travel-ledger, offline-currency-converter, PathTracker and AI-Map. Ideas only: most are GPL/AGPL or proprietary,
so no code is copied.

## Translate
| Tab | Have | To do |
|---|---|---|
| Speak | DONE v0.6: translation-only; type or dictate; speak aloud, slowly, or show in big letters; copy and repeat; quick phrases from your own and starred phrases | share button; situation chips |
| Talk | Push-to-talk both ways, live captions, readiness line, continuous listening with noise filter and auto-stop | NEW P2: price helper ("50,000 dong ≈ $2.00", one tap to add expense); save a conversation to meeting or client notes. NEW P3: private mode that does not save |
| Chat | Conversation log, retention choice | IMPROVE P2: search, group by day, export, default keep 1 day |
| Phrases | DONE v0.6: 80 phrases in 8 situation sets (including Health and Business), stars, speak, big letters, and "My phrases" that you add and delete yourself | none |
| Camera | DONE v0.6: photo reading; type-or-paste fallback; starts on a readable language; prices converted to home currency (unit-tested, to be seen on a phone abroad) | live viewfinder translate (later) |
| Languages | DONE v0.6: total space used by packs and offline speech, cancel and retry, delete unused packs | per-pack exact sizes (the phone does not report them per language) |

## Trip
| Tab | Have | To do |
|---|---|---|
| Ready | Readiness checklist | IMPROVE P1: include weather, packing, passport and visa, backup |
| Back | Compass, distance, breadcrumbs, safe places, retrace | NEW P2: save my walk as GPX; home-screen widget |
| Nearby | Categories, radius, quick-then-wide search, saved list, cancel | NEW P2: "tap the map to learn about a place" (Wikipedia, free); public transport links |
| Plan | Plans with 15-minute reminders | NEW P2: day-by-day view, auto-sort a day's stops, "leave by" times, calendar (.ics) and PDF export |
| Meetings | Quick meeting, notes, follow-ups | IMPROVE P2: link to a client; prep card |
| Clients | Card scan, notes, follow-up | IMPROVE P2: search, tags, export vCard/CSV, add to phone contacts |
| Maps | Offline areas, pins with types, opens on hotel | NEW P2: "around my hotel" one-tap pack (map + nearby + phrases) |
| Docs | Encrypted documents, scan a booking, expiry reminders | NEW P2: share an email, PDF or screenshot to TravelMate and review before saving; trash and restore; visa wallet with days left; loyalty and membership cards; insurance details |
| Essentials | Plugs, driving side, tipping, dial code | IMPROVE P3: verify against official sources; more countries |
| Time | Home vs local time, call windows, jet lag | none |
| Intel | Destination facts with source and date | IMPROVE P3: verify against official sources; more countries and categories |
| NEW P1 | | Taxi card: a big screen showing your hotel's name and address (typed or copied from the booking) with "Please take me here" in the local language and the hotel phone number, so a driver can read it; works offline |
| NEW P2 | | World clock with favourite cities (Time tab); plan my day from real saved places near the hotel, ordered by distance, with the AI only writing the schedule (no invented places) |
| NEW P3 | | Non-destructive "fill in details" for a place (Wikipedia text and photo, online, saved); trip PDF with a blank notes area for each day |
| NEW P1 | | Weather (Open-Meteo, saved offline); packing lists with templates, suggested by trip type (business, family, solo, holiday, pilgrimage, visiting relatives) and by the weather forecast; "Before you leave" home checklist |

## AI
| Tab | Have | To do |
|---|---|---|
| Assistant | Understands requests, routes to screens, honest offline answers | NEW P1: global search screen (logic already exists); P3: proposals shown as cards to apply, with undo |
| Guide | AI Q&A and day planner with preview, cache, economy mode, your own key | NEW P3: optional AI reading of messy booking emails (preview first); apply plan to Plan with undo |

## More
| Tab | Have | To do |
|---|---|---|
| SOS | Calls, text my location, medical card, lost-passport steps | NEW P3: check-in timer (prepares a message only); lost-phone checklist |
| Expenses | Voice entry, receipt scan, splitting, settle-up, CSV | NEW P1: freeze the exchange rate at entry; per-person summary; daily view and daily budget; per-diem (a company daily allowance with optional limits for meals, transport and hotel, showing what is left today and flagging anything over the limit in the report); cash/card tag. P2: business report PDF. P3: price notebook (the prices you were quoted and paid for taxis, SIM cards and meals, so you can judge the next quote; your own data only) |
| Insights | Charts, budget | NEW P1: daily average vs budget |
| Currency | Converter, card/ATM/desk comparison | NEW P2: favourites multi-currency view, rate trend chart, freshness badge, widget |
| Safety | Contacts, backup and check, reminder check, crash report, PINs | NEW P1: automatic weekly local snapshot and a snapshot before restore or wipe |
| Privacy | Protection score, storage | NEW P1: storage manager (per-pack, delete) |
| Vault | Encrypted passwords | NEW P2: clipboard auto-clear |
| Settings | AI providers, limits, test message | none |
| NEW P1 | | My travels: days abroad per year, Schengen 90/180-day counter, country history, and a short note for each place you have been |

## Cross-cutting
- Stability: crash report and Android exit record HAVE; investigate the user's phone crashes (waiting for report).
- Verification: real-phone test round for Talk, camera, SMS, offline maps; verified destination facts (25 chosen countries first).
- Not building: accounts, sharing servers, real-time collaboration, plugins, booking marketplace, loyalty points, social feed, cloud speech.

---
## Batch A status (v0.7 in progress, 2026-11-26)
Verified on the emulator (not on a real phone): Packing list + Before-you-leave (Trip > Packing), Weather card (Trip > Ready, live Open-Meteo call), Taxi card screen (Trip > Taxi), My travels (More > Travels, auto-logged country), global Search (AI > Search), Safety copies (More > Safety: automatic, manual, restore), Expenses: Cash/Card tag, daily totals, per-person share, daily allowance setting.
Unit-tested only: frozen exchange rate, per-person/per-day maths, allowance rules, Schengen 90/180 count, stay auto-log rules, CSV columns.
Not verified: Taxi card translation into the local language (needs the language pack), allowance over-limit display, Insights cash/card line, migration 10 to 11 on an upgraded install (fresh install only), everything on a real phone.
Not built yet from Batch A: Privacy storage manager link, assistant intents for taxi/packing/travels.

## Batch A finished + Batch B part 1 (v0.7, 2026-11-26)
Batch A complete: Privacy storage screen now shows "Safety copies" and can delete them and the saved weather; assistant understands taxi / packing / travels questions (unit-tested).
Batch B done so far (emulator-checked unless noted):
- Clients: search, tag filter, tags field, export vCard / CSV (share sheet), "Add to phone" contact insert. (Export/Add-to-phone open other apps: not exercised past the button.)
- Meetings: link a client when planning; "Prep card" with their details, last notes and later plans.
- Docs: trash with 30-day auto-empty and Restore; visa wallet with days left; new "Loyalty card" type. (Share-to-import not built.)
- Plan: export to calendar (.ics, 15-minute alert). Already grouped by day. (Leave-by and PDF not built.)
- Chat: search, day headings, export to text. Unit-tested + compiled; not looked at on screen. Default keep-time is still 7 days: changing it to 1 would silently delete 6 days of saved chat for current installs, so left for you to choose.
- Vault: Copy button that clears the clipboard after 30 s if nothing else was copied. Compiled only.
Still to do in Batch B: Talk (price helper, save to meeting/client notes), Docs share-to-import, Maps "around my hotel" pack, Back (GPX export, widget), Currency (favourites, trend, freshness badge, widget), Nearby (tap map for Wikipedia, transport links), world clock, plan-from-real-places, leave-by, trip PDF.

## Batch B part 2 (v0.7, 2026-11-26)
Checked on the emulator: Currency saved pairs + freshness badge ("Rates up to date"); trend text appears after a few days of saved rates (needs days of real use). Time: "Other cities" world clock (Tokyo showed the right +3.5 h).
Compiled + unit-tested only: Back > Export GPX (opens the share sheet), Talk/Chat price lines ("about X USD" under what they say, needs saved rates and a different local currency).
Device suite: 72 tests, 0 failures, 2 skipped (by design). It caught a real bug (decoy database failed to open after the schema change); fixed.
Release APKs rebuilt (0.7): not yet smoke-tested as release builds, not installed on a real phone.
Still to do: Talk save-to-notes, Docs share-to-import, Maps "around my hotel", Back widget, Currency widget, Nearby (Wikipedia, transport links), plan-from-real-places, leave-by, trip PDF, Batch C.

## Batch B part 3 (v0.7, 2026-11-26)
Checked on the emulator: Docs share-to-import (a picture shared from another app opens Docs with it attached and a prompt; nothing saved until you tap Save; ignored in the decoy). Tested with a file link, not a real content:// share from a gallery app. Trip sheet PDF (Trip > Ready): file is created, valid PDF structure, 1 page; the page's look was not viewed (no PDF renderer here) and it was not opened in a PDF reader.
Unit-tested + compiled only: Talk "Note" button saves a line into the notes of the meeting that is on now (starts within the last 3 h or next 12 h).
Already existed: "Around my hotel" offline map (Maps, 2 km around a saved place).
Not built: Back widget, Currency widget (need a home-screen widget; separate work), Nearby Wikipedia + transport links, plan-from-real-places, leave-by (events have no location).

## Batch B finished (v0.7, 2026-11-26)
Checked on the emulator: Nearby "Worth knowing nearby" (live Wikipedia notes for San Francisco, closest first, saved for offline); Plan with a place: pick a saved place, card shows "At <place>" and "Leave by ...: about 21 min by taxi or local transport, plus 10 min to spare" (matches the hand calculation; no live traffic, said on screen); tapping a widget's open action lands on the Back screen.
Device-tested: upgrade from a database at version 10 (with data) through the real migrations to version 12: Room accepts it, old rows kept, new tables and columns work. Both widgets are registered with the system and their layouts draw correctly.
Not seen: the widgets actually placed on a home screen (not done on the emulator), "Public transport there" link opening Maps, Wikipedia note opening the article.
Database is now version 12 (plans can store a place). Calendar export now includes the place.
Batch B is complete. Next would be Batch C (AI cards with undo, AI booking parse, SOS check-in timer, price notebook, private Talk mode, trip PDF notes, verify Essentials/Intel facts).

## Live verification of the RELEASE build (0.7), emulator, 2026-11-26
Installed TravelMate-universal.apk, set an emulator screen lock, went through the real unlock prompt.
WORKED (live, release build): unlock via system PIN; every one of the 31 screens opens with no crash (Home; Translate: Speak/Talk/Chat/Phrases/Camera/Languages; AI: Assistant/Search/Guide; Trip: Ready/Packing/Taxi/Back/Nearby/Plan/Meetings/Clients/Maps/Docs/Essentials/Time/Intel; More: SOS/Expenses/Insights/Currency/Travels/Safety/Privacy/Vault/Settings).
Actions that worked: add expense (title kept, cash tag, daily total), Insights totals + cash/card, packing list, weather forecast (live), Docs add, Clients add + search + export (share sheet opens), Plan add + export, Meetings with linked client + prep card, Vault save, Taxi card + big card, Back save hotel, Currency saved pair + trend text, Search, Assistant answer, language pack download (Spanish, ~2 min, 43 MB), live translation (typed sentence -> Spanish), Phrases translate, Camera typed text translate, Chat log, Talk screen renders, Safety copies (auto + manual), restore old copy (data gone) then restore newer copy (34 items back), data survives kill + relaunch, trip sheet PDF opens share sheet, Privacy storage incl. "Safety copies", Intel "Update holidays", app PIN set, wrong PIN rejected, duress PIN opens decoy (fake data, 4 tabs, real data hidden), real PIN opens real data.
FOUND AND FIXED during this pass: (1) Nearby places failed: two of the three free places servers time out; added overpass.openstreetmap.fr first, honest error text; retest: 250 places saved. (2) Exchange-rate refresh trusted an overdue "next update" time and would re-download on every tap; now waits at least an hour. (3) Earlier: decoy database failed to open after schema change (device suite caught it); fixed.
OBSERVED: right after a fresh install, the first launch on the (2 GB, swapping) emulator showed a "not responding" dialog once; every later launch took 2-3 s with smooth frames (median 20 ms). Not reproduced after.
NOT TESTED (cannot be on an emulator or needs your accounts): real microphone / speech recognition / offline speech models, camera photo scanning (receipts, cards, signs), SMS "tell someone where I am", taxi card in a foreign language (emulator is in the US), real GPS walking trail, offline map download and offline display, backup file create/restore through the file picker, widgets placed on a home screen, AI features (need your own key), notifications/reminders firing at the set time, battery/Doze behaviour, real-phone speed and memory.

## Crash from the user's phone, fixed (v0.7.1, code 8, 2026-11-26)
Phone report (OnePlus GM1901, Android 12, v0.7): IllegalArgumentException: Key "1" was already used (a list screen). Cause: Trip > Maps listed saved places and saved offline map areas in ONE list, both keyed by their raw number (places 1,2,3... and map areas 1,2,3...). A hotel place (1) plus an "Around my hotel" map area (1) = crash on opening Maps. The same bug is in v0.6, so it was very likely the earlier "phone crashing" report.
Reproduced on the emulator (hotel place + saved area, open Maps -> exact same exception), fixed by prefixing the keys ("pin<id>", "area<id>"), re-verified: the same data now opens Maps normally. Also made the Phrases favourites list de-duplicate. Other lists were audited: no other screen mixes two lists keyed by raw numbers.

## One design across every page (v0.7.2, 2026-11-26)
Request: every tab and page should follow the Home dashboard's design so the app looks like one product.
Done: shared building blocks in ui/theme (ScreenHeader = the Home teal gradient as a compact header with a round icon, title and one-line purpose; SectionTitle; HintText; PageIcons = one icon per page). Every page now starts with that header (all Translate, AI, Trip and More pages), forms and lists sit in the same rounded white AppCards, spacing between blocks is 12 dp everywhere, hints use one quiet style. Pages that were plain fields on a bare background (Expenses, Docs, Vault, Languages, Currency, Safety, My travels, Taxi, Packing, Maps) now use cards like Home.
Checked on the emulator (debug build): screenshots of all 32 screens before and after, light mode, plus Home / Expenses / Documents in dark mode; no crashes while visiting every screen.
Not changed on purpose: Home keeps its larger greeting header (it is the dashboard); the top tab row and bottom bar are shared already.
Not checked: the redesign on a real phone, the release (shrunk) build visually, accessibility with large text.

## Second phone crash, fixed (v0.7.3, code 10, 2026-11-26)
Phone report (v0.7.2): IndexOutOfBoundsException "Index 4 (and 8) out of bounds for length 3", three times in 80 seconds. The release mapping file showed the crashing code was Material's tab-row indicator (ScrollableTabRow), the strip of sub-tabs at the top. It read the selected tab number from the group you came from (4 = Trip > Nearby, 8 = More > Settings) in a list sized for the group you arrived in (the AI group has 3 tabs). Triggers: any button that jumps from an AI page straight to a deep tab, e.g. Assistant "Show vegetarian places" (opens Trip > Nearby, 4th tab) and Guide "Open Settings" (opens More > Settings, 9th tab). Tapping the bottom bar never triggers it (it always resets to the first sub-tab), which is why my first stress test did not crash.
Reproduced on the emulator with the exact 0.7.2 APK (same exception), fixed by giving each group its own tab bar and an indicator that checks its index, and re-verified on the fixed release build: both jumps now land correctly with no crash.

## Ten improvements (v0.8.0, code 11, 2026-11-27)
- Dashboard: greeting, HERE clock and HOME clock, 12/24 h follows the phone; "Set home" dialog; travel mode as icons at the top; search icon on the dashboard.
- Translate: Speak (continuous listening with the foreground service, live translation box), Chat = Type / Phrases / History in one place; Phrases tab removed.
- AI: only Assistant and Guide. Trip: Taxi tab removed (taxi card lives inside Back). More: grouped menu (Money, Papers and travel info, Safety, App).
- In-app directions (Maps): route asked once online (routing.openstreetmap.de), saved, drawn as a line, followed by GPS offline with spoken steps. Organic Maps cannot be embedded, so this replaces it. A new route cannot be worked out offline.
- Verified: 288 unit tests; emulator: dashboard, tabs, More menu, route request/saving/restart. NOT verified: real GPS following, spoken steps, microphone/background listening, the drawn line on a long route.

## Four features (v0.8.1, code 12, 2026-11-27)
- Safety check-in (More > SOS): on/off switch; length 15 min to 24 h (quick chips or - / + stepper, remembered); optional repeat (tapping I'm okay starts the next period); I'm okay / +1 hour / Stop. Notification at the deadline and again 15 min later; opens SOS where one tap prepares the text with the last known position. The app cannot send the text itself and cannot act if the phone is lost, off or has no signal. Uses WorkManager like plan reminders (can be a few minutes late). Only the deadline and contact number are kept in the app's private settings.
- Lost-phone checklist (More > SOS): on/off switch, 7 steps and 5 tick-off preparation items.
- Facts check: tipping advice cross-checked 2026-11-27 against Wikipedia's list of tipping customs for 13 countries (India, Turkey, Pakistan corrected); the other 25 stay "Not verified". Plugs/voltage could NOT be checked against IEC (site blocks automated access). Regional-only and duplicate public holidays are no longer shown.
- Expense report (Expenses): period (7 days, 30 days, this month, everything), business only or all, PDF or CSV, totals in the home currency, formula-safe CSV. No receipt photos are kept by the app.
- Plan: Directions button per item with a place; leave-by uses a saved real route that starts at the hotel and ends at the place, otherwise the straight-line estimate.
- Verified: 300+ unit tests; device suite 77 tests (0 failures, 2 skipped by design) plus 3 check-in/report device tests; emulator: SOS check-in start, stepper, switch. NOT verified: the notification appearing on a real phone while the screen is off, the text message send, expense report and plan screens on screen, real-phone timing.

## 100 situations test round (v0.8.2, code 13, 2026-11-27)
Full list with results in QA_SCENARIOS.md: 101 situations tested (89 automatic logic tests, 5 on the emulated phone, 7 by hand on the emulator) and 4 analysed only. 19 real bugs found and fixed, among them: a huge typed amount crashed the app; "raj" and "Raj" were two people in "who pays whom"; "12,50" read as 1250 in the converter; a spoken "room 302 cost 500 dollars" took 302; "Combo 2 120,000" read as 2,120,000; very long routes were stored in full (now at most 1,500 points); chat search ignored accents; Business/Translate labels broke at 160% text size; 15-minute time-zone gaps showed as "0.3 h"; "1000 m" and "59' 60.0"" displays.
Known limits (not bugs): round-trip routes cannot tell start from arrival; spoken amounts in words ("five") are not understood; new routes need internet; tipping for 25 of 38 countries and all plug/voltage data are not checked against official sources; the check-in cannot send the text by itself.
Not testable here (needs a real phone): microphone, camera, SMS sending, GPS in motion, battery-saver notification delays, widgets, lock timing.

## Three improvements (v0.8.2, code 13, 2026-11-27)
- Backup reminder: a daily background check posts one gentle notification when there is data worth saving and (no backup after the first 7 days, or the last backup is over 14 days old); never more than once a week; switch in More > Backup and security; says nothing about what is stored; tapping it opens Backup and security.
- Spoken amounts in words: "twenty five thousand dong", "a hundred baht", "one hundred and twenty" are read like digits (English). "five five" and "five and ten" stay two numbers; digits followed by a big word ("2 million") are left alone.
- Follow me guards: stops by itself after 10 minutes standing still (within 25 m); at 15% battery the screen may turn off (voice continues); at 5% it stops following. Charging never triggers it.
- Verified: 416 unit tests; device tests for the reminder; emulator: following with a saved route, fake battery 10% and 4%. See the "standing still" result in the final report.

## More situations (v0.8.2, round 2 and 3, 2026-11-27)
See QA_SCENARIOS.md (138 situations tested in all). Fixed: assistant phrases (stolen/robbed variants, medical, danger, lost; whole-word matching), phone numbers and line breaks in the contacts export, polar map boxes, damaged saved routes, plan times like "2:30pm", the backup now carries trip settings (home, trip kind, allowance, clocks, currency pairs, check-in choices), a once-a-week backup reminder, Follow me stops after 10 minutes standing still (a real wiring bug found on the emulator) and when the battery is low, "Business only" report explains an empty result, tick boxes respond to a tap on their words.

## Travelling together, Stage 1 (v0.9.0, code 14, 2026-11-27)
No server, no accounts. More > Travelling together: **My details** (name required for groups, phone and email optional, a random unique ID such as TM-4YXP-ZKWT-TP7K made once and never changed; kept in the encrypted database and the backup) and **Travel group**.
- Groups: small (up to 12) or large (up to 50). The creator is the leader. Join by QR code (Google's code scanner, no camera permission) or by pasting the invitation text. The invitation carries the group's secret key.
- Shared expenses: anyone adds expenses (paid by, shared by, currency); only the owner edits or deletes their own entries (enforced when phones merge too). "Who pays whom" counts families or rooms as one unit and every phone shows the same answer. People are always matched by ID, never by name.
- People: family or room name, optional phone number shared with that group only by ticking, "heard from" times, leader can remove someone. Notices: the leader posts announcements and meeting points (with an optional pinned position and a Directions button).
- Sharing: "Send my update" makes a small file encrypted with the group's key (AES-256-GCM, tamper-proof) to send over WhatsApp or any app; "Open a friend's update" merges it. Merging is safe in any order and any number of times; malformed or hostile entries are dropped. Phones also relay what they know, so updates reach everyone.
- Group options: leave (this phone only); the leader can start a new group code (people and expenses carry over, the old code stops working).
- Backup version 7 carries the ID, groups (with keys, inside the encrypted file), people, expenses and notices; older backups still restore.
- Limits: no live tracking and no automatic sync (that needs a server: Stage 3); entries are not individually signed, so a malicious member who has the group key could forge an update time; the group key in an invitation lets anyone with it join and read; not available for iPhones. Roll call, "someone is missing", group check-in and nearby sync are the next steps.
- Verified: 469 unit tests (21 group logic tests incl. a full group of 50 with 4,000 expenses, merge order, hostile files); 7 two-phone tests on the emulated phone (join, share, edit-only-own, leader powers, new code, leave, backup restore); screens checked on the emulator (details, group, invitation QR, expense). NOT verified: scanning a QR code with a camera, sharing the file through a real WhatsApp, several real phones.

## Travelling together, Stage 2a: Sync nearby (v0.9.1, code 15, 2026-11-27)
In a group: **Sync nearby** swaps the group's encrypted update directly with friends' phones close by, over Bluetooth and Wi-Fi, with no internet (Google Nearby Connections, play-services-nearby). Both people open Sync nearby in the same group. Phones recognise each other by a short code made from the group ID; of any two phones exactly one (the smaller unique ID) starts the connection; each sends its update as a file and opens the other's with the same safe merge as the WhatsApp file. A stranger who connects reads nothing (everything is encrypted with the group key). It keeps the screen on while searching and stops by itself after five minutes or when you leave the screen. The file route stays as a backup. Asks the Android "Nearby devices" permission (and location on Android 12 and older, as Android requires for Bluetooth scanning). The privacy page lists it.
- Verified: 475 unit tests (rules: group tag, who initiates, permissions by Android version, error sentences); on the emulator: the permission prompt, the search starting, Stop, restart, leaving the screen, no crash. NOT verified: an actual exchange between two real phones (an emulator has no Bluetooth and a single emulator has nobody to meet), range, battery use, hotel/public Wi-Fi.
- Next: roll call, "someone is missing", group check-in. iOS: a separate app (Swift), to be planned after this.
