# Trip tab: walkthrough, changes, checklist (Android, 2026-12-08)

Branch `android/tab-trip` (from `ios-integration`). Owner's goal: maximum benefit, no confusion, easy to use and understand without explanation, fast interface. Screenshots: `docs/tabs/trip/` (540 px wide copies of real emulator screens). iPhone changes are listed in `docs/PARITY.md` (section "Trip tab pass"); no iOS file was touched; no golden vector (`docs/ios/*.json`) changed. Nothing was removed: things were moved, merged in presentation, renamed or hidden under "More".

How it was tested: one headless private AVD `trp` (copy of the `ex` settings, port 5720, fresh `-wipe-data`), debug build `-PtestIdSuffix=.tr -Pwithx86`, `--ez tm_skip_lock true`, mock GPS Hanoi with `adb emu geo fix`. Phone clock zone is Asia/Kolkata (UTC+5:30), the trip is in Vietnam (UTC+7), so destination time and phone time differ by 1 h 30 min on purpose. `:app:testDebugUnitTest` is green (new `TripTabTest`).

## 1. First-time-user walkthrough (before the changes)

Taps are counted from Home. Trip is a bottom tab (1 tap from anywhere).

| # | Job | Taps from Home | What happened | Unclear words / dead ends / slow |
|---|---|---|---|---|
| 1 | Start a trip in under 30 s | Trip, Start a trip = 2, then name, Country (dropdown), First day, Last day, Save = about 8 taps and 10 s of typing | Works. Defaults: active, 1 adult, leisure. Date pickers are the system ones | Country is a 40-item dropdown with no search (Vietnam is the last one; 4 swipes). Page header says "My trips" while the card says "New trip". Last day is set equal to the first day automatically (good) |
| 2 | Add a flight or hotel to the plan | Trip, My plan, Add activity = 3, then type chip, What, Day, time, Save | Works, reminder 15 min before by default | **Start time box opened with a suggested time and typed digits were appended to it ("21:00" + "1530" = "21:001530")**. Suggested time came from the PHONE clock though the form says times are in the destination zone. At 23:30 the suggestion was 00:00 of the same (past) day. Form is long (13 sections) but the order is sensible |
| 3 | Get a reminder | Included in 2 | "You will be reminded: 15 min before." Notification permission asked after the first save with a date | "Calcutta" shown for the phone zone (old zone name; cosmetic) |
| 4 | Store passport / ticket / insurance | Trip, Documents, Add a document = 3 | Types as chips, scan a ticket, attach photo or PDF, encrypted | Expiry label said only "e.g. 2029-03-15" (which way round?). A passport saved with no expiry date was reported by Ready to go? as "No passport saved." (wrong). Wallet lock needs a phone screen lock, otherwise says so plainly (good) |
| 5 | See "am I ready" | Trip dashboard hero "View checklist" = 2 | Hero percent, Ready tile, Ready page all show one number (same check list) | The download question ("Get ready for <trip>, 45 MB") was a SEPARATE card on the dashboard and on Home, with its own page; the dashboard also computed its own readiness input that the shared list ignores (wasted IO) |
| 6 | Pack | Trip, Packing, Suggest my list = 3 | 23 items, weights, templates | Mentions "open Weather once online" (Weather is on the Ready page) |
| 7 | Get to the hotel | Trip, gold Take me back = 2 | Works with GPS only | The arrow and distance were BELOW the hotel card (address, call, taxi, map status, share, edit), a lost person had to scroll first. Seven buttons, "Breadcrumb trail" style card, Where I am and the on/off switch all on one long page |
| 8 | Find hotel or flight prices | Trip, Flights and hotels = 2 | Page opens, boxes, tick list | Offline: no word that prices and sites need internet |
| 9 | Share or import a trip | Trip, My trips = 2; Share details / Export PDF / .ics under "More" on each trip; Import card on top | Works | Not changed |
| 10 | After the trip | Trip dashboard of a finished trip | Showed the same page as during the trip: readiness percent for a trip that is over, "Take me back" gold, no next step | No obvious next action. The Free up storage card only exists on Home and in Offline Center |

States looked at: no trip (screen 01), upcoming (18), active (05), finished (19), offline (every screen: the emulator has no internet, the offline banner shows throughout, airplane mode confirmed in section 3), no location permission (code path: Take me back "Location needed" card, unchanged), large font (section 3).

## 2. What changed (before / after)

| Area | Before | After |
|---|---|---|
| Trip dashboard, ONE next action | The gold "Take me back to my hotel" button was always the primary button, whatever the phase | Before the trip: gold **Get ready for this trip** (opens the Ready page), then outline "Take me back" and "Way back (map)". On the trip: gold **Take me back to my hotel**, then "Next up" (only when something is planned) and **Today's plan** ABOVE the tiles. After: free-up card (when there is one), gold **Start a new trip**. No trip: gold **Start a trip** (the outline "Take me back" below it). Same phase rule as Home (`TripPhase.of`) |
| "Am I ready / get ready" | Dashboard hero (percent), a separate "Get ready for <trip>" download card on Trip and Home, Ready page, Offline Center | One page: **Ready to go?** now holds the percent, the one "Get ready for this trip" download button (only when something is missing) and the checklist. The separate card was removed from the Trip dashboard (Home still shows it; proposal 2). The dashboard no longer gathers its own readiness input |
| Plan form start time | Appended typed digits to the suggestion; suggestion on the phone clock; 23:30 gave a time in the past | Tapping selects the box, typing replaces; "1530" becomes 15:30; default = next full hour on the clock the form shows (destination clock for a trip abroad), rolls to the next date after 23:00; another day than today starts at 09:00. New line: "Times are on the clock of your destination (Ho Chi Minh)." A typing bug found while testing (a copied text state lost fast keystrokes: "1530" became "130") was fixed too |
| Dashboard times | "Next up" and "Day by day" used the phone's zone while My plan showed destination time: a 15:30 dinner showed 14:00 on the dashboard | Dashboard uses the trip's country zone like My plan (both pages now agree), and says "(Ho Chi Minh time)" when it differs from the phone |
| Passport check wording | "No passport saved. Add it in Documents with its expiry date." also when a passport WITHOUT expiry existed | "Your passport is saved, but it has no expiry date. Open it in Documents and add the date." plus a "Passport needs its expiry date" card with "Add the date" on Documents |
| Documents expiry field | "Expiry date, e.g. 2029-03-15" | "Expiry date, year-month-day, e.g. 2029-03-15" and "You get a reminder before it runs out. Leave it empty if there is no date." |
| Take me back | Hotel card first, arrow and distance below, breadcrumb, Where I am, on/off switch all open | Arrow + distance first; then the hotel card (map pin status, directions, Show to taxi driver, call, share); then one "More: steps I walked, where I am, turn off" button for the rest. OFF state still shows at the top. Wording "distance below" fixed ("at the top of this page") |
| Hero card | "ACTIVE TRIP" with no status before the trip starts; readiness percent shown for a finished trip | "ACTIVE TRIP · STARTS IN 12 DAYS", "FINISHED TRIP · ENDED" and no readiness box once the trip is over |
| Flights and hotels offline | no word | "You are offline. Prices and the travel sites need internet. Your search is kept..." |

## 3. Bugs

1. Plan start time field appended typed digits to the suggestion: FIXED (unit test `typingReplacesTheSuggestedTime`, verified on the emulator: tap, type 1530, shows 15:30).
2. Default plan time used the phone clock, read as destination time, and could be in the past after 23:00: FIXED (`PlanLogic.defaultStart`, tested for Paris, Ho Chi Minh, midnight roll-over, future day).
3. Dashboard "Next up" and "Day by day" used a different time zone than My plan: FIXED (verified on the emulator).
4. "No passport saved" shown for a passport with no expiry: FIXED (`ReadyFacts.hasPassportDoc`, tested). Home's own readiness list (`RealLife.kt`, "Passport valid for 6+ months") keeps the old words (not part of this tab).
5. Dashboard computed a readiness input nobody used (extra database reads on every refresh): REMOVED.
6. Wording "compass arrow and distance below" wrong after the reorder: FIXED.
7. Readiness percent shown for a finished trip: hidden.
8. NOT fixed, cosmetic: the phone zone is shown as "Calcutta" (zone id `Asia/Calcutta`); Country picker is a long list without search (proposal 3); Home's Next up line was not checked for the zone issue (Home is not this tab).

## 4. Final checklist per screen

| Screen | Result | Notes |
|---|---|---|
| Trip dashboard, no trip | Pass | one gold "Start a trip", import, tool list |
| Trip dashboard, before / on / after | Fixed | phase-aware main action; screens 05, 18, 19 |
| Start a trip form | Improve | 8 taps; Country dropdown has no search (proposal 3) |
| My plan, plan form | Fixed, Improve | time field and clocks fixed. Improve: 13 sections in one form (type, what, day, time, length, clock, repeat, reminders, place, leave alert, booking, files, notes); a "More options" fold would shorten it (proposal 4) |
| Documents | Fixed | expiry hint, passport-without-expiry card. Wallet lock unchanged |
| Ready to go? | Fixed | one place for percent, download button, checklist; weather and trip sheet stay at the bottom |
| Get ready (download page) | Pass | not changed; reached from the button on Ready |
| Packing and to-do | Pass | |
| My trips (saved, share, import) | Pass | not changed |
| Take me back | Fixed | arrow first, More fold |
| Hotel (inside Take me back), Way back | Pass | Way back needs a hotel pin and a saved map (KNOWN-LIMITS) |
| Free up storage card | Pass | shown on the finished-trip dashboard when downloads exist; unchanged logic |
| Flights and hotels | Fixed | offline line. Live prices need internet and engine (COMPARE-LIVE.md): not tested here |
| Emergency kit entry, Weather tile | Pass | tile unchanged (opens Ready where the weather card is) |

## 5. Proposals for the owner (NOT done)

1. Home still shows its own "Get ready for <trip>" card. Before: card on Home and (now only) on the Ready page. After: remove it from Home and let the Home trip hero say "Ready 11%, tap to get ready" (it already opens the trip). Needs the Home tab owner.
2. **DONE 2026-12-08 (branch android/proposals-2).** Ready to go?, Get ready and Offline Center "Suggested for my trip" are one page. The Ready to go? page now holds the percentage, then the whole Get ready part (what will be saved with sizes, optional speech packs, Wi-Fi only, the one download button, progress, finished view with Try again), then the checklist groups. The old Get ready page and every link to it (notification, Home card, shortcuts, More menu entry) open the Ready to go? page. The Offline Center keeps its storage list and per-kind buttons, but its "Suggested for my trip" block and the extra "one button" row are replaced by one short card "Ready for my trip" with the button Open Ready to go?. The download progress shows as "Saved so far: N%" so the only big percentage is the readiness one.
3. **DONE 2026-12-08.** Country picker (every place that uses it: trip form, Essentials, Ready, My trips, Home setup) opens a list with a search box (accents and case ignored, name or two-letter code, names that start with the text first). With nothing typed, the last five countries picked come first, then common ones (US, UK, France, Germany, Italy, Spain, Japan, Thailand, India, UAE, Australia, Canada, Mexico, Turkiye, Singapore), then the rest A to Z. "Countries near my trip" was not built.
4. **DONE 2026-12-08.** Plan form: short part first (Type, What, Day, Starts/Ends, Length, time zone, Place) then one button "More options: repeat, reminders, booking, notes" holding Repeat, Reminders (with custom), leave alert, Booking (confirmation, linked documents, files) and Notes. Nothing removed. The fold opens by itself when editing an activity that already uses any of them, and shows a one-line "Set in More options: ..." when closed. Place stayed in the short part (it is the "where").
5. NOT approved, not done: Dashboard tiles: 9 tiles. Weather tile and Ready tile open the same page. Suggest replacing the Weather tile with "Way back" in the before and after phases, or dropping it.

## 6. Not verified

- Live flight and hotel prices (no engine, no internet in the emulator).
- Real GPS accuracy, compass: only mock fixes.
- Notification delivery of a reminder at its time (permission granted, reminder created and listed; the 15-minute alarm itself not waited for).
- Free up storage card with real downloaded packs (no packs were downloaded: the emulator has no internet).
- Large font and RTL: see the screenshot index for what was captured.
- iPhone: not touched, not built.

## 7. Screenshot index (`docs/tabs/trip/`)

01 no trip | 02 start form | 03 date picker | 04 form filled | 05 on the trip (top: Take me back gold, Next up, Today's plan) | 05b tiles | 06 plan form (default time on the destination clock: 21:00 at 20:57 Ho Chi Minh) | 08 plan saved | 09 add document | 10 passport without expiry card | 11 Ready to go? with the Get ready button and the passport sentence | 12 to 14 Take me back (arrow first, hotel card, More open) | 15, 16 packing | 17 Flights and hotels | 18 before the trip (gold Get ready) | 19 finished trip (gold Start a new trip, no readiness box) | 20 to 22 airplane mode (dashboard with "15:30 (Ho Chi Minh time)", Flights and hotels offline line, Ready) | 23 large text 1.6.

Verified on the emulator: typing "1530" into the start box gives 15:30; at 23:42 destination time the suggested start was 00:00 of the NEXT day; the dinner saved at 15:30 destination time shows as 15:30 (Ho Chi Minh time) on the dashboard and as 03:30 PM in My plan (earlier it showed 14:00 on the dashboard).
