# H: User-review samples, maps / translation / discovery apps

Read date for all sources: 2026-12-30. Method label for everything below: REVIEW (public user reviews). US storefront only.

**Important caveats (read first)**
- The Apple RSS review feed (`itunes.apple.com/us/rss/customerreviews/...`, json and xml, several URL variants, ids 585027354, 414706506, 1358823008 tested) returned a valid feed header (updated 2026-12-29) with **zero review entries and empty next/last links**. The prescribed method therefore produced no reviews.
- Fallback 1: the review snippets shown on each public App Store listing page (3 to 4 per app, 10 for Flighty). These do NOT show per-review star ratings in what I could read (stars: "not shown") and are Apple's chosen selection, not a random or recent sample.
- Fallback 2: Trustpilot company pages (up to 24 of the most recent reviews each, with stars). Trustpilot reviews are mostly about the company/website, not always the mobile app (e.g. Booking, Airbnb, Tripadvisor, HERE). Several profiles are unclaimed and the company has not invited reviews, so they skew negative.
- Google Play returned HTTP 404 for the one page tried; Reddit (old.reddit.com) is blocked for the fetch tool. Neither was read.
- **None of these samples is representative of the whole market.** Counts are my hand-coding of short snippets; treat as indicative only.
- Theme labels per the brief. "AS" = App Store listing page sample, "TP" = Trustpilot sample.

## Per-app blocks

### Google Maps
- App Store id 585027354 (US). Snapshot: 4.7 of 5, 7.5M ratings [https://apps.apple.com/us/app/google-maps/id585027354, date not shown, read 2026-12-30] DOC.
- Read: AS 4 reviews (2 off-topic spam about clinics, so 2 usable); dates 2019, 2025, Feb 10 (year not shown). Stars: not shown. No Trustpilot page tried that was relevant.
- Themes: OTHER 2 (wants speedometer and CarPlay location sharing; wants better checks on user edits). Praise for arrival-time estimates and multi-stop planning (1, review text only).
- Quotes: "Love Hate Relationship" (05/28/2019, five-star emojis in text): praises reliable arrival times, multi-stop trips.
- Confidence: LOW (2 usable reviews).

### Apple Maps
- Has a US App Store listing, id 915056765: 2.2 of 5, 66K ratings [https://apps.apple.com/us/app/apple-maps/id915056765, read 2026-12-30] DOC. Note this is a low rating for a listing that appears to be a distinct App Store entry; I did not verify what it is or who publishes it beyond the listing existing.
- Read: AS 4 reviews, 2022 to 2025. Stars not shown.
- Themes: ADS 1 ("Unintuitive, and now with Ads", 01/05/2022), TOO MANY STEPS 1 (multi-stop hard), NAVIGATION/CONFUSING 1 (alert banners cover turn bar, 04/13/2023), PERMISSIONS 1 (Location Services turned off after update, 10/30/2025), OTHER 1.
- Quote: "Unintuitive, and now with Ads" (title, 01/05/2022).
- Confidence: LOW.

### Organic Maps
- id 1567437057. 4.7 of 5, 4.4K ratings [https://apps.apple.com/us/app/organic-maps-offline-map/id1567437057, read 2026-12-30] DOC.
- Read: AS 4 reviews (2024 to Dec 13/May 13 no year). Stars: two state 5/5 in text, two not stated.
- Themes: PRAISE: OFFLINE 3 (works without data in Europe, hiking, backup when signal drops), PRAISE: FREE 2 (free, no ads), BATTERY praise 1 ("uses little battery"), HIDDEN FEATURES 1 (no help files), CLUTTERED/UGLY/OUTDATED 1 ("rough around the edges").
- Quotes: "This is the best map app you'll find!!!" (05/09/2025, 5 stars in text); "Directions Where You Want to Go - Not Ads" (May 13).
- Confidence: LOW.

### CoMaps
- id 6747180809 (listing found via search; current version 2026.12.28 shown). 4.7 of 5, 161 ratings [https://apps.apple.com/us/app/comaps/id6747180809, read 2026-12-30] DOC.
- Read: AS 4 reviews (07/25/2025, Feb 1, Oct 4, Dec 3). Stars not shown.
- Themes: PRAISE: OFFLINE 2, PRIVACY 1 and PERMISSIONS 1 (a Dec 3 reviewer said it kept using location in background, later raised rating to 5), PRAISE: FREE/alternative to data-collecting firms 1.
- Quote: "Ignores location privacy" (Dec 3, title; reviewer later raised to 5 stars).
- Confidence: LOW.

### MAPS.ME
- id 510623322. 4.7 of 5, 79K ratings [https://apps.apple.com/us/app/maps-me-offline-map-and-gps/id510623322] DOC. Trustpilot: TrustScore 1.3, 110 reviews, 5★ 7% / 4★ 0% / 3★ 4% / 2★ 13% / 1★ 76% [https://www.trustpilot.com/review/maps.me, current] REVIEW.
- Read: AS 4 (2017 to 2023) + TP 20 (Oct 2023 to Dec 2025). TP sample stars: 1★ 16, 2★ 2, 3★ 1, 5★ 1.
- Themes (AS): PRAISE: OFFLINE 2 (2017, 2018), PRAISE: FREE 1 (2017), SUBSCRIPTION/PRICE 2 (paid map-download limits), SLOW/CRASHES 1 (search freezes).
- Themes (TP, of 20): SUBSCRIPTION/PRICE 16 (10-map limit, Pro charges, refunds), ACCOUNT REQUIRED 4 (Pro tied to one device/Apple account, "another device is logged in"), DATA LOSS/SYNC 2 (bookmarks lost after Pro; "Years of personal data wiped clean", 10/26/2023), ADS 1.
- Quotes: "Completely ruined from what it used to be" (AS, 10/01/2023); "Limit of 10 small maps; switched to Organic Maps" (TP, Aug 24, 2025, 1★, paraphrase).
- Confidence: MEDIUM (TP count) for the paywall theme; the TP page says company has not invited reviews.

### OsmAnd
- id 934850257. 4.6 of 5, 5.8K ratings [https://apps.apple.com/us/app/osmand-maps-travel-navigation/id934850257] DOC. Trustpilot: 2.8, 7 reviews [https://www.trustpilot.com/review/osmand.net] REVIEW.
- Read: AS 4 (2020 to Jan 22) + TP 2 (1★ May 2026, 4★ Sep 2022).
- Themes: NAVIGATION/CONFUSING 3 ("complicated UI", "hard to use", learning curve), OFFLINE FAILS 1 (map downloads fail), SLOW/CRASHES 1 (slow search, bugs), PRAISE: OFFLINE 1, PRAISE cycling detail 1, OTHER 1 (TP: auto-downloaded maps, hit free download limit).
- Quote: "Many features but hard to use" (AS, 05/23/2021).
- Confidence: LOW.

### HERE WeGo
- id 955837609. 3.7 of 5, 1.6K ratings [https://apps.apple.com/us/app/here-wego-maps-navigation/id955837609] DOC. Trustpilot page for here.com (35 reviews, 2.0) is dominated by in-car map-update purchases, NOT WeGo; I read 20 and treat them as off-topic for the app [https://www.trustpilot.com/review/here.com] REVIEW.
- Read: AS 4 (2017 to 08/12/2025). Stars not shown.
- Themes: PRAISE: OFFLINE 2 (accurate offline navigation Ireland/Europe), INACCURATE 1 (Disneyland routing), OTHER 1 (CarPlay dark mode/voice search).
- TP 20 (not about the app): 1★ 15, 2★ 3, 5★ 2; map data errors and refund issues for car map packs.
- Quote: "Great offline map, especially for outside of US" (AS, 01/13/2020).
- Confidence: LOW.

### Citymapper
- id 469463298. 4.9 of 5, 113K ratings [https://apps.apple.com/us/app/citymapper-transit-navigation/id469463298] DOC. Trustpilot 2.1, 68 reviews, 1★ 56% [https://www.trustpilot.com/review/citymapper.com] REVIEW.
- Read: AS 3 (2021, 2024) + TP 21 (Jan 2025 to Dec 2026). TP stars: 1★ 12, 2★ 3, 4★ 1, 5★ 5.
- Themes (AS): PRAISE: SIMPLE 1 (user-friendly), PRAISE: OFFLINE 1, BATTERY 1 and SLOW/CRASHES 1 (energy-intensive, crashes on older phones), INACCURATE 1.
- Themes (TP of 21): INACCURATE 11 (wrong bus/tube times and routes, London and Sydney), PRAISE: DESIGN 1 ("Great UI, terrible accuracy", 02/26/2026, 2★), OTHER (only works in supported cities) 1.
- Quotes: "Consistently wrong. Never can safely plan a journey in London." (TP, Dec 9, 2026, 1★); "Great UI, terrible accuracy." (TP, 02/26/2026, 2★).
- Confidence: MEDIUM for accuracy complaints (11 of 21 recent TP), low for app-wide.

### Rome2Rio
- id 569793256. 4.7 of 5, 939 ratings [https://apps.apple.com/us/app/rome2rio-find-out-howto-get/id569793256] DOC. Trustpilot 3.2, 1,110 reviews [https://www.trustpilot.com/review/rome2rio.com] REVIEW.
- Read: AS 4 (2017 to 2019) + TP 10 (Oct to Dec 2026). TP stars: 5★ 5, 4★ 1, 2★ 1, 1★ 3.
- Themes: PRAISE: SIMPLE 2 AS (solo travel stress-free, compares modes), INACCURATE 1 AS + 2 TP (non-existent train, "FALSE INFO").
- Quote: "Absolutely inaccurate! Absolute nonsense!!!" (AS, 10/02/2018).
- Confidence: LOW to MEDIUM.

### Google Translate
- id 414706506. 4.3 of 5, 85K ratings [https://apps.apple.com/us/app/google-translate/id414706506] DOC. Trustpilot 1.9, 146 reviews [https://www.trustpilot.com/review/translate.google.com] REVIEW.
- Read: AS 4 (2018 to 2022) + TP 20 (Mar 2024 to Dec 2026). TP stars: 5★ 4, 4★ 1, 2★ 3, 1★ 12.
- Themes (AS): TRANSLATION QUALITY 1 (Japanese pronunciation), SLOW/CRASHES 1 (voice input fails), CLUTTERED/UGLY/OUTDATED 1 (text editing clumsy), PRAISE 1.
- Themes (TP of 20): TRANSLATION QUALITY 11, SLOW/CRASHES 1 (listening mode), OTHER 2 (rating pop-up; unrelated review dispute).
- Quote: "Considers it much worse than Apple's translation service." (TP, 09/22/2025, 1★, paraphrase); "Both very useful and very buggy..." (AS, 02/21/2018).
- Confidence: LOW to MEDIUM.

### DeepL
- id 1552407475. 4.8 of 5, 14K ratings [https://apps.apple.com/us/app/id1552407475] DOC. Trustpilot 2.3, 811 reviews, 1★ 52% [https://www.trustpilot.com/review/deepl.com] REVIEW.
- Read: AS 4 (2021 to 2024) + TP 24 (Sep to Dec 2026, plus three Jan 6 2026 items). TP stars: 1★ 18, 2★ 4, 3★ 2, 5★ 0.
- Themes (AS): PRAISE: grammar/natural 3, PRIVACY praise 1, TRANSLATION QUALITY 1 (invents pronouns), SUBSCRIPTION/PRICE 1 (feature removed, stopped paying).
- Themes (TP of 24): SUBSCRIPTION/PRICE 14 (renewal/trial charges, refunds refused), TRANSLATION QUALITY 5, ADS 2, SLOW/CRASHES 1.
- Quote: "Latest Version Lost Critical Functionality" (AS, 01/03/2024); "Still charged years after canceling" (TP, paraphrase, 1★).
- Confidence: MEDIUM for the billing theme.

### Microsoft Translator
- id 1018949559. 4.8 of 5, 158K ratings [https://apps.apple.com/us/app/microsoft-translator/id1018949559] DOC. No Trustpilot page tried.
- Read: AS 4 (2020 to 2024). Stars not shown.
- Themes: PRAISE: FREE 1 (no ads/IAP), PRAISE group conversation 1, TOO MANY STEPS 1 (cumbersome setup), SLOW/CRASHES/bugs 1 (auto-speak, split-screen).
- Quote: "The best I have found for a large group conversation" (04/07/2023).
- Confidence: LOW.

### iTranslate
- id 288113403. 4.7 of 5, 534K ratings [https://apps.apple.com/us/app/itranslate-translator/id288113403] DOC. Trustpilot 1.8, 20 reviews, 1★ 90% (unclaimed) [https://www.trustpilot.com/review/itranslate.com] REVIEW.
- Read: AS 4 (2021 to 2023) + TP 15 (Apr 2021 to Nov 2025). TP stars: 1★ 14, 2★ 1.
- Themes (AS): SUBSCRIPTION/PRICE 3 (unexpected yearly charges, upgrade pop-ups), TRANSLATION QUALITY 2, PRAISE 1.
- Themes (TP of 15): SUBSCRIPTION/PRICE 14 (free trial converts, cancellation difficult, refunds refused), TRANSLATION QUALITY 3, OFFLINE FAILS 1.
- Quotes: "Yearly subscription!?! Really?" (AS, 12/07/2022); "Free trial auto subscribes to a year." (TP, 01/05/2023, 1★).
- Confidence: MEDIUM-HIGH that billing complaints recur.

### Papago
- id 1147874819. 4.7 of 5, 3.5K ratings [https://apps.apple.com/us/app/naver-papago-ai-translator/id1147874819] DOC. No Trustpilot page tried.
- Read: AS 4 (2020 to 04/29/2025). Stars not shown.
- Themes: PRAISE: SIMPLE 1 (no sign-in needed), TRANSLATION QUALITY 1 (honorific use), TOO MANY STEPS 1 (image translation resets language each time), PRAISE 1.
- Confidence: LOW.

### Tripadvisor
- id 284876795. US 4.8 of 5, 483K ratings; UK storefront 4.8, 284K [https://apps.apple.com/us/app/tripadvisor-plan-book-trips/id284876795, https://apps.apple.com/gb/app/id284876795] DOC. Trustpilot 1.7, 3,963 reviews [https://www.trustpilot.com/review/tripadvisor.com] REVIEW.
- Read: AS 3 US + 3 UK (all are place reviews written in the app, not reviews of the app: off-topic). TP 20 (Nov to Dec 2026): 1★ 17, 2★ 1, 5★ 2.
- Themes (TP): OTHER 17 (review moderation/removal 9, refunds/bookings 6, subscription cancellation 2 counted under SUBSCRIPTION/PRICE).
- Quote: "Says honest reviews are removed by the automatic system" (TP, 11/11/2026, 1★, paraphrase).
- Confidence: LOW for the app; TP is about the company.

### Airbnb
- id 401626263. 4.8 of 5, 704K ratings [https://apps.apple.com/us/app/airbnb/id401626263] DOC. Trustpilot 1.2, 18,945 reviews, 1★ 85% [https://www.trustpilot.com/review/airbnb.com] REVIEW.
- Read: AS 3 customer reviews (2020 to 2025) + TP 22 (Dec 2026, all 1★).
- Themes: OTHER 22 TP (host cancellation/refund 12, misrepresented listing 4, support/payout 6); AS: support complaint 1, support praise 1.
- Quote: "Don't expect any help if anything goes wrong." (AS, 09/07/2020).
- Confidence: LOW for app UX; MEDIUM that refund/support complaints recur on TP.

### Booking.com
- id 367003839. 4.8 of 5, 2.3M ratings [https://apps.apple.com/us/app/booking-com-hotels-travel/id367003839] DOC. Trustpilot 1.5, 134,242 reviews, 1★ 74% [https://www.trustpilot.com/review/www.booking.com] REVIEW.
- Read: AS 4 (2020 to Aug 14) + TP 24 (Nov to Dec 2026). TP stars: 5★ 6, 3★ 1, 2★ 4, 1★ 13.
- Themes: AS: mostly hotel reviews (3 off-topic); INACCURATE 1 (amenity info), SUBSCRIPTION/PRICE 1 (prices, missing rewards). TP: OTHER 17 (cancellation/refund, hidden fees, support unreachable, property mismatch), PRAISE 6 (stays).
- Quote: "Misleading search results" (TP, 11/14/2026, 1★, hidden pool fee).
- Confidence: LOW for app; TP is mostly about bookings.

### Skyscanner
- id 415458524. 4.8 of 5, 507K ratings [https://apps.apple.com/us/app/skyscanner/id415458524] DOC. Trustpilot 4.4, 23,441 reviews, 5★ 73% [https://www.trustpilot.com/review/skyscanner.net] REVIEW.
- Read: AS 4 (2018 to 2020) + TP 20 (Dec 2026). TP stars: 5★ 16, 4★ 2, 2★ 1, 1★ 1.
- Themes: AS: INACCURATE/price higher than airline sites 2, HIDDEN FEATURES/regression 1 (explore anywhere broke 2018), accessibility (VoiceOver) 1 OTHER. TP: PRAISE: SIMPLE 7 of 20, OTHER 2 (poor support, resellers).
- Quote: "Anytime & anywhere feature is back!!" (AS, 11/09/2018).
- Confidence: LOW to MEDIUM.

### PackPoint
- id 896337401. 4.7 of 5, 2.5K ratings [https://apps.apple.com/us/app/packpoint-packing-list/id896337401] DOC. No Trustpilot tried.
- Read: AS 4 (2019 to 05/02/2024). Stars not shown.
- Themes: TOO MANY STEPS 1 ("UI needs refinement": forced list creation, field-by-field dates), HIDDEN FEATURES/OTHER 1 (no multi-location packing, 04/03/2025), SLOW/CRASHES 1 and DATA LOSS/SYNC 1 (stopped working, lost lists after reinstall, 05/02/2024), PRAISE: SIMPLE 1 (easy to use).
- Quote: "Was great when it worked." (AS, 05/02/2024).
- Confidence: LOW.

### Flighty
- id 1358823008. 4.8 of 5, 171K ratings [https://apps.apple.com/us/app/flighty-live-flight-tracker/id1358823008] DOC. Trustpilot 2.7, 12 reviews, unclaimed [https://www.trustpilot.com/review/flighty.com] REVIEW.
- Read: AS 10 (2022 to 10/09/2025; stars not shown) + TP 10 (6 recent 2024 to 2026, 4 are 2015 to 2016 for an unrelated flight-booking site, excluded from themes). TP stars of the 10: 5★ 5, 4★ 1, 2★ 1, 1★ 3.
- Themes (AS 10): PRAISE: notifications/reliability 6, SUBSCRIPTION/PRICE 1 (options cater to frequent flyers; others gladly pay Pro), PERMISSIONS 1 (full Calendar access a "privacy risk"), OTHER 1 (works poorly outside US), PRAISE: DESIGN 1 ("Gorgeous").
- Themes (TP, 6 recent): OTHER 3 (iOS only, no data outside US, import failure), SUBSCRIPTION/PRICE 1 (price rise), PRAISE 1.
- Quotes: "Great, but Privacy questionable" (AS, Jul 26); "Gorgeous, well done app! BUT…" (AS, 09/30/2023).
- Confidence: LOW to MEDIUM.

## Combined theme counts (hand-coded, approximate)

Total reviews read: **314** = 86 from App Store listing snippets (AS) + 228 from Trustpilot pages (TP). Many AS items are off-topic or duplicates of marketing text; TP skews negative.

| Theme | AS | TP | Total | Main apps |
|---|---|---|---|---|
| SUBSCRIPTION/PRICE | 8 | 47 | 55 | MAPS.ME 18, iTranslate 17, DeepL 15 |
| TRANSLATION QUALITY | 4 | 19 | 23 | Google Translate 12, DeepL 6, iTranslate 5 |
| INACCURATE | 5 | 20 | 25 | Citymapper 12, Rome2Rio 3, HERE 7 (TP is car-map related) |
| SLOW/CRASHES | 5 | 2 | 7 | GT, MAPS.ME, OsmAnd, Citymapper, PackPoint |
| ACCOUNT REQUIRED | 0 | 4 | 4 | MAPS.ME Pro device/account link |
| DATA LOSS/SYNC | 1 | 2 | 3 | PackPoint, MAPS.ME |
| ADS | 1 | 3 | 4 | Apple Maps, DeepL, MAPS.ME |
| NAVIGATION/CONFUSING | 3 | 0 | 3 | OsmAnd (2), Apple Maps |
| TOO MANY STEPS | 3 | 0 | 3 | Apple Maps, Papago, PackPoint |
| CLUTTERED/UGLY/OUTDATED | 3 | 0 | 3 | GT, MAPS.ME, Organic |
| HIDDEN FEATURES | 2 | 0 | 2 | Organic, Skyscanner |
| OFFLINE FAILS | 1 | 1 | 2 | OsmAnd, iTranslate |
| BATTERY | 1 | 0 | 1 | Citymapper |
| PERMISSIONS | 3 | 0 | 3 | Apple Maps, CoMaps, Flighty |
| PRIVACY | 1 | 0 | 1 | CoMaps (background location) |
| PRAISE: OFFLINE | 11 | 0 | 11 | Organic, CoMaps, MAPS.ME, HERE, OsmAnd, Citymapper |
| PRAISE: FREE | 4 | 0 | 4 | Organic, MAPS.ME, Microsoft Translator |
| PRAISE: SIMPLE | 3 | 7 | 10 | Skyscanner TP 7, Rome2Rio, Papago, Citymapper |
| PRAISE: DESIGN | 1 | 1 | 2 | Flighty, Citymapper |
| OTHER (refund/host/support/moderation/stay quality) | ~15 | ~70 | ~85 | Booking, Airbnb, Tripadvisor TP are about the company, not the app |

Signal worth noting (still not representative): the most repeated complaint is billing (trial converts to a yearly charge, hard cancel, refund refused) in iTranslate, DeepL and MAPS.ME; for MAPS.ME also paid map-download limits and Pro tied to a device. The most repeated praise is offline maps working without data and "no ads" for the OSM-based apps.

## Limits
- Apple RSS customer-review feed (json, xml, with and without page/sort variants) returned no entries for every id tested; the 20-app, 50-reviews-per-page sampling was impossible. I tested ids 585027354, 414706506 and 1358823008 only, and inferred the same for the rest rather than testing all.
- App Store listing pages: only 3 to 4 reviews per app (10 for Flighty), no star ratings visible, not chosen at random.
- Google Play: one fetch (Flighty) returned 404; no Play reviews read. Reddit blocked. No Trustpilot page tried for Google Maps, Apple Maps, Microsoft Translator, Papago, PackPoint, CoMaps; Organic Maps Trustpilot returned 404.
- Trustpilot pages show recent reviews only and several are unclaimed; Booking, Airbnb, Tripadvisor and HERE pages mostly describe the company/web/in-car service, not the mobile app.
- Trustpilot and App Store snapshot numbers are as displayed on 2026-12-30 (Trustpilot pages carry current-date relative times).
- Apple Maps: I only confirmed a US App Store listing exists with 2.2 of 5 / 66K ratings; I did not verify details of the listing.
