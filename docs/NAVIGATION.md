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
