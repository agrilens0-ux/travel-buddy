# 00. Research progress (updated 2026-12-30)

Purpose: so any later session can continue without repeating work. Branch `launch-prep-and-simplify`. Research and documentation only: **no application code was changed for this task.**

## How the evidence was gathered (read this before trusting any number)
| Label | Meaning |
|---|---|
| MEASURED | Done by us on the Travel Buddy release build on the Android emulator (AVD `tm`, x86_64, Android 16, 2 GB RAM, software GPU). Emulator numbers are indicative only, never equal to a real phone. |
| COUNTED | Number of taps and screens counted from the real Travel Buddy navigation code and our screenshots. Not timed by a human. |
| DOC | Read in an official page (website, App Store listing, help page) by a research agent on 2026-12-30. |
| REVIEW | Read in public user reviews or independent articles. Sample sizes are stated; never representative of the market. |
| ESTIMATE | Our own reasoning from documentation or general knowledge, **not executed**. Used for competitor tap counts. |
| NOT VERIFIED | Could not be confirmed. Never treated as a pass or a fail. |

**We did not install or use any competitor app.** Every competitor statement is from documentation, store listings or reviews. Google Play pages could not be read by our tools, so all competitor store snapshots are Apple App Store (US) unless stated.

## Status by phase
| Phase | State |
|---|---|
| 1 Baseline (inspect Travel Buddy, screenshots, inventory) | Done. 54 screens before and 100+ after-redesign screenshots exist (`docs/design/screens/`). Inventory in `docs/design/01-EXISTING-SCREEN-INVENTORY.md`. Release-build measurements taken today. |
| 2 Competitor research | Wave 1 done (6 files, 41 apps and benchmarks, `research/A` to `F`). Wave 2 done: 522 reviews read (`research/G`, `H`), offline, size and tracker gap-fill (`research/I`). |
| 3 Deep benchmarking (80 audits, 141-row feature matrix) | Done: `03`, `24`; many cells NOT VERIFIED by necessity. |
| 4 Visual and simplicity analysis | Travel Buddy side is evidenced (screenshots). Competitor visuals are NOT compared side by side because no legally reusable competitor screenshots were saved; store links are given instead. |
| 5 Strategy | Done: `17` to `23`. |
| 6 Owner review | **STOP: waiting for the owner's approval. Nothing will be implemented.** |

## Research files (raw, with sources)
`research/_BRIEF.md`, `_BRIEF2-reviews.md` (instructions), `A-trip-planners.md`, `B-maps-navigation.md`, `C-translation.md`, `D-travel-finance.md`, `E-discovery-prep.md`, `F-design-benchmarks.md`, then wave 2: `G-reviews-planners-finance.md`, `H-reviews-maps-translate-discovery.md`, `I-gap-fill-offline-size-privacy.md`.

## Important findings about the competitor landscape (status changes)
- **TripCase:** reported discontinued (April 2025) from third-party pages; Sabre's own notice not read; MEDIUM confidence.
- **Sygic Travel** was renamed back to **Tripomatic** (November 2024): one product, alive.
- **SayHi:** appears discontinued (forum posts, no official notice found), LOW confidence.
- **Organic Maps** forked as **CoMaps** in 2025; **MAPS.ME** now has ads and PRO subscriptions; **Citymapper** alive (Via, 2023); **Tricount** was bought by bunq and removed CSV and PDF export in its new app (vendor help centre).
- **Flighty** is Apple-only; **Aviate** (2026) is an Android counterpart.

## Known gaps in the research (carried into every document)
Google Play listings and data-safety labels unreadable; very few reviews read in wave 1; offline pack sizes mostly unverified; no hands-on use of any competitor; no real-device Travel Buddy testing (the owner's phone round has not happened).

## Next steps if the owner approves
1. Real-phone test round for Travel Buddy (the same 30 tasks, timed with a stopwatch, TalkBack on).
2. Hands-on timing of the same 30 tasks in 4 to 6 competitor apps installed on one reference phone (the procedure is in `09-TAP-COUNT-AND-TASK-EFFICIENCY.md`).
3. Re-run the weighted scorecard with the new evidence.

## Deliverables checklist (all written 2026-12-30)
00 progress, 01 competitor inventory, 02 sources (236 URLs), 03 feature matrix (141 rows), 04 scorecard (provisional), 05 review analysis, 06 visual comparison, 07 simplicity, 08 feature accessibility, 09 tap counts, 10 cognitive load, 11 screen benchmarking (24 groups), 12 visual comparisons (annotations, charts, diagram in `screens/`), 13 complexity audit, 14 accessibility, 15 performance (measured), 16 privacy and offline, 17 SWOT, 18 gap analysis, 19 USP, 20 App Store positioning, 21 improvements, 22 roadmap, 23 executive summary, 24 the 80 audits.
