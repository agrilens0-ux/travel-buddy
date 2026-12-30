# 08. Feature accessibility and reachability audit

Method: every Travel Buddy feature was traced through the real navigation (`ui/MoreMenu.kt`, `logic/Shortcuts.kt`, `logic/PageSearch.kt`) and checked against our screenshots. Taps are COUNTED from the Home screen with the app open and unlocked. Classes: IMMEDIATELY ACCESSIBLE (1 tap or always visible), EASILY DISCOVERABLE (2 to 3 taps, obvious label), MODERATELY DIFFICULT TO FIND (3 or more taps or an unobvious place), UNNECESSARILY HIDDEN, INACCESSIBLE OR BLOCKED, NOT VERIFIED. Real-user discoverability was **not** tested with people; the class is an expert judgement.

## Verified structural facts
- 4 bottom tabs (Home, Translate, Explore, Money) plus a top bar with Search, SOS and Menu on every page. SOS is reachable in **1 tap from anywhere** (except on the SOS page itself).
- The Menu shows **8 rows**; 14 more pages (Emergency kit, Emergency numbers, Passwords, Privacy and storage, Travel tools, Language packs, Country essentials, Time and calls, Destination facts, My travels, AI settings and others) are behind a gold text link at the bottom ("More: emergency card, passwords, privacy, ...") that looks like a hint, not a button (seen in screenshot 23).
- Trip pages (Plan, Documents, Ready, Packing, My trips, Pickup, Flights and hotels) open from the Home trip card, then the Trip page: 2 to 3 taps.
- Home shortcuts are user-editable; the default grid has 8 (Translate speech, Camera translate, Phrases, Currency, Maps, Documents, Flights and hotels, Language packs).
- Global search finds **data** (expenses, plan items, documents, clients, translations, checklist items, saved places, trips) and **39 pages** (`Shortcuts.all`, `PageSearch`). **It does not find these 12 pages by name or synonym: Show this to a local, Compass, Emergency kit, Passwords, Privacy and storage, Offline Center, All settings (and the new Appearance setting), AI settings, Help, Destination facts, Travel tools, My travels.** (CODE evidence: they are not in `Shortcuts.all`; confirmed by reading the catalogue of 39.) So a user who types "compass" or "privacy" finds nothing, although these are exactly the pages hidden behind the Menu link.

## Map (Travel Buddy)
| Feature | Shortest path from Home (taps) | In global search? | Class | Comment |
|---|---|---|---|---|
| SOS and emergency numbers | SOS pill: 1 | Yes (sos) | IMMEDIATELY ACCESSIBLE | Best-in-app accessibility |
| Translate by voice | Translate tab (1) or shortcut (1) | Yes | IMMEDIATELY ACCESSIBLE | |
| Camera translate | Shortcut (1) or tab + Camera (2) | Yes | IMMEDIATELY ACCESSIBLE | |
| Phrases | Shortcut (1) | Yes | IMMEDIATELY ACCESSIBLE | |
| Add expense | Money tab (1) | Yes | IMMEDIATELY ACCESSIBLE | Keypad is already open |
| Currency | Shortcut (1) | Yes | IMMEDIATELY ACCESSIBLE | |
| Maps | Explore tab (1) | Yes | IMMEDIATELY ACCESSIBLE | |
| Take me back to hotel | Home banner, widget, app shortcut (0 to 1) | Yes | IMMEDIATELY ACCESSIBLE | Two routes |
| Global search | Top-bar icon: 1 | n/a | IMMEDIATELY ACCESSIBLE | |
| Two-way conversation | Translate + Two-way (2) | Yes | EASILY DISCOVERABLE | Label "Two-way" is clear |
| Type a message | Translate + Type (2) | Yes | EASILY DISCOVERABLE | |
| Nearby places | Explore + Nearby (2) | Yes | EASILY DISCOVERABLE | |
| Split a bill | Money + Split (2) | Yes | EASILY DISCOVERABLE | |
| Places, Guide, Planner | Explore + Discover + sub-tab (3) | Yes | EASILY DISCOVERABLE | Second tab row easy to miss (screenshot 14) |
| Documents | Shortcut (1) or Trip page (2 to 3) | Yes | EASILY DISCOVERABLE | |
| My plan, Ready, Packing, My trips, Pickup, Flights and hotels | Home trip card > Trip page > item (2 to 3) | Yes | EASILY DISCOVERABLE | Needs the user to know the trip card opens a hub |
| Show this to a local | Menu (1) > row (2); app shortcut on the icon | **No** | EASILY DISCOVERABLE | Key differentiator, not searchable |
| Compass | Menu > row (2) | **No** | EASILY DISCOVERABLE | |
| Notes | Menu > row (2) | Yes (data) | EASILY DISCOVERABLE | |
| Backup and security | Menu > row (2) | Partly ("backup") | EASILY DISCOVERABLE | |
| Offline Center | Menu > row (2) | **No** | EASILY DISCOVERABLE | |
| All settings | Menu > row (2) | **No** | EASILY DISCOVERABLE | |
| Appearance (Dark, Light, Auto) | Menu > All settings > scroll (3 plus scroll) | **No** | MODERATELY DIFFICULT TO FIND | New this round |
| Help | Menu > row (2) | **No** | EASILY DISCOVERABLE | |
| Emergency kit and medical card | SOS pill > Emergency kit button (2); Menu needs the hidden link (3) | **No** | EASILY DISCOVERABLE via SOS | Emergency feature behind a button that looks secondary (outlined, gold text) |
| Check-in timer, Keep my trail | SOS page, scroll down (2 plus scroll) | Partly | MODERATELY DIFFICULT TO FIND | Long page; important safety tools below the fold |
| Insights (charts) | Money > Expenses > More menu > Insights (3) | Partly | MODERATELY DIFFICULT TO FIND | Hidden in an overflow menu |
| Passwords, Privacy and storage, Travel tools, Language packs, Country essentials, Time and calls, Destination facts, My travels | Menu > "More:" text link > row (3) | Mostly **No** | **UNNECESSARILY HIDDEN** (the link is the only door) | Language packs also reachable from Translate banners |
| Meetings, Clients | Only listed in Business mode (mode switch first) | Yes | MODERATELY DIFFICULT TO FIND | Reasonable: advanced, context-gated |
| AI guide | Explore > Ask (2) | Yes | EASILY DISCOVERABLE | Needs setup before use |
| Widgets and app shortcuts | System UI | n/a | NOT VERIFIED (users must know to add them) | |
| Anything for a real traveller who has not read help | (user test needed) | | NOT VERIFIED | No user test done |

## Findings
1. **F1 (high value, small effort):** extend page search to every Menu page with plain synonyms (compass, privacy, password, help, medical, allergy, settings, theme, dark mode, battery...). Evidence is code-level and certain.
2. **F2:** the bottom "More:" Menu link should be a visible button or the pages should be grouped by the five sections already in the code (`MoreMenuData.sections`).
3. **F3:** put Emergency kit and the medical card as a first-level action on the SOS page (a primary button), not an outlined secondary one.
4. **F4:** surface Insights as a visible Money sub-tab or card.
5. **F5:** the check-in and trail tools on SOS deserve a short "Safety tools" section header near the top.
Nothing here requires removing a feature.

## Not verified
Time for a first-time user to find each item (no usability test), one-handed reach (thumb zone) measured on a real phone, TalkBack navigation order, search ranking quality.
