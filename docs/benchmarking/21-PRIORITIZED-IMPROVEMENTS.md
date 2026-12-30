# 21. Prioritised improvements (proposals; nothing is implemented, owner approval required)

Every item is original (no copied designs). Effort: S under 1 day, M 1 to 3 days, L over 3 days. Priority P1 before launch, P2 soon after, P3 later. Evidence: doc number. Competitor benchmark is named where one exists; many items have none because they come from Travel Buddy's own measured gaps.

## A. Detailed cards for the 12 highest-value items
| # | Problem | Screen | Benchmark | Existing approach | Recommended original solution | Evidence | Benefit | Simplicity | Accessibility | Offline | Feasibility / effort | Maintenance | Perf | Regression risk | Acceptance tests | Prio |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Search misses 12 pages | Search | OS-style settings search | `PageSearch` over 39 shortcuts | Add all Menu pages with plain synonyms (compass, privacy, password, medical, allergy, dark mode, help) | 08, 09 (code) | Finds hidden pages in 3 taps | + | + (recall) | none | High / S | low | none | low | unit test: each of 12 queries returns the page; existing 1,296 pass | P1 |
| 2 | 14 pages behind a text link | Menu | Simple menus | 8 rows + "More:" link | Show the five existing sections as collapsible headers, "Safety", "Tools", "Settings" first | 08, 13 | Hidden pages discoverable | + | + | none | High / M | low | none | medium (navigation change, needs approval) | tap counts unchanged or lower; screenshot before and after | P1 |
| 3 | Emergency kit as secondary button; tools below fold | SOS | (none) | Outlined button, long page | Primary row: Call, Medical card, Text my position; "Safety tools" header above check-in and trail | 08, 11 | Faster in stress | + | + | none | High / M | low | none | low | SOS reachable 1 tap; medical card 2 taps; landscape check | P1 |
| 4 | Settlements, Report hidden | Money | Splitwise balances on main screen (ESTIMATE) | More menu | One-line "who owes" under the totals strip; visible Report button | 09 | 4 taps to 1 | + | neutral | yes | High / M | low | none | low | unit test summary line; tap count 1 | P1 |
| 5 | First-run language dialog blocks Translate | Translate | Google Translate (no dialog) | Dialog | Inline card above the orb with one sentence "Pick the language you will hear most" | 07, 11 | Cleaner first use | + | + | yes | High / S | low | none | low | first launch screenshot; Skip remembered | P2 |
| 6 | Compare errors before input | Compare | Skyscanner | Immediate red text | Validate on Search tap; neutral hints | 11, 13 | Less alarming | + | + | none | High / S | low | none | low | form test | P2 |
| 7 | Take me back is a text wall | Trip | Google Maps saved place | 4 buttons, long text | One primary button, collapsed "How it works" | 11 | Faster, calmer | + | + | yes | High / S | low | none | low | taps unchanged | P2 |
| 8 | Booking entry is manual | Plan | TripIt forwarding (privacy trade-off) | Manual form | "Paste confirmation text" using the existing `DocParser` to prefill | 03, 09 | Less typing, still private | + | neutral | yes | Medium / M | medium | none | medium | parser tests on 20 sample texts | P2 |
| 9 | No offline route for new places | Maps | Organic Maps, OsmAnd | Server route, saved ahead | Prominent one-tap hand-off to an installed offline map app when offline; document the limit on the page | 03, 18 | Honest, faster | + | neutral | yes | High / S | low | none | low | intent test; no new permission | P1 (the full offline router is a roadmap item, L) |
| 10 | Unknown real-phone behaviour | all | n/a | none | Run the 30-task timed test and TalkBack pass (docs 09, 14) | 15 | Evidence for every claim | n/a | + | n/a | High / M | n/a | n/a | none | report with n, device, date | P1 |
| 11 | Raw switches and mixed buttons | Settings and app | Material guidance | 17 raw switches | Convert all to `SwitchRow`; one button set | 06, 14 | Screen reader and consistency | + | + | none | High / M | lowers | none | low | TalkBack names every switch | P2 |
| 12 | Reduced motion ignored | app | HIG, Material | few animations | Honour the system animation setting | 14 | Comfort | neutral | + | none | High / S | low | none | low | test with animations off | P3 |

## B. Short lists (one line each; each is a candidate for a detailed card later)
**Top 20 verified strengths to preserve:** no account; no ads; no analytics; whole-app offline design; SQLCipher and sealed notes; PIN, decoy PIN, wipe; SOS pill on every page; one-tap Take me back; Show this to a local cards; lost-child and allergy cards; encrypted backup; free with no paywall; keypad expense flow; readiness check; contextual Home line; widgets and app shortcuts; saved routes; spoken directions with screen off; light and dark themes with contrast tests; 1,296 unit tests and CI.

**Top 20 competitor-inspired improvements:** email or text parsing for bookings (TripIt); balances on the main screen (Splitwise); offline route hand-off (Organic Maps); one visible Today card (Wallet, Airbnb Trips); auto-hide expired items with a way back (Wallet); a settings-style search (OS patterns); per-traveller profiles (Splitwise people); calendar file import (planners); CSV export visible (TravelSpend); saved-phrase search (iTranslate phrasebook); compact itinerary day strip (Tripsy); packing templates (PackPoint); trip recap (Polarsteps, local only); flight alert links (Flighty, hand-off only); entry requirement link-out (Sherpa, official links only); on-device language count shown in the pack list (Google Translate); undo snackbar after delete (Material); recent items on Home (Notion-style, local); quick add from widget (Things); onboarding checklist for offline readiness (Duolingo-style, no streaks).

**Top 20 premium visual improvements:** bigger Home trip card with a real destination photo (local); consistent hero header across pages; one button set; section headings in sans at small sizes; icon set unified; empty-state icons everywhere; calm motion on tab change; one accent per page; Places page theme-aware; Camera and Pickup palettes aligned; light theme tuned page by page; softer card borders but 3:1 for controls; photo treatment for Guide; map placeholder with an illustration and a Download button; success states with a small check; skeleton rows while loading; consistent corner radius; elevation only on the orb; compass tab icon in both themes; app icon variants for light and dark launchers.

**Top 20 simplicity improvements:** search coverage; menu sections; SOS primary row; visible who-owes; visible Report; inline language card; Compare validation; Take me back one button; remember last Translate mode; remember last currency; default plan reminders; one name per concept; hide Meetings and Clients unless Business mode (done); move AI settings into All settings; fewer words in page subtitles; collapse Help into 4 topics; default trail length 2 h (done); group Settings into 5 headings; collapse Country essentials by default; reduce footer repetition.

**Top 20 feature accessibility improvements:** all items above in section A 1 to 4, plus: Emergency kit link on the Home trip card; Compass and Show this to a local as default shortcut tiles for travellers abroad; Offline Center link in the Ready page; Insights tab visible; language packs reachable from Translate and Settings with the same name; a "Find" result for each Settings page; shortcut to Appearance; Help search; widget for Show this to a local; Quick Settings tile for SOS (roadmap F47); notification action to open Take me back; accessible names for every icon; larger text option reachable from the first screen; one-handed mode (bottom-aligned page actions); undo for expense entry.

**Top 15 unnecessary complexities:** see doc 13 items 1 to 15.

**Top 15 task-step reductions:** settlements 4 to 1; report 4 to 1; itinerary 3 to 2; typed translate 3 to 2 (remember mode); medical card 3 to 2; settings search; add flight 7 to 3 (parser); add hotel 7 to 3; group split names prefilled; reminder default; Insights 3 to 1; Offline Center from Ready 3 to 2; language pack from Translate stays 2; check-in 4 plus scroll to 3; backup 5 to 4 (remember last password hint? no, keep strict); expense with category chip stays 5.

**Top 10 critical competitive gaps:** public transport; offline routing for new routes; booking import; flight tracking; entry requirements; iPhone parity; localised interface; remote group sync; calendar import; verified TalkBack and real-device quality.

**Top 10 innovative feature opportunities (from docs/innovation, re-checked against this research):** arrival guide per country; entry-check links; missed-flight playbook; emergency mode (one big screen); menu allergen check (high risk, later); trip diary; ask-my-trip local search; offline phrase search; per-traveller profiles; signed pack updates.

**Top 10 quick wins:** search coverage; SOS primary row; who-owes line; Report button; Compare validation; inline language card; Take me back one button; reduced motion; switch row conversion; hand-off to offline map app.

**Top 5 flagship differentiators:** (1) Take me back with no signal, (2) Show this to a local cards, (3) the offline readiness check, (4) the whole-app private offline design, (5) emergency mode combining SOS, medical card and local phrases in one big screen. All are candidates, not proven uniques.

**Features and patterns to avoid:** forced accounts; engagement streaks and nagging (Duolingo-style growth tactics noted as a warning in research F); advertising; hidden auto-renewing trials (top complaint, doc 05); dark patterns in permission prompts; background location; automatic SMS; vague safety promises; copying competitor screens or wording; adding a tab; hiding emergency features; adding AI that sends data without a visible button.

---
## Implementation status (2026-12-30, after the owner said "proceed with your recommendation")
| Card | Status | Evidence |
|---|---|---|
| 1 Search coverage | **Done**: 14 more pages searchable (Show this to a local, Compass, Emergency kit, Passwords, Privacy, Offline Center, All settings, Appearance, AI settings, Help, Destination facts, Travel tools, My travels, My details) with plain synonyms; the Home shortcut editor catalogue is unchanged (39) | 3 new unit tests (1,299 total, 0 failures); emulator: typing "privacy" shows "Privacy and storage" |
| 2 Menu sections | **Done** (owner approved navigation change by approving the recommendation): the hidden "More:" link is gone; all pages are listed under their headings | screenshot `docs/design/screens/after-benchmark-p1/sheet.png` |
| 3 SOS primary row and Safety tools | **Done**: filled "Medical card and emergency kit" button (56 dp) and a "Safety tools" heading; the check-in link now reads "More safety tools: check-in, lost passport, lost phone" | same screenshot |
| 4 Who owes and Report | **Done**: visible Report button on Money; one-line "Who owes: A pays B ..." (appears when there is a debt, uses the existing `Splitter.settle`) | Report seen on emulator; the who-owes line needs expense data and was **not seen on screen** (logic reused, no new maths) |
| 9 Offline map-app hand-off | Already present (Maps hands off to other apps); no change | code |
| Cards 5 to 8, 10 to 12 | Not started | |
Real-phone, TalkBack and timed tests are still pending (stage 0 of doc 22).

### Update: cards 5 to 7 (2026-12-30)
| Card | Status | Evidence |
|---|---|---|
| 5 Inline language card | **Done in code** (the "Which language will you hear most?" dialog became an inline card with Use it and Skip; same rules for when it is asked). **Not seen on screen**: the test install had already passed the one-time question, so the card could not be triggered without a data wipe | build and 1,299 tests; no screenshot |
| 6 Compare validation | **Done**: three red messages replaced by one calm line "To see the sites: ..." | `docs/design/screens/after-benchmark-p2/sheet.png` |
| 7 Take me back | **Done**: the page now leads with the address, distance, the taxi button and the map status; offline pin, sharing, and the offline navigation note and app link are under one "More" toggle | same screenshot |
Cards 8 (booking text parser), 10 (real-phone round), 11 (raw switches, one button set) and 12 (reduced motion) are still open.

### Update: cards 8, 11, 12 (2026-12-30, final round)
| Card | Status | Evidence |
|---|---|---|
| 8 Booking text parser | **Done**: "Paste a booking confirmation to fill this in" on New activity; uses the existing on-phone `DocParser` (text only, nothing sent); fills title, reference, day and notes, all still editable | emulator: a pasted hotel confirmation produced the title "Hotel booking" and the day Fri 12 (12 Mar 2027); screenshot `after-benchmark-p2/plan-paste-fill.png` |
| 11 Raw switches | **Mostly done**: 24 labelled one-tap switch rows; 2 raw switches remain (a per-site switch in live comparison, and the ready-check tick that already has a spoken label). A single button style was **not** done | code count |
| 12 Reduced motion | **Done for the one looping animation** (the listening orb ripple stands still when the phone's remove-animations setting is on); the short camera tracking tween was left | code; not tested with the setting on |
Final rating: `25-FINAL-APP-RATING.md` (74 of 100, self-assessed). Final release build: 68,270,144 bytes, 0 native libraries misaligned, launched and unlocked on the emulator with no crash (the release build blocks screenshots by design, so its screens could not be captured).
