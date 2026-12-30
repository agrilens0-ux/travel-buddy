# 12. Visual screenshot comparisons, annotations, charts and diagrams

Files live in `docs/benchmarking/screens/`. All images show **real Travel Buddy screenshots** (emulator, release or debug build, 2026-12-30) or **charts drawn from the numbers in this folder**. Nothing here is a mock-up presented as an implemented screen. Competitor screenshots are **not included**: we did not view or save any (legal reuse and tool limits); the store pages to compare are listed in `06`.

## Annotated Travel Buddy problems (before the redesign round; red boxes added by us)
| File | What it shows |
|---|---|
| `annotated-home-before.png` | Full-width Offline box, tall greeting, tall suggestion card, shortcuts below the fold. (Fixed in round 1: chip, one-line clocks, slim row.) |
| `annotated-sos-before.png` | Soft-pink main call button, outlined Emergency kit, long page. (Call button fixed; kit and tools still to do.) |
| `annotated-menu-before.png` | 8 rows only and the "More:" text link that hides 14 pages. (Still true.) |
| `annotated-explore-before.png` | Two stacked tab rows; the second is easy to miss. (Still true.) |
| `annotated-translate-firstrun-before.png` | First-visit dialog over a blocked page. (Still true.) |

## Charts and maps
| File | Meaning | Evidence label |
|---|---|---|
| `chart-tap-counts.png` | Taps for 15 tasks: Travel Buddy COUNTED vs best competitor ESTIMATE; hatched bars are placeholders where no comparable feature was found | competitor side ESTIMATE |
| `chart-screen-scores.png` | Before and after scores for 15 screens (author's judgement) | self-assessment |
| `map-feature-accessibility.png` | Feature accessibility heat map (green = immediate, red = unnecessarily hidden) | expert judgement from code |
| `diagram-navigation-flow.png` | Navigation structure from code: tabs, hubs, Menu, hidden pages, SOS | CODE |

## Before and after sets already in the repository (Travel Buddy only)
`docs/design/screens/before/` (54 screens), `after-slice1/`, `after-slice2/`, `after-slice3/`, `light-step2/`, `light-step3/`, `light-step5/`, `after-landscape/`, `after-responsive/`, `dark-regression/`, and the three concept previews in `docs/design/concepts/`. The concept previews are **design proposals** drawn from HTML, not screenshots of the app.

## Proposed wireframes (proposals, not implemented)
Text wireframes for the three most valuable changes (see `21`):
```
HOME (target)                 MONEY (target)                SOS (target)
[Greeting, 1 line]            Today 4,200  Trip 31,600      [CALL 911 big red, 64 dp]
[Offline chip]                [Who owes: Asha owes 12 >]    [Medical card] [Say it local]
[NEXT card: dinner 8:00 >]    [keypad]  [chips]  [Save]     [Text my position]
[8 shortcut tiles]            [History] [Report] [Insights] ---- Safety tools ----
                                                            [Check-in] [Keep my trail]
```
Search page target: typing "compass", "privacy", "dark mode", "medical", "password" returns the matching page.

## To complete this deliverable properly
Capture matched competitor screens by hand (10 per group, from the store listings or by installing the apps), paste each beside the Travel Buddy screen at the same width, and add red callouts for the differences. A person or a vision-capable review is needed for that step.
