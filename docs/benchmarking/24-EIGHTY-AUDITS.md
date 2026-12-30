# 24. The 80 benchmarking audits (results table)

Each audit compares Travel Buddy with the best relevant competitor **where documentation allows**. Classes use the gap vocabulary of `18`. A class that ends with UNVERIFIED means there is not enough evidence to call a winner; it is neither a pass nor a fail. Evidence labels: MEASURED, COUNTED, code, screenshots, doc, NOT MEASURED, NOT TESTED.

| # | Category | Audit | Travel Buddy finding | Evidence | Gap class |
|---|---|---|---|---|---|
| 1 | A Core | Overall feature coverage | Broad: planning, documents, maps, translation, money, safety, tools; 141 capabilities listed, 107 fully supported | COUNTED (doc 03) | COMPETITIVE ADVANTAGE (breadth) / UNVERIFIED (depth) |
| 2 | A Core | Trip planning | Trip card, plan, readiness, packing, sharing; no booking import, no collaboration | code, screenshots | FEATURE GAP vs TripIt/Wanderlog |
| 3 | A Core | Itinerary organisation | Day, week, agenda views; reminders; works offline | screenshot 16 | PARITY |
| 4 | A Core | Flight and hotel management | Manual entry; price search opens sites; no status tracking | code | FEATURE GAP |
| 5 | A Core | Document management | Encrypted vault, expiry alerts, share-in, trash; screen protected | code | COMPETITIVE ADVANTAGE (unverified elsewhere) |
| 6 | A Core | Packing and preparation | Suggested lists, readiness percentage | screenshots 19, 22 | PARITY or ADVANTAGE (readiness unverified elsewhere) |
| 7 | A Core | Travel reminders | Local, restored after reboot | code | PARITY |
| 8 | A Core | Maps and navigation | Offline map areas, saved routes, voice with screen off; no offline routing of new routes | code, earlier emulator tests | FEATURE GAP vs Organic Maps/OsmAnd |
| 9 | A Core | Place discovery | Nearby categories, Places (102 curated, photos), Guide | screenshots 13, 14 | PARITY (breadth smaller than Maps/Tripadvisor) |
| 10 | A Core | Public transport | None; hands off to other apps | code | FEATURE GAP (CRITICAL for some travellers) |
| 11 | B Translate | Text translation | Type tab, packs offline | screenshot 04 | PARITY (quality UNVERIFIED) |
| 12 | B Translate | Voice translation | Speak tab, Vosk on phone or system | code | PARITY |
| 13 | B Translate | Two-way conversation | Two-way mode with a visible microphone service | code | PARITY |
| 14 | B Translate | Camera translation | ML Kit packs incl. CJK and Devanagari | manifest | PARITY (quality UNVERIFIED) |
| 15 | B Translate | Phrasebook | 10 hand-written languages without a download; unreviewed by natives | code | PARITY, quality UNVERIFIED |
| 16 | B Translate | Offline language availability | Packs about 30 MB each (screenshot); count not verified | screenshot 06 | UNVERIFIED |
| 17 | C Finance | Currency conversion | Cached rates, converter, home totals | screenshot 27 | PARITY |
| 18 | C Finance | Expense tracking | Keypad, chips, speak it; 5 taps for a typical item | COUNTED | COMPETITIVE ADVANTAGE (solo) |
| 19 | C Finance | Budget management | Trip budget, partial daily allowance | code | PARITY |
| 20 | C Finance | Group expenses | Split, no account, Nearby sync only | code | DIFFERENTIATED ADVANTAGE (privacy) / FEATURE GAP (remote sync) |
| 21 | C Finance | Settlement calculations | Who pays whom; hidden in a More menu (4 taps) | COUNTED | SIMPLICITY GAP |
| 22 | C Finance | Reports and exports | Report mode; CSV not verified | code | UNVERIFIED / possible FEATURE GAP |
| 23 | D Safety | Emergency assistance | SOS pill on every page; country numbers; red 64 dp call buttons | screenshots | COMPETITIVE ADVANTAGE |
| 24 | D Safety | Location-sharing controls | User-started, nothing automatic, no account | code | DIFFERENTIATED ADVANTAGE (privacy) |
| 25 | D Safety | Personal safety | Check-in timer, trail, lost-item steps; some below the fold | screenshot SOS | PARITY or ADVANTAGE; ACCESSIBILITY GAP |
| 26 | D Safety | Offline emergency communication | Cards and numbers offline; SMS needs signal | code | COMPETITIVE ADVANTAGE (cards); honest limit (SMS) |
| 27 | D Safety | Country-specific information | Essentials, facts with source and date; no entry-requirements checker | screenshots 30, 32 | PARITY; FEATURE GAP (entry rules) |
| 28 | D Safety | Travel utilities | Converter, tip, sun, torch, time tools, Schengen counter | screenshots | PARITY |
| 29 | E Visual | First-impression visual quality | Distinct dark and brass look; Home improved | screenshots | UNVERIFIED vs competitors |
| 30 | E Visual | Premium appearance | Hero cards, orb strong; list pages plain; average 71/100 (own scorecard) | docs/design 09 | DESIGN GAP candidate, UNVERIFIED |
| 31 | E Visual | Brand identity and originality | Compass mark, brass, serif; original | screenshots | COMPETITIVE ADVANTAGE (originality) UNVERIFIED |
| 32 | E Visual | Colour palette and harmony | Coherent; contrast tested | computed | PARITY |
| 33 | E Visual | Typography and readability | Serif headings thin when small; body 16 sp target | screenshots | DESIGN GAP (minor) |
| 34 | E Visual | Visual hierarchy | Good on hero pages; many text-only buttons weak | screenshots | DESIGN GAP (minor) |
| 35 | E Visual | Iconography consistency | Material icons, emoji flags in text | code | PARITY |
| 36 | E Visual | Spacing and alignment | Token system, 794 raw dp remain | code | PARITY |
| 37 | E Visual | Card and component design | Consistent cards; 66 raw cards | code | PARITY |
| 38 | E Visual | Balance and whitespace | Home fixed; some pages dense | screenshots | PARITY |
| 39 | E Visual | Cross-screen consistency | Same header and tabs; Places and Camera keep own palettes | screenshots | PARITY |
| 40 | E Visual | Light and dark theme quality | Dark default, Light and Auto added; 52 of 54 screens viewed in light | docs/design | PARITY (new) |
| 41 | F Simple | Navigation simplicity | 4 tabs; 4-level maximum depth | code | PARITY |
| 42 | F Simple | Information architecture | Trip hub and Menu; 14 pages behind a text link | code | SIMPLICITY GAP |
| 43 | F Simple | Feature discoverability | 12 pages not found by search | code | ACCESSIBILITY GAP |
| 44 | F Simple | Feature reachability | Core features 1 to 2 taps; settings and safety tools deeper | COUNTED | PARITY / mixed |
| 45 | F Simple | Number of taps | Equal or better on about 12 of 20 compared tasks; behind on about 8 (competitor side ESTIMATE) | doc 09 (ESTIMATE competitors) | PARITY |
| 46 | F Simple | Task completion efficiency | No timed data | NOT MEASURED | UNVERIFIED |
| 47 | F Simple | Cognitive load | Moderate; many pages; see doc 10 | judgement | UNVERIFIED |
| 48 | F Simple | Learning curve | Unknown: no tests with new users | NOT TESTED | UNVERIFIED |
| 49 | F Simple | One-handed usability | Bottom tabs and keypad good; top-bar controls high | judgement | UNVERIFIED (measure on phone) |
| 50 | F Simple | Content clarity | Plain honest wording; some text walls | screenshots | PARITY |
| 51 | F Simple | Search and feature finding | Data and 39 pages; 12 pages missing | code | ACCESSIBILITY GAP |
| 52 | F Simple | Error prevention and recovery | Delete confirmations, trash, backups; validation shown early on Compare | code, screenshots | PARITY / SIMPLICITY GAP (Compare) |
| 53 | F Simple | Onboarding | Name then Skip; language dialog on first Translate visit | screenshots | SIMPLICITY GAP (dialog) |
| 54 | F Simple | Accessibility for elderly and disabled | Large text, Senior mode, 48 to 64 dp targets; TalkBack untested | code, emulator | UNVERIFIED |
| 55 | F Simple | Context-aware presentation | Home suggestion line; trip phases | code | DIFFERENTIATED ADVANTAGE candidate |
| 56 | F Simple | Advanced feature organisation | Business mode hides Meetings, Clients; More menu | code | PARITY |
| 57 | G Interact | Interaction feedback | Not tested on device | NOT TESTED | UNVERIFIED |
| 58 | G Interact | Animation and transitions | Minimal (8 animation uses); reduced-motion not honoured | code | UNVERIFIED / small gap |
| 59 | G Interact | Loading, empty, error states | Empty states improved on 5 pages; errors plain red text with the next step | screenshots | PARITY |
| 60 | G Interact | Offline user experience | Reassuring chip, graceful empty states | screenshots | COMPETITIVE ADVANTAGE (design intent) |
| 61 | G Interact | Keyboard, gestures, forms | Custom keypad; no gesture-only actions found | code | PARITY |
| 62 | G Interact | Responsive layouts | Landscape rail, width cap; small phone and 200% text verified; tablets not | emulator | PARITY after round 1; tablets UNVERIFIED |
| 63 | H Tech | Application size | Release 68.3 MB; competitors 50 to 133 MB (third-party Android) | MEASURED / third-party | PARITY |
| 64 | H Tech | Startup speed | Cold 3.1 to 6.2 s, warm 0.33 s on emulator | MEASURED | UNVERIFIED vs competitors |
| 65 | H Tech | Rendering performance | Not measured (software GPU) | NOT MEASURED | UNVERIFIED |
| 66 | H Tech | Memory consumption | 75.7 MB PSS idle on Home (emulator) | MEASURED | UNVERIFIED vs competitors |
| 67 | H Tech | Battery consumption | Not measured | NOT MEASURED | UNVERIFIED |
| 68 | H Tech | Low-end device compatibility | minSdk 26; never run on a low-end phone | NOT TESTED | UNVERIFIED |
| 69 | H Tech | Reliability and crash resistance | 1,296 unit tests, CI green, release build smoke-tested earlier; no field data | MEASURED (tests) | UNVERIFIED in the field |
| 70 | H Tech | Android and iOS parity | iPhone app behind; shared vectors; needs a Mac | docs/audit/08 | FEATURE GAP (iOS) |
| 71 | I Market | Offline functionality | Whole-app offline design; routing is the gap | doc 16 | COMPETITIVE ADVANTAGE (breadth) |
| 72 | I Market | Account requirements | None | code | DIFFERENTIATED ADVANTAGE vs planners |
| 73 | I Market | Ads and tracking | None found | code audit | COMPETITIVE ADVANTAGE (vs Splitwise, MAPS.ME) |
| 74 | I Market | Personal data collection | Nothing sent unprompted; no capture test | code audit | COMPETITIVE ADVANTAGE (design); PARITY with Organic Maps |
| 75 | I Market | Encryption and authentication | SQLCipher, TextVault, PIN, decoy, wipe | code | DIFFERENTIATED ADVANTAGE candidate (unverified elsewhere) |
| 76 | I Market | Backup, portability, deletion | Encrypted backup; wipe; few open formats | code | PARITY / FEATURE GAP (CSV) |
| 77 | I Market | Free versus paid | All free | code | COMPETITIVE ADVANTAGE (user), sustainability risk (owner) |
| 78 | I Market | App Store positioning | Not yet listed; see doc 20 | n/a | UNVERIFIED |
| 79 | I Market | User reviews and satisfaction | No users yet; market themes in doc 05 | n/a | UNVERIFIED |
| 80 | I Market | Innovation and differentiation | Take me back offline, Show to a local, readiness, contextual Home line, whole-app offline | code | DIFFERENTIATED ADVANTAGE candidates (sample-limited) |

## Tally of first-listed classes
- PARITY: 28
- UNVERIFIED: 14
- COMPETITIVE ADVANTAGE: 11
- FEATURE GAP: 3
- SIMPLICITY GAP: 3
- UNVERIFIED vs competitors: 3
- PARITY or ADVANTAGE: 2
- DIFFERENTIATED ADVANTAGE: 2
- DESIGN GAP: 2
- ACCESSIBILITY GAP: 2
- DIFFERENTIATED ADVANTAGE candidate: 2
- FEATURE GAP vs TripIt/Wanderlog: 1
- FEATURE GAP vs Organic Maps/OsmAnd: 1
- PARITY, quality UNVERIFIED: 1
- DESIGN GAP candidate, UNVERIFIED: 1
- PARITY after round 1: 1
- UNVERIFIED in the field: 1
- DIFFERENTIATED ADVANTAGE vs planners: 1
- DIFFERENTIATED ADVANTAGE candidates: 1

**Reading:** of 80 audits, about a quarter (roughly 20) end in UNVERIFIED because competitor measurements, user tests or real-device data do not exist yet. Advantages cluster in privacy, offline breadth and emergency access; gaps cluster in public transport, offline routing of new routes, booking import, flight tracking, search coverage of menu pages, hidden menu pages and iPhone parity.
