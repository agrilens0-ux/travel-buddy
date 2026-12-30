# A - Trip planners benchmark research

Researcher notes. Read date for all sources: 2026-12-30. Tools: WebSearch and WebFetch only; no hands-on testing. Method labels: DOC, REVIEW, OSS, UNVERIFIED.

General caveats:
- The Google Play pages could not be read (the fetch returned no content), so Play ratings, installs, Play data-safety and Play update dates are NOT VERIFIED for every app. All store snapshots below are from Apple App Store listings read via WebFetch, which summarised the page.
- App Store pages show "Dec 17" style update dates without a year, or "3d ago". I treat them as recent (Dec 2026) because they sit next to today's date, but the year is not shown on the page.
- Fetch tool returns an AI summary of a page, not the raw page. Treat exact numbers as "as relayed by the fetch tool".

---

### TripIt
- Category / what it is: Itinerary organiser; forward booking emails and it builds a trip plan (DOC).
- Status: Available on iOS (v21.2.0, "Dec 17", year not shown). Developer TripIt Inc; copyright Concur Technologies, Inc. Platforms listed: iOS, iPadOS, macOS (M1+), visionOS, watchOS. Android: NOT VERIFIED (Play page unreadable). [https://apps.apple.com/us/app/tripit-travel-planner/id311035142, date not shown, read 2026-12-30] DOC
- Business model: Freemium. TripIt Pro (1 year) $48.99 in the US App Store [same URL]. A search summary said US$49/year, 30-day trial, free tier 3 document uploads per trip vs 25 on Pro; the sources for that were third-party pages (search result only, not fetched), so MEDIUM-LOW [https://help.tripit.com/en/support/solutions/articles/103000063396-tripit-or-tripit-pro-, not fetched]. DOC/REVIEW
- Account required? Yes in practice: privacy label lists contact info (name, email) and user ID linked to you; the email-forwarding model needs an account. Explicit "account required" statement NOT VERIFIED. [App Store URL above]
- Ads / tracking: App Store privacy label (developer-reported): linked to you = location (precise and coarse), contact info, user content, identifiers, usage data; not linked = diagnostics. Purposes: analytics, product personalization, app functionality. No "used to track you" category listed. [App Store URL above, read 2026-12-30] DOC
- Offline: Reservation details viewable offline (store listing). A search summary said offline itinerary viewing is in the free tier. [App Store URL; help.tripit.com not fetched] DOC
- Key features:
  - Forward confirmation emails to build the itinerary.
  - Calendar sync, sharing.
  - Upload PDFs, photos, boarding passes, passport QR codes; travel documents storage.
  - Pro: flight status alerts, refund/fare-drop notices, points tracking, airport maps, disruption alerts, Travel Guidance (visa/vaccination/safety).
  - Apple Watch app, widgets, Siri shortcuts.
- Strengths: Mature email-parsing import; large rating base (store snapshot). Supported only by the listing, not independent review.
- Weaknesses / complaints: 0 reviews read. NOT VERIFIED.
- Design traits: Not examined from screenshots. NOT VERIFIED. Screenshots are on the App Store page above.
- Store snapshot: App Store (US) 4.8 out of 5, 315K ratings, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: MEDIUM. Official store data read once; no reviews, no Play data.

### Wanderlog
- Category / what it is: Collaborative trip planner with map, route optimisation, budget and bill splitting (DOC).
- Status: Available on iOS, version 2.233, "updated 3d ago" (no exact date). Developer Vacation and Travel Planner App LLC (copyright Travelchime Inc.). Android: NOT VERIFIED (Play page unreadable). [https://apps.apple.com/us/app/wanderlog-travel-planner/id1476732439, date not shown, read 2026-12-30] DOC
- Business model: Freemium. App Store Wanderlog Pro in-app purchases listed: $5.99 and $16.99 monthly, annual $31.99, $39.99, $49.99, $59.99 [same URL]. Wanderlog's own blog was quoted by search as $39.99/year (blog page not fetched). DOC
- Account required? NOT VERIFIED. Privacy label lists contact info and user ID linked to you, which suggests accounts.
- Ads / tracking: Label (developer-reported): linked to you = contact info, user ID, product interaction, performance/crash data, user content; used for functionality, analytics, marketing, personalization. Not linked = precise and coarse location, contacts. No "used to track you" category listed. [App Store URL] DOC
- Offline: Store copy says plans are stored offline automatically. Wanderlog blog (via search summary, not fetched) says basic itinerary access offline is free while offline maps need Pro; WhistleOut says the opposite. Conflicting; unresolved. [search summary 2026-12-30] REVIEW/UNVERIFIED
- Key features:
  - Itinerary with map and routes between stops; route optimisation.
  - Real-time collaboration.
  - Budget tracking, bill splitting.
  - Import reservations by email forwarding or Gmail.
  - Guide recommendations, link/reel import, Trip Journal in newer versions.
  - Pro: Google Maps export, Gmail linking.
- Strengths: Very high store rating on a large base (snapshot). Independent praise for itinerary organisation on Product Hunt (search snippet only).
- Weaknesses / complaints: About 5 review snippets seen via a search summary (Trustpilot, App Store), not read in full. Themes: Pro paywall for offline and document attachments (1 reviewer), yearly-only billing complaint, cancellation wording confusing, renewal without warning (1 Norwegian review), Pro upsell bugs (1 App Store review). One reviewer said it worked offline in Japan/China without Pro. Tiny sample; not representative. [https://www.trustpilot.com/review/wanderlog.com, listed in search, not fetched] REVIEW
- Design traits: Not examined. NOT VERIFIED. Screenshots on the App Store page.
- Store snapshot: App Store (US) 4.9 out of 5, 37K ratings, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: MEDIUM-LOW on offline gating, MEDIUM on the rest.

### TripCase
- Category / what it is: Itinerary manager by Sabre (now closed).
- Status: DISCONTINUED. Search results reported the app and web version sunset on April 1, 2025; Sabre's own notice was NOT found, and the one forum thread (Australian Frequent Flyer) returned 403 when fetched, so this rests on search-result summaries of third-party pages. Search results also included a Spanish headline suggesting data downloads were allowed until June 30, 2025 (not confirmed). The search summary named mTrip and Folio Wallet as replacements, but those are third-party suggestions, not an official successor. [https://www.australianfrequentflyer.com.au/community/threads/tripcase-app-being-discontinued.116985/, date not shown, search summary only; https://www.sirchandler.com.ar/2025/03/tripcase-dejara-los-datos-para-descarga-hasta-el-30-de-junio/, not fetched] REVIEW/UNVERIFIED
- Business model: NOT VERIFIED (moot).
- Account required? NOT VERIFIED.
- Ads / tracking: NOT VERIFIED.
- Offline: NOT VERIFIED.
- Key features: Not recorded; app is gone.
- Strengths / weaknesses: Not applicable.
- Design traits: Not applicable.
- Store snapshot: Not recorded. The App Store URL https://apps.apple.com/us/app/tripcase/id309620151 returned 404 on fetch, consistent with removal but not proof.
- Confidence: MEDIUM that it is discontinued (multiple independent search hits agree, no official notice read).

### Polarsteps
- Category / what it is: Travel tracker and journal with automatic route tracking, plus an AI planner and printed travel books (DOC).
- Status: Available on iOS, version 10.27.0, "released 1 day before capture". Developer Polarsteps B.V. [https://apps.apple.com/us/app/polarsteps/id947925763, date not shown, read 2026-12-30] A Play listing exists at play.google.com/store/apps/details?id=com.polarsteps (seen in search, content unreadable). DOC
- Business model: Free with in-app purchases. Plus Monthly $9.99, Plus Yearly $34.99, a second Plus Yearly $44.99 (US App Store). Printed Travel Books sold separately (price NOT VERIFIED). [App Store URL] DOC
- Account required? NOT VERIFIED (privacy label and followers/sharing model imply accounts).
- Ads / tracking: Label (developer-reported): "Used to track you" = Purchases, Identifiers, Usage Data. Linked to you = purchases, financial info, location, contact info, contacts, user content, search history, identifiers, usage data, diagnostics. This is the heaviest label in this batch. [App Store URL] DOC
- Offline: A store listing (search summary) says route tracking works offline. Offline maps/planning behavior and any paid gating NOT VERIFIED. [https://apps.apple.com/gb/app/id947925763, search summary]
- Key features:
  - Automatic route tracking on a world map.
  - Photo/video/story steps, travel stats, travel buddies.
  - AI itinerary planner, transport planner.
  - Sharing with privacy controls (everyone, followers only, only you).
  - Trip Reels and printed Travel Books.
- Strengths: Strong tracking-plus-memories angle; explicit visibility controls (listing).
- Weaknesses / complaints: 0 reviews read. NOT VERIFIED. One user review snippet asked to track without publishing (search summary).
- Design traits: Not examined. NOT VERIFIED.
- Store snapshot: App Store (US) 4.9 out of 5, 11K ratings, read 2026-12-30. Listing text cited "10 million explorers" in some regions and "3M+" in others, inconsistent. Play: NOT VERIFIED.
- Confidence: MEDIUM-LOW.

### Tripsy
- Category / what it is: Apple-ecosystem travel planner combining flights, hotels, activities and expenses (DOC).
- Status: Available on iOS, version 3.10.15, "Dec 17". Developer Tripsy LLC. Requires iOS 18+. Apple platforms only per listing; no Android seen. [https://apps.apple.com/us/app/tripsy-travel-planner/id1429967544, date not shown, read 2026-12-30] DOC
- Business model: Freemium subscription. Listed IAPs include Pro Monthly $7.99, Pro Annual $39.99, Premium Monthly $4.99, Premium Yearly $39.99, Pro Annual $59.99, Family yearly $59.99, plus $3.99 and $9.99 entries. The listing is messy (legacy tiers); which are current is NOT VERIFIED. [App Store URL] DOC
- Account required? NOT VERIFIED.
- Ads / tracking: Label (developer-reported): not linked to you = device ID and product interaction (analytics), crash data (diagnostics). No data linked to you, no tracking category. Lightest label of the apps with accounts. [App Store URL] DOC
- Offline: Listing mentions "offline itinerary access". Details NOT VERIFIED.
- Key features:
  - Day-by-day itinerary; Smart Routes with travel-time estimates.
  - Smart Import of screenshots, docs, links, map lists (Pro).
  - Smart Insights (requires Apple Intelligence).
  - Calendar sync, edit or view-only sharing.
  - Flight updates, 10-day weather, multi-currency expenses with CSV export, travel statistics.
  - Apple Watch support.
- Strengths: Clean label; native Apple features. Listing-based only.
- Weaknesses / complaints: 0 reviews read. NOT VERIFIED. Apple-only reach is a limitation per listing.
- Design traits: Not examined. NOT VERIFIED.
- Store snapshot: App Store (US) 4.7 out of 5, 5.9K ratings, read 2026-12-30.
- Confidence: MEDIUM-LOW.

### Sygic Travel / Tripomatic (same product, renamed)
- Category / what it is: Place-database trip planner with day itineraries, maps, AI assistant (DOC).
- Status: They are the same product. Sygic Travel (so named since 2016 when Sygic took 51 percent) was renamed back to Tripomatic in mid-November 2024, and the two brands were separated. Account migration deadline was 15 December 2024; Premium subscriptions transfer. Not discontinued. [https://touchit.sk/sygic-travel-konci-tripomatic/663827/, published 2024-11-15, read 2026-12-30] REVIEW (tech press, Slovak). Current App Store listing "Tripomatic: AI Trip Planner", developer Tripomatic s.r.o., version 27.0.8, "Dec 19". [https://apps.apple.com/us/app/tripomatic-trip-planner-maps/id519058033, date not shown, read 2026-12-30] DOC
- Business model: Freemium. IAPs: Premium Monthly $3.99, 3 Months $14.99, Yearly $23.99, Tripomatic Premium $29.99, AI Assistant Upgrade $19.99. [App Store URL] DOC
- Account required? A Tripomatic account exists and migration was required for existing users (touchit.sk). Whether use without an account is possible: NOT VERIFIED.
- Ads / tracking: Label (developer-reported): "Used to track you" = Identifiers. Linked to you = purchases, precise location, contact info, user content, user ID, usage data, diagnostics. Not linked = device ID, advertising data, coarse location. Purposes include advertising/marketing. [App Store URL] DOC
- Offline: Offline maps for selected trip days are a Premium feature (paid) per listing. [App Store URL] DOC
- Key features:
  - AI-assisted planning and day-by-day itineraries.
  - Large places database and destination guides.
  - Multi-mode route planning.
  - Trip sharing; export to PDF, GPX, KML.
  - Disruption alerts; live flight status (Premium).
- Strengths: Export formats (GPX/KML) and place database per listing. Listing only.
- Weaknesses / complaints: 0 reviews read. One journalist reported needing to repeat account migration twice (touchit.sk).
- Design traits: Not examined. NOT VERIFIED.
- Store snapshot: App Store (US) 4.6 out of 5, about 3.3K ratings, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: MEDIUM on status (a news article plus current store listing), MEDIUM-LOW on the rest.

### Lambus
- Category / what it is: Group trip planner with documents, expenses and offline PRO access (DOC).
- Status: Available on iOS, version 14.1.0, "Nov 30" (year not shown). Developer Lambus GmbH. Android listing mentioned by a search result (Softpedia APK page); not verified from Play. [https://apps.apple.com/app/id1446178879, date not shown, read 2026-12-30] DOC
- Business model: Freemium. IAPs: Monthly $3.99, Yearly $24.49, Pay Per Trip $8.99, Lifetime $89.99, Yearly Upgrade $24.99. One-time/lifetime and per-trip options are unusual here. [App Store URL] DOC
- Account required? NOT VERIFIED.
- Ads / tracking: Label (developer-declared): not linked to you = Device ID (analytics), crash data (app functionality). No tracking category. [App Store URL] DOC
- Offline: Offline trip access (places, POIs, expenses, transport, photos, documents, notes) is a PRO feature, enabled by a download button in My Trips; changes sync daily or when online. [https://support.lambus.com/en/articles/6485503-how-can-i-access-my-trip-offline-without-internet, date not shown, read 2026-12-30] DOC. Store copy implies offline documents more generally; the support article is the better source.
- Key features:
  - Itinerary with movable stops; .gpx import.
  - Travel document storage.
  - Group expense tracking and debt splitting.
  - Notes (packing lists, PINs).
  - Discover section; transport planning.
  - PRO (via third-party review, not fetched): calendar sync, PDF/expense export, currency conversion, flight updates.
- Strengths: Light privacy label; flexible pricing including lifetime and pay-per-trip. Listing-based.
- Weaknesses / complaints: 0 reviews read. Offline is paid. NOT VERIFIED beyond that.
- Design traits: Not examined. NOT VERIFIED.
- Store snapshot: App Store (US) 4.7 out of 5, 83 ratings, read 2026-12-30 (a different search snippet showed 73 ratings; counts vary by storefront and time). Play: NOT VERIFIED.
- Confidence: MEDIUM-LOW (small rating base, single reads).

---

## Not verified / gaps
- Google Play data for all apps (ratings, installs, data safety, update dates): page unreadable.
- Year of all App Store "last updated" dates (pages show only month and day or relative time).
- TripCase: no official Sabre notice read; shutdown date (April 1, 2025) comes from search summaries of third-party pages. Forum fetch got 403.
- Hands-on UX, design traits and screenshots: none examined for any app.
- Real review complaint themes: only Wanderlog got a partial sample (about 5 snippets via search); other apps 0 reviews read.
- Account-required status for most apps.
- Wanderlog offline gating (sources conflict).
- Polarsteps offline detail and Travel Book prices.
- Tripsy current price tiers (listing shows many legacy tiers).
- TripIt free vs Pro details rest on a search summary of third-party pages; tripit.com pricing page 404 on fetch.

## Emerging or notable alternatives found
- TREK (github.com/liketrek/TREK; forks and variants exist, e.g. mauriceboe/TREK) - self-hosted, AGPL v3 trip planner; PWA with per-user IndexedDB offline storage, offline edit queue, downloadable map tiles, GPX/KML, budgets, packing, journal, optional AI (off by default). Some features call Open-Meteo and OpenStreetMap. [https://raw.githubusercontent.com/liketrek/TREK/main/README.md, date not shown, read 2026-12-30] OSS
- TRIP (github.com/itskovacs/trip) - self-hostable minimalist map tracker and trip planner; states "No telemetry. No tracking. No ads."; Docker; license and offline support not stated in the README read. [https://raw.githubusercontent.com/itskovacs/trip/main/README.md, date not shown, read 2026-12-30] OSS
- Avventura - described in a search summary as an offline-first travel planner storing itinerary, documents, notes and expenses on-device first; open-source status and details NOT VERIFIED. [https://www.producthunt.com/posts/avventura, listed in search, not fetched] UNVERIFIED
- Folio Wallet and mTrip - named in search summaries as TripCase replacements (consumer and white-label business travel respectively); not researched further. [https://folio.id/en/blog/tripcase-alternative/, https://www.mtrip.com/tripcase-alternative/, not fetched] UNVERIFIED

Note: all three offline/privacy alternatives above are web or self-hosted; none was confirmed as a native iOS/Android app with no account and no backend, which is Travel Buddy's position.
