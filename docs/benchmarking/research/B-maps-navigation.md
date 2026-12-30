# B. Maps and navigation competitors

Read date for all sources: 2026-12-30. Method: WebFetch/WebSearch only (no hands-on testing). Google Play listings could not be read (fetch returned empty/truncated or 404), so Play ratings, install counts and Play data-safety sections are NOT VERIFIED unless noted. App Store listings were read for most apps. App Store pages show version dates without a year (for example "Dec 17"); read on 2026-12-30, so these are most likely Dec 2026, but the year is not shown on the page.

Note: tool outputs are summaries by a small model from fetched pages; treat figures as snapshots.

---

### Google Maps
- Category / what it is: General map, navigation and place-discovery app.
- Status: Available on iOS (App Store listing shows version 26.50.1, "Dec 11", year not shown) and Android (Play listing not readable). Developer: Google. [https://apps.apple.com/us/app/google-maps/id585027354, date not shown, read 2026-12-30] DOC
- Business model: Free. iOS in-app purchases are Google One storage/AI tiers (30 GB $0.89, 100 GB $1.99, 200 GB $2.99, Google AI Plus 2 TB $9.99, USD, App Store listing). The listing says it contains advertising. [App Store URL above, 2026-12-30] DOC
- Account required? NOT VERIFIED for basic use. Saved lists and sync are tied to a Google account (general knowledge, not fetched).
- Ads / tracking: iOS privacy label "Data Linked to You" lists purchases, financial info, location, contact info, contacts, user content, search and browsing history, identifiers, usage data, sensitive info, diagnostics, other data; purposes include third-party advertising, analytics, personalization. No "Used to Track You" section was shown. [App Store URL above, developer-provided label] DOC
- Offline: Download a map area (search a place, More, Download offline map; or profile, Offline maps, Select your own map). Size estimate shown before download; the help page gives no file size or max area. Driving, walking and cycling navigation work offline if the whole route is inside the downloaded area; transit, bicycling and walking directions are listed as unavailable offline in the same page (the page is internally inconsistent about walking and cycling, so treat as unclear). No traffic or alternate routes offline when driving. Maps expire; auto-update attempts when within 15 days of expiry on Wi-Fi. Download can go to SD card on Android. Some countries/regions cannot be downloaded (contractual, language, address format). Free. [https://support.google.com/maps/answer/6291838?hl=en, date not shown, read 2026-12-30] DOC. Secondary source: typical mid-size city 100-500 MB and older caps (about 1.5-2.5 GB per map) are from older articles and conflict; NOT VERIFIED. [search summary: https://www.androidcentral.com/how-save-map-use-offline-google-maps, date not shown] REVIEW
- Key features relevant to a traveller:
  - Turn-by-turn with live traffic and rerouting
  - Transit, ride-share, bike/scooter info
  - Street View, Immersive View, Lens walking directions
  - Saved and shared lists
  - Reviews and photos, reservations
- Strengths: Breadth of features and place data (from store listing). 
- Weaknesses / recurring complaints: Only 2 reviews read on the App Store page: one asks for an always-on speedometer and location sharing in CarPlay; one (2019) says users can submit false reports. Sample far too small to generalise. Offline limitations above are from Google's own docs.
- Design traits: Map-first with a bottom sheet and a profile menu for offline maps. Screenshots: https://apps.apple.com/us/app/google-maps/id585027354 (not saved).
- Store snapshot: App Store 4.7 out of 5, 7.5M ratings [2026-12-30]. Google Play: NOT VERIFIED.
- Confidence: MEDIUM-HIGH for offline behaviour and iOS data; LOW for Play data.

### Apple Maps
- Category / what it is: Built-in maps and navigation app for Apple devices.
- Status: Available on iOS (App Store listing, free, developer Apple, requires iOS 10.0 or later as listed). iOS only; no Android app (general knowledge, not fetched). [https://apps.apple.com/us/app/apple-maps/id915056765, date not shown, 2026-12-30] DOC
- Business model: Free. [same] DOC
- Account required? NOT VERIFIED.
- Ads / tracking: iOS privacy label lists "Data Not Linked to You": location (precise and coarse), search history, usage data, diagnostics, fitness, user content, other data; purposes include analytics, personalization, app functionality. [same] DOC. Listing reviewers mention "Editor's Picks"/ads.
- Offline: The listing lists downloadable offline maps, custom walking routes, topographic trail maps. Size, region availability, and whether offline transit works: NOT VERIFIED (the Apple support page I tried was the wrong page). [same] DOC
- Key features: Turn-by-turn for driving, walking, cycling, transit; up to 15 stops; lane guidance; speed-limit and camera alerts; indoor maps for airports and malls; Look Around; Guides; Places Library; Visited Places; CarPlay; natural-language search.
- Strengths: Preinstalled, listing shows broad feature set. 
- Weaknesses / recurring complaints: Listing rating is low (see snapshot). About 4 reviews summarised from the page: trip planning unintuitive, ads/Editor's Picks, banner notifications covering the top bar while driving, Location Services problems. Small sample.
- Design traits: Map with bottom card; Look Around, Guides. Screenshots at the App Store URL above.
- Store snapshot: App Store 2.2 out of 5, about 66K ratings [2026-12-30]. 
- Confidence: MEDIUM for listing facts; LOW for offline details.

### Organic Maps
- Category / what it is: Free open-source offline map app based on OpenStreetMap (hiking, cycling, driving).
- Status: Available on App Store, Google Play, Huawei AppGallery, F-Droid, Accrescent, Obtainium; Linux beta. iOS version 2026.12.02 released "Dec 7" (135.9 MB, iOS 15+). [https://organicmaps.app/ date not shown; https://apps.apple.com/us/app/organic-maps-offline-map/id1567437057, 2026-12-30] DOC. Project post-fork governance concerns reported (see CoMaps below).
- Business model: Free; relies on donations, grants and sponsors. No in-app purchases section on the iOS listing. [same] DOC
- Account required? No required registration. [https://organicmaps.app/] DOC
- Ads / tracking: iOS label "The developer does not collect any data from this app." Site says no ads, tracking, data collection, verified by Exodus Privacy and TrackerControl. [same] DOC. CoMaps reports Organic Maps had added Kayak affiliate links and Firebase/Fused Location components (as claimed by CoMaps; see Emerging). REVIEW/OSS-adjacent
- Offline: Download maps in advance; then search, route, record tracks and navigate offline. Site gives no download process detail or sizes. Public transport routing listed. [https://organicmaps.app/] DOC. Per-region file sizes: NOT VERIFIED.
- Key features: Turn-by-turn voice navigation; multi-stop route planning; GPX/KML/KMZ/GeoJSON import/export; bookmarks and track recording; contour lines, elevation profile, 3D terrain; Wikipedia lookup; map editor; dark mode; CarPlay and Android Auto; iCloud sync (iOS).
- Strengths: Free, no tracking, fully offline (store listing/site).
- Weaknesses / recurring complaints: 1 critical review read (iOS, Dec 13): "rough around the edges," missing basic things, few help files, small community; plus a warning to check which region is downloaded. Sample of roughly 3-5 reviews on one page.
- Design traits: Map-first, dark mode, minimal chrome. Screenshots on the App Store URL.
- Store snapshot: App Store 4.7 out of 5, 4.4K ratings [2026-12-30]. Google Play per a search summary: 5M+ downloads, rating about 4.3-4.4 depending on third-party tracker (AppBrain/Chrome-stats; Play page not fetched directly). [https://www.appbrain.com/app/app.organicmaps, date not shown] REVIEW. Developer's year-end 2025 post says almost 3M Google Play downloads, about 6M total (reported by search summary, https://organicmaps.app/news/2025-12-31/, not fetched).
- Confidence: MEDIUM-HIGH.

### MAPS.ME
- Category / what it is: Offline OpenStreetMap-based map and GPS app (the ancestor of Organic Maps and CoMaps).
- Status: Available on App Store; version 18.2.0 "Dec 17"; seller Convexity Holdings AG, copyright MAPS.ME (Cyprus) Ltd. Release notes mention resumable map downloads, better offline search ranking, CarPlay crash fix. [https://apps.apple.com/us/app/maps-me-offline-map-and-gps/id510623322, 2026-12-30] DOC. Android Play listing: NOT VERIFIED (the package I tried returned 404).
- Business model: Freemium. Free with ads; iOS IAP: ads removal about $0.99 to $7.99, PRO monthly about $4.49 to $7.99, yearly plans up to $62.99 (as listed). Reviews say free users are limited to 10 downloaded maps (older reviews). [same] DOC/REVIEW
- Account required? NOT VERIFIED.
- Ads / tracking: Listing "Contains: Advertising". Linked to you: purchases, financial info, precise/coarse location, contact info, user content, user ID. Not linked: device ID, usage data, diagnostics. [same] DOC
- Offline: Offline maps and search; driving, walking, cycling navigation. Download sizes NOT VERIFIED. Free tier map-count limit per reviews only.
- Key features: Travel guides, hiking trails, bookmarks, Booking.com hotel booking.
- Strengths: Large installed rating base (see snapshot). 
- Weaknesses / recurring complaints: About 5-6 mostly older reviews on one page: slowdowns/freezing, wrong location, search problems, 10-map free limit and paywall, deleted maps reappearing, ads. Small sample.
- Design traits: Map with bottom sheet; promo of hotels. Screenshots on App Store URL.
- Store snapshot: App Store 4.7 out of 5, 79K ratings [2026-12-30].
- Confidence: MEDIUM.

### OsmAnd
- Category / what it is: Highly configurable OpenStreetMap-based offline maps and navigation app.
- Status: Available on iOS (OsmAnd Maps, developer OsmAND B.V., version 5.5.1 "Dec 17", 352.6 MB, iOS 15+) and Android (Play listing not readable). [https://apps.apple.com/us/app/osmand-maps-travel-navigation/id934850257, 2026-12-30] DOC
- Business model: Freemium. iOS prices (USD, listing shows conflicting numbers in two sections): Pro Monthly $5.99; Maps+ Annual $6.99 (trial) or $14.99; Pro Annual $19.99 (trial) or $39.99; All Inclusive Monthly $1.99; All Inclusive Annual $8.99; Maps+ one-time $24.99; North America $14.99; All World Maps $19.99; Contour lines $8.99. Free version: offline maps for one region (per release notes: "Free version: all maps of one region"). [same; https://osmand.net/docs/versions/free-versions/ date not shown] DOC
- Account required? NOT VERIFIED (Pro adds OsmAnd Cloud account for sync).
- Ads / tracking: iOS label: data not linked to you: usage data (product interaction, advertising data) and diagnostics. [same] DOC
- Offline: Maps must be downloaded to use offline; one region free; all regions need Maps+/Pro. Offline navigation, search, trip recording in free version. Map sizes NOT VERIFIED. [https://osmand.net/docs/user/start-with/, date not shown] DOC
- Key features: Turn-by-turn voice, stops planning, GPX, contour lines, nautical depths, offline Wikipedia/travel guides, CarPlay; Pro adds cloud, hourly map updates, weather, 3D relief, OBD-II.
- Strengths: Customisation and offline depth per reviews on the listing.
- Weaknesses / recurring complaints: About 7 complaints on one listing page (number of reviews not clear): hard to learn, slow POI search, failed downloads restart from scratch, some small road names not shown, street name indicator disappears.
- Design traits: Dense, settings-heavy; screenshots on App Store URL.
- Store snapshot: App Store 4.6 out of 5, 5.8K ratings [2026-12-30]. Play: NOT VERIFIED.
- Confidence: MEDIUM-HIGH for iOS data.

### HERE WeGo
- Category / what it is: Maps, navigation and public transport app with offline maps.
- Status: Available on App Store; developer HERE Europe B.V.; version 4.22.200 "Dec 16"; 282.9 MB; iOS 18+. [https://apps.apple.com/us/app/here-wego-maps-navigation/id955837609, 2026-12-30] DOC. Android: NOT VERIFIED.
- Business model: Free; listing shows no in-app purchases. [same] DOC
- Account required? NOT VERIFIED. 
- Ads / tracking: iOS label: linked to you: contact info, user content (support), search history, identifiers (user ID, device ID); not linked: precise/coarse location, usage data, diagnostics. [same] DOC
- Offline: Listing says offline maps for regions, countries or continents. Walking guidance and public transport routing in more than 1,900 cities, voice driving navigation, parking. Which features work fully offline and map sizes: NOT VERIFIED.
- Key features: Saved collections, shortcuts, waypoints; CarPlay incl. split screen.
- Strengths: Free offline maps with transit coverage (per listing).
- Weaknesses / recurring complaints: About 5 reviews on the listing page: CarPlay defaults/dark mode issues, traffic accuracy, speed alerts too sensitive (2020), large France download stalled (2020), wrong destination entrance (2015, 2021). Very old samples.
- Design traits: Screenshots at App Store URL.
- Store snapshot: App Store 3.7 out of 5, 1.6K ratings [2026-12-30]. Play: NOT VERIFIED. (Own site pages returned 404.)
- Confidence: MEDIUM.

### Citymapper
- Category / what it is: Urban public transport and multimodal journey planner.
- Status: ALIVE but changed ownership. Citymapper joined Via (acquisition announced March 2023 per Bloomberg/other headlines); Via said consumer apps would continue and its tech would be integrated into Via's platform. [https://citymapper.com/i/2582/citymapper-joins-via, date not shown; https://www.bloomberg.com/news/articles/2023-03-16/citymapper-journey-planning-app-sold-to-transit-tech-company-via, 2023-03-16] DOC/REVIEW. iOS app version 11.57 "Dec 21" (iOS 17+), so still updated. [https://apps.apple.com/us/app/citymapper-transit-navigation/id469463298, 2026-12-30]. No shutdown found; per-market exits NOT VERIFIED. citymapper.com says "400+ major cities" in its ad pitch; the list of covered cities was not on the page.
- Business model: Free with ads and a subscription. iOS IAP: Citymapper CLUB $1.49 and $9.99, CLUB+ $99.99 (listing, USD). Home page says CLUB features are now available to all users. A TechCrunch snippet mentions a $1.49/month, $9.99/year fee to remove ads (date unclear). [App Store URL; https://citymapper.com, 2026-12-30] DOC. Exact current paywall: NOT VERIFIED.
- Account required? NOT VERIFIED.
- Ads / tracking: iOS label: used to track you: usage data. Linked to you: precise/coarse location, contact info, payment info, search history, user ID, advertising data. Not linked: user content, usage, diagnostics. [App Store URL] DOC
- Offline: Listing mentions "offline transit maps." Extent NOT VERIFIED.
- Key features: Multimodal planning; turn-by-turn for transit, walking, cycling, scooters; live wait times; trip sharing; disruption alerts; ride-hail and bike-share integrations; "Best for you" AI route choice; calendar sync; iOS Lock Screen navigation.
- Strengths: Very high store rating (below), live transit focus.
- Weaknesses / recurring complaints: 2 reviews read (July 2024 and 2021): live location not updating on trains, unreliable arrival times, inaccurate walking directions/search, battery heavy, crashes on older phones. Tiny sample.
- Design traits: Transit-first route cards with line colours; screenshots at App Store URL.
- Store snapshot: App Store 4.9 out of 5, 113K ratings, Editors' Choice, rank #18 in Navigation [2026-12-30]. Play: NOT VERIFIED.
- Confidence: MEDIUM.

### Rome2Rio
- Category / what it is: Multimodal "how do I get from A to B" search across flights, trains, buses, ferries and cars with cost/time estimates.
- Status: Available; Melbourne-based, founded 2011, part of Omio Group since 2019 (company says it is a separate company from Omio for support purposes per Trustpilot replies). iOS version 2026.12.03 "Dec 10", 41.9 MB, iOS 17.6+. [https://www.rome2rio.com/about, date not shown; https://apps.apple.com/us/app/rome2rio-find-out-howto-get/id569793256, 2026-12-30] DOC
- Business model: Free app; advertising and operator listings/booking referrals implied by site links ("Advertise", "Get Listed"); revenue model not stated. [about page] DOC
- Account required? NOT VERIFIED.
- Ads / tracking: iOS label: not linked to you: coarse location, search history, user ID, product interaction, crash and performance data; purposes analytics, personalisation, app functionality; contains advertising. [App Store URL] DOC
- Offline: Per a search summary of listings, the app can save searches and routes and view them offline (not the App Store text itself; the App Store page does not mention offline). Live prices/schedules need a connection. No downloadable map. [https://appfollow.io/ios/rome2rio-trip-planner/569793256?country=us, date not shown] REVIEW. Confidence LOW on this.
- Key features: Route search, real-time schedules and fare estimates, multimodal routes, save and share routes.
- Strengths: Long-distance, cross-border comparison; small app size.
- Weaknesses / recurring complaints: 1 negative review visible (2018): inaccurate prices/nonexistent train. Other reviews positive; sample tiny.
- Design traits: Search from/to, ranked list of modes. Screenshots at App Store URL.
- Store snapshot: App Store 4.7 out of 5, 939 ratings [2026-12-30] (another storefront listing showed 917 votes, updated 2026-03-04, per directory; not fetched).
- Confidence: MEDIUM.

---

## Comparison notes for offline maps

| App | Offline maps cost | Offline routing | Offline public transport | Account/tracking (store label) |
|---|---|---|---|---|
| Google Maps | Free | Driving (and per docs walking/cycling inside area; conflicting) | No (per Google doc) | Extensive linked data |
| Apple Maps | Free | Listing: offline maps; details NOT VERIFIED | NOT VERIFIED | Not linked to you |
| Organic Maps | Free | Yes | Transit layer/routing listed | No data collected |
| MAPS.ME | Free tier + paid (10-map limit per reviews) | Yes | NOT VERIFIED | Ads, linked data |
| OsmAnd | One region free; paid for all | Yes | NOT VERIFIED | Not linked data only |
| HERE WeGo | Free | Listed | Transit in 1,900+ cities (offline use NOT VERIFIED) | Some linked data |
| Citymapper | Free/subscription | NOT VERIFIED | Offline transit maps only | Tracks usage |
| Rome2Rio | n/a | n/a | Saved routes only | Not linked, ads |

## Not verified / gaps
- Google Play pages (rating, installs, data safety, last update) for every Android app: unreadable by fetch; all Play figures NOT VERIFIED except Organic Maps third-party numbers.
- Offline map download sizes for every app (Google Maps help gives no number).
- Apple Maps offline details (regions, routing, transit); the Apple support page fetched was wrong.
- Account requirements for most apps.
- Citymapper market coverage and current paywall/offline extent; no 2026 news on exits found.
- HERE WeGo official site pages returned 404; OsmAnd pricing page content not rendered; Mapy.com site not readable.
- Review themes are from 1-7 snippets per listing; not representative.

## Emerging or notable alternatives found
- CoMaps: community fork of Organic Maps (Apache 2.0) founded 2025 after governance disputes; on Google Play, App Store, F-Droid, Flathub; offline, no tracking, outdoor mode, subway layer, Android Auto/CarPlay. Claims removal of Kayak links, Firebase and Fused Location. [https://github.com/comaps/comaps, date not shown; https://itsfoss.com/news/organic-maps-fork-comaps/, 2025-05-29; search summary of January 2026 post, https://community.openstreetmap.org/t/announcing-comaps-navigate-with-privacy-discover-more-of-your-journey/132197] OSS
- Magic Earth (Magic Lane): offline navigation, claims no personal data collection, offline transit. Pricing conflicting: its site mentions a Premium licence; a search summary says offline maps now need a subscription after a 30-day trial ($0.99 vs about $20/year conflicting), and AppBrain shows 1.72 Play rating with complaints about price change and bugs. [https://www.magicearth.com/, 2026 footer; https://www.appbrain.com/app/com.generalmagic.magicearth, date not shown] DOC/REVIEW, LOW confidence.
- Mapy.com (Seznam.cz): offline maps and hiking/cycling routing; free tier lets you download and swap one offline map, Premium $18.99 listed (one-time or recurring not stated); privacy label includes tracking of purchases, location, identifiers; iOS 4.8 out of 5, 1.4K ratings. [https://apps.apple.com/us/app/mapy-com-offline-maps-gps/id411411020, 2026-12-30] DOC
