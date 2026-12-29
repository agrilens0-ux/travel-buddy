# 01. Existing screen inventory

Captured on the Android emulator (AVD `tm`, Android 16, 1080 x 2400, software GPU) on 2026-12-30 from the debug build of branch `launch-prep-and-simplify`, with no trip, no expenses and no network (airplane mode). Screenshots: `screens/before/NN-Name.png` (54 files) and `screens/contact-sheets/before-sheet-0..5.png`. Responsive checks: `screens/responsive/`.

**Limits of this inventory (read first).** Emulator only, never a real phone. Empty-data state only: screens with a trip, expenses, a map or a plan loaded were not captured (so results lists, charts and the filled-in versions are NOT SEEN). Secure screens (Documents, PIN lock, lock-screen card) cannot be captured on purpose. Widgets, notifications, the iPhone app and the dialog states of most pages were not captured. The app has about 86 UI files and the count of screens below is what could be opened by name.

| # | Screen | How to reach | Capture status | Notes |
|---|---|---|---|---|
| 01 | Home | Home tab | Seen | Greeting card with clock, offline banner, suggestion line, trip card, 'Do it now' shortcut grid |
| 02-05 | Speak / Talk / Type / Camera | Translate tab strip | Seen (first-use 'Which language will you hear most?' dialog on top) | Needs a language pack; dialog hides the page on first use |
| 06 | Languages | Translate > Languages | Seen | Pack list, downloads |
| 07 | Assistant (Ask Travel Buddy) | Explore > Ask | Seen | Input, 2 sample chips |
| 08-09 | Guide / Planner | Explore > Discover | Seen | Country guide, trip plan form |
| 10 | Compare (flights, hotels) | Trip tools | Seen | Long form, red validation lines before any input |
| 11 | Notes | Menu | Seen | Search, New |
| 12 | Maps | Explore > Maps | Seen | Map card, Save Place / Offline Map / More |
| 13 | Nearby | Explore > Nearby | Seen | Category tiles, radius chips |
| 14 | Places | Explore > Discover | Seen | Photo cards, filters |
| 15 | Take me back | Trip | Seen | Hotel card, map, long text blocks |
| 16-18 | Plan / Meetings / Clients | Trip tools | Seen | Agenda, forms, empty states |
| 19-20 | Ready to go? / Get ready | Trip tools | Seen (two sub-names show the same page) | Readiness % with checks |
| 21 | Way back | Trip | Seen | 'No hotel saved' map placeholder |
| 22 | Packing | Trip tools | Seen |  |
| 23 | Menu | Top-right menu | Seen | 8 rows, then a text link |
| 24 | Trip hub | Trip | Seen | No-trip state |
| 25-27 | Expenses / Insights / Currency | Money tab | Seen | Keypad, 4 sub-tabs |
| 28, 31 | Group / Time | Money / Menu | Both opened Home (the sub-name has no page of its own); NOT inventoried separately |  |
| 29 | Documents | Trip tools | NOT SEEN: screen is protected from capture (black), by design |  |
| 30 | Country essentials | Menu | Seen |  |
| 32-33 | Destination facts / My travels | Menu | Seen |  |
| 34-36 | SOS / Emergency kit / Show to a local | Menu, SOS pill | Seen |  |
| 37-38 | Compass / Travel tools | Menu | Seen |  |
| 39-42 | Backup and security / Passwords / Privacy and storage / AI settings | Menu | Seen |  |
| 43-44 | Offline Center / All settings | Menu | Seen |  |
| 45-51 | Help, How-to, Privacy, Terms, Credits, About, Report | Menu > Help | Seen (How-to and Privacy long text pages checked as pictures only) |  |
| 52-54 | My trips / Pickup card / My details | Menu | Seen |  |
| - | Welcome (first run), PIN lock, recovery, lock-screen emergency card, widgets, notifications | System | Welcome seen. Lock screens are secure windows (cannot be captured); widgets and notifications NOT captured |  |

## Navigation structure observed
Four bottom tabs (Home, Translate, Explore, Money). Top bar on a tab: title, search, red SOS pill, menu. On a pushed page the top bar becomes a gold "Home / Back" link, so the page title appears only in the page header card. A full-width **Offline** notice sits under the top bar on almost every page. Menu holds 8 rows plus a text link "More: emergency card, passwords, privacy, language". Trip pages are reached from the Home trip card, not from a tab.

## Shared patterns
- `ScreenHeader`: dark gold-tinted hero card with round icon, serif title, one-line purpose (50 uses).
- Segmented gold pills for in-tab sections (Maps|Nearby|Discover, Expenses|Split|Currency|Insights).
- Cards with thin outline (`AppCard`, 223 uses; 66 plain `Card(` uses bypass it).
- One gold gradient primary button; outlined and text buttons otherwise.
