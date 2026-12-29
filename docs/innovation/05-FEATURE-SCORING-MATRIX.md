# 05. Feature scoring matrix

## Method
Each idea is scored 0 to 10 on twelve criteria by the lead engineer, from the evidence in files 01, 02, 03 and 07. **These are judgments, not measurements.** Where evidence is thin the score is kept moderate; none of the effort, battery or storage figures were measured on a real phone.

For the four cost criteria (development effort, maintenance, battery, storage) a HIGH score means LOW cost or impact, so a higher number is always better.

| Criterion | Key | Weight | What 10 means |
|---|---|---|---|
| Real-world usefulness | U | 20% | Solves a frequent or serious traveller problem |
| Traveller demand | D | 12% | Many travellers ask for it or complain without it (file 02) |
| Competitive differentiation | F | 10% | Rivals do not offer it, or lock it behind accounts, ads or payment (file 01) |
| Innovation | I | 6% | New to the category |
| Offline compatibility | O | 10% | Works fully with no signal |
| Privacy compatibility | P | 8% | Sends nothing, needs no new sensitive permission |
| Technical feasibility | T | 8% | Known technology, no blocker (file 07) |
| Ease of use | E | 6% | Understood at once, no new screen needed |
| Development effort | Ef | 6% | Days, not months |
| Maintenance burden | M | 5% | Content or code that does not go out of date |
| Battery impact | B | 5% | None |
| Storage impact | S | 4% | None |

Overall score = sum of (score x weight), out of 10. **Classes:** P0 essential missing functionality (assigned by judgment: a safety, entry, accessibility or bug-level gap); P1 = overall 7.6 or more, P2 = 6.8 to 7.59, P3 = below 6.8; a few items are moved by judgment (for example items that depend on hosting or a Mac), and the reason is in the notes. Why the weights favour usefulness and demand: a feature nobody needs is not rescued by being clever or cheap.

## Scores, highest first

| Rank | ID | Feature | U | D | F | I | O | P | T | E | Ef | M | B | S | Overall | Class |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | F09 | Recovery kit: lost passport, phone, cards, no accommodation, separated | 9 | 9 | 8 | 6 | 10 | 10 | 9 | 8 | 7 | 6 | 10 | 10 | **8.66** | P0 |
| 2 | F06 | Arrival detection without location: the phone's time zone or network c | 8 | 8 | 9 | 9 | 10 | 10 | 8 | 9 | 7 | 7 | 10 | 10 | **8.65** | P1 |
| 3 | F19 | Last 10% card: when the battery is low show hotel, ticket, contacts an | 8 | 8 | 8 | 7 | 10 | 10 | 9 | 9 | 8 | 8 | 10 | 10 | **8.62** | P1 |
| 4 | F05 | Arrival-day guide: one page with airport to hotel notes, currency, eme | 9 | 9 | 8 | 7 | 10 | 10 | 8 | 9 | 6 | 6 | 10 | 9 | **8.6** | P1 |
| 5 | F18 | One simple Emergency mode: call the local number, show the medical car | 9 | 9 | 8 | 6 | 10 | 10 | 8 | 9 | 6 | 6 | 9 | 10 | **8.53** | P0 |
| 6 | F01 | Entry check (passport validity, blank pages, entry-form reminder) | 9 | 9 | 6 | 5 | 9 | 10 | 9 | 9 | 8 | 7 | 10 | 10 | **8.47** | P0 |
| 7 | F40 | Show the existing context suggestions on Home (already written and tes | 7 | 7 | 7 | 6 | 10 | 10 | 10 | 10 | 10 | 9 | 10 | 10 | **8.45** | P1 |
| 8 | F57 | Emergency-call script: what to say to an ambulance or police in the lo | 8 | 7 | 7 | 5 | 10 | 10 | 10 | 9 | 8 | 8 | 10 | 10 | **8.36** | P1 |
| 9 | F22 | Child safety card: child's name, parent's phone, hotel and allergies i | 7 | 6 | 7 | 6 | 10 | 10 | 10 | 9 | 9 | 9 | 10 | 10 | **8.21** | P1 |
| 10 | F03 | Ready-to-go v2: tell me what is missing (maps, packs, contacts, medica | 8 | 7 | 6 | 5 | 10 | 10 | 9 | 9 | 8 | 8 | 10 | 10 | **8.18** | P1 |
| 11 | F02 | Booking import: paste text or share a PDF or screenshot, get plan item | 9 | 9 | 8 | 8 | 9 | 10 | 6 | 8 | 4 | 4 | 9 | 9 | **8.07** | P1 |
| 12 | F07 | Boarding-pass and ticket wallet: scan the barcode, show gate and seat, | 8 | 8 | 5 | 6 | 10 | 10 | 8 | 9 | 7 | 7 | 10 | 10 | **8.07** | P1 |
| 13 | F46 | Finish accessibility: labels, touch targets, large text, TalkBack pass | 9 | 8 | 4 | 3 | 10 | 10 | 9 | 9 | 6 | 8 | 10 | 10 | **8.06** | P0 |
| 14 | F12 | Use the hand-written phrases without a downloaded pack, and add Hindi, | 8 | 8 | 6 | 4 | 10 | 10 | 9 | 9 | 8 | 5 | 10 | 9 | **8.05** | P0 |
| 15 | F11 | Immigration and customs phrase cards (purpose of visit, length of stay | 7 | 6 | 6 | 4 | 10 | 10 | 10 | 9 | 9 | 9 | 10 | 10 | **7.99** | P1 |
| 16 | F25 | Daily spending allowance on Home: you can still spend X today | 7 | 7 | 4 | 4 | 10 | 10 | 9 | 9 | 9 | 9 | 10 | 10 | **7.83** | P1 |
| 17 | F43 | Scam awareness cards, curated per country with source and date, shown  | 8 | 8 | 7 | 5 | 10 | 10 | 7 | 9 | 5 | 4 | 10 | 9 | **7.82** | P1 |
| 18 | F39 | Smarter in-app assistant: more requests, synonyms and fuzzy matching,  | 7 | 7 | 6 | 6 | 10 | 10 | 8 | 9 | 7 | 6 | 10 | 10 | **7.8** | P1 |
| 19 | F08 | Delay, missed flight and lost luggage playbook (steps, rights summary  | 7 | 7 | 6 | 5 | 10 | 10 | 9 | 8 | 7 | 6 | 10 | 10 | **7.76** | P1 |
| 20 | F14 | Where am I, in words: name the nearest known place from saved map area | 8 | 7 | 8 | 7 | 9 | 10 | 6 | 9 | 6 | 6 | 8 | 8 | **7.76** | P1 |
| 21 | F29 | Meeting point and 'I am separated' prepared message to the group (shar | 7 | 7 | 7 | 6 | 9 | 10 | 8 | 8 | 7 | 7 | 9 | 10 | **7.74** | P1 |
| 22 | F36 | Trip diary and recap built from plan, places, notes and spending, shar | 8 | 7 | 7 | 6 | 10 | 10 | 7 | 8 | 5 | 5 | 10 | 8 | **7.71** | P1 |
| 23 | F42 | Ask my trip: questions answered from local data by rules and search (n | 7 | 7 | 7 | 6 | 10 | 10 | 7 | 8 | 6 | 6 | 10 | 10 | **7.7** | P1 |
| 24 | F10 | Menu and allergen check: scan a menu, translate it and highlight the u | 9 | 8 | 9 | 9 | 8 | 10 | 5 | 8 | 3 | 3 | 7 | 8 | **7.68** | P1 |
| 25 | F24 | Cash wallet by currency: how much cash is left | 7 | 7 | 6 | 5 | 10 | 10 | 8 | 8 | 6 | 6 | 10 | 10 | **7.62** | P1 |
| 26 | F55 | Localisation: move 1,370 strings to resources, then Hindi and Spanish  | 9 | 9 | 4 | 3 | 10 | 10 | 7 | 9 | 2 | 4 | 10 | 10 | **7.58** | P1 |
| 27 | F47 | Quick Settings tile and app shortcuts for SOS, Show, Compass | 6 | 6 | 5 | 5 | 10 | 10 | 9 | 9 | 8 | 8 | 10 | 10 | **7.56** | P2 |
| 28 | F04 | Country essentials packs (plugs, driving side, tipping, emergency numb | 8 | 8 | 6 | 5 | 10 | 10 | 7 | 9 | 4 | 3 | 10 | 7 | **7.53** | P1 |
| 29 | F32 | Calendar file import (.ics) into Plan | 7 | 7 | 5 | 5 | 10 | 10 | 8 | 8 | 6 | 6 | 10 | 10 | **7.52** | P2 |
| 30 | F23 | Per-traveller profiles for families: allergies, medicines, passport ex | 8 | 7 | 7 | 6 | 10 | 10 | 6 | 6 | 4 | 4 | 10 | 9 | **7.44** | P2 |
| 31 | F21 | Safety check-in with a prepared message ready at the deadline (never s | 7 | 7 | 5 | 4 | 9 | 10 | 8 | 8 | 7 | 7 | 9 | 10 | **7.42** | P2 |
| 32 | F13 | Doctor-visit phrase pack (symptoms, pain scale, medicines, allergies) | 7 | 6 | 6 | 5 | 10 | 10 | 8 | 8 | 6 | 5 | 10 | 9 | **7.41** | P2 |
| 33 | F15 | Open in another map app (Organic Maps, OsmAnd, Citymapper, Google Maps | 7 | 8 | 3 | 3 | 6 | 10 | 9 | 9 | 9 | 9 | 10 | 10 | **7.39** | P2 |
| 34 | F38 | Speak a note: dictate a note with the offline recogniser | 6 | 6 | 5 | 5 | 10 | 10 | 8 | 9 | 8 | 8 | 8 | 10 | **7.38** | P2 |
| 35 | F33 | Time-zone overlap planner for business calls and meetings | 6 | 6 | 6 | 6 | 10 | 10 | 8 | 8 | 6 | 6 | 10 | 10 | **7.36** | P2 |
| 36 | F49 | Airport pickup card: add a meeting-point line and a phone number | 5 | 6 | 4 | 3 | 10 | 10 | 10 | 9 | 9 | 9 | 10 | 10 | **7.33** | P2 |
| 37 | F51 | Camera price tags: show the converted price on shop signs | 7 | 8 | 5 | 5 | 9 | 10 | 7 | 9 | 6 | 6 | 7 | 9 | **7.33** | P2 |
| 38 | F44 | Cultural etiquette card from the same country pack | 6 | 7 | 5 | 4 | 10 | 10 | 8 | 9 | 6 | 5 | 10 | 10 | **7.27** | P2 |
| 39 | F26 | Tipping helper that uses the country's custom | 5 | 6 | 4 | 4 | 10 | 10 | 9 | 9 | 8 | 8 | 10 | 10 | **7.2** | P2 |
| 40 | F20 | Loud alarm and torch signal for personal safety | 5 | 6 | 3 | 3 | 10 | 10 | 9 | 9 | 9 | 9 | 8 | 10 | **7.05** | P3 |
| 41 | F34 | Business card scan into Clients (text reading on the phone) | 6 | 6 | 4 | 5 | 10 | 10 | 8 | 8 | 6 | 6 | 9 | 10 | **7.05** | P2 |
| 42 | F35 | Multi-country business trip view and trade-fair checklist templates | 5 | 5 | 5 | 4 | 10 | 10 | 9 | 8 | 7 | 7 | 10 | 10 | **7.01** | P3 |
| 43 | F28 | Trip budget planner before departure | 6 | 6 | 4 | 4 | 10 | 10 | 8 | 7 | 6 | 6 | 10 | 10 | **6.98** | P2 |
| 44 | F50 | Layover and leave-for-the-airport reminder from the saved route and a  | 6 | 6 | 5 | 5 | 9 | 10 | 7 | 8 | 6 | 6 | 9 | 10 | **6.97** | P2 |
| 45 | F16 | Offline road routing from small area files hosted by the owner (BRoute | 8 | 8 | 7 | 7 | 9 | 10 | 4 | 7 | 2 | 3 | 7 | 3 | **6.86** | P2 |
| 46 | F37 | Photo notes: attach photos to notes and places, stored encrypted | 7 | 8 | 4 | 4 | 10 | 9 | 7 | 7 | 5 | 5 | 9 | 4 | **6.86** | P2 |
| 47 | F54 | iPhone catch-up: widgets, Compass, Show-to-a-local, saved routes, cura | 8 | 7 | 2 | 2 | 10 | 10 | 5 | 9 | 2 | 4 | 10 | 10 | **6.72** | P1 |
| 48 | F48 | Ongoing next-plan notification (Android Live Updates, iPhone Live Acti | 5 | 6 | 5 | 6 | 10 | 10 | 6 | 8 | 5 | 5 | 8 | 10 | **6.69** | P3 |
| 49 | F56 | Signed update channel for country packs: a static file hosted on a fre | 6 | 6 | 6 | 6 | 9 | 9 | 6 | 7 | 5 | 4 | 9 | 8 | **6.67** | P2 |
| 50 | F31 | Shared itinerary for the group (merge, not only read-only copy) | 6 | 6 | 5 | 5 | 9 | 10 | 6 | 6 | 4 | 4 | 10 | 10 | **6.6** | P2 |
| 51 | F58 | First-aid pocket guide (official links and short text where the licenc | 6 | 6 | 4 | 3 | 10 | 10 | 6 | 8 | 5 | 4 | 10 | 8 | **6.58** | P3 |
| 52 | F27 | Banknote and coin guide with pictures | 5 | 5 | 5 | 4 | 10 | 10 | 7 | 8 | 5 | 5 | 10 | 6 | **6.47** | P3 |
| 53 | F30 | Text messages between nearby group phones over Bluetooth and Wi-Fi (Ne | 6 | 6 | 7 | 7 | 8 | 10 | 5 | 6 | 3 | 3 | 5 | 10 | **6.38** | P3 |
| 54 | F45 | Embassy and consulate links for more nationalities (official pages) | 6 | 6 | 5 | 4 | 8 | 10 | 5 | 8 | 4 | 3 | 10 | 8 | **6.35** | P2 |
| 55 | F41 | Optional on-phone language model (Gemini Nano or Apple's built-in mode | 6 | 6 | 6 | 8 | 8 | 10 | 5 | 7 | 4 | 3 | 6 | 4 | **6.27** | P3 |

## Top 10 must-have (essential or high value, not blocked by hosting or a Mac)

1. **F09 Recovery kit: lost passport, phone, cards, no accommodation, separated from group, low money (steps and phrases, offline)** (P0, 8.66)
2. **F18 One simple Emergency mode: call the local number, show the medical card, say the key phrases, send my position text, all on one calm screen, reachable from the lock screen** (P0, 8.53)
3. **F01 Entry check (passport validity, blank pages, entry-form reminder)** (P0, 8.47)
4. **F46 Finish accessibility: labels, touch targets, large text, TalkBack pass** (P0, 8.06)
5. **F12 Use the hand-written phrases without a downloaded pack, and add Hindi, Thai and Vietnamese tables** (P0, 8.05)
6. **F05 Arrival-day guide: one page with airport to hotel notes, currency, emergency numbers, phrases, SIM tips, hotel address in the local language** (P1, 8.6)
7. **F02 Booking import: paste text or share a PDF or screenshot, get plan items** (P1, 8.07)
8. **F10 Menu and allergen check: scan a menu, translate it and highlight the user's allergens, with clear warnings** (P1, 7.68)
9. **F06 Arrival detection without location: the phone's time zone or network country changes, so offer the arrival guide** (P1, 8.65)
10. **F19 Last 10% card: when the battery is low show hotel, ticket, contacts and the way back on one dim screen** (P1, 8.62)

## Top 10 genuinely differentiated (works offline and private, and rivals lack it)

1. **F10 Menu and allergen check: scan a menu, translate it and highlight the user's allergens, with clear warnings** (differentiation 9, innovation 9)
2. **F06 Arrival detection without location: the phone's time zone or network country changes, so offer the arrival guide** (differentiation 9, innovation 9)
3. **F02 Booking import: paste text or share a PDF or screenshot, get plan items** (differentiation 8, innovation 8)
4. **F05 Arrival-day guide: one page with airport to hotel notes, currency, emergency numbers, phrases, SIM tips, hotel address in the local language** (differentiation 8, innovation 7)
5. **F19 Last 10% card: when the battery is low show hotel, ticket, contacts and the way back on one dim screen** (differentiation 8, innovation 7)
6. **F14 Where am I, in words: name the nearest known place from saved map areas, for taxis, SOS and lost-and-found** (differentiation 8, innovation 7)
7. **F09 Recovery kit: lost passport, phone, cards, no accommodation, separated from group, low money (steps and phrases, offline)** (differentiation 8, innovation 6)
8. **F18 One simple Emergency mode: call the local number, show the medical card, say the key phrases, send my position text, all on one calm screen, reachable from the lock screen** (differentiation 8, innovation 6)
9. **F16 Offline road routing from small area files hosted by the owner (BRouter)** (differentiation 7, innovation 7)
10. **F30 Text messages between nearby group phones over Bluetooth and Wi-Fi (Nearby)** (differentiation 7, innovation 7)

## Top 10 quick improvements (days to two weeks, tagged Q, ranked by usefulness x low effort)

1. **F01 Entry check (passport validity, blank pages, entry-form reminder)** (effort S (1 to 2 weeks))
2. **F40 Show the existing context suggestions on Home (already written and tested, never displayed)** (effort XS)
3. **F19 Last 10% card: when the battery is low show hotel, ticket, contacts and the way back on one dim screen** (effort S)
4. **F57 Emergency-call script: what to say to an ambulance or police in the local language (location, patient, problem)** (effort S)
5. **F03 Ready-to-go v2: tell me what is missing (maps, packs, contacts, medical card, passport copy, insurance number)** (effort S)
6. **F12 Use the hand-written phrases without a downloaded pack, and add Hindi, Thai and Vietnamese tables** (effort S)
7. **F22 Child safety card: child's name, parent's phone, hotel and allergies in big text and a QR** (effort XS)
8. **F11 Immigration and customs phrase cards (purpose of visit, length of stay, hotel address, nothing to declare)** (effort XS (days))
9. **F25 Daily spending allowance on Home: you can still spend X today** (effort XS)
10. **F15 Open in another map app (Organic Maps, OsmAnd, Citymapper, Google Maps) with the destination, for transit and offline routing** (effort XS)

## Top 5 potential flagships

1. **Arrival mode**: F04 + F05 + F06 + F43 + F44. One calm card on the right day, built from the phone's own time-zone and network-country change, with no location tracking.
2. **When things go wrong**: F09 + F18 + F19 + F57 + F08. Recovery kit, one-screen Emergency mode and a low-battery card.
3. **Safe to eat? (menu and allergen check)**: F10. The hardest and the most valuable for allergic travellers; needs careful wording and word lists per language.
4. **Booking import to smart itinerary**: F02 + F07 + F32. Paste or share a confirmation and the plan fills itself, entirely on the phone.
5. **Trip brain**: F03 + F39 + F40 + F42. The app notices what is missing and answers questions about the trip from local data, with no cloud model.

## Never implement

See `08-REJECTED-IDEAS.md` (22 ideas, each with the reason).

