# 10. Final design verification (end of round 1, 2026-12-30)

Direction chosen by the owner: hybrid (Concept C's simple structure and accessibility rules, Concept A's midnight and brass look as the dark theme). Dark stays the default; Light and Auto are options in Settings > Appearance.

## What was verified
| Check | Result | Evidence |
|---|---|---|
| Unit tests | 1,296 run, 0 failures, 2 skipped (7 new: contrast guards in both looks, theme preference) | Gradle 8.7, JDK 17 |
| Debug build and release (R8) build | Both compile and package | local |
| Dark look unchanged by the colour refactor | Home and Speak compared before and after | `screens/dark-regression/` |
| Light look | 52 of 54 screens viewed in light, plus the setting changing live and surviving a restart | `screens/light-step2/`, `light-step3/`, `light-step5/` |
| Landscape | Home, Expenses, SOS: side rail, centred column | `screens/after-landscape/` |
| Small phone (720 x 1280, 320 dpi) | Home, Expenses, SOS | `screens/after-responsive/small/` |
| Large text 200% | Home, Expenses, SOS; one real bug found and fixed ("More" split into "Mo / re") | `screens/after-responsive/font20b/` |
| Privacy, encryption, PIN, wipe, shared iPhone contracts | Untouched (only a look-only preference was added and is kept on wipe by design) | `WipeCoverageTest` passes |
| Before and after score | 67 before, 71 after on 15 screens; the 80 goal is NOT reached | `09-VISUAL-QUALITY-SCORECARD.md` |

## NOT verified (honest list)
- Any real phone. TalkBack, switch access, colour-blind view, right-to-left.
- Tablets, foldables, split screen (the width cap and rail are in the code, never seen on such a device).
- Screens with real data (trip, expenses, plan, saved maps). Everything was captured in the empty-data state.
- Documents (a protected screen), PIN lock screens, widgets, notifications, app shortcuts, the lock-screen emergency card, the iPhone app.
- The release (R8) build was compiled but not installed and used this round.
- Camera, Pickup card, Way-back map and the Places page keep their own dark or fixed colours in the light look (by design for photo or map screens, but not tuned).
- Cold start on the emulator takes 25 to 30 seconds; real-phone speed is unknown.
- The short dark flash at start-up in the light look.

## Left for later (not part of round 1)
Speak first-run dialog to an inline card; Compare and Take me back restructure; remaining 17 raw switches; one button set; reduce-motion; Explore second tab row; tablet and TalkBack testing; scorecard re-run after those.
