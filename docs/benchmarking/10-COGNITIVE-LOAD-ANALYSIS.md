# 10. Cognitive load and learning-curve analysis

**Evidence basis:** structure counted from code and screenshots; first-party principles from research F (Nielsen's heuristics, Hick's law, Fitts's law, progressive disclosure, recognition over recall, each with an authoritative source there). **No participant was observed**, so learning-curve statements are expert predictions, not measurements.

## Questions from the brief
| Question | Finding | Confidence |
|---|---|---|
| Does a new user understand the main navigation quickly? | Probably yes: 4 labelled tabs with icons, the same top bar on every page, SOS always visible. Risk: the Home trip card opens a Trip hub (a second hub level) that users must discover | MEDIUM (judgement) |
| Are important actions recognised immediately? | SOS, the translate orb, the Money keypad, the trip card: yes. Emergency kit (outlined secondary), Insights (inside a menu), "More:" link (reads as a hint): no | MEDIUM |
| Must users remember where features live? | Yes for 14 Menu pages and for Insights and settlements; global search should compensate but misses 12 pages (recall required) | HIGH (code) |
| Is the terminology understandable? | Mostly plain. Related terms vary: Take me back, Way back, Pickup name card, Two-way, Talk; Offline Center, Language packs, Offline | MEDIUM |
| Too many simultaneous choices? | Home first screen is now about 8 elements (was about 12); Money Add screen: keypad 12 keys + chips + fields, acceptable; Settings pages long | MEDIUM |
| Do ordinary tasks need instructions? | Core tasks (translate, add expense, call help) should not; first-run language dialog and Download banners need a sentence of explanation; no usability test done | LOW |
| Do irrelevant features distract? | Business-mode items hidden by default; seven Home cards hidden by default; 8 Menu rows. Some pages (Password vault, Schengen counter, torch) are rarely relevant but sit away from main flows | MEDIUM |
| Can complicated information be understood at a glance? | Readiness percentage and the Home "Next" card yes; country essentials and facts are text lists with source lines (accurate but dense) | MEDIUM |

## Load hot spots (ranked)
1. **Menu and its hidden half** (recall-heavy): 8 + 14 pages, four levels.
2. **SOS page length**: 3 safety tools plus kit button plus medical card on one long page, under stress (highest-stakes place for load).
3. **Settings hub**: many cards, 17 unlabelled switches elsewhere.
4. **Money second row**: three tabs, then a More menu with five more views.
5. **Flights and hotels**: form with immediate validation errors.
6. **First Translate visit**: dialog plus "Download a language first".

## Recognition-over-recall principles to apply
- Visible labels instead of icon-only controls (already largely true).
- Put the three most likely next actions on each hub page as buttons, not menu items.
- Use one name per thing across the app and the store listing (glossary: Way back vs Take me back).
- Context beats configuration: show the page only when relevant (Home line, trip phases) rather than adding settings.
- Defaults over decisions: pre-select the last language, the last currency, the home currency, a 2-hour trail.

## Learning-curve estimate (not measured)
First-time international traveller: core tasks in minutes, provided the first-run dialog is understood; frequent traveller: fast; elderly: Senior mode exists but TalkBack and large-target behaviour untested; business: Business mode adds items. A think-aloud test with 5 people per profile is the recommended next step.
