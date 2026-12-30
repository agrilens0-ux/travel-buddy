# Navigation (Android v2, copy this on iPhone)

Goal: fewer places to look, one clear way to get everywhere, big touch targets. Nothing was removed; every page and every old link still works.

## The shape

```
Bottom bar (4 tabs):  Home | Translate | Explore | Money

**Change (this release):** your trip is no longer a bottom tab. It is a page you open from the trip card on Home ("Open my trip: plan, documents, packing"); Back from a page inside it returns to the trip page, then Home. The name `Trip` still works in old links and opens that page over Home. Explore shows three choices, Maps, Nearby and Discover; Discover holds Places, Guide and Planner under a small second strip. Page names did not change, so every old link still lands. The iPhone still has the five-tab layout; change it together with the shared vectors if it should match. The Translate row is Phrases, Emergency and a History icon.


Top bar on every main page:   [title or Back]  ...  Search   SOS   Menu
  Translate only: a microphone with an "HQ" badge (clearer listening, see below)
  Explore only:   a small "Ask" next to the title (opens the assistant)

Second level (one block of big choices, never a scrolling row, each at least 48 dp):
  Translate: Speak | Talk | Type | Camera, and under it one fixed row: Phrases | History | Emergency
  Explore:   Maps | Nearby | Places | Guide | Planner
  Money:     Expenses | Group | Currency | Insights
  Home, Trip: none (Trip is one page that lists everything)
```

Pages that open on top of a tab (they show a Back arrow in the top bar):

- **Trip list** (the Trip tab itself): a gold "Take me back to my hotel" button, then My plan, Documents, Ready to go, Packing and to-do, My trips, Pickup name card, and (Business mode only) Meetings, Clients.
- **Menu** (top bar, right): five headings, no page listed twice. *Me*: My details, Notes, My travels. *Safety and backup*: SOS, Backup and security, Passwords, Privacy and storage. *Offline Center*: Offline Center, Language packs, Country essentials, Time and calls, Destination facts. *Settings*: All settings, AI settings. *Help and support*: Help and support. A one-line version note and the brand footer follow. Details in the section "Menu pages" below.
- **Assistant**: the gold "Ask Travel Buddy anything" bar on Home, the small "Ask" in Explore, and every old Assistant link.
- **Search**: the magnifier in the top bar.

Why five tabs and these five: the old bar had six tabs and each had a scrolling second row (up to six names), 40+ places in all. Travellers think "I need to talk to someone", "where is it / what is near", "my own trip papers and plans", "my money". The AI tab was a mixed bag (assistant, guide, planner, places, seasons, trips); its items now sit with what they are about. Rarely used pages (notes, language packs, facts, passwords, settings) moved to the Menu, one tap away from anywhere. SOS is always visible, calm (outlined, not a red banner), one tap.

## Before to after

| Before | After |
|---|---|
| Tabs: Home, Money, Translate, AI, Trip, More | Home, Translate, Explore, Trip, Money |
| Money > Expenses, Group, Currency, Insights | Money > the same four |
| Translate > Speak, Talk, Chat, Camera | Translate > Speak, Talk, Type, Camera (Chat is now Type; the old name still resolves) + one row Phrases | History | Emergency on every one |
| AI > Assistant | Assistant page: Home gold bar, "Ask" in Explore |
| AI > Guide, Planner | Explore > Guide, Planner |
| AI > Places (Destinations) and This month (Seasons) | Explore > Places (one page, switch "All places / This month") |
| AI > My trips | Trip list > My trips |
| Trip > Maps, Nearby | Explore > Maps, Nearby |
| Trip > Back (Take me back, taxi card) | Trip list: gold button on top |
| Trip > Plan, Meetings, Clients | Trip list > My plan, Meetings and Clients (Business only) |
| More > Documents, Ready, Packing, Pickup card | Trip list > Documents, Ready to go, Packing, Pickup name card |
| More > Notes, Language packs, Country essentials, Time and calls, Destination facts, My travels | Menu > Me / Offline Center (same page names) |
| More > SOS, Backup and security, Passwords, Privacy | Menu > Safety and backup, and SOS also in the top bar |
| More > AI settings | Menu > Settings > AI settings (page name Settings, unchanged) |
| Your name on Home > My details | same, and Menu > My details |
| Search icon on the Home header | Search in the top bar of every page |
| Expenses: five big buttons ("What do you want to do?") | one switch: Add, History, Who pays, Summary, Report |

## Home: the "what do I need right now" dashboard

Opens instantly: the shortcut tiles need no database and no network, and nothing on Home ever starts a network search by itself. Blocks lower on the page are only built when you scroll to them. Top to bottom:

1. **Greeting** (compact): avatar and name (opens My details), date and country, the two clocks (here, home). Search, SOS and Menu are in the top bar.
2. **Do it now**: up to 8 one-tap tiles, 4 to a row (2 to a row with big text), each at least 48 dp. "Edit shortcuts" (top right of the block) opens a list to remove, move up and down, and add from the full catalogue (about 30 features, see `Shortcuts.all`), plus "Most used first" and "Use the suggested set". Saved in the trip settings (`tm_trip` keys `shortcuts`, `shortcuts_use`) and included in the encrypted backup (`BackupSettings`). Tap counts stay on the phone only.
   - Tiles: Translate speech, Camera translate, Show address (taxi card), Take me back, Add expense (opens Expenses on the Add form with the cursor in the first box), Currency, Maps, and Nearby pre-filtered (Food, Cash machine, Pharmacy, Hospital, Bus and taxi).
   - Suggested eight per kind of trip (`Shortcuts.defaults`): Holiday speak, camera, taxi, back, expense, currency, food, maps. Business talk, meetings, clients, taxi, back, expense, currency, docs. Family back, taxi, food, pharmacy, SOS, expense, speak, maps. Solo back, SOS, speak, camera, food, ATM, expense, maps. Senior back, SOS, speak, taxi, ask, docs, pharmacy, expense. A saved choice always wins over the suggestion.
3. **Next up**: the next plan or meeting, the countdown ("In 25 min", "Tomorrow"), the leave-by line from `LeaveBy` when the plan has a place (from where the phone last saw you, else the hotel), and one button: Directions (opens Maps on the place) or Open my plan.
4. **Around you now** (below the first screen): 3 to 5 nearest saved places of different kinds (food, cash, pharmacy, transport, hospital, police) with distance, from the Nearby list and the places saved with offline map areas. Tap opens that place's detail in Nearby. With nothing saved: one "Find places near me" button that only opens Nearby (nothing is looked up until Update is pressed there).
5. **Ready to go**: a short checklist, problems first, each with a one-tap fix: offline map saved (Save this area for offline), language pack (Download Hindi pack), hotel saved, emergency contact, documents expiring in 90 days (Open documents), spending today against the daily allowance or the trip total against the budget.
6. **Safety**: emergency numbers for the country with Call, "Share my location" (opens a text to your first emergency contact with your last known position; opens SOS if there is no contact or no position), "Medical card" (opens SOS).
7. **Trip style** (Business, Holiday, Family, Solo, Senior): changes the suggested tiles, tips and text size.
8. **This month**: one line with three places at their best, and "See all" (Places, This month).
9. **More options** (closed): tips, what works right now, battery saver.

The decoy Home is unchanged (its own plain cards).

### Home round 2 (active trip, Today, Edit home) - copy this on iPhone

Pure logic: `logic/HomeCards.kt` (tests `HomeCardsTest`); UI: `ui/HomeCardsUi.kt`. New default order below the greeting:

| Order | Card (key) | What it shows |
|---|---|---|
| 1 | **My trip** (`trip`) | Hero. Active trip (`TripStore.active`): flag, name, `tripLine` ("Day 3 of 7", "Starts in 9 days", "Starts tomorrow", "Ended 3 days ago", "5 days planned", "No dates yet"), readiness bar and "Ready N%" from `TripReadiness.summary` (same checks as the Trip page; shows "Checking..." until computed off the main thread). Tap opens the Trip dashboard (`TripHub`). No trip: "NO TRIP YET / Where to next?" with the one gold button "Start a trip" (opens the new-trip form). |
| 2 | **Do it now** (`shortcuts`, always shown) | Unchanged, with "Edit shortcuts". |
| 3 | **Today** (`today`) | Saved weather line from the cache only (`tm_weather`, never fetched on open; "(saved N days ago)" when 24 h or older), then the next 3 Plan items of the active trip (`TripMath.eventsFor`, repeats expanded with `PlanLogic.expand`, cancelled and finished left out): today's remaining items first, else the next days (day label "Tomorrow" / "Tue 3 Dec"). Times are in the trip's zone, with "Times are in Hanoi time (UTC+7)" when that differs from the phone. Without a trip all Plan items are used. Empty: "Nothing planned yet" + "Add to my plan"; no trip: "Start a trip and your day shows here" + "Start a trip". |
| 4 | **Next up** (`next`) | Unchanged (Directions is now an outlined button so the page has one gold primary action). |
| 5 | **Money today** (`money`) | Read only. Expenses under the active trip's heading (`Ledgers.of(e) == trip.ledger`, all expenses without a trip), settlements ignored, in the home currency: "Spent today 45.00 EUR" and, when a budget is set (`tm_trip` `budget`, the existing field), "... · 700.00 EUR left of 1,000.00 EUR" or "... over the ... budget", with a thin bar. No expenses: "Nothing spent yet" + "Add an expense". |
| 6 | **Works without signal?** (`offline`) | Three chips: offline map, language pack, emergency contact. Tick or warning; tapping a warning opens the fix (Maps, Languages, Safety). |
| 7-12 | Around you now (`around`), Ready to go (`ready`), Safety (`safety`, always shown), Kind of trip (`mode`), This month (`month`), Tips and battery saver (`tips`) | Unchanged. |

**Edit home** (the sliders icon in the greeting, and a text button at the bottom): every card in a list with up and down arrows (48 dp) and an on/off switch; Shortcuts and Safety show "Always shown" and cannot be switched off. Buttons Save, Reset, Cancel. Saved as one text in `tm_trip` key `home_cards` (in the encrypted backup via `BackupSettings`; erased by `AppDb.wipeReal` because it clears all of `tm_trip`): card keys in order, a leading `-` means hidden, e.g. `trip,shortcuts,-today,next`. Reading: unknown keys are dropped, repeats ignored, cards the text does not mention are added visible at the end, locked cards are always visible. Empty text = default order, all shown.

First frame: the hero reads the small trips settings file, Today, readiness and weather are computed on a background thread after the first frame, and cards below the first screen are only built when scrolled to.

Edit on iPhone the same way: same blocks, same order, same defaults, same keys in the backup (`shortcuts`, `shortcuts_use`, `home_cards`), same Nearby category names (`FOOD`, `ATM`, `PHARMACY`, `HOSPITAL`, `TRANSPORT`) so a tile opens the right list.

Not in the dashboard on purpose: a Toilets tile. The free places data used by Nearby has no toilets category (the query is shared with iPhone), so there is nothing honest to show yet.

## Back button

Back goes to the previous level. A page opened on top returns to what was under it (a Menu page returns to the Menu, a Trip page to the Trip list). At the root of a tab it goes Home. On Home it exits. The bottom bar always shows the current tab; tapping the tab you are on returns to its first page.

## Old links still work

Every call is `open(group, page)` (Home tiles, the Assistant, Search, widgets, notifications, "Open" buttons). The page name decides where it lands; the old group name is only used if the page name is unknown. The function is `NavData.resolve` in `ui/MoreMenu.kt`, checked by `NavLayoutTest` for every old pair.

- Phrases opens the Type tab with the phrasebook sheet on top (the row button does the same on any Translate tab). Chat is the old name of Type. Taxi opens Take me back.
- Destinations and Seasons open Places (on "All places" and "This month").
- Docs, Ready, Packing, PickupCard, Trips, Plan, Meetings, Clients, Back open as pages in the Trip tab.
- SOS, Safety, Vault, Privacy, Notes, Languages, Essentials, Time, Intel, Travels, Settings, MyDetails open as pages with Back.
- Widgets and notifications send `com.travelmate.app.OPEN` with `tm_group` and `tm_sub`; old values still resolve. Unknown page: `AI` goes to Ask, `More` to the Menu, other groups to that tab's first page.
- The decoy keeps its own small layout and tab row unchanged.

## Clearer listening (Whisper) in the Translate bar

The microphone with a small "HQ" badge: muted when off, gold when on, a progress ring (with the percent) while the model downloads. Tap opens a sheet with the same block as Language packs (`WhisperSettings`): switch, Standard or Light, Get, Stop, Delete, progress. Plain wording: adds about 25 MB plus a model (Light 153 MB, Standard 358 MB) only when switched on, best on Wi-Fi, works offline, English best, Hindi not reliable yet. One composable, two places, no duplicate meaning. The speech engine code was not touched.

## Spacing and design system (`ui/theme/Spacing.kt`)

- Space: 4 (Xs), 8 (S), 12 (M, between blocks), 16 (L, screen edge and card padding), 24 (Xl); corner 24; minimum touch target 48 dp (`touchTarget()`).
- `SegmentedTabs`: the second level. With big text and more than three choices it wraps to two lines instead of squeezing.
- `NavRow`: icon, title, one-line hint, arrow. Used by the Menu and the Trip list.
- `AppCard`, `ScreenHeader`, `SectionTitle` use the tokens. Screens no longer add their own 16 dp on top of the shell's 16 dp (Places, This month, My trips had 32 dp).
- One gold primary action per screen; the others are outlined or text. Rarely used options are collapsed (Home: "More options: tips and battery saver").
- Phone text size: bottom labels are capped at 1.1 times, top bar at 1.2 times so nothing is cut off; Senior mode still scales the pages.

## Explore > Nearby (Android, copy this on iPhone)

Order top to bottom: header card ("Nearby Places", "Find food, transport, services & more"); "Near: <My location | hotel name | saved area>  Change" (menu: My location, Hotel, each saved offline area); a 3-column grid of category tiles; distance chips; "List view / Map view" (list is the default); gold "Update places around <you>" button; one status line ("Last updated <date, time>  ·  Works offline: saved list / saved area (N places)"), one result message; busy-server message (red) with a Retry button; the results; the Wikipedia card ("Worth knowing nearby") at the very bottom. No long instruction texts.

Tiles, in order (key = what Home and the Assistant send in `NearbyBus.category`; keep these exact keys): `FOOD` Food, `VEG` Veg food, `INDIAN` Indian food, `SUPERMARKET` Supermarkets, `HOTEL` Hotels, `ATTRACTION` Attractions, `ATM` ATM, `EXCHANGE` Currency exchange, `BANK` Bank, `HOSPITAL` Hospital, `PHARMACY` Pharmacy, `POLICE` Police, `EMERGENCY` Emergency services, `TRANSPORT` Transport, `SHOPPING` Shopping, `NIGHTLIFE` Nightlife, `MORE` More. More opens a second row: `CLUB` Clubs, `BAR` Bars and pubs, `FIRE` Fire stations. Old keys still accepted: all of `Nearby.labels`. Transport adds filter chips All / Airports (`airport`) / Railway (`rail`) / Bus stops (`bus`) / Taxis (`taxi`).

Distance chips: 500 m, 1 km, 2 km, 5 km, 10 km.

What each tile shows (`Nearby.select`): `FOOD`, `HOSPITAL`, `PHARMACY`, `POLICE`, `CLUB`, `BAR` = the saved places of that category. `INDIAN` = FOOD whose cuisine contains "indian". `ATM` = category ATM with kind not "bank"; `BANK` = category ATM with kind "bank". `EMERGENCY` = HOSPITAL with kind "emergency" + POLICE + FIRE. `NIGHTLIFE` = CLUB + BAR. `TRANSPORT` = TRANSPORT + AIRPORT (narrowed by kind). `VEG` = the existing vegetarian view. `HOTEL`, `ATTRACTION`, `SUPERMARKET`, `EXCHANGE`, `SHOPPING`, `FIRE`, `AIRPORT` are new saved categories (see below).

Query rules (shared with iPhone through `docs/ios/nearby-vectors.json`, regenerated; the existing keys are unchanged, only added keys are new):
- The base query (food, clubs, bars, hospital, pharmacy, ATM, bank, police, taxi, bus, rail) is byte-identical up to 2 km. Above 2 km it gets `[maxsize:268435456]`, a longer timeout (`queryTimeoutSec`: 25 s up to 2 km, 60 s up to 5 km, 90 s above), more rows (`outLimit`: 300 / 1500 / 3000) and a longer per-server wait (`readTimeoutFor`: 15 s, 25 s, 45 s, 70 s). The update still runs a quick 500 m search first, then the chosen radius, merges both (`merge`, then `capNearest`), and tries 4 mirrors, treating a "remark: timed out / out of memory" with no rows as busy. A place saved with the new radius replaces the list only after a good answer.
- The new kinds are NOT in the base query. Each has its own small question `queryMore(category, lat, lon, radius)` (same time/size rules), one kind at a time, sent only when the user taps the "Download <kind> within <radius>" button (the Nearby page never downloads by itself). Tags: HOTEL `tourism~hotel|hostel|guest_house|motel|apartment`; ATTRACTION `tourism~attraction|museum|viewpoint|gallery|zoo|theme_park` (unnamed ones dropped); SUPERMARKET `shop=supermarket`; EXCHANGE `amenity=bureau_de_change`; SHOPPING `shop~mall|department_store|clothes|shoes|jewelry|gift|electronics|bag|books|variety_store` plus `amenity=marketplace` (unnamed dropped); FIRE `amenity=fire_station`; AIRPORT `aeroway=aerodrome`. Each searches node and way. A 8 s pause between these requests (60 s between base updates). Result caps per kind in `Nearby.caps`. Each kind remembers its own spot, time and radius ("fresh" = same spot within 150 m, under 6 hours, radius not smaller). Tiles that need a kind: HOTEL, ATTRACTION, SUPERMARKET, EXCHANGE, SHOPPING, FIRE, EMERGENCY (fire), TRANSPORT (airports): `Nearby.moreNeeded`.
- A base update replaces only the base categories (all of them if the spot moved more than 150 m), so downloaded extra kinds survive a refresh at the same spot.

Result row: name; line with distance and walking minutes, then ONLY what the map has (Open now / Closed now from `opening_hours`, cuisine, vegetarian mark, wheelchair yes/limited, emergency, kind); never ratings, prices or photos. Four-to-five icon buttons: directions (opens the Maps page route), call (dialer, only with a phone), website (only with a website), save (to saved places), share (text = name + `https://www.openstreetmap.org/?mlat=..&mlon=..#map=18/lat/lon`, see `Nearby.shareText`). Tap the row for details (hours, address, phone, Wikipedia summary, own stars and note, Google reviews button).

Map view: the same MapLibre style as Maps, gold pins for the places (nearest 60), a blue dot for the "Near" spot, tap a pin to open the details.

## Explore > Places: filters and details (Android, copy for iPhone)

List: header "Destinations: Explore places, plan & get travel ideas", search, one chip row: All, India, International, This month, Wishlist (n), Filters (n). Under the chips: "N places match" and "Clear filters" when anything is on. The last filter (not the typed search) is remembered in prefs (`PlaceFilterStore`, JSON of `PlaceFilter`).

Filters sheet (applies at once, button "Show N places"): Travel type (Family, Couple), Budget (Budget, Mid-range, Luxury), Duration (Weekend, 3-5 days, 7-10 days), Experience (Adventure, Beaches, Nature, Shopping, Culture), Season (month), Region, Mood, Country, and a Visa note. Choices inside a group are OR, groups are AND.

Tag rules (pure logic in `Destinations.kt`, golden examples in `docs/ios/destinations-vectors.json` keys `filterTags`, `filterCombos`; sources in `docs/factcheck/filter-tags.md`):
- Family = mood family; Couple = mood romance. Solo and Business are not offered (no data).
- Budget: words before the first "." or "," of `guide.budget`: "Budget" -> Budget, "Mid-range" -> Mid-range, "High"/"Very high" -> Luxury; a phrase "A to B" covers all bands between. No guide = no match.
- Duration: first "N days" or "N to M days" in `guide.bestDays`; Weekend overlaps 1-3, 3-5 days overlaps 3-5, 7-10 days overlaps 7-10.
- Culture = mood culture; Nature = mood wild or tag nature; Adventure, Beaches, Shopping = tags in `assets/destinations/destination-tags.json`.
- Season = month in `months`.
- Visa: no filter and no facts (see `docs/factcheck/visa.md`); one line "Visa rules: check the official embassy site" opens a web search.

Details page: photo header, tagline, moods, description, summary strip (Duration, Best season, Budget; a cell with no data is hidden), then sections closed by default, one tap, nothing remembered: Top attractions (highlights), Day-by-day itinerary (+ classic routes), Estimated trip expenses (the verified band text, labelled "Estimate"), Transport and getting around, Local food and restaurants, Tickets and advance bookings, Weather and best time to visit (month grid + season text, always present). Hidden because there is no data: Best areas to stay, Safety and travel advice, Shopping and local markets. Buttons: "See a sample itinerary" / "Open the Trip planner for X", "+ Add to my trip planner", Share.

## For iPhone

Copy the tab order, the top bar, the second-level choices, the Trip list, the Menu headings, and the routing table above. Keep page names the same as Android so links, widgets and the shared test vectors line up.

## Explore > Maps (Android v2 structure, copy this on iPhone)

Top to bottom, one scrolling page, no numbered instructions:

1. **Header card**: "Maps & Navigation", "Search, navigate, save & use offline".
2. **Search box** with a search icon and a microphone (phone speech dialog). It finds your saved places and the places saved with offline areas (`PlaceSearch.filter`, works with no internet). Each hit: tap to show on the map, arrow icon for directions. No hit: honest text that searching other places is not built in yet (there is no geocoder in the app; no paid API).
3. **Large map** (340 dp, 380 dp with big text), MapLibre. On top of it:
   - top-left **status chip**: green or red dot, "Online" / "Offline", "N saved maps" (`OfflineStatus.chip`). Tap opens the plain lines (`OfflineStatus.lines`: what works with no signal). The five old status lines are gone from the page.
   - right side, 48 dp round buttons: **Layers** (menu: Standard = OpenFreeMap liberty, Bright, Light = positron; all free; offline areas are always saved in Standard), **My location** (last known GPS position, asks permission once), **Zoom +**, **Zoom -**.
   - bottom-left **scale bar** (drawn from zoom and latitude, `MapMath.metersPerPixel` + `niceScale`; MapLibre Android has no built-in scale bar).
   - red + in the middle; **tap the map** to drop a gold marker (blue dot = my position, hotel red, other pins blue).
4. **Route preview card**: destination chips (hotel first), Walking / Driving chips, gold **Directions** button. After the route: "To X", distance, "about 12 min on foot (estimate)", Walking/Driving switch (asks again online), first step, **Start following me** (live GPS, voice, off-route, battery guards unchanged), Clear route, "Voice and all steps". Router: routing.openstreetmap.de, online only; saved route works offline.
5. **Three tiles** in one row (Save Place, Offline Map, More; 2 x 2 with big text; "Take me back to <hotel>" gold bar above the map when a hotel is saved); More holds My Places and the map tools (the old fourth tile "Map Tools" is now inside More): **Save Place** (one tap pins the tapped point, else the centre; then a dialog asks the name and type; first pin becomes the hotel), **Offline Map**, **More** (My Places, then one menu: Import GPX or KML, Export GPX, Export KML, Open this spot in Google Maps / Organic Maps / any maps app, Get Organic Maps).
6. **Offline Map panel**: name, estimated size (tiles x 20 KB, capped at the 50 MB rule, labelled estimate), free space, "Allow mobile data", Download this area, progress bar and text, Save area around my hotel.
7. **My Places panel**: chips Hotel / Airport / Parking (go to that saved place, or say none is saved), then a card per place with Directions and a menu (Show, Rename or change type, Set as my hotel, Save map around it, Delete).
8. **Saved Maps (Offline)**: count and total size, a row per area with a green tick when complete, real size, country, "N places work offline", delete. "From other countries" card with delete all.

Kept: every old feature (hotel shortcut, save around a pin, other-country cleanup, GPX/KML, geo: hand-off, Organic Maps link, route following). Removed: the 1-2-3 text, the five status lines, the "More options" toggle, the six text buttons per place row (they overflowed).

## Explore > Guide and Planner (Android, copy this on iPhone)

### Guide
Header "Travel Guide: Pocket guide, tips, safety and local info". A two-way switch (SegmentedTabs): **Country guide** (default, free, offline, no key) | **Ask AI** (optional).
- Country guide: a card with the country (default the country the phone is in; falls back to India) and a Change menu; one line "Works offline, already on your phone". The data ships in the app, so there is NO download button and no size. Then expandable rows (tap to open, At a glance open first): At a glance, Local customs and etiquette, Transport and getting around, Food and must try, Safety and emergency numbers, Common scams, Useful phrases (opens Translate > Phrases), Important contacts, Visa and entry requirements.
- Every row shows its source line. A row is HIDDEN when the country has no checked data for it (`CountryGuide.sections` returns only rows with data). Always present for the 37 Essentials countries: At a glance, Customs (tipping), Phrases, Contacts, Visa. Written tips (transport, food, safety, scams, customs) exist only for Japan, Thailand, India, France, Italy (transport), Spain (transport), from Wikivoyage; see docs/factcheck/guide.md.
- Visa row never lists rules: "check the official embassy or government site", plus a link to the UK government entry-requirements page for the six countries.
- Time zone line only for single-zone countries (offset computed from the tz database).
- Ask AI: when there is no key, one line "Add your key in AI settings..." and a button "Open AI settings" (Menu > AI settings). With a key: Ask / Plan my day / Camera as before.
- Code: logic/CountryGuide.kt (pure, tested), ui/CountryGuideView.kt, ui/GuideScreen.kt. `GuideScreen` got an optional `onOpenPhrases` (the caller should pass `{ open("Translate","Phrases") }`; without it the row says "Find it under Translate > Phrases").

### Planner
Header "Trip Planner: Create a day-by-day plan with cost". One card of compact rows, each opening a small picker: Destination (country list plus cities typed with commas), Travel dates (departure and return, system date picker; or just a number of days), Travellers (adults, children), Purpose (Leisure, Business, Family), Budget (amount in home currency if a rate is known, else US dollars; total or per person), Stay (Budget, Mid-range, Luxury), Food (Vegetarian, Jain, Indian, Local), Pace (Relaxed, Balanced, Packed), Interests (Sightseeing, Shopping, Food, Nature, Nightlife, Meetings), Transport (Public transport, Taxi, Rental car). Gold button "Create my trip plan".
- Result: route title; Day by day (date, stops with Up, Down, Note, Remove per stop, "Add a stop", "Add to my Plan"); "Getting around: by <transport>" line per day (no invented times); Estimated expenses (labelled ESTIMATES, from the bundled mid-range tables, not scaled by stay or pace; budget comparison); Food notes; More things to do; "Save the plan offline" (a text copy into Saved plans, PlannerStore), "Make PDF" and "Share PDF" (PdfDocument, TripPdf).
- Rules: pace = stops per day (Relaxed drops the afternoon, Packed adds one extra thing from the bundled list); interests order those extras; food choice only adds notes; the existing TripPlanner generator and docs/ios/planner-plans.json are NOT changed. No map route: the stops have no coordinates in the data.
- Code: logic/PlanBuilder.kt (pure, tested) on top of logic/TripPlanner.kt, ui/TripPlannerScreen.kt, ui/PlannerPickers.kt.

## Trip tab (Android, copy this on iPhone)

The Trip tab (`TripHub`) is now the active-trip dashboard, built from `docs/design-trip/mockup-trip-dashboard.png`. The model, storage, links and counts are in `docs/TRIP-MODEL.md`: copy them first (same field names, same `tm_trips` keys `trips`, `active`, `links` in the backup).

Top to bottom:
1. **Trip switcher chip** (suitcase, trip name, arrow): menu of your non-archived trips (name and "Starts in N days" / "Day 2 of 7"), then "Start a new trip" and "All my trips". Choosing one makes it the active trip and marks its hotel place as "my hotel".
2. **Hero card**: "ACTIVE TRIP" (with "Day N of M" while it runs), flag and name in the serif face, dates and day count, cities, travellers, pencil (edit this trip), then a "Trip readiness" panel: real percent, gold bar, "x of y checks ready", "View checklist" (opens Ready to go?).
3. **Gold "Take me back to my hotel"** (the one primary action). 
4. **Six tiles**, 3 per row (2 per row with big text), all counts computed: My plan ("N activities"), Documents ("N saved"), Ready to go? ("x of y ready"), Packing ("x of y items"), My trips ("N trips"), Pickup card ("For <first traveller>"). Each opens the existing page.
5. **Next scheduled activity**: title, date, time, place, a pill "Today" / "Tomorrow" / "In N days", arrow to My plan. Empty: "Nothing is planned yet" and Open my plan.
6. **Day by day**: chips "Day 1", "Day 2" ... with the date (today marked), the chosen day's plan read only (numbered, time, title, place or first note line). No dates: a hint to add them.
7. Business mode: a Business card with Meetings and Clients.

No trip yet: friendly card "Your trip, in one place" with gold "Start a trip" and "Import a trip", the Take me back button and the old list (My plan, Documents, Ready to go, Packing and to-do, My trips, Pickup name card) so nothing is unreachable.

**My trips**: gold "Start a trip" (form: name, country, cities, first and last day or a day count, traveller names, adults, children, kind of trip, hotel from saved places, notes, "Make this my active trip"), "Import a trip" (text, code, file, as before). Sections Active, Upcoming (with "Starts in N days"), Past, Archived. Each trip: Make active, Edit, More (Share details with chosen fields, Export PDF, Export calendar (.ics), Export trip file, Duplicate, Archive or Bring back, Delete with a confirmation). Imported trips keep "Show days and contacts".

**Explore > Planner > "Save as my trip"** (result view, "Keep it" card): makes a trip from the plan (country, cities, dates or day count, travellers, purpose), writes the plan days as Plan items at 09:00 when dates exist, then asks to make it active.

Page names are unchanged (`TripHub`, `Plan`, `Docs`, `Ready`, `Packing`, `Trips`, `PickupCard`, `Back`, `Meetings`, `Clients`), so old links and widgets still work.

## Translate > Speak, Talk, Chat (Android v2, copy this on iPhone)
Design: `docs/design-translate/mockup-speak-talk-chat.png`. The shell (top bar with HQ mic, Search, SOS, Menu; Speak/Talk/Chat/Camera tabs) is unchanged. The pages have no extra header or intro card.
Shared pieces (`ui/TranslateParts.kt`): a **language pair** per page (From, swap arrows, To; remembered; the dropdown lists English plus every ML Kit language, those without a pack say "needs download"); round gold-ringed action buttons; **SOS sheet** (full screen: the phrases of `EmergencyData.helpPhrases` plus penicillin and lost, translated with the Translations API, big text, speaker and slow speaker per phrase, works offline with a pack, English shown when there is no pack); **Phrases sheet** (the phrasebook opened on "Saved"); **Listening dialog** (same ListeningQuality + Whisper settings as the HQ mic).
- **Speak**: one hero card on the gold gradient: status dot ("Ready", "Listening...", "Paused"), the big **mic orb** with live waveform bars either side (real mic level, flat when not listening), "Tap to Speak" / "Tap to pause" / "Tap to resume", the engine line ("Understanding X with ..."), From <-> To chips (locked while listening), a result card "Your translation will appear here" with a speaker (translation big, original small with its own speaker; the live words are translated after a 450 ms pause on the phone, the final sentence replaces them), action row **Play, Copy, Share, Save** (Save puts the English side into `fav_phrases`/`own_phrases`; refused with a plain message when neither language is English), chips Slow voice and Read aloud, and the **Auto Detect Language** switch row. Auto detect is honest: Google speech cannot detect; it works only when Gemini or Whisper listens first (they are then told "any language" and ML Kit language-id names it; the detected language is shown; if the person spoke the target language it is translated back to From). Otherwise the page says "Auto detect needs Gemini or Whisper listening" with a link that opens the Listening dialog. Below the card: download prompt when a pack is missing, privacy line while the mic is on, error text and "Open speech settings", a chip row (History, Saved phrases, SOS translation, End and save, Tell them I use a translator) and "Earlier in this conversation". Continuous listening is the existing foreground service (`ConversationService`, extras EXTRA_LANG, EXTRA_TO, EXTRA_AUTO; ConvState.partial and ConvState.detected are new). Pause = stop, Resume = start again, lines stay until End and save.
- **Talk**: card "Two-Way Conversation": two large mic buttons (You gold, Other Person grey) with swap arrows between and a language dropdown under each; tap a mic, speak, tap again (or stop talking); the words appear and are translated live, then the finished translation is shown and spoken ("Speak aloud"). Honest checklist: Translation as you speak; Spoken translation (ticked only if the phone has voices for both languages); "N languages" (N is the real ML Kit count, 59, never "100+"). Gold **Start Conversation** opens a full-screen dialog: big text for the other person (newest line 40 sp), both mics, End (saves like End and save), Back; the screen stays on. Under the card: pack prompt, errors, engine badge, Open in Google Translate, chip row (History, Phrases, SOS translation, End and save, Speak aloud, Slow voice, Tell them I use a translator), "This conversation".
- **Chat**: header card with the language pair and a trash (confirm "Delete this chat?", nothing saved); WhatsApp-style bubbles: the original grey on the left with speaker and "Language, time"; the translation gold on the right with speaker, "Language, time" and the romanization when the Translations result has one; both sides translated automatically with the last 8 turns as context (swap the pair to write the other person's reply); engine badge and Open in Google Translate under the bubbles; chip row (Phrases, SOS, History, End and save, Speak aloud, Slow voice, quick phrases when From is English); "Type a message..." field with gold send; action row **Speak** (mic = dictate into the box, arrow = Auto / Online / Offline / More listening settings), **Copy**, **Share**, **Clear** (clears the text box). The Chat history is the existing page, reached from the History chip, with a Back to Chat button.
- Code: `ui/TalkHub.kt` (Speak, ChatHub), `ui/TalkPage.kt`, `ui/ChatPage.kt`, `ui/TalkScreen.kt` (dispatcher + Chat history), `ui/TranslateParts.kt`, `ui/Orb.kt` (MicOrb), pure rules in `logic/TranslatePages.kt` (AutoDetect, LiveText, Favourites, Sos, LanguageCount; tests in `TranslatePagesTest.kt`).

## Trip > Documents wallet (Android, copy this on iPhone)

- **Lock**: two switches in the wallet, "Lock wallet" and "Ask again before showing numbers" (`DocLock`: fingerprint, face or the phone screen lock via BiometricPrompt; nothing leaves the phone). When the wallet switch is on and the phone can authenticate, the Documents page shows only "Your wallet is locked" with an Unlock button (it prompts on opening) and composes nothing from the wallet until unlocked. Unlock stays valid for a short window; "Lock now" relocks. If the phone has no screen lock the switches do nothing (never lock people out). Decoy mode never locks.
- **Fields per type** (`logic/DocFields.kt`): each type (passport, visa, insurance, ticket, ...) has its own labelled fields (number, holder, dates...); they are stored inside the existing `notes` text with an invisible versioned marker, so no database migration. Numbers are masked (`mask`) until revealed (reveal asks again when the second switch is on).
- **Checks**: `validate` gives plain messages (missing title, bad or past dates, expiry before issue); `passportVsTrip` / `passportTripAlert` warn when a passport expires within 3-6 months of the trip end ("check the destination's rule").
- **Find and group**: search across title, type, fields and notes; filter by traveller name; "this trip only" documents versus every-trip ones (`defaultEveryTrip`).
- **Trash**: deleted documents go to trash and are purged after the retention period (`DocTrash.cutoff`) when the page opens.
- **Expiry reminders**: `ExpiryNotifier` / `ExpiryLogic` use the field dates.
- Code: `ui/DocumentsScreen.kt` (DocumentsScreen -> LockedWallet / WalletBody), `security/DocLock.kt`, `logic/DocFields.kt` (tests in `DocFieldsTest.kt`).


## Trip > Ready to go, Packing, Pickup card, Take me back to my hotel (Android, copy this on iPhone)

Code: `logic/ReadyGo.kt`, `logic/PackPlan.kt`, `logic/PickupLayout.kt`, `logic/HotelBack.kt` (pure, tested in `TripReadyPackTest`), `data/ReadyGather.kt` (reads the phone), `data/TripReadyStore.kt` (settings file `tm_tready`, in the encrypted backup, erased with the real data), `docs/TaskReminders.kt`, pages `ReadyToGoScreen.kt`, `PackingTodoScreen.kt`, `PickupCardScreen.kt`, `HotelBackCard.kt` (top of Take me back).

### Ready to go?
One list of 16 checks in 4 groups, each group with "x of y checks": Documents (passport valid for this trip, visa and entry requirements, travel insurance, flight booking, hotel booking), Offline preparation (language pack, offline speech, offline maps, offline itinerary), Money and connectivity (exchange rates saved, forex card or cash, roaming or eSIM), Safety (emergency contacts, medical information, encrypted backup, notifications enabled). Registered with `TripReadiness` (`useLegacy = false`), so the dashboard hero, the tile and this page show the same percentage. Automatic where the phone can see it (language pack, speech model, saved map, rates age, documents of the right type, plan items, hotel place, contacts, medical card, last backup, notification permission). Manual ticks, stored per trip, only for visa (a saved visa also counts), insurance (a saved policy also counts), forex or cash, roaming or eSIM. Passport: compare the expiry with the trip END date; never a universal 6-month rule; the text says "check this country's rule" unless `ReadyGo.verifiedPassportMonths` has the country (it ships empty). Each failed automatic check has a "Fix this" button to the page that fixes it. The old trip-sheet PDF and weather card stay on the page.

### Packing and to-do
Two tabs on one list, tied to the trip by `LinkKind.PACKING` (no copies; progress is `TripMath.packingProgress`). "Packing list": suggested from country (plug types), trip length (clothes stop at 7), purpose, children, and the saved forecast (`WeatherLogic.packingExtras`); groups Documents and money, Clothing, Business essentials, Electronics, Health and personal care, Weather, Children, Leisure, My items. Each item has quantity, weight of one piece (grams) and bag (Cabin or Checked); the weight card shows cabin and checked totals and compares them with limits the traveller types (the app assumes no allowance). Templates: save the list under a name, load or delete later (items already present are skipped). "Before you leave": standard tasks (web check-in, currency, hotel confirmation, airport transport, charging devices, offline downloads, passport and entry rule, copies of tickets, home, plus work tasks for business) with "Remind me": a notification N days before the start date at 09:00 (needs trip dates), through WorkManager and the Plan reminders channel; a ticked task stays silent. Quantity, weight, bag and reminder live in `tm_tready` keyed `tripId|list|item text`.

### Pickup name card
Full screen. Lines: top line (WELCOME), name (default = first of `trip.travellers`, chips for the others), company, small line. Company logo from the gallery, copied into the app's private files and shrunk to 512 px (never uploaded). Font size: Small, Medium, Largest that fits (`PickupLayout.sizes` fits every line to the real space). Second language: pick a language, the top and small lines are translated with the offline translator and shown beside the English (name and company are never translated; needs the language pack). Portrait, landscape or auto; maximum brightness switch; white card (default) or dark card; screen stays on. Settings are per trip.

### Take me back to my hotel
The hotel card is the first block of Take me back: hotel name, address in English, address in the local language (typed or imported; if missing, an offline-translator button that labels the result "Machine translation: check it with the hotel"), directions button (the maps app), distance as an ESTIMATE from the last known position with its age, hotel phone with a Call button, the offline location pin (coordinates text, Copy and Share), and "Show to taxi driver" (full-screen card, local address as large as fits). Two status lines are always shown: "Offline MAP: available / only places saved / not saved" (from the saved map area) and "Offline TURN-BY-TURN: not available in this app: use the compass arrow and straight-line distance, or Organic Maps". The off switch, follow guard, compass arrow and breadcrumbs below are unchanged.

## Trip > My plan (smart itinerary, Android, copy this on iPhone)

Page "Plan" (opened from the Trip tile "My plan" and the day block). Data: the existing Plan table (`event`: title, start, notes, place, lat, lon) plus ONE side record per item keyed by event id (Android `PlanExtraStore`, settings file `tm_plan`, JSON `extras`; in the encrypted backup, erased with the real data, empty in decoy mode). No database change. An item without a record behaves as before (one reminder 15 min before, upcoming, type guessed from its title).

Side record (short JSON keys): `ty` type (flight, hotel, meeting, sight, food, transport, other), `end` end ms (0 none), `ld` reminder leads in minutes (absent = [15]), `cf` confirmation number, `dc` linked Documents ids, `fl` linked files [{u uri, n name}] (links only, never copied, never uploaded), `st` COMPLETED/CANCELLED (absent = decided by the clock), `rp` repeat {k none/daily/weekly, u last epoch day} (one rule, max 400 occurrences, max 1 year), `sk` skipped epoch days, `tz` zone id the time was entered in, `la`/`lt` leave-alert flag and the moment worked out when saved.

Layout, top to bottom: header; "All my plan" switch (off = only the active trip via `TripMath.eventsFor`; new items are linked to the active trip); zone note when destination and phone clocks differ, with chips Destination time / Phone time (destination = trip `tz`, else the single zone of the trip's country, else phone; a menu sets the trip's `tz` when the country has several); segmented tabs Day | Week | Agenda; Day: chips "Day N / date" (trip days, else today + 14 days and any day with items), heading "Day 1 - 10 December 2026 (Thu)", numbered timeline with a type icon on the line and a card (time range, title, place, length, chips: Reminder 3 hrs before / Repeats / Booking), tap a card to open it (notes, confirmation, linked documents and files, leave-by estimate, actions Edit, Mark done, Cancel (removes reminders), Skip this day, Delete); Week: Monday-first week with prev/next, one card per day; Agenda: all upcoming grouped by day, "Show earlier items"; gold button "Add activity"; "Export to calendar (.ics)"; "Clear past items" (never deletes a repeating item).

Form: type chips, what, day chips + Other date, start / end text and length buttons (30 min, 1 h, 1.5 h, 2 h, 3 h), time zone chips, repeat (none / every day / every week + until date), reminders (chips 0, 15, 30, 45 min, 1 h, 3 h, 1 day, 2 days + custom number with min / hours / days, at most 5), place (search saved places and pins, hotel first, or type a name; "Pin a place on the map" opens Maps), switch "Remind me when to leave (an estimate)", confirmation number, link a document / attach a file, notes. Gold Save button.

Pure logic (port these and the golden values in `PlanLogicTest`): reminder instants are start minus lead in absolute time (past leads dropped; if all are past and the item has not begun the shortest fires in 5 s); a repeat keeps the LOCAL time of day in its own zone across clock changes (23 / 25 hour days); status = cancelled, else done if marked or the end (no end: start + 60 min) has passed, else upcoming; leave-by = saved route when it fits (hotel to place) else straight-line estimate x1.3 (`LeaveBy.best`), always labelled as an estimate with no live traffic. ICS: `Ics.buildPlan` writes end times, location, one VALARM per reminder, category = type, one VEVENT per occurrence, skips cancelled items, never writes booking numbers. The old `Ics.build` is unchanged (golden vectors).

## Money (Expenses, Group, Currency, Insights) - Android structure to copy on iPhone

Four pages under the Money tab. Pure logic is in `logic/MoneyPlus.kt` (unit-tested in `MoneyPlusTest`; port these and the test values), screens in `ui/Screens.kt` (ExpensesScreen), `ui/CurrencyScreen.kt`, `ui/InsightsScreen.kt`, `ui/GroupScreens.kt`, shared pieces in `ui/MoneyParts.kt`.

Which ledger: Money opens on the ACTIVE TRIP's heading (`TripStore.active().ledger`, never in the decoy), so it reads the same expenses the Trip dashboard shows. The dashboard's expense line and the overview card both come from `MoneyOverview.build(expenses, ledger, home, rates, budget)` (`MoneyOverview.tripLine` gives the dashboard text, for example "123.40 USD spent"). Tap "All headings" for everything. Settlements ("A paid B back") are never spending.

Expenses page, top to bottom: header ("Speak it" is the voice add); Money overview card; heading chips with totals; five-way switch Add / History / Who pays / Summary / Report.
- Overview card: heading name (and "your trip: name"), spent so far in home currency, count and today's spend, budget progress bar, banner at 80% ("You have used 85% of your budget. X left.") and at 100% ("Over budget by X."), Cash / Card / Other totals, "Includes X of ATM and exchange fees", top four categories as bars with whole-number percentages that add to 100, amounts with no known home rate listed separately in their own currency (never added), a line "Rates updated N days ago (rates of 28 Nov 2026). Each expense keeps the rate saved when it was added." and a "Set a budget / Change budget" button (dialog, home currency; empty removes it).
- Home value of an expense: the home amount frozen when it was saved wins; otherwise today's saved rate; otherwise unconverted.
- Budget storage (no database change): settings file `tm_ledgers`, key `budgets`, text lines `heading TAB currency TAB amount`. Renaming or deleting a heading moves or drops its budget. All headings view uses the older single trip budget (`tm_trip` key `budget`, a number; as before it is not in the backup). `tm_ledgers` is in the backup whitelist (keys names, last, budgets) and erased with all data.
- Add card, top to bottom: Scan receipt / From a photo (reads total, shop, currency on the phone), optional "keep the photo" (below), BIG amount display with a currency box and quick currency chips (default currency and home), number pad (1-9, point, 0, Del; two decimals, 12 digits; `Keypad.press`), What for (text) with Recent chips (last six different titles) or Did you mean chips while typing, Category chips (Auto, Food, Transport, Stay, Shopping, Activities, Other, Fees; Auto guesses from the title), Paid with chips (Cash, Card, Other; tap again to clear), optional ATM or exchange fee, Paid by, Shared by, Which heading, New heading, Business, Also send to a group, then ONE gold button "Save expense".
- Fee: saved as a second expense under category "Fees" (same heading, payment, currency, only the payer shares it), so no database change. It counts in the total and in "of which fees".
- Receipt photos: when kept, a small JPEG copy (max 1600 px) goes to private app storage `files/receipts/e<expenseId>.jpg` (iPhone: the app's private Documents area, excluded from backup and from the Photos library). History shows "View receipt photo" with Close and Remove photo. Deleted with the expense and by Erase all data; NOT in the backup file; never kept in the decoy. Reports and exports do not include photos.
- Who pays: allowance, by day, each person's share, then "Who pays whom" (fewest payments, `Splitter.settle`; biggest debtor pays biggest creditor) with Mark paid per line and "Send a reminder message" (`SettleMessage.build`, plain text through the share sheet).
- Summary and Report modes unchanged (PDF and CSV via share sheet; the PDF note now says photos are not included).

Group page: unchanged sync features; "Who pays whom" now says these are the fewest payments and has "Send a reminder message" (`SettleMessage`, group name as the title).

Currency page: header "Rates updated N days ago (date)"; a warning card at 3 days (plain) and 7 days (red, "may be far off"), or "Tap Update rates once while online" when none; card "Convert or check a price": From / To pickers with Swap, Save pair, big amount with number pad, "Read a price with the camera" / "From a photo" (on-phone text reader, first price found, photo deleted at once; typed input always works), result both ways plus "Rate: 1 USD = ... Rates updated N days ago" (red when old); Update rates; Saved pairs with sparklines; Quick prices; Tip calculator (uses the amount above: 0, 5, 10, 15, 20 percent, people stepper, round total up, tip, total, per person, total at home); Card, ATM or exchange desk comparison. Tip maths: `TipMath.compute` rounds to cents.

Insights page: heading chips (the trip's is labelled "(this trip)"; Personal and others are the trip-vs-personal filter), Total spent (per day, allowance, cash / card / other, fees, unconverted), By day (7 or 30 days, bars with guide lines and a stated scale), By category (donut plus bars with percentages), By person (bars, only with two or more people), Budget (same stored budget as the overview), Reports (Business only tick, Share spreadsheet CSV, Share PDF report via `PdfDocument`). Charts are drawn with the platform canvas, no chart library.


## Menu pages (Offline Center, All settings, Help and support)
Page names (same on Android and iPhone): `Offline`, `AllSettings`, `Help`; Help opens `HelpHowTo`, `HelpPrivacy`, `HelpTerms`, `HelpAbout`, `HelpCredits`, `HelpReport` one step deeper (Back returns to Help). `Settings` stays the AI settings page. Every old link still resolves (`NavLayoutTest`).
- **Offline Center**: Storage card (sentence "X used for offline use. Y free on this phone.", bar, **Wi-Fi only** switch, on by default; stored as `tm_offline.wifi_only`, in the backup whitelist and erased with the real data); **Suggested for my trip** (active trip's country: its language pack, a map of the country (opens Maps, the traveller picks the area), clearer listening; each with a button, the first one gold; never downloads by itself; refused with a plain message when Wi-Fi only is on and the phone is on mobile data); then one card per kind with real sizes read from disk: Offline maps (MapOffline area bytes), Language packs (ML Kit folders measured together and shared out, shown as "about"), Offline speech models (Vosk), Clearer listening (engine plus models, with Download buttons for the models not yet installed), Saved places lists (area files, plus counts of cached places and saved pins), Trip files and logos (imported trip files are listed but deleted only from My trips). Delete asks first and says what stops working. iPhone: same cards, reading the sizes of its own model and map files.
- **All settings** (one scrolling page of cards): AI (link to AI settings, with on/off line), Listening and translation quality (the same controls as the Translate tab), Home country and currency (the Home "Save your home" dialog), Units (fixed, metric, said plainly), Notifications (open the system notification settings, backup reminder switch), Text size (Senior mode switch), Appearance (Dark by default, Light, or Auto to follow the phone), App language (English only), Lock (30 s grace stated, link to Backup and security for PIN, decoy PIN, wipe limit).
- **Help and support**: list page with How to use the app (bundled `howto.md`), Report a problem, About (version name and build number from the package, test or release), Privacy policy, Terms of use, Credits and licences (bundled copies of docs/PRIVACY-POLICY.md, TERMS.md, CREDITS.md in `assets/help`, a test keeps them equal). Text is drawn with plain Text from a tiny reader (headings, bullets, tables as lines), no web view. The `[OWNER NAME]` and `[CONTACT EMAIL]` placeholders are shown as "to be filled in by the owner" with a Draft note. Report a problem shows the saved crash report (copy, share, delete) and a button that builds a plain note: app version and build, phone model, Android version, storage numbers per kind, last exit reasons; no names, trips, documents or expenses; copy or share only, nothing uploads.

## Get ready, Way back, Free up storage (android/getready)

- **Trip tab**: after the gold "Take me back to my hotel" button come an outlined "Way back on the map" button and the **Get ready** card ("Get ready for <trip>", or "Ready for offline" with a tick). Pages `GetReady` and `WayBack` are Trip pages (Back arrow, `NavData.tripPages`).
- **Get ready page**: ONE gold button "Get ready for this trip (N MB)", the list of what will be saved, a Wi-Fi only switch, optional speech pack ticks. While running: one percent and bar, one row per item (check / ... / cross with the reason), Cancel. Finished: "Ready" or "Almost ready" with Try again, and Done.
- **Home**: the same Get ready card only while the active trip is not ready, and ONE free-up card ("Welcome home. Free up N MB") with Delete and Later, only after a trip is over. Neither shows in the decoy.
- **Way back banner** (top of every screen, only offline and only when far from the hotel): "You are 30 km from your hotel. Open the way back", Open and Later. The **Way back page** is the saved offline map fitted to you and the hotel, with distance and arrow on top, one line about the map, and one Done button.
- **Offline Center**: a "Get ready for this trip" button and "Delete the packages of past trips".
- **All settings > Way back**: one choice, Off / 2 / 5 / 10 / 30 km.
- **Update 2026-12-08 (android/proposals-2)**: the Get ready page is now the middle of Ready to go? (percent, download part, checklist); route `GetReady` opens Ready. Offline Center: "Suggested for my trip" and the Get ready button are replaced by a card "Ready for my trip" with Open Ready to go?. Country picker is a searchable dialog. Plan form has a More options fold. History rows open an expense for editing.
