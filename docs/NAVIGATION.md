# Navigation (Android v2, copy this on iPhone)

Goal: fewer places to look, one clear way to get everywhere, big touch targets. Nothing was removed; every page and every old link still works.

## The shape

```
Bottom bar (5 tabs):  Home | Translate | Explore | Trip | Money

Top bar on every main page:   [title or Back]  ...  Search   SOS   Menu
  Translate only: a microphone with an "HQ" badge (clearer listening, see below)
  Explore only:   a small "Ask" next to the title (opens the assistant)

Second level (one block of big choices, never a scrolling row, each at least 48 dp):
  Translate: Speak | Talk | Chat | Camera
  Explore:   Maps | Nearby | Places | Guide | Planner
  Money:     Expenses | Group | Currency | Insights
  Home, Trip: none (Trip is one page that lists everything)
```

Pages that open on top of a tab (they show a Back arrow in the top bar):

- **Trip list** (the Trip tab itself): a gold "Take me back to my hotel" button, then My plan, Documents, Ready to go, Packing and to-do, My trips, Pickup name card, and (Business mode only) Meetings, Clients.
- **Menu** (top bar, right): three headings. *Safety and backup*: SOS, Backup and security, Passwords, Privacy and storage. *Travel info*: Notes, Language packs, Country essentials, Time and calls, Destination facts, My travels. *Me and the app*: My details, AI settings. Then an "About" card with the version.
- **Assistant**: the gold "Ask Travel Buddy anything" bar on Home, the small "Ask" in Explore, and every old Assistant link.
- **Search**: the magnifier in the top bar.

Why five tabs and these five: the old bar had six tabs and each had a scrolling second row (up to six names), 40+ places in all. Travellers think "I need to talk to someone", "where is it / what is near", "my own trip papers and plans", "my money". The AI tab was a mixed bag (assistant, guide, planner, places, seasons, trips); its items now sit with what they are about. Rarely used pages (notes, language packs, facts, passwords, settings) moved to the Menu, one tap away from anywhere. SOS is always visible, calm (outlined, not a red banner), one tap.

## Before to after

| Before | After |
|---|---|
| Tabs: Home, Money, Translate, AI, Trip, More | Home, Translate, Explore, Trip, Money |
| Money > Expenses, Group, Currency, Insights | Money > the same four |
| Translate > Speak, Talk, Chat, Camera | Translate > the same four (Phrases is inside Chat, as before) |
| AI > Assistant | Assistant page: Home gold bar, "Ask" in Explore |
| AI > Guide, Planner | Explore > Guide, Planner |
| AI > Places (Destinations) and This month (Seasons) | Explore > Places (one page, switch "All places / This month") |
| AI > My trips | Trip list > My trips |
| Trip > Maps, Nearby | Explore > Maps, Nearby |
| Trip > Back (Take me back, taxi card) | Trip list: gold button on top |
| Trip > Plan, Meetings, Clients | Trip list > My plan, Meetings and Clients (Business only) |
| More > Documents, Ready, Packing, Pickup card | Trip list > Documents, Ready to go, Packing, Pickup name card |
| More > Notes, Language packs, Country essentials, Time and calls, Destination facts, My travels | Menu > Travel info |
| More > SOS, Backup and security, Passwords, Privacy | Menu > Safety and backup, and SOS also in the top bar |
| More > AI settings | Menu > Me and the app |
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

Edit on iPhone the same way: same blocks, same order, same defaults, same keys in the backup (`shortcuts`, `shortcuts_use`), same Nearby category names (`FOOD`, `ATM`, `PHARMACY`, `HOSPITAL`, `TRANSPORT`) so a tile opens the right list.

Not in the dashboard on purpose: a Toilets tile. The free places data used by Nearby has no toilets category (the query is shared with iPhone), so there is nothing honest to show yet.

## Back button

Back goes to the previous level. A page opened on top returns to what was under it (a Menu page returns to the Menu, a Trip page to the Trip list). At the root of a tab it goes Home. On Home it exits. The bottom bar always shows the current tab; tapping the tab you are on returns to its first page.

## Old links still work

Every call is `open(group, page)` (Home tiles, the Assistant, Search, widgets, notifications, "Open" buttons). The page name decides where it lands; the old group name is only used if the page name is unknown. The function is `NavData.resolve` in `ui/MoreMenu.kt`, checked by `NavLayoutTest` for every old pair.

- Phrases opens Chat on its Phrases view. Taxi opens Take me back.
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

## For iPhone

Copy the tab order, the top bar, the second-level choices, the Trip list, the Menu headings, and the routing table above. Keep page names the same as Android so links, widgets and the shared test vectors line up.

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
