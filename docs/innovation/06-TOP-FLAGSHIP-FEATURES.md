# 06. Top flagship and shortlisted features (full evaluation)

Product plan only; nothing is built. Scores are in `05-FEATURE-SCORING-MATRIX.md`. Competitor facts come from `01-GLOBAL-COMPETITOR-ANALYSIS.md` (access date 2026-12-30; items marked UNVERIFIED there stay unverified here). Technology limits come from `07-TECHNICAL-FEASIBILITY.md`. Effort sizes: XS days, S 1 to 2 weeks, M 3 to 5 weeks, L 6 to 10 weeks.

A rule for every item below: nothing here sends data anywhere, needs an account or adds a background service, unless stated. Information that could be out of date (rules, scams, advisories) is shown **with its source and "last reviewed" date**, and with a link to the official page; it is never presented as authoritative.

---

## 1. Arrival mode (F04 + F05 + F06 + F43 + F44)  FLAGSHIP, P1
- **Problem.** The first hours abroad are the most stressful and the least prepared: unfamiliar money, taxi and ATM scams, no data, nowhere written down for the driver.
- **Real-life example.** Asha lands in Tokyo. The phone's time zone and network country change. Home shows one dismissible card "Welcome to Japan": emergency numbers, 6 phrases, tipping and driving-side notes, how people usually get from the airport (text only), local SIM tips, the hotel name and address in Japanese for the taxi, and two scam warnings with a source and date.
- **Competitors.** Maps and translators give pieces. Trip planners (Wanderlog, TripIt) need accounts and, for offline guides, a paid plan (file 01). No app reviewed bundles an offline, no-account arrival page. UNVERIFIED for the smaller apps.
- **Our advantage.** It uses data the app already holds (hotel, language pack, phrases, emergency numbers, Essentials) and runs with no signal.
- **Functionality.** (a) Country pack: a small bundled table per country (plugs and voltage, driving side, emergency numbers, tipping, tap water, SIM tips, two to four scam notes, etiquette lines) with `source` and `reviewed` date for each line. (b) Arrival card on Home, default off in Settings so existing users are not surprised, shown once per trip. (c) Trigger: the phone's time zone or network country changes (no location). It is a suggestion, never automatic action.
- **Placement.** One Home card plus a page under Trip > "Arrival guide". No new tab. Reuses `CountryGuide`, `Essentials`, `EmergencyData`, `ShowCards`, `HotelBack`.
- **Offline.** Fully. Pack updates need internet only when the user asks (F56).
- **Permissions.** None new. (Network country is read from the telephony state; time-zone changes from the system broadcast. Both are UNVERIFIED on real phones: a one-week spike on several makes is the first task.)
- **Privacy.** Nothing leaves the phone. No location, no tracking.
- **APIs and dependencies.** None paid. Facts from public sources with licences recorded (Wikivoyage is CC BY-SA, so redistributed text must carry attribution; the CIA World Factbook is no longer available, file 07). Start with a hand-written table for 15 to 20 countries, reviewed by a person.
- **Effort.** M for the engine plus content work per country; content is the real cost.
- **Maintenance.** High for content (facts go stale). Mitigation: dated lines, "check the official page" links, the signed update file (F56).
- **Android.** Feasible. **iPhone.** Feasible (same time-zone and carrier country signals; needs a Mac to build).
- **Risks.** Stale or wrong advice; a trigger that fires wrongly (for example roaming SIM that still shows the home country). Wrong scam advice is worse than none, so content needs review and sources.
- **Acceptance tests.** Changing the emulator's time zone shows the card once. The card works in airplane mode. Every line shows a source and date. Dismiss and "do not show again" are remembered. A trip with no country set shows nothing. Unit tests for the trigger rules and the data table (no line without a source).

## 2. When things go wrong (F09 + F18 + F19 + F57 + F08)  FLAGSHIP, P0
- **Problem.** Loss and emergencies abroad (passport, phone, cards, luggage, missed flight) are the most feared and the least prepared, and the internet may be gone (file 02, rank 2).
- **Example.** Raj loses his passport. "Recovery kit" gives the steps in order, the embassy line, what to bring, a police-report phrase card, and a checklist; he can show the local-language request on the screen.
- **Competitors.** Not found as an offline, no-account kit in the apps reviewed (UNVERIFIED for niche safety apps; Sitata and GeoSure covered only through roundups).
- **Advantage.** The app already has the medical card, SOS numbers, contacts, lost-phone steps and Show-to-a-local; this joins them.
- **Functionality.** (a) **Emergency mode**: one calm screen with five big actions (call local emergency, show medical card, say the key phrases in the local language, text my position or "no position", battery saver), reachable from the lock-screen card and the SOS button. (b) **Recovery kit**: step lists for lost passport, phone, cards, luggage, missed flight, no accommodation, separated from the group. (c) **Last-10% card** at low battery: hotel, ticket, contacts and the way back on one dim screen. (d) **Emergency-call script**: what to say to an ambulance (location, patient, problem) in the local language.
- **Placement.** Emergency mode replaces confusion in SOS and the Emergency kit (fewer clicks, no new tab). Recovery kit is a Menu page linked from Emergency mode. The last-10% card is a one-time prompt.
- **Offline.** Fully.
- **Permissions.** None beyond existing (location only when the user taps "text my position").
- **Privacy.** Nothing is sent. The app prepares the text; the user sends it. No automatic SMS.
- **Dependencies.** None. Content: steps written from official sources (embassy and airline pages), each marked with source and date; links open the official page when online.
- **Effort.** M. **Maintenance.** Medium (rules change; keep generic steps plus links).
- **Android.** Feasible. **iPhone.** Feasible (App Store guideline 5.1.5: do not imply the app summons emergency services; wording matters, file 07).
- **Risks.** Presenting unverified guidance as authoritative; users believing the app can call for help. Disclaimers and "call the official number" as the first action.
- **Acceptance tests.** Every screen works in airplane mode. Emergency mode reachable in two taps from the locked screen card. No screen needs a GPS fix (the audit's dead end, OFF-001, is already fixed). Content lines each show a source and date. Screen-reader labels pass.

## 3. Safe to eat? Menu and allergen check (F10)  FLAGSHIP, P1 (L)
- **Problem.** Allergic travellers cannot read menus or ingredient lists (file 02, rank 4).
- **Example.** The user marks peanuts and shellfish once. Scanning a menu in Thai highlights lines whose translation contains matching words, and shows a "ask the waiter" card.
- **Competitors.** Translators translate text but do not know the user's allergies. Allergy translation cards exist as separate tools (UNVERIFIED, not researched in file 01).
- **Advantage.** Combines the camera translator, the allergy cards and the language packs on one phone with no account.
- **Functionality.** Per-language allergen word lists (curated, reviewed by native speakers), applied to the recognised and translated menu text; each match is shown as "may contain", never "safe". Without a match the app still says "ask to be sure".
- **Placement.** An optional switch inside Camera translate and in the medical card; no new tab.
- **Offline.** Mostly (needs the language pack; the text recogniser for some scripts downloads on demand through Google Play services).
- **Permissions.** Camera (existing).
- **Privacy.** On-device only.
- **Effort.** L plus native-speaker review for each language (the existing curated phrases are still unreviewed, owner item A9).
- **Maintenance.** High: word lists and review.
- **Risks.** **Safety**: a wrong "no allergen found" could harm someone. Wording must never claim safety; this is the reason it ships last among the flagships and needs the owner and a reviewer.
- **Acceptance tests.** A test set of menu photos per language; recall on allergen words measured; screens never use the words "safe" or "free of". NOT STARTED, needs real-phone testing.

## 4. Booking import (F02) with boarding-pass wallet (F07) and calendar file import (F32)  FLAGSHIP, P1 (L)
- **Problem.** Typing bookings by hand; screenshots scattered; no signal at the gate.
- **Example.** The user shares a flight confirmation (PDF or screenshot) into Travel Buddy. The on-device reader finds flight number, times, airports and booking code, and offers to add Plan items and a boarding-pass card with the barcode.
- **Competitors.** TripIt and Wanderlog parse emails but need accounts and read mailboxes or forwarded mail (file 01). Ours never touches a mailbox.
- **Functionality.** Text reading with ML Kit text recognition and document scanner; our own parsers for the airline barcode format (BCBP) and common confirmation layouts; always shows what it found and asks to confirm. ML Kit Entity Extraction is not relied on (beta, file 07).
- **Placement.** The existing share sheet entry and "Flights and hotels"; no new tab.
- **Offline.** Fully. **Permissions.** None new (share sheet, file picker, camera).
- **Privacy.** Nothing leaves the phone; booking numbers are stored in the encrypted store.
- **Effort.** L. **Maintenance.** High (layouts change): keep parsers small, fail safely to manual entry.
- **Risks.** Mis-parsed times; the confirm step is mandatory.
- **Acceptance tests.** A test corpus of 30 anonymised confirmations; extraction accuracy measured; wrong data never saved without confirmation.

## 5. Entry check (F01)  P0, quick (S)
- **Problem.** Refused boarding or entry for passport validity, blank pages or a missing entry form (file 02, rank 1).
- **Functionality.** From passport expiry and trip dates: warns if validity is short of the common rule of thumb (six months, or the destination's published rule where we hold it), warns about blank pages, and reminds about entry forms with the official link. The app does **not** decide visa rules (they depend on nationality and change); it links to the official government page and shows the date it was last reviewed.
- **Placement.** A row in "Ready to go?" and a Home card only when something is wrong.
- **Offline.** Full. **Permissions.** None. **Privacy.** Nothing sent.
- **Effort.** S. **Maintenance.** Low (generic rule plus links).
- **Android and iPhone.** Both; needs an iPhone catch-up for parity vectors.
- **Acceptance tests.** Unit tests for the date rules (leap years, month ends); a passport that expires within the rule triggers the warning; no warning when no passport is saved.

## 6. Trip brain (F03 + F39 + F40 + F42)  FLAGSHIP, P1 (S to M)
- **Problem.** The app holds the trip but does not notice what is missing or answer questions about it.
- **Functionality.** (a) Show the context suggestions that already exist in code but are never displayed (`Capabilities.suggestions`, tested; one dismissible line on Home). (b) Readiness v2: "your hotel area map is not saved", "no medical card", "passport expires before you return". (c) A smarter assistant (more requests, synonyms, fuzzy matching) and "ask my trip" answers from local data by rules and search: where is my hotel address, when does my visa expire, what did I spend on food. No language model required.
- **Placement.** Existing Home and the existing assistant and search; no new screens.
- **Offline.** Full. **Permissions.** None. **Privacy.** Local only.
- **Competitors.** AI planners (Mindtrip, Layla) are cloud and account based (file 01). Ours is deterministic and private.
- **Effort.** S for (a) and (b), M for (c). **Maintenance.** Low.
- **Android and iPhone.** The suggestions logic already has shared test vectors, so iPhone follows.
- **Acceptance tests.** Existing unit tests plus new ones for each rule; no suggestion shown twice in a day after dismissal.

## 7. Curated phrases without a pack, and three more languages (F12)  P0, quick (S)
- **Problem.** The Phrasebook and Emergency kit show English until a language pack is downloaded, although hand-written phrases exist (audit OFF-008); Hindi, Thai and Vietnamese have none (file 03).
- **Functionality.** Use the curated tables first, with or without a pack; add the three tables. A note says "not yet reviewed by a native speaker" until reviewed.
- **Effort.** S. **Risks.** Unreviewed translations in a medical context: label them, and plan native review (owner item A9).
- **Acceptance tests.** The completeness test already requires 80 sentences per language; extend it. Phrasebook shows target text with no pack installed.

## 8. Quick, high-value small features (all XS to S)
| Feature | What it does | Why now |
|---|---|---|
| F11 Immigration and customs cards | Show-to-a-local cards: purpose of visit, stay length, hotel address, nothing to declare | Reuses Show-to-a-local; days of work |
| F22 Child safety card | Big text screen with child's name, parent's phone, hotel, allergies, QR | Family travellers; trivial |
| F25 Daily allowance on Home | "You can still spend X today" from the existing allowance | Budgets get used when visible |
| F15 Open in another map app | Hand a destination to Organic Maps, OsmAnd, Citymapper or Google Maps | The honest answer to public transport (file 07) |
| F47 Shortcuts and tile | App shortcuts and a Quick Settings tile for SOS, Show, Compass | Speed in stress |
| F38 Speak a note | Dictate a note with the offline recogniser | Typing on the move is slow |
| F49, F26 | Pickup card meeting-point line; tipping helper using the country's custom | Small polish |

## 9. Trip diary and recap (F36)  P1 (M)
Built from plan items, saved places, notes and spending; shareable as a PDF. Photos (F37) are an optional second step because storage grows. Offline, private, no account. Rivals keep memories on their servers (file 01: Polarsteps). Acceptance tests: recap for a trip with no notes still reads sensibly; photos are stored encrypted and counted in the storage page.

## 10. Per-traveller profiles (F23)  P2 (L)
Families need allergies, medicines and passport expiry per person. Larger change to the document model; do after the first public release. Acceptance tests: documents belong to one person; the entry check runs per person.

---

## What stays out
No chat assistant as a headline, no social, no live data feeds, no automatic SMS, no background tracking. See `08-REJECTED-IDEAS.md`.
