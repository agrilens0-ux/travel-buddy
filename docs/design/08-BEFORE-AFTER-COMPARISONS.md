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
