# 25. Final app rating (Travel Buddy 0.23.0, build 35, end of 2026-12-30)

**Headline: 74 out of 100 (7.4 / 10), self-assessed, confidence LOW to MEDIUM.**
Meaning: a strong, unusually complete, privacy-first beta that is ready for a **closed real-phone test round**, **not yet ready for a public store launch**. The rating is the author's judgement from code, emulator measurements, screenshots and documentation research. It is not a user score, no real phone and no outside tester has been involved, and competitors were never installed, so the number must not be advertised or compared with other apps' store ratings.

## Scorecard (same framework and weights as `04`)
| Category | Weight | Score | Weighted | What moved since the first scorecard (71.5) | Confidence |
|---|---|---|---|---|---|
| Premium visual design and consistency | 15% | 7.2 | 1.08 | Light and Auto themes, empty states, calm hints; Places and Camera keep own palettes | LOW-MED |
| Simplicity and ease of use | 15% | 7.0 | 1.05 | Menu lists every page, SOS medical button, inline language card, calm Compare, shorter Take me back, visible Report and who-owes | LOW (no user test) |
| Feature accessibility and navigation | 10% | 7.5 | 0.75 | Search finds every Menu page (14 added); core tasks 1 to 2 taps | MEDIUM |
| Functionality and completeness | 15% | 7.6 | 1.14 | Paste a booking confirmation to fill a plan item; gaps remain: public transport, offline routing of new routes, flight tracking, entry rules, localisation | MEDIUM |
| Offline capability | 10% | 8.5 | 0.85 | unchanged; never tested on a real phone | MEDIUM |
| Privacy and security | 10% | 9.0 | 0.90 | unchanged; no independent audit or traffic capture | MEDIUM |
| Performance and reliability | 10% | 6.0 | 0.60 | unchanged: 1,299 unit tests pass; release cold start 3.1 to 6.2 s on the emulator; battery, jank, low-end unmeasured | LOW |
| Innovation and differentiation | 5% | 8.0 | 0.40 | unchanged | MEDIUM-LOW |
| Universal accessibility | 5% | 6.0 | 0.30 | 24 switches are now labelled one-tap rows (2 raw switches remain, one already labelled), reduced-motion respected for the listening orb, 200% text tested; **TalkBack never run** | LOW |
| Cost and cross-platform | 5% | 6.5 | 0.33 | free, no account; iPhone app still behind | MEDIUM |
| **Total** | 100% | | **7.40 / 10** | up from 7.15 | **LOW to MEDIUM** |

## Strengths that carry the score
No account, no ads, no analytics; whole-app offline design; encrypted storage and lock model; one-tap SOS; Take me back with GPS only; Show this to a local cards; free; 1,299 passing tests; light and dark themes with contrast tests; landscape and large-text handling.

## What holds the score back (all evidenced)
1. **Never run on a real phone** by anyone but the developer; no TalkBack run; no battery, jank or low-end data; no crash data from users.
2. **Feature gaps:** public transport, offline routing for new routes, flight tracking, entry-requirement check, calendar import, English-only UI, iPhone behind.
3. **Content risk:** phrases and country facts have no native or expert reviewer.
4. **Owner items open:** privacy policy not published, Play declarations, store listing, signing and release steps.
5. **Two raw switches** remain (a per-site switch in live comparison, and the ready-check tick which already has a spoken label); button styles are still mixed.

## Launch readiness verdict
| Stage | Verdict |
|---|---|
| Developer and emulator testing | Done as far as an emulator can go |
| Closed test with 3 to 5 real phones | **Ready now** (use `docs/TESTER-GUIDE.md`) |
| Google Play closed or open test | Not yet: owner items and a real-phone round first |
| Public launch | Not yet: needs the real-phone round, TalkBack pass, native-speaker review, published policy |

## How to raise the rating (measurable)
Real-phone timed tasks and a TalkBack pass (+0.5 on accessibility and simplicity evidence), publish the policy and review phrase languages (+0.3 on trust), offline routing hand-off and booking parser polish (+0.2 functionality), tablet and iPhone parity (+0.3 cost and platform). A realistic next target after a successful tester round is 78 to 80 of 100, to be earned with evidence, not assumed.

---
## Final close-out (owner asked for every category at 9 or above)
Final rating after the last engineering round: **74 to 75 out of 100** (accessibility semantics added: page and card titles are now announced as headings and the page header is read as one unit; evidence for the score is still code-only, so no category score was raised on this change alone). **The 9-plus target was not reached and cannot be reached by code alone.** Scores only rise with evidence:

| Category | Now | Gap to 9 | What closes it | Who |
|---|---|---|---|---|
| Visual design | 7.2 | outside rating, one button set, Places/Camera on the theme, competitor side-by-side | raters, design pass | tester, me |
| Simplicity | 7.0 | no user test | think-aloud with 5 people per profile, then fixes | tester, me |
| Navigation | 7.5 | no timed data | timed 30 tasks; settings individually searchable | tester, me |
| Functionality | 7.6 | public transport, offline routing of new routes, flight tracking, entry rules, translated interface | months of work; some need hosting | owner decides, me |
| Offline | 8.5 | no real-phone airplane-mode proof, no offline routing | real-phone round | tester |
| Privacy | 9.0 | at target on current evidence | publish the policy; independent traffic capture | owner |
| Performance | 6.0 | mostly unmeasured | startup, battery, jank on 2 real phones (procedure in doc 15) | tester |
| Innovation | 8.0 | one or two more shipped flagships (Emergency mode, arrival guide) | build | me |
| Accessibility | 6.0 | TalkBack never run | TalkBack pass, fixes, users with impairments | tester, me |
| Cost and platforms | 6.5 | iPhone behind, tablets untested | a Mac; tablet emulator | owner, me |
