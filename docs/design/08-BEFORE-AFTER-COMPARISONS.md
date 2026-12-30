# 08. Before and after comparisons

**Not started.** No screen has been redesigned, so there is no "after". This file is reserved for the implementation phase.

"Before" evidence already captured: `screens/before/` (54 screenshots), `screens/contact-sheets/`, `screens/responsive/`.
Design directions (not the app): `concepts/concept-A-overview.png`, `concept-B-overview.png`, `concept-C-overview.png`.

Rule for later: every changed screen gets a before and after pair from the same emulator, same data, same text size, plus a re-score with the method in `09-VISUAL-QUALITY-SCORECARD.md`.

## Direction chosen (2026-12-30): hybrid
Owner chose the recommendation: Concept C's simple structure, large targets and a light theme, wearing Concept A's midnight and brass look with serif headings as the dark theme.

## Slice 1 (implemented, tested on emulator, not pushed)
| Change | Before | After | Evidence |
|---|---|---|---|
| Offline notice | Full-width box, 2 lines | Small chip, one line ("Offline: saved data and maps still work") | `screens/after-slice1/sheet.png` vs `screens/before/` |
| SOS call button | Soft salmon, standard height | Emergency red `#D92D20`, white text (5.0:1), 64 dp tall, larger label | same |
| Control outlines (text fields, outlined buttons) | 2.1:1 | about 4.7:1 | computed, `Theme.kt` `outline` |
| Page header at text size above 130% | Title and subtitle | Title only, so content stays above the fold | `after-slice1/font20/` |
Verified: build on Gradle 8.7, 1,289 unit tests pass (0 failures, 2 skipped), emulator screenshots at normal and 200% text. NOT verified: real phone, TalkBack, landscape. Card borders (decorative) were left as they are.

## Slice 2 (implemented, emulator-checked, not pushed)
Home greeting card: the two clock tiles became one line ("Kolkata 4:32 AM", plus "Home <time>" or "+ Add home time"), so the trip card and shortcuts rise higher. Evidence: `screens/after-slice2/01-Home.png` vs `screens/before/01-Home.png`. 1,289 unit tests pass. The first capture attempt showed the loading screen and then the launcher on a slow cold start; a plain relaunch showed the page correctly and no crash was logged. The rest of Home (one "Next" card, four big actions) is NOT done yet.

## Light theme, steps 1 and 2 (implemented, emulator-checked, NOT offered to users, not pushed)
- Step 1: light colour scheme (warm white, ink text, deep brass `#8A6410`) defined next to the dark one, plus `ThemeContrastTest` (dark and light text pairs at least 4.5:1, outlines at least 3:1). The app still starts dark.
- Step 2: the 4 brand colours that must flip (gold, bright gold, ivory, obsidian) now come from `BrandNow` and follow the theme in 21 files; the bronze hero cards are always dark (`DarkScope`) so their text keeps its contrast. A debug-only switch (`--ez debug_light true`, debug builds only) shows the light look for testing.
- Evidence: `screens/light-step2/` (12 screens in light), `screens/dark-regression/` (Home and Speak unchanged in dark). 1,292 unit tests pass.
- Known open items before the setting can be shown to users: selected segmented buttons (dark text on brass, about 3.4:1, too low, seen on All settings and Backup), about 100 hard-coded colour literals in 28 files not yet reviewed, the other 40+ screens not yet looked at in light, TalkBack and real-phone checks not done.
- Cold start on this emulator takes about 25 to 30 seconds ("Opening your data..."); real-phone speed is unknown and should be measured.

## Light theme, steps 3 and 4 (implemented, emulator-checked, not pushed)
- Step 3: ink on theme-gold surfaces now follows the theme (`BrandNow.onGold`: dark ink on bright gold, white on deep brass), which fixes the low-contrast selected segmented buttons. 24 more screens checked in light (`screens/light-step3/`); only Places (Explore > Discover) stays a dark panel in light mode because it has its own private dark palette and photo cards (left as it is for now).
- Step 4: Settings > All settings > Appearance: Dark (default, unchanged for everyone), Light, Auto (follows the phone). It applies at once, survives a restart (`screens/light-step3/settings-appearance-light.png`, `home-after-restart-light.png`), and the status bar icons turn dark in the light look. The setting is a look-only preference kept on wipe (no personal data). 1,296 unit tests pass (4 new).
- Not done: remaining private palettes (Destinations, Camera, Pickup card, Compare) and the rest of the 54 screens in light, the brief dark flash on start-up in the light look (the start-up window is dark), TalkBack and real-phone checks.

## Slice 3: Home attention line (implemented, emulator-checked)
The tall "You are offline with no saved map..." card became one slim row (text, Open, close icon with a spoken label). With slice 2 (one-line clocks), the greeting, the trip card and the whole 4 x 2 shortcut grid now fit on the first screen (`screens/after-slice3/01-Home.png`, shown in the light look). I did not add a separate "four big buttons" block: the existing configurable "Do it now" grid already does that job, and replacing it would break users' own shortcut choices. 1,296 unit tests pass.
