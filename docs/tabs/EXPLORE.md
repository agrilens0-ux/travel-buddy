# Explore tab: walkthrough, changes, checklist (Android, 2026-12-08)

Branch `android/tab-explore` (from `ios-integration`). Owner's goal: maximum benefit, no confusion, easy to use and understand without explanation, fast interface. Screenshots: `docs/tabs/explore/` (540 px wide copies of real emulator screens, about 6 MB). iPhone changes are listed in `docs/PARITY.md` (section "Explore tab pass"); no iOS file was touched. The five sub-tabs (Maps, Nearby, Places, Guide, Planner) were kept.

How it was tested: one headless private AVD (copy of `tt` settings, own port 5710, fresh `-wipe-data`, debug build `-PtestIdSuffix=.ex -Pwithx86`, mock GPS Hanoi with `adb emu geo fix`), first-time path from a clean install, online, then airplane mode (Wi-Fi and data also off), then font scale 1.6. `:app:testDebugUnitTest` is green (new `ExploreTabTest`).

## 1. First-time-user walkthrough (before changes)

Taps are counted from Home. Explore is a bottom tab, so every sub-tab is 2 taps from Home (Explore, then the sub-tab; Maps is the default).

| # | Job | Taps from Home | What happened | Unclear words / dead ends / slow |
|---|---|---|---|---|
| 1 | Find a place near me | Explore, Nearby = 2, tap a category = 3, Update = 4 | Works when the free places server answers. With no GPS fix the page asks "Allow location" and waits | 17 equal-sized tiles (3 columns, 6 rows) before the Update button; Update button sits below the tiles, distance chips and list switch. "Near: My location Change" is clear |
| 2 | Find food | Nearby, Food (selected by default) = 2, Update = 3 | Food is the default category: good | Food was one of 17 small (11 sp) tiles |
| 3 | See where I am on a map | Explore = 1 (Maps default), My location = 2 | System location prompt only when My location is tapped (good). Map then zooms to me, blue dot | Map opened at world view (and was blank cream for several seconds) when no hotel and no earlier position |
| 4 | Save a map for offline | Maps, Offline Map = 2, then name + Download this area = 4 | Panel has the estimate, free space, mobile-data tick | The easiest button, "Save area around <hotel>", was the LAST thing in the panel; the main button needs a typed name first |
| 5 | Find my way back to the hotel | Home tile "Take me back", or Trip tab, or the Way back banner. In Explore: Maps > My Places > Hotel, or Route preview chip | Works; the Way back banner only shows offline and far from the hotel (see KNOWN-LIMITS) | Two words for one idea (Way back banner, Take me back page); not reachable from the Explore tab itself (proposal 3) |
| 6 | Read about a destination | Places = 2, tap a card = 3 | Photo, summary strip, expandable sections, all bundled | Header says "Destinations" while the tab says "Places"; "This month" appears twice (switch and chip); list opened on India for every trip |
| 7 | Plan days / itinerary | Planner = 2, Create my trip plan (scroll) = 3 | Built-in plan, edit, PDF, save | Saved plan could be deleted with one tap, no question. Destination defaults to the phone country |
| 8 | Check an attraction's opening info | Nearby, More tiles, Attractions, Download, tap a row = 5 | Sheet shows opening hours only when the map has them, "Open now by your phone's clock" | Buttons that need internet looked tappable offline |
| 9 | Use it offline | same taps | Maps opens on the saved area, Places and Guide and Planner work, Nearby shows the saved list | Opening Maps offline with no hotel pin and no known position went to the world view, not the saved map |
| 10 | Share / save a place | Nearby row icons: bookmark and share, 1 tap each; Maps: Save Place | Good | none |

Every state looked at: empty (Nearby "Nothing saved", Maps "Nothing saved yet", Route preview), loading (area download, Nearby "Updating"), error (Nearby server reply unreadable: screenshot 07), offline (17 to 20), no location permission (Maps card text, Nearby "Allow location"), GPS off (Maps "Your position is not known yet..." text, code path only), no saved map (01, 02), slow network (QA online, GSM), large font (21, 22; tabs wrap to two rows, map and header fit).

## 2. What changed (before / after)

| Area | Before | After |
|---|---|---|
| Nearby categories | 17 equal tiles in a grid | Six big one-tap buttons (Food, Pharmacy, ATM, Hospital, Toilet, Taxi; 76 dp high, 13 sp text) then "More places: hotels, sights, veg food, bars..." which opens the other categories. Nothing removed (screens 06, 08) |
| Toilet and Taxi | not available | Toilet (OpenStreetMap `amenity=toilets`, asked on tap like Hotels), Taxi (view of saved taxi stands) |
| Maps first view | World view unless a hotel pin or last position existed | Hotel, else last known position, else the first saved map area (so offline it is never blank), else world view. A map left earlier comes back where it was (rule `OfflineCoverage.startView`, tested) |
| Offline Map panel | "Save area around <hotel>" last | First, as the main gold button with "One tap, about 4 km wide" (screen 04) |
| Delete saved map | one tap, gone | "Delete this map?" with size, "Delete it / Keep it" |
| Delete saved plan (Planner) | one tap | "Delete this plan?" first |
| Back from Flights and hotels opened from a Place or the Planner | went to the Trip tab | stays in Explore: Back returns to the same Place (verified, screens 12, 13) |
| Places order | India first for every trip | The active trip's country first when nothing is typed or filtered (`Destinations.countryFirst`, tested) |
| Place detail | two buttons with the same action (gold "Open the Trip planner", grey "+ Add to my trip planner") | one button |
| Works offline / Needs internet | only on Maps and Nearby | one plain line on Places ("Works offline..."), Guide (Country guide "Works offline", Ask AI "Needs internet and your own AI key"), Planner |
| Nearby place sheet offline | "See reviews on Google Maps", "Wikipedia summary", "Public transport there" looked live | disabled and labelled "(needs internet)" |
| Nearby empty state | "Press update while online to save places." | one next step, different online and offline wording |

Verified earlier QA items: Maps search says "Search saved places" (pass); blank map outside the saved area shows the Zoom out / Go to saved map card (code path unchanged, covered by `OfflineCoverage`, seen in QA 2026-12-03); offline size estimate uses the calibrated 450 KB per tile (shown 43 MB for a big view, real 22.8 MB for the hotel area: the estimate is high on purpose); Places detail works offline (screen 19).

## 3. Bugs

1. Back from Flights and hotels (opened from Places or the Planner) landed on the Trip tab: FIXED (verified on emulator).
2. Maps opened on the world view when offline with no hotel and no known position: FIXED (rule tested; with a hotel verified offline, screen 17).
3. Places list started with India on every trip: FIXED (rule tested; not shown on the emulator because no trip was active).
4. Deleting a saved map or a saved plan had no question: FIXED.
5. Place sheet buttons that need internet were tappable offline with no word: FIXED (code, not screenshotted).
6. Duplicate planner button on a Place: removed.
7. NEW finding, not fixed: the saved area is tagged with the country the phone is in when saving ("United States" for a Hanoi map on this emulator): already in QA 7e. Needs the destination country from the position, not the phone's network country (proposal 5).
8. NEW finding, environment: Nearby update and "Download toilets" failed with "reply the app could not read" because the public Overpass servers answered HTML or refused (403 and 406 from the host as well). The error and Retry states are good; the live fetch could NOT be verified this run.
9. Gradle note (tooling, not the app): a first build run with `-q` and a piped output stalled with no progress for about 40 minutes; the same build with `--console=plain` redirected to a file took 2.5 minutes.

Unit tests added: `app/src/test/java/com/travelmate/app/ExploreTabTest.kt` (map start priority, country first, quick keys, toilet query and classify, taxi view). The golden file `docs/ios/nearby-vectors.json` was regenerated because the tile list and "more" kinds gained Toilet and Taxi: iPhone must reproduce it.

## 4. Final checklist per screen

| Screen | Result | Notes |
|---|---|---|
| Explore shell (5 sub-tabs, Ask, Search, SOS, Menu) | Pass | wraps to two rows at 1.6 times text |
| Maps | Fixed, Improve | opens on hotel / position / saved map; Offline Map one-tap first. Improve: four tiles plus floating buttons plus a hint line is a lot (proposal 2); country tag of a saved area wrong when away from home |
| Maps: Offline Map panel | Fixed | hotel button first; estimate honest |
| Maps: My Places, Map Tools (GPX import/export, open in other apps) | Pass | not exercised end to end here: no GPX file and no GPS hardware (KNOWN-LIMITS) |
| Nearby | Fixed, Unverified | quick buttons, honest empty and error states. Live fetch unverified this run (servers refused) |
| Nearby place sheet | Fixed | offline buttons disabled and labelled |
| Places list | Fixed, Improve | trip country first. Improve: three layers of switch and chips ("All places / This month" switch, then "All / India / International / This month" chips, then Filters) (proposal 4) |
| Place detail | Fixed | one planner button; Hotels / Flights buttons return to the Place |
| Guide | Pass, Fixed | offline line added; AI part needs a key (not tested, no key) |
| Planner | Pass, Fixed | works offline (screen 16b); delete asks first. Improve: destination defaults to the phone's country, not the trip's when no trip exists |
| Way back, Take me back (entry points) | Pass | not changed; see proposal 3 |
| Large text 1.6, dark, offline | Pass | screens 17 to 22 |
| RTL | Unverified | no Arabic or Hebrew content opened |

## 5. Proposals for the owner (NOT done: structure or product decisions)

1. NOT APPROVED (owner decision 2026-12-08). Five sub-tabs to three (simplicity audit item 8). Before: `Maps | Nearby | Places | Guide | Planner`. After: `Maps | Nearby | Discover`, where Discover holds Places, Guide and Planner as three cards or a switch. Gain: fewer top choices, no more "Places vs Destinations vs Guide" confusion. Cost: one more tap to reach Guide or Planner, and a rewrite of NavData, old links and tests. Recommendation: not yet; the labels now say what each does and Places-first ordering is fixed.
2. DONE 2026-12-08 (branch android/proposals-1). Maps tile row. Before: Save Place, Offline Map, My Places, Map Tools plus a hint line. After: one gold bar "Save this spot" and one "Offline maps", with My Places and Map Tools behind a "More" menu. Fewer things next to the map; same features.
3. DONE 2026-12-08. One home for "find my way back". Before: Take me back (Trip tab, Home tile), Way back banner (only offline and far), My Places chip Hotel (Maps). After: a small gold "Take me back to <hotel>" row at the top of Maps when a hotel is saved, opening the existing page. Lost people open the map first.
4. DONE 2026-12-08 (switch removed, header "Places", one This month chip). Places header. Before: tab, "All places / This month" switch, "Destinations" header, chips, Filters. After: drop the switch (the "This month" chip already does it) and rename the header "Places". Needs `PlacesPage` and the Home/Seasons links changed.
5. DONE 2026-12-08 (bundled city table instead of a 200 KB country table; older maps fixed on read). Country of a saved map. Tag it with the country of the saved area's centre, not of the phone's network. Needs a small offline lat/lon-to-country table (about 200 KB) or the destination's country when saved from a trip.
6. NOT APPROVED. Nearby needs a place data source that does not depend on four volunteer servers. Options: cache more per saved area at save time (already done for map areas), or host a small mirror (cost, accounts: not done).

## 6. Not verified (and why)

- Live Nearby fetch (Overpass) this run: all public servers refused or answered HTML. Rows with data, the Toilet and Taxi lists with real places, and the place sheet with data were not exercised on screen (logic is unit tested).
- Real GPS and compass: only mock fixes from `adb emu geo fix`; no accuracy or walking behaviour. Take me back live arrow, Way back banner distance, Follow me were not run.
- GPX / KML import and export end to end, Open in Google Maps / Organic Maps (no such apps or files on the emulator).
- Ask AI and AI plan note (no key).
- Nearby at 1.6 times text (the screenshot taken is Maps; the Nearby page uses wrapping tiles but was not looked at).
- Maps blank card outside a saved area offline (seen in QA 2026-12-03, unchanged here).
- iPhone: not touched, not built.

## 7. Screenshot index (`docs/tabs/explore/`)

01 Maps first open (world view, blank before any position; before the fix this was the start for everybody) | 02 My location in Hanoi | 03 name a saved place | 04 Offline Map panel with the hotel button first | 05 saved area 22.8 MB | 06 Nearby with six quick buttons (online, nothing saved) | 07 Toilet download error state | 08 Nearby "More places" open | 09 Places list | 10, 11 Kyoto detail | 12 Flights and hotels opened from Kyoto | 13 Back lands on Kyoto | 14 Guide | 15 Planner | 16 plan result | 16b planner offline | 17 Maps offline opens on the hotel and saved map | 18 Nearby offline | 19 Places offline | 20 Guide offline | 21, 22 Maps at 1.6 times text.
