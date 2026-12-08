# Polish pass 1: visual verification (Android, 2026-12-09, branch `android/polish-1`)

Setup: one headless AVD `hm` (fresh `-wipe-data`, port 5750, software GPU), debug build `-PtestIdSuffix=.pl -Pwithx86`, `--ez tm_skip_lock true`, 1080x2400. Normal text and 1.6x (`settings put system font_scale 1.6`). Online (Wi-Fi) and airplane mode. Screenshots (540 px wide copies) are in `docs/tabs/polish/` (6 MB).

## Checked on screen

| Screen | Normal | 1.6x | Airplane | Result / screenshot |
|---|---|---|---|---|
| First-run language question (fresh install: Welcome, name, Continue, Translate tab) | yes | - | - | Appears at the first Translate open (02). The logic is right for a real install: first install time equals last update time, so it is not "existing". It is skipped only if the app was updated more than 60 s after install, if a pair or an answer is already stored, or if a trip with a country exists (then the trip language is used silently). |
| 5 default Home cards, brand-new user | yes | - | - | 01 (trip hero with "Start a trip", tiles, Ready to go, Safety; Today hidden with no trip). No header Edit icon any more |
| Home on the trip (Weather tile, Money line under the hero) | yes | yes | yes | 18, 33; Way back banner on top in airplane mode (29) |
| Single merged Ready page | yes | yes | - | 19, 20, 37 (percentage, what will be saved, optional speech pack, Wi-Fi only, one download button, checklist) |
| Country picker (type to search, keyboard, list height) | yes | yes | - | 16, 17, 38, 39, 42. BUG found and fixed (below) |
| Plan form short form, "More options" fold, auto-open on edit | yes | - | - | 21, 22, 23, 25 (an activity with a note re-opens with the fold open) |
| History row tap to edit an expense (Save changes / Delete / Cancel) | yes | - | - | 10, 11, 12. BUG found and fixed |
| Silent rate refresh on opening Currency | yes | - | - | A fresh phone showed "Rates from today" on first open of Currency, no spinner, no message (the emulator has internet). Not seen offline (nothing to refresh). Logic is unit tested |
| Offline Center "Ready for my trip" card | yes | - | - | 26 |
| Way back banner (airplane, hotel saved, far away) | yes | - | yes | 29, 30; Way back page 31, 32 |
| "Take me back to <hotel>" bar in Maps | yes | - | yes | 30 |
| Split a bill | yes | yes | - | 13, 35, 43. BUGS found and fixed |
| Emergency kit (home, card, location, local phrases, lost items) | yes | home page | - | 05-09, 41 |

## Bugs found and fixed here

1. Expense edit form showed "Category: Other" twice (above Save, and again in the folded summary). Now once.
2. Split a bill: with one currency the chip repeated the Currency box next to it; at 1.6x the label "Currency" broke into "Currenc / y". Chips show only when there is a choice; the box is wider and keeps one line.
3. Maps, offline blank-map notice covered the zoom buttons and the scale bar. It now leaves the right side free, and the scale bar hides while the notice shows.
4. Country picker at 1.6x with the keyboard up: the Cancel button hid behind the keyboard (fixed 320 dp list). The list is now at most 200 dp while typing and only as tall as its matches.

## Bigger or open points (not changed)

- Country picker, empty search: 7 rows then a half row (scroll hint). Fine, but the dialog is tall on short phones.
- Money and Translate tab rows wrap to two lines at 1.6x. Readable; no fix needed.
- Emergency kit sub-pages: the top-left back arrow names the page you came from (for example "Speak") and the page has its own "< Emergency kit" link. Two back routes on one screen; consider keeping one.
- The "Money today" line under the hero has generous empty space around it (48 dp touch row plus card spacing). Cosmetic.
- The Way back banner uses a cached fix (up to 30 min old) while the Way back page uses the live fix, so the two distances can differ for a moment (seen: 13071 km vs 6216 km after a mock GPS jump).

## Not verified on screen

- Free up storage card with a real package: needs a finished trip plus a recorded download of a language pack (the planner lists only what is really on the phone). The Offline Center empty state ("Nothing to free up...") was seen (26). Logic is unit tested (`FreeUp`).
- Way back and the hotel bar at exactly 30 km: the hotel pin was saved at the map centre, not near the mock GPS (the screens showed 1120 km to 13071 km). Banner, page and bar all showed; the 30 km threshold itself is unit tested.
- Rate refresh while offline or with old rates.
- 1.6x for the plan form, expense edit, Offline Center, lower Ready checklist, Way back and Maps screens.
