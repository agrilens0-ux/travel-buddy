# 07. Simplicity and ease of use

Basis: Travel Buddy's real navigation (code and screenshots) counted against first-party guidance (Material 3 navigation bar of 3 to 5 destinations, HIG tab bars and sheets, Nielsen's heuristics, Hick's law, progressive disclosure: research F) and against what documentation says the best relevant competitor does. No usability test with people was done, so every "complexity" call is an expert judgement, not a measured user result.

## Measured structure of Travel Buddy (COUNTED)
| Measure | Value |
|---|---|
| Bottom tabs | 4 |
| Second-level choices | Translate 4, Explore 3 (+3 under Discover), Money 3 (+Insights in a menu) |
| Menu rows visible | 8; 14 more pages behind a text link |
| Pages reachable by name | about 54 (inventory `docs/design/01-EXISTING-SCREEN-INVENTORY.md`) |
| Maximum navigation depth to a page | 4 (Menu, More link, row, sub-page) |
| Home shortcut grid | 8 tiles, user-editable |
| Home cards (default shown) | trip hero, shortcuts, today (with a trip), plus suggestion line when needed; 7 more cards hidden by default |
| Settings rows | 13 labelled switches converted; 17 raw switches remain; one Settings hub plus a separate AI settings page |

## Complexity assessment against the brief's checklist
| Aspect | Finding | Necessary or avoidable | Class |
|---|---|---|---|
| Choices at once on Home | Greeting, notice, suggestion, trip card, 8 tiles. Before round 1 about 12 visible elements on the first screen; now about 8 | Avoidable | IMPROVED, keep reducing |
| Primary actions per screen | Most pages have one gold primary button | Fine | KEEP |
| Menu depth | 4 levels to reach Passwords or Privacy | **Avoidable** | REORGANIZE |
| Repeated headings | Every pushed page has a hero header card repeating the title shown in the page name | Partly avoidable | SIMPLIFY (compact variant exists at large text) |
| Duplicate functionality | Language packs reachable from Translate banners, Menu and Offline Center; Take me back from banner, hub, widget, shortcut | Mostly helpful redundancy | KEEP, make labels identical |
| Duplicate navigation names | "Offline Center", "Language packs", "Offline", "Maps and Navigation"; "Trip", "My trips", "Trips" | Avoidable | COMBINE wording |
| Terminology | "Two-way", "Pickup name card", "Way back" and "Take me back" used for related things | Avoidable | SIMPLIFY |
| Settings count | Large (listening, translation, home, notifications, widget, text size, lock, appearance, AI) | Mostly necessary | KEEP, group under 5 headings |
| Dialogs | First-run language dialog before the user sees the page | Avoidable | IMPROVE (inline card) |
| Confirmations | Delete confirmations and the second "Delete for good" in Trash | Necessary (safety) | KEEP |
| Offline notice on every page | Was a full box; now a chip | Was avoidable | FIXED |
| Search | Finds data and 39 pages, misses 12 menu pages | Avoidable gap | IMPROVE |

## Simplest relevant competitor per feature (from documentation)
- Translate: Google Translate's first screen is the text box and a language bar (C). Travel Buddy needs a tab and a mode (Speak, Two-way, Type, Camera) = 1 more tap for typed text. Trade-off: Travel Buddy exposes modes explicitly (clear), Google merges them (faster).
- Expenses: Splitwise and TravelSpend add an expense in about 6 to 7 taps with group and description fields (ESTIMATE); Travel Buddy 5 with the keypad already open. Travel Buddy is **simpler for solo spending**, behind for **seeing who owes** (hidden in a menu).
- Maps: Organic Maps is a single map with search and a bookmarks button (B). Travel Buddy puts maps inside a tab with a page header, a search box and three buttons: heavier but also holds saved places and the hotel flow.
- Trip planning: TripIt makes the **inbox** do the work (forwarding emails) so the user types almost nothing (A). Travel Buddy's manual forms are more effort per booking, the price of not having a server.

## Where the same task can be done with fewer decisions (evidence-based)
1. Search covers every page (task 28, 30).
2. "Who owes" and Report visible on Money (tasks 20, 21).
3. One tap from Home "Today" to My plan (task 5).
4. Medical card as a primary action on SOS (task 24).
5. Remember the last Translate mode (task 9).
6. Plan form: paste a confirmation text, reuse the existing document parser (tasks 2, 3).

## Protected complexity (do not remove)
PIN and decoy PIN, delete confirmations, the "nothing is sent until you press" consent steps, permission explanations, privacy and safety wording, encrypted backup password, content sources and dates.

## Confidence
Structure counts: HIGH (code). Competitor step counts: LOW (estimates). User effect: NOT VERIFIED (no test with people).
