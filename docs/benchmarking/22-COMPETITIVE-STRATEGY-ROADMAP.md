# 22. Competitive strategy and roadmap (proposal; owner approval required for everything)

Principles: evidence before claims; fix discoverability before adding features; keep privacy, offline and the four-tab structure; one change at a time with before and after screenshots, unit tests and an emulator check; never push or merge without approval.

## Stage 0: evidence (2 to 3 weeks, no code risk)
| Item | Output |
|---|---|
| Real-phone round for Travel Buddy: 30 timed tasks, TalkBack, offline, startup, battery | measured replacements for every ESTIMATE and NOT TESTED cell (docs 09, 14, 15) |
| Competitor hands-on timing in 4 to 6 apps (TripIt, Wanderlog, Splitwise or TravelSpend, Google Translate, Organic Maps, Google Maps) | real competitor tap and time data |
| Matched screenshot comparison done by people | doc 06 side-by-side |
| 5-person think-aloud test per profile (first-time, elderly, business) | learning-curve evidence (doc 10) |
| Native-speaker review of the 10 phrase languages and the 8 card languages | removes the top accuracy risk |

## Stage 1: before public launch (P1, about 2 weeks of work)
Search coverage of all pages (card 1); Menu sections (card 2, needs approval); SOS primary row and Safety tools header (card 3); who-owes line and Report button (card 4); offline map app hand-off (card 9); owner items: publish the privacy policy, store listing, signing, Play declarations. Exit criteria: unit tests green, CI green, no regression in the 15-screen scorecard, TalkBack pass on Home, SOS, Translate, Money.

## Stage 2: soon after launch (P2, 3 to 5 weeks)
Inline language card; Compare validation; Take me back simplification; booking text parser; switch rows and one button set; Places and Camera theme alignment; screen scores re-run with a second rater (target no screen under 65 and an average of 78 or more).

## Stage 3: differentiators (P3, 2 to 4 months)
Emergency mode (one screen: call, medical card, local phrases, position text); country arrival guide with official links; trip diary and recap; per-traveller profiles; Quick Settings tile; calendar file import; signed pack updates; iPhone catch-up if a Mac is available; interface translation starting with Hindi.

## Stage 4: long term (6 months and beyond)
Offline road routing from small area files (only if hosting is possible); optional on-device language model; menu allergen assist only with native word lists and careful wording; nearby text messages between group phones.

## Measures that define success
| Measure | Today | Target | How measured |
|---|---|---|---|
| Median taps for the 30 tasks (Travel Buddy) | counted (doc 09) | 10 percent fewer on the 8 worst tasks | COUNTED again |
| Pages findable by search | 39 pages plus data | 100 percent of Menu pages | unit test |
| Screen scorecard average (24 groups) | 68.3 | 78 or more, none under 65 | re-score, second rater |
| TalkBack coverage | 0 screens | core 10 screens pass | real phone |
| Cold start median on a real mid-range phone | not measured | recorded, then under 3 s as a goal | doc 15 procedure |
| Crash-free sessions in testers | unknown | recorded | tester group |
| User-reported "could not find X" | unknown | lower after the Menu change | test notes |

## Risks
Content accuracy, solo capacity, third-party service terms, platform rules, scope creep. Mitigation: fewer, evidenced changes; sources and dates on content; owner-approved navigation changes.
