# Home tab: walkthrough, changes, checklist (Android, 2026-12-08)

Branch `android/tab-home` (from `ios-integration`). Owner's goal: maximum benefit, no confusion, easy to use and understand without explanation, fast interface. Screenshots: `docs/tabs/home/` (540 px wide copies of real emulator screens, 2.9 MB). iPhone changes are in `docs/PARITY.md` (section "Home tab pass"); no iOS file was touched; no golden vector (`docs/ios/*.json`) changed. Nothing was removed: things were moved, merged in presentation, renamed or hidden.

How it was tested: one headless private AVD `hm` (fresh `-wipe-data`, port 5740, 2 GB RAM, software GPU), debug build `-PtestIdSuffix=.hm -Pwithx86`, `--ez tm_skip_lock true`. Trips were written into the `tm_trips` settings file with dates around today (2026-12-08) to get the four phases. The phone has no internet (offline banner state throughout; Wi-Fi and data were also switched off with `svc`). Phone zone is Asia/Kolkata. `:app:testDebugUnitTest` result is in the final checklist.

## 1. First-time-user walkthrough (before the changes)

What a user saw in the first 5 seconds, from code and the earlier screens:

| Phase | Top of Home (before) | Problem |
|---|---|---|
| No trip | Greeting + two clocks (HERE, and "HOME / Set home / Tap to save"), then a "Get ready" card only if a trip existed (so none), "No trip yet, Start a trip" hero, tiles: **Start a trip**, Ready to go?, Flights and hotels, Documents, Maps, Language packs, Packing, Currency | The most common first job, translating, had no tile (only the bottom tab). "Start a trip" appeared twice (hero and tile). "Ready to go?", "Packing" mean nothing without a trip. "Tap to save" with no value. Today card said "Start a trip and your day shows here" with a second Start a trip button |
| Before the trip | A separate "Get ready for <trip>" card ABOVE the trip hero (download button), hero with percent but no button, tiles start with "Start a trip" although a trip exists | Two cards answered "am I ready?"; the hero did not say what to do |
| On the trip | Get ready card (if something was missing) above the hero, hero (no button), tiles, Today, Ready to go (4 red warnings on a new phone), Safety | The primary action (Take me back) was only a tile among 8; a wall of warnings |
| After the trip | Hero with "Ready 5%" for a trip that is over, tiles incl. "Start a trip", Today card "Nothing planned yet" for a finished trip | Empty and meaningless cards, no obvious next step |

The 10 jobs, taps counted from Home (after the changes in brackets when different):

| # | Job | Taps | Notes |
|---|---|---|---|
| 1 | Start a trip | 1 (hero gold button, no trip) | form opens directly (`TripUi.startForm`) |
| 2 | Translate now | 1 tile "Translate speech" (first tile with no trip, and on the trip); Translate tab is also 1 tap | before this pass: no tile with no trip |
| 3 | Get to hotel | 1 (on the trip: gold hero button, plus the "Take me back" tile) | needs a saved hotel, otherwise the page asks for one |
| 4 | Call for help | 2 (SOS pill in the top bar, then Call) or Safety card Call button, 1 tap + system dialer | four entrances, all kept |
| 5 | Add an expense | 1 tile "Add expense" on the trip (opens the Add form with the cursor in the amount) | tile is not in the no-trip set: use Money tab (1 tap) |
| 6 | See today's plan | 0 (Today card, on the trip) or 1 ("My plan" tile) | |
| 7 | Find a document | 1 ("Documents" tile in every set except on-the-trip; there Search "passport" = 3 taps incl. typing, or Trip, Documents = 2) | Search now finds the page by what you want to do |
| 8 | Weather / currency | Currency tile 1 tap. Weather: tile "Weather" exists in the catalogue (Edit shortcuts) but is in no default set; Search "weather" opens it (3 taps). Home Today shows the saved forecast line when one was fetched | proposal 3 |
| 9 | Get ready | 1: gold "Get ready for this trip" on the hero opens the Ready page, which holds the download button | |
| 10 | Find flight / hotel prices | 1 tile "Flights and hotels" (no trip and before sets), else Search "flight" (3 taps) or Trip, Flights and hotels (2) | |

States looked at: new user (screens 01), customised user (saved tile/card choices are never touched, see tests), offline (every screen; also airplane-style: Wi-Fi and data switched off, Home unchanged), large font 1.6 (screen 07), decoy (code: `DecoyHome` is a separate small screen, untouched; Search hides trips in decoy), no location permission (Near me card text unchanged and hidden by default).

Speed (debug build, software-rendered emulator with another Gradle build and other emulators running, so absolute numbers are pessimistic): first launch after wipe including the one-time encrypted database creation and Welcome screen 6.7 s; later cold starts `am start -W` TotalTime 2.7 to 3.5 s; the first cold start after a reinstall 7.5 to 8.2 s (dex verification). `dumpsys meminfo` on Home with a trip: TOTAL PSS 228 MB, Java heap 33 MB, native heap 15 MB (debug build, includes the software GL buffers, so not comparable to the older 53.8 MB figure which was a release build on a phone). No release build or real phone was measured.

## 2. What changed (before / after)

| Area | Before | After |
|---|---|---|
| Trip hero: the ONE gold button | none (whole card was a tap target) | Before the trip: **Get ready for this trip** (opens Ready; no button once 100% ready). On the trip: **Take me back to my hotel**. After: **Start a new trip**. No trip: **Start a trip**. Same rule as the Trip tab. Readiness bar hidden once the trip is over. No other gold button on Home |
| Duplicate "Get ready" card | Separate download card above the hero (also on the Ready page) | Removed from Home (owner approved in TRIP.md proposal 1). The hero leads to the Ready page, which holds the same card and button. The Ready page was not changed |
| Free up storage card | Above the hero | Directly under the hero, only appears when something can be freed (unchanged rules) |
| Tile sets | no trip: Start a trip, Ready to go?, Flights and hotels, Documents, Maps, Language packs, Packing, Currency. Before: same with Start a trip first. After: ...Start a trip | **No trip**: Translate speech, Camera translate, Phrases, Currency, Maps, Documents, Flights and hotels, Language packs. **Before** (trip exists): Ready to go?, Language packs, Packing, Documents, Flights and hotels, Currency, Maps, Translate speech. **After**: Expenses and report, Split a bill, Documents, My trips, Notes, Backup, Currency, Flights and hotels. On the trip unchanged. Saved choices are never changed. New `hasTrip` parameter |
| Today card | "Start a trip and your day shows here" with a second Start a trip button; "Nothing planned yet" after a finished trip | Only while a trip is active or coming; with a trip and nothing planned it keeps "Nothing planned yet" and "Add to my plan" |
| Clocks | HOME showed "Set home / Tap to save"; the gap ("1 h 30 min ahead of home") sat under HOME and read backwards; time in a large size | "HOME TIME / Add / time back home"; the gap sits under HERE ("you are ... ahead of home"); the date sits under HOME; time in a medium size |
| Greeting at large font | "Good evening," and the name or country cut off | Greeting and the date line may use two lines |
| Ready to go card | 4 warning rows plus ticks | Up to 3 problems with their one-tap fix, "N more to check" opens Ready, what is fine in one quiet line |
| Search | Only things you saved; keyboard not opened; trips not found | Keyboard opens at once; an empty box says what to type; pages by what you want to do (type "passport", "weather", "taxi", "split", "flight"... opens that page; `PageSearch`); saved trips are found; decoy never searches trips |
| Startup work | crash log file read and the system exit reasons asked on every redraw of Home | read once, off the main thread |

## 3. Bugs

1. Large font cut the greeting name and the country line: FIXED (screen 07).
2. The clock difference text under HOME read as if home was ahead: FIXED (moved under HERE).
3. Today card and Free up card on a finished trip, and "Ready 5%" for a trip that is over: fixed/hidden.
4. Crash log file and `ExitReasons` (a system call) ran on the main thread on every Home recomposition: FIXED.
5. Search could not find a trip, a page, or anything but stored data: improved (not a crash).
6. NOT fixed, cosmetic: in Places an image-less card shows a faint globe watermark behind the title ("Imperial City of Hue", screen 11); the phone locale on the emulator is US so the country line says United States (follows the SIM/locale, correct).

## 4. Final checklist per screen

| Screen | Result | Notes |
|---|---|---|
| Home, no trip | Pass | translate first, one gold Start a trip, screen 01 |
| Home, before trip | Pass | gold Get ready, screen 03 |
| Home, on trip | Pass | gold Take me back, tiles, Today, Ready, Safety, screens 02, 05 |
| Home, after trip | Pass | gold Start a new trip, no empty cards, screen 04 |
| Large font | Fixed | tiles go two per row, greeting wraps, screen 07 |
| Offline | Pass | nothing on Home needs internet |
| Search | Improved | screen 06 |
| Top bar (Search, SOS pill, Menu) | Pass | unchanged |
| Edit home / Edit shortcuts | Pass | quiet text buttons, not changed |
| Way back banner | Not checked | needs a saved hotel and map (see KNOWN-LIMITS) |
| Translate tabs row (Speak, Talk, Type, Camera + Phrases, History, Emergency) | Pass | screen 08, no visual bug |
| Maps header, More menu | Pass | screens 09, 10; the hotel bar was not seen (no hotel saved) |
| Places header | Pass with note | screen 11, the watermark note above |
| Money: expense form, converter | Pass | screens 12, 13 (converter keeps a fixed empty answer area above the pad by design) |
| Money: Split | Not captured | the tap missed (tab already changed); not looked at |
| First-run language question | Not seen | the first run showed only the name Welcome screen then Home; no language question appeared on this emulator |

## 5. Proposals for the owner (NOT done)

1. "Take me back" is now both the gold hero button and a tile on the trip. Dropping the tile on the trip would free a slot (for Weather). Cost: Family and Solo defaults put it first by habit.
2. Merge Ready to go (Home card), Offline readiness (hidden) and the hero percent into one "Ready" line, since the Ready page has them all.
3. Add Weather to the default tiles on the trip (today only Search or Edit shortcuts reach it, 3 taps).
4. Remove the second "Edit home" entry (the header icon without a word) and keep the text button at the bottom, or the other way round.
5. Cards under "More on Home" (Next up, Money today, Offline readiness, Near me, Trip style, This month, Tips) are hidden by default; Money today is the most wanted of them on the trip, consider showing it as one line under the hero.

## 6. Not verified

- Release build speed and memory on a real phone.
- The Way back banner, the hotel bar in Maps, the first-run language question, Split a bill (not captured), Free up card with real downloads.
- A trip with planned items in the Today card with times (no plan items were created; logic is unit tested).
- iPhone: not touched, not built.

## 7. Screenshot index (`docs/tabs/home/`)

01 no trip | 02 on the trip (top) | 03 before the trip | 04 after the trip | 05 on the trip (Ready, Safety, More on Home) | 06 Search "passport" | 07 large font | 08 Translate tabs | 09 Maps | 10 Maps More menu | 11 Places | 12 Money expense form | 13 Money converter

## 8. Done 2026-12-09 (branch `android/polish-1`): owner-approved proposals

- Proposal 4 DONE: only one "Edit home" entry. The header icon was removed; the labelled text button "Edit home: reorder or hide cards" at the bottom stays (less clutter at the top, and it has words).
- Proposal 3 DONE: Weather is a default tile on the trip (replaces "Food near me"; business replaces Currency; senior unchanged). Saved tile choices are never touched.
- Proposal 5 DONE: "Money today" shows as one tap-through line under the hero on the trip ("Spent today ..." or "Nothing spent yet"). The full card stays under "More on Home" and is not doubled if a saved layout shows it.
- Not done (still open): proposals 1 and 2 (drop the Take me back tile; merge Ready to go and the hero percent).
- Unit tests: `HomeDashboardTest` (tile sets), `HomeCardsTest.moneyLineUnderTheHeroOnlyOnTheTripAndNotTwice`. iPhone list: `docs/PARITY.md`, "Home proposals applied".
