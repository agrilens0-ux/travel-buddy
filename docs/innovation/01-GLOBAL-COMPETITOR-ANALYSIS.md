# 01. Global competitor analysis (researched 2026-12-30)

Scope: 17 named competitors plus 6 emerging apps, compared with Travel Buddy 0.23.0 (branch launch-prep-and-simplify). Read-only web research. All access dates are 2026-12-30.

Evidence rules used here:
- Every competitor fact has a source tag like [S12] that points to the sources list at the end.
- UNVERIFIED means I could not confirm it from an official page or the sources disagree.
- Apple App Store "App Privacy" labels are developer-declared and not verified by Apple. I used the iPhone listings because the Google Play pages did not load for me (see "Pages that failed"). Android data-safety labels may differ.
- Trustpilot scores are self-selected reviews; for several companies Trustpilot notes the company has not invited reviews, so the sample is not representative. They show complaint themes, not market share.
- Travel Buddy facts come from `docs/KNOWN-LIMITS.md` and `docs/audit/00-BASELINE.md`. I did not test any competitor app on a device.

## 1. Summary and key takeaways

1. **No big app combines "works with no signal" with "no account, no tracking".** The apps that are really private and offline (Organic Maps, OsmAnd) are map-only. The apps that bundle trip planning (Wanderlog, TripIt, Polarsteps, TravelSpend, Splitwise) need accounts, a server, and mostly declare data linked to the user. [S8, S9, S10, S5, S14, S26, S11, S20]
2. **Offline is a paywall almost everywhere.** Wanderlog puts offline trip plans and guides under Pro in its help centre [S38]; Maps.me limits free users to 10 map regions [S41, S31]; OsmAnd limits free users to one region [S10]; Mapy.com limits free users to one offline map at a time [S23]; Splitwise caps free expense entries per day [S27, S40]. A fully free offline kit is a clear gap.
3. **Google Maps offline is still driving-only for turn-by-turn.** Google's own help page says transit, bicycling and walking directions are unavailable offline, no traffic or alternate routes offline, and offline areas expire [S1]. An August 2026 Android Authority column says the offline feature has barely changed and asks for whole-country downloads [S43].
4. **Google Translate offline exists but is weaker than online, and its privacy label is broad.** Google admits online is more accurate [S44]; the iPhone label lists contacts, search history, location and more as linked data [S13].
5. **Subscription and billing complaints dominate the paid planners.** TripIt (renewal without warning, no refund), Wanderlog (charged after a free trial), Maps.me (Pro not unlocking, trial charges), Splitwise (daily limit, upgrade pressure) all show this theme on Trustpilot [S28, S29, S31, S27]. Travel Buddy (no account, no subscription claim) can say "no surprise charges" credibly. Its own price is UNVERIFIED in the docs I read.
6. **Trip-day tools are scattered.** Nobody I found combines documents vault, offline translate, offline map, expenses with group settle-up, emergency card, and "get ready" offline downloads in one app. Competitors are single-purpose (TripIt, Splitwise, PackPoint, XE) or social (Polarsteps).
7. **Booking and price-comparison apps (Booking.com, Tripadvisor, Skyscanner, Rome2Rio) are ad- or commission-funded and declare tracking.** Their iPhone labels list "used to track you" for Booking.com, Skyscanner, Tripadvisor; none of their listings mention offline use. [S15, S16, S17, S22]
8. **Emerging apps are going AI and eSIM, not offline.** AI planners (Mindtrip, Layla) are cloud-first and need sign-in [S25, S49, S50]; eSIM apps (Airalo) solve connectivity by selling data, with an account and tracking-style identifiers [S24, S56]. Offline-first safety content is thin: I found no confirmed offline mode for Sitata or GeoSure [S51].

## 2. Comparison table

Legend: Y = yes, N = no, P = partly, ? = UNVERIFIED. "iOS label" means the App Store privacy label. Prices are US list prices seen on the cited pages and vary by region.

| App | Offline with no signal (what really works) | Paywall / price seen | Ads | Account | Privacy signal (own label or policy) | Top recurring complaints |
|---|---|---|---|---|---|---|
| Travel Buddy | Offline language packs, saved street and wide maps, Vosk offline speech, plans, documents, expenses, notes; Way back is a straight line, no road routing [KL] | Price UNVERIFIED (not in docs read) | N (per brief) | N (per brief) | No server; local encrypted data; PIN; erase-all [KL, 00] | n/a (pre-launch; known limits in KNOWN-LIMITS.md) |
| Google Maps | Saved areas: search places, driving navigation inside the area; no transit, bike, walk directions; no traffic; areas expire [S1] | Free; iOS storage add-ons listed [S12] | Y (iOS "Contains advertising") [S12] | N for maps? UNVERIFIED | iOS label: many linked types incl. location, search, browsing history [S12] | Offline unchanged for years, area-rectangle download [S43]; transit weakness [S43] |
| Google Translate | Downloaded languages translate offline; camera offline only "could be able to" [S2]; iOS says offline supported, varies by language [S13] | Free [S13] | iOS label lists advertising use [S13] | N? UNVERIFIED | iOS label: contacts, search history, location, etc. linked [S13] | Offline quality lower, slang/dialects [S44] |
| TripIt | Saved booking details viewable offline [S14]; details of offline scope UNVERIFIED (help page 404) | Free; Pro $48.99/yr (store) or $49/yr (site) [S14, S3] | N declared | Y (sign-in; Trustpilot login loops) [S28] | iOS label: linked precise location, email, name [S14] | Login loops, surprise renewals, parser errors [S28] |
| Wanderlog | Help centre lists offline trip plan and guides under Pro; blog says basic itinerary offline free and offline maps Pro; sources conflict [S38] | Free; Pro about $39.99/yr, annual only in US per reviewers [S42, S5] | iOS label lists advertising/marketing purposes [S5] | Y (log in / sign up) [S4] | iOS label: name, email, user ID linked; location "not linked" [S5] | Charged after trial, wrong listings, bugs [S29] |
| Polarsteps | Adds steps offline per one reviewer (single user) [S6]; store text says works offline [S6 search]; details UNVERIFIED | Free; Plus $9.99/mo, $34.99 or $44.99/yr [S6] | N (cookie statement: no marketing cookies) [S26] | Y [S26] | Policy: name, email, location with consent, contacts optional, AI providers incl. Anthropic [S26]; iOS label: tracking across apps [S6] | Trustpilot 4.8, no recurring complaint found [S30] |
| Maps.me | Offline maps and search, GPS navigation [S7]; free capped at 10 regions [S41, S31] | Pro $39.99-$62.99/yr plus ad-removal purchases [S7] | Y [S7] | N required? UNVERIFIED | iOS label: precise location, name, phone, photos, audio, linked [S7] | Pro not unlocking, trial charges, support silent [S31] |
| Organic Maps | 100% offline search and navigation; walk, bike, drive, public transport routing; no live timetables or traffic [S8, S53] | Free [S8] | N [S9, S8] | N [S54] | Policy: no location, statistical or personal data collected [S9]; iOS "no data collected" [S8] | No live traffic/transit; manual map updates [S53] |
| OsmAnd | Offline navigation, search, trip recording in free app; one region free [S10] | Maps+ $69.99 lifetime or $14.99/yr; Pro $39.99/yr or $5.99/mo [S10] | N? UNVERIFIED | N for core? UNVERIFIED (Pro uses cloud) | UNVERIFIED (policy not fetched) | Auto map downloads, free download cap (1 review) [S37]; thin evidence |
| Tripadvisor | Not mentioned on listing [S15] | Free; booking commissions | Y [S15] | UNVERIFIED | iOS label: tracking and many linked types [S15] | Review removal, fake reviews, support, refunds [S34] |
| Booking.com | Not mentioned [S16] | Free; booking commissions | Y? iOS label lists advertising use [S16] | UNVERIFIED (rewards imply) | iOS label: identifiers used to track [S16] | Support, refunds, hidden fees, listing accuracy [S33] |
| Skyscanner | Not mentioned [S17] | Free; referral income | Y [S17] | UNVERIFIED | iOS label: tracking, linked location, purchases [S17] | Price changes at checkout, partner service [S32] |
| Rome2Rio | Third-party sites disagree; no official offline page found [S46] | Free, no IAP [S22] | Y [S22] | N? UNVERIFIED | iOS label: data not linked [S22] | UNVERIFIED (no complaint source fetched) |
| Citymapper | Offline official transit maps for some cities [S18]; cities coverage varies | Free; CLUB $9.99 and others, prices inconsistent [S18, S45] | Y [S18, S45] | UNVERIFIED | iOS label: precise location, name, payment linked; usage tracked [S18] | Bus accuracy, line closures, billing [S36, S45] |
| Splitwise | Add expenses offline, backs up when online [S11] | Free capped; Pro about $39.99/yr or $4.99/mo [S40] | Y (reports of ads) [S27, S40] | Y [S11] | iOS label: email, name, phone, coarse location linked [S11] | Daily entry cap, upgrade pressure [S27] |
| TravelSpend | "Works offline" [S20] | Free; Premium $4.99-$24.99, lifetime $59.99 [S20] | UNVERIFIED | UNVERIFIED (syncs shared trips) | iOS label: purchases, financial info, location linked [S20] | UNVERIFIED (no complaint source) |
| XE Currency | Not mentioned on listing [S19] | Free [S19] | Y [S19] | UNVERIFIED | iOS label: tracking identifiers, payment, contact [S19] | Slow transfers, fees, rates, support [S35] |
| PackPoint | Not claimed; weather fallback only [S21] | Free; Premium $2.99 one-time-style IAP [S21] | N declared | N? UNVERIFIED | iOS label: coarse location, search history, device ID [S21] | UNVERIFIED |
| Mindtrip (AI) | Not stated [S25] | Free for consumers [S25] | N, says no ads [S25] | Y likely [S49] | Policy dated 2025-09-05 [S49] | UNVERIFIED |
| Layla (AI) | UNVERIFIED | UNVERIFIED (sources differ: $49/yr vs Free/$9.99) [S50] | UNVERIFIED | UNVERIFIED | UNVERIFIED | AI errors in general [S50] |
| Airalo (eSIM) | n/a, sells mobile data | From about $4 [S24] | N declared | Y (email OTP login) [S24] | iOS label: tracking, payment, contact [S24] | UNVERIFIED |
| Mapy.com | Offline maps, one country free [S23] | Premium $18.99 [S23] | N? UNVERIFIED | Optional sign-in [S23] | iOS label: tracking incl. location [S23] | Free offline limited [S55] |
| Sitata / GeoSure (safety) | No confirmed offline [S51] | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED |

[KL] = docs/KNOWN-LIMITS.md, [00] = docs/audit/00-BASELINE.md.

## 3. One section per app

### Travel Buddy (reference)
Facts from the repo only. No account, no ads, no server (per brief). Four tabs plus Menu. Offline language packs (Google downloader) and Vosk speech models, saved street map around the hotel (about 2 km) and wider map (40 km), plans, documents, expenses with a "short list of payments" settle-up, notes, emergency kit, "Way back" straight-line return, PIN lock with erase-after-wrong-tries, backup file, group sync over Wi-Fi/Bluetooth with one shared key. English-only UI. Weak points that matter against rivals: no road or transit routing offline (Way back is a straight line), no live data of any kind, maps depend on a free map provider's rules (3,000 tiles and 50 MB per download), group sync is limited to 4 phones, and several features untested on real hardware. Source: [KL], [00].

### Google Maps
- Does well: Offline saved areas with search and driving navigation inside the area. [S1]
- Offline reality: Navigation works only if the whole route is inside the saved area; transit, bicycling and walking directions unavailable; no traffic or alternate routes; areas expire and must be updated, with automatic update for maps expiring within 15 days on Wi-Fi; some countries unsupported. [S1]
- Pricing: App free; iOS listing shows storage add-ons ($0.89 to $9.99 Google One). [S12]
- Ads: Listing says it contains advertising. [S12]
- Account: UNVERIFIED.
- Privacy: iOS label lists linked precise and coarse location, contact info, contacts, search and browsing history, identifiers, purchases and more; and "may use your location even when it isn't open". [S12]
- Complaints: Android Authority (Aug 2026) says offline maps "haven't changed much" and wants whole-country download rather than drawing a rectangle [S43]. Transit criticised in a 2023 review [S43].

### Google Translate
- Does well: Typing, handwriting, camera, conversation mode, phrasebook, up to 249 languages per the listing (about 77 in the store list text). [S13]
- Offline: Downloaded languages translate with no connection; camera translation offline "could be" possible; support varies by language; packs can be upgraded, updated or removed. [S2, S13] Google's blog says offline packs are roughly 35-45 MB in one report and online remains more accurate. [S44]
- Pricing: Free; no IAP listed. [S13]
- Privacy: iOS label lists contacts, search history, coarse location, email, photos and more as linked, with some used for advertising and marketing. [S13]
- Complaints: G2 reviewers note accuracy issues for technical content and some languages; one says offline wording is lower quality [S44]. A 2026 unstar roundup (methodology unclear) says offline packs miss slang and dialects [S44].

### TripIt
- Does well: Builds itineraries from forwarded confirmation emails to plans@tripit.com; calendar sync; Pro adds flight alerts, fare drop, seat tracker, airport maps. [S14, S3]
- Offline: Listing says you can find booking details "even when you're offline". Help page for offline scope returned 404, so exact scope is UNVERIFIED. [S14]
- Pricing: Pro $48.99/yr on iOS listing, "$49/year" and 30-day trial on website. [S14, S3]
- Ads: Not declared.
- Account: Required in practice (Trustpilot login complaints). [S28]
- Privacy: iOS label: linked precise and coarse location, email, name, user ID for app functionality. [S14]
- Complaints (Trustpilot 1.7 of 5, 47 reviews, not invited): login/email verification loops, renewals without warning and no refunds, wrong parsed dates, outages, slow support. [S28]

### Wanderlog
- Does well: Itinerary, map, route optimisation, budget, packing, email import, real-time collaboration, bill splitting; free tier with unlimited stops per listing. [S4, S5]
- Offline: Conflicting. Help centre lists offline trip plan and offline guides as Pro features; co-founder blog says basic itinerary offline is free and offline maps are Pro; App Store listing says plans are stored offline automatically. Treat as UNVERIFIED which parts are free. [S38, S5]
- Pricing: Pro about $39.99/yr; listing shows annual options $31.99 to $59.99 and monthly $5.99 or $16.99; reviewers say annual-only in the US. [S5, S42]
- Ads: Listing declares advertising/marketing data use. [S5]
- Account: Log in and sign up shown on the site; whether required to plan is not stated. [S4]
- Privacy: iOS label: name, email, user ID, usage, user content linked. [S5]
- Complaints (Trustpilot 2.0, 53 reviews): unexpected charges after "free" trial, wrong listing content (some described as AI-generated), slowness, forwarded bookings missing, no metric option. [S29] Another review notes slowing on big itineraries and wishes offline were free. [S42]

### Polarsteps
- Does well: Automatic route tracking, travel journal, followers, trip reels, printed books, AI itinerary planner. [S6]
- Offline: Store text says it works offline and does not drain battery; one user says entries can be added offline. Specifics UNVERIFIED. [S6, search result in S26 list]
- Pricing: Plus $9.99/mo, $34.99 or $44.99/yr listed. [S6]
- Ads: Policy and cookie statement say no marketing cookies and no sharing with advertisers. [S26]
- Account: Required to plan, track and relive trips. [S26]
- Privacy: Policy (modified 2026-10-01): name, email, city, location with consent, optional contacts, photos with geotags, IP and device data; some processing in Australia, India, Israel, UK, US; AI providers named include Anthropic; does not sell data. [S26] iOS label also lists used to track across apps. [S6]
- Complaints: Trustpilot 4.8 from 4,652 reviews; no recurring complaint on the visible page (1-2 star text not visible). [S30]

### Maps.me
- Does well: Offline maps, search, GPS navigation, hiking, resumable downloads and alternative routes for walking/cycling/transit in 2025 updates. [S7]
- Offline: Works without internet, but free tier is capped (Trustpilot users say 10 maps; OSM wiki says a subscription is needed for more than 10 regions). [S31, S41]
- Pricing: iOS shows PRO $39.99 to $62.99 yearly, ads removal from $0.99/week. [S7]
- Ads: Yes. [S7]
- Account: UNVERIFIED (device-login errors reported). [S31]
- Privacy: iOS label: precise and coarse location, name, address, phone, photos, audio, user ID linked. [S7] Developer name differs across listings (UNVERIFIED reasons). [S41]
- Complaints (Trustpilot 1.3, 110 reviews): Pro not working after payment, device-lock errors, free map cap, unexpected charges, no support reply. [S31]

### Organic Maps
- Does well: Free, no ads, offline search and navigation, walking/cycling/driving/public-transport routes, bookmarks, import KML/GPX/GeoJSON, 3D terrain and contours added in 2026.12.02. [S8]
- Offline: "100%" offline per listing; map data refreshed about every two weeks; live timetables still in development; no live traffic. [S8, S53]
- Pricing: Free. [S8]
- Account: Not required (stated pledge of no registration, per OSM wiki). [S54]
- Privacy: Policy says no collection of location, statistical or personal data, no tracking, no ads. [S9] iOS label: no data collected. [S8] Privacy Guides recommends it but notes policies cannot be guaranteed. [S54]
- Complaints: Lack of live transit and traffic, manual map updates (reviews, forums). [S53]

### OsmAnd
- Does well: Deep offline map and navigation feature set, trip recording, GPX, contour lines, offline Wikipedia and Wikivoyage in paid tiers. [S10]
- Offline: Offline and online turn-by-turn in the free app; map downloads limited to one region free. [S10]
- Pricing: Maps+ $69.99 lifetime, $14.99/yr; Pro $5.99/mo or $39.99/yr; currently on a Christmas sale ending January 1 (sale prices half). [S10]
- Ads / account / privacy policy text: UNVERIFIED.
- Complaints: Only one Trustpilot review with detail (7 reviews total, 2.8): automatic map downloads, free cap, hard uninstall. Thin evidence. [S37]

### Tripadvisor
- Does well: Reviews, hotel/restaurant/tour booking, AI review summaries, rewards "Trip Cash". [S15]
- Offline: Not mentioned. [S15]
- Ads: Contains advertising. [S15]
- Privacy: iOS label: identifiers, usage and diagnostics used to track; linked location, contacts, purchases, search and browsing history. [S15]
- Complaints (Trustpilot 1.7, 3,963 reviews): review removal, fake reviews, support, refunds and cancellations, listing accuracy. [S34]

### Booking.com
- Does well: Wide inventory, free cancellation on many properties, 24/7 service in 40+ languages. [S16]
- Offline: Not mentioned. [S16]
- Privacy: iOS label: identifiers used to track; device IDs for advertising. [S16]
- Complaints (Trustpilot 1.5, 134,211 reviews): customer service, refunds, hidden fees, listing accuracy. [S33]

### Skyscanner
- Does well: Price comparison, Everywhere search, price alerts, "no booking fees". [S17]
- Offline: Not mentioned. [S17]
- Privacy: iOS label: tracking identifiers and usage; linked purchases, location, email. [S17]
- Complaints (Trustpilot 4.4, 23,439 reviews): checkout price differences, partner problems, no help after booking. [S32]

### Rome2Rio
- Does well: Train, bus, ferry, flight route search across 10M+ destinations, 20,000+ operators, unlimited free searches. [S22]
- Offline: Official page not found; a comparison site says no offline search, only cached results. UNVERIFIED. [S46]
- Ads: Yes. Privacy: iOS label lists data not linked to identity. [S22]
- Complaints: No source fetched. UNVERIFIED.

### Citymapper
- Does well: Real-time multimodal transit, turn-by-turn, live times. [S18]
- Offline: Official transit maps for some cities (NYC, DC, others). [S18]
- Pricing: CLUB prices inconsistent across sources ($1.49, $9.99, CLUB+ $99.99 on iOS; older launch coverage £2.99/mo). [S18, S45] Ads yes; CLUB removes ads. [S45]
- Privacy: iOS label: linked precise location, name, payment info; usage used to track. [S18]
- Complaints (Trustpilot 2.1, 68 reviews): wrong bus times, line closures mishandled, journey planning only in current city, users moving to Google Maps. [S36] Billing and Pass refunds (older). [S45]

### Splitwise
- Does well: Group splits across currencies; offline entry syncing later. [S11]
- Pricing: Free with daily cap on new expenses (reports vary: 2 to 5 per day, no official page); Pro about $4.99/mo or $39.99/yr. [S40, S27]
- Account: Required (email and name linked). [S11]
- Privacy: iOS label: coarse location, contact info, identifiers linked. [S11]
- Complaints (Trustpilot 2.0, 73 reviews): daily cap, upgrade pressure and ads, confusing splits, support. [S27]

### TravelSpend
- Does well: Budgets, any-currency entry converted to home currency, shared trips, charts, CSV export, works offline. [S20]
- Pricing: Free; Premium $4.99 to $24.99; lifetime $59.99 (US iOS). [S20]
- Privacy: iOS label: purchases, financial info, location, contact info linked. [S20]
- Complaints: UNVERIFIED (no source found).

### XE Currency
- Does well: Live rates, rate alerts, money transfers. [S19]
- Offline: Not mentioned on listing. UNVERIFIED whether cached rates work. [S19]
- Ads: Contains advertising. Privacy: iOS label: tracking identifiers; linked payment, location, contact. [S19]
- Complaints (Trustpilot 4.4, 88,566 reviews): slow transfers, fees, rate differences, support. [S35]

### PackPoint
- Does well: Builds a packing list from destination, nights, weather and activities. [S21]
- Offline: Not claimed; weather fallback only. [S21]
- Pricing: Free; Premium Package $2.99, plus $0.99 add-ons. [S21]
- Privacy: iOS label: coarse location, search history, device ID, linked for app functionality. [S21]
- Complaints: UNVERIFIED.

### Emerging apps

**Mindtrip (AI planner).** Free for consumers; earns commissions and sells to businesses; says no ads or paid placement; offline not stated; may require sign-up. Roundups call it the leading AI planner of 2026, with in-chat flight booking launched May 2026 and a caveat that it is not fully tested. [S25, S49, S50]

**Layla (AI planner).** Roundup (vendor-published) says it builds end-to-end itineraries with live prices and links to Skyscanner, Booking.com, GetYourGuide. Pricing differs across sources; everything else UNVERIFIED. Official pricing page returned 403. [S50]

**Wanderboat (AI companion).** Described in an independent guide as inspiration and quick suggestions; no pricing or tests found. UNVERIFIED. [S50]

**Airalo (eSIM).** Local eSIMs from about $4; 200+ destinations; login by email one-time code; iOS label includes tracking identifiers and payment info; policy (March 2026) says some identity checks may apply where laws require. [S24, S56]

**Mapy.com (offline-first maps).** Free for one offline country at a time; Premium $18.99; optional sign-in via Google, Microsoft or Apple; iOS label includes tracking of location and purchases. [S23, S55]

**Sitata, GeoSure and others (safety).** A 2026 roundup describes real-time alerts and safety scores; I found no confirmed offline mode or embassy contact feature. The roundup mentions the French Ariane registration service. [S51]

**Apple Maps (reference).** Added offline map downloads with turn-by-turn and search in iOS 17 (2023 coverage, so current limits UNVERIFIED). [S52]

## 4. What nobody does well (gaps Travel Buddy could own)

Each gap is tied to evidence. These are opportunities to consider, not commitments; the owner decides.

1. **Free, complete offline kit with no account.** Wanderlog offline is Pro or disputed [S38]; Maps.me capped [S31]; OsmAnd one region [S10]; Mapy.com one country [S23]; Splitwise daily cap [S27]. Only Organic Maps is fully free and offline, and it does only maps [S8].
2. **Offline walking and transit directions.** Google Maps cannot do them offline [S1]; Organic Maps offers them but with no live timetables [S8, S53]. Travel Buddy today has only a straight-line "Way back" [KL]. The docs already cite an offline routing spike (`docs/OFFLINE-ROUTING-SPIKE.md`). This is a gap for everyone and a weakness for Travel Buddy.
3. **Private expense splitting.** Splitwise requires an account, caps free entries and ranks 2.0 on Trustpilot [S11, S27]. Travel Buddy's group sync is account-free but uses one shared key [KL], which should be explained honestly.
4. **Honest billing.** Surprise renewal and trial-charge complaints appear for TripIt, Wanderlog, Maps.me, Splitwise [S28, S29, S31, S27]. A simple, upfront model is a trust advantage.
5. **Privacy-first trip documents.** TripIt and Wanderlog import by forwarding emails to a server [S14, S5] and TripIt's parser drew accuracy complaints [S28]. A local, encrypted documents vault with PIN is rare among the apps I checked; none of the listings advertised one (absence in listings is not proof).
6. **Offline translation with a travel focus.** Google Translate offline is lower quality for slang and dialects [S44] and its label is broad [S13]. Travel Buddy uses the same Google packs, so quality will be similar; the difference is fewer data types collected (UNVERIFIED until the app's own label is written).
7. **"Get ready for this trip" bundle.** Competitors need separate steps to download maps, language and plans [S1, S2, S38]. One button that prepares everything is a differentiator [KL].
8. **Offline safety information.** Safety apps found are alert-driven, with no confirmed offline mode [S51]. Travel Buddy's emergency kit and embassy data are offline-capable [KL], though embassy data covers only some countries and is untested on real phones.
9. **Not claimed by anyone found:** a lost-phone or duress mode. I did not find it in competitor listings (absence not proof).

Risks the table reveals for Travel Buddy: no live data (traffic, transit times, flight status), English-only UI, no AI planner, no social/sharing network, and real-device testing is missing [00, KL].

## 5. Pages that failed or were incomplete

- https://www.tripit.com/web/pricing: 404. https://wanderlog.com/pricing: 404. https://help.tripit.com/... offline article: 404. https://layla.ai/pricing: 403.
- Google Play listings for Wanderlog, Polarsteps, Maps.me, Organic Maps: page text did not come through (truncated), so I used iPhone App Store listings instead. Android data-safety labels were therefore not read.
- https://apps.apple.com/us/app/rome2rio/id436164810 and PackPoint id371000610: 404 (used alternate IDs).
- Maps.me own policy (maps.me/policy), OsmAnd privacy policy, Booking.com and Tripadvisor own policy pages, Google privacy policy: not fetched. Their privacy entries rely on store labels only.
- Store reviews on Google Play were not readable; complaint themes use Trustpilot and a few reputable articles instead.

## 6. Sources (accessed 2026-12-30)

Official pages and store listings
- S1 https://support.google.com/maps/answer/6291838
- S2 https://support.google.com/translate/answer/6142473
- S3 https://www.tripit.com/web/pro
- S4 https://wanderlog.com/
- S5 https://apps.apple.com/us/app/wanderlog-travel-planner/id1476732439
- S6 https://apps.apple.com/us/app/polarsteps-travel-tracker/id947925763
- S7 https://apps.apple.com/us/app/maps-me-offline-map-nav/id510623322
- S8 https://apps.apple.com/us/app/organic-maps-offline-map/id1567437057
- S9 https://organicmaps.app/privacy/
- S10 https://docs.osmand.net/docs/user/purchases/android
- S11 https://apps.apple.com/us/app/splitwise/id458023433
- S12 https://apps.apple.com/us/app/google-maps/id585027354
- S13 https://apps.apple.com/us/app/google-translate/id414706506
- S14 https://apps.apple.com/us/app/tripit-travel-planner/id311035142
- S15 https://apps.apple.com/us/app/tripadvisor-plan-book-trips/id284876795
- S16 https://apps.apple.com/us/app/booking-com-hotels-travel/id367003839
- S17 https://apps.apple.com/us/app/skyscanner-flights-hotels-cars/id415458524
- S18 https://apps.apple.com/us/app/citymapper-all-live-transit/id469463298
- S19 https://apps.apple.com/us/app/xe-currency-converter-money/id315241195
- S20 https://apps.apple.com/us/app/id1434284824 (TravelSpend)
- S21 https://apps.apple.com/app/id896337401 (PackPoint)
- S22 https://apps.apple.com/app/id569793256 (Rome2Rio)
- S23 https://apps.apple.com/us/app/mapy-com-offline-maps-gps/id411411020
- S24 https://apps.apple.com/app/id1475911720 (Airalo)
- S25 https://mindtrip.ai/pricing
- S26 https://polarsteps.com/legal/privacy

Trustpilot (self-selected reviews)
- S27 https://www.trustpilot.com/review/splitwise.com
- S28 https://www.trustpilot.com/review/tripit.com
- S29 https://www.trustpilot.com/review/wanderlog.com
- S30 https://www.trustpilot.com/review/polarsteps.com
- S31 https://www.trustpilot.com/review/maps.me
- S32 https://www.trustpilot.com/review/www.skyscanner.net
- S33 https://www.trustpilot.com/review/booking.com
- S34 https://www.trustpilot.com/review/tripadvisor.com
- S35 https://www.trustpilot.com/review/xe.com
- S36 https://www.trustpilot.com/review/citymapper.com
- S37 https://www.trustpilot.com/review/osmand.net

Search-result summaries and third-party articles (secondary; snippets only, pages not individually opened)
- S38 https://help.wanderlog.com/hc/en-us/categories/4450528751643-General and https://wanderlog.com/blog/?p=1120
- S39 https://en.wikipedia.org/wiki/OsmAnd (OsmAnd free-tier note, conflicting older cap)
- S40 https://www.moneycrashers.com/splitwise-review/ and https://www.activepieces.com/blog/splitwise-pricing-2026-free-vs-pro-costs-and-limits
- S41 https://wiki.openstreetmap.org/wiki/MAPS.ME and https://www.sikayetvar.com/en/mapsme-us/mapsme-charged-me-1000-for-a-yearly-subscription-without-my-approval
- S42 https://www.whistleout.com/CellPhones/Apps/wanderlog-group-trip-planning-app and https://www.endlesstravelplans.com/guides/planning-tools/wanderlog-review
- S43 https://androidauthority.com/google-maps-missing-features-2026-3701802 and https://www.bgr.com/2268815/google-maps-offline-what-works-without-internet/
- S44 https://blog.google/products/translate/offline-translation/ ; https://www.g2.com/products/google-translate ; https://unstar.app/blog/google-translate-deepl-itranslate-microsoft-translator-translation-apps-ranked-2026
- S45 https://uk.finance.yahoo.com/news/citymapper-launches-membership-subscription-features-110020200.html ; https://unstar.app/blog/transit-citymapper-moovit-google-maps-trainline-public-transit-apps-ranked-2026
- S46 https://travelvient.com/tools/travel-apps/compare/google-maps-vs-rome2rio/
- S47 https://alternativeto.net/software/travelspend/about
- S48 https://www.techradar.com/computing/websites-apps/packpoint
- S49 https://mindtrip.ai/privacy-policy ; https://mindtrip.ai/terms-of-service
- S50 https://layla.ai/blog/destinations/ai-trip-planners-tier-list ; https://www.unite.ai/best-ai-tools-for-travel-planning/ ; https://docs.stippl.io/blog/best-ai-travel-planner-2026
- S51 https://pixidia.com/en/travel-safety-apps-2026/
- S52 https://www.macrumors.com/2023/06/07/apple-maps-offline-downloads-ios-17/
- S53 https://privacygear.pages.dev/en/reviews/organic-maps-review/ ; https://discuss.grapheneos.org/d/22162-best-open-source-navigationmaps-app
- S54 https://wiki.openstreetmap.org/wiki/Organic_Maps ; https://privacyguides.org/ru/maps
- S55 https://apps.apple.com/PK/app/id411411020 (Mapy.com other-region listing)
- S56 https://www.airalo.com/uk/more-info/privacy-policy

Total distinct source groups: 56 tags (about 75 distinct URLs). Of these, 26 are official pages or store listings opened directly, 11 are Trustpilot pages opened directly, and the rest are search-result summaries of secondary articles.
