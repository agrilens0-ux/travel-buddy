# E: Discovery and trip-prep apps (Tripadvisor, Airbnb, Booking.com, Skyscanner, PackPoint, Flighty)

Researcher notes. Read date for every source: 2026-12-30. Method: WebFetch of App Store listings (US/UK storefronts) and official pages, plus WebSearch result summaries. No app was tested hands-on. No user reviews were read for any app in this file (see gaps).

Important limitation: every Google Play listing fetch returned either a truncated placeholder or HTTP 404. So **no Google Play data-safety label, rating, or install count was obtained for any app**. All store snapshots below are **Apple App Store** (iOS). Apple privacy labels are developer-declared and "not verified by Apple" (as the listings say). Labels may differ by storefront (Skyscanner showed different tracking text across countries in search snippets).

Note on dates: App Store pages show relative dates ("5d ago", "Dec 8") without a year; the year is inferred from page context only where stated.

---

### Tripadvisor
- Category / what it is: Travel discovery and review app (attractions, restaurants, hotels) with trip saves, itineraries and booking of hotels, tours and experiences.
- Status: Available on iOS (listing seen: apps.apple.com/gb/app/id284876795, version 100.7.0, "1 day ago", copyright 2026 TripAdvisor LLC, developer Tripadvisor). Android listing NOT VERIFIED (Play fetch failed). [DOC, https://apps.apple.com/gb/app/id284876795, date not shown, read 2026-12-30]
- Business model: Free app; earns from booking/affiliate. In-app purchases not stated on the page. Price points: none seen. [DOC, same URL]
- Account required? NOT VERIFIED (not stated on the listing). Listing mentions saves, collaboration and writing reviews, which imply sign-in for those features. [DOC, same URL]
- Ads / tracking (Apple label): Data Used to Track You: Identifiers, Usage Data, Diagnostics. Data Linked to You: Purchases, Financial Info, Location, Contact Info, Contacts, User Content, Search History, Browsing History, Identifiers, Usage Data, Diagnostics. [DOC, same URL, read 2026-12-30]. Play data-safety: NOT VERIFIED.
- Offline: Offline city content (maps, photos, up to 10 reviews per point of interest) was introduced in 2014 via download-while-connected [REVIEW/press, https://thenextweb.com/apps/2014/07/03/tripadvisor-app-now-lets-download-reviews-maps-go-access-even-offline/, 2014-07-03]. **Whether this still exists today is NOT VERIFIED**; the current listing does not mention offline.
- Key features relevant to a traveller:
  - Trips: create itinerary, view saves on a map, share/collaborate with travel companions [DOC listing]
  - AI summaries of traveller reviews [DOC listing]
  - Nearby recommendations; book hotels, tours, experiences; app-only deals [DOC listing]
- Strengths: Huge review base is the core value (listing implies); specific numbers NOT VERIFIED.
- Weaknesses / recurring complaints: NOT VERIFIED (0 reviews read).
- Design traits: Not examined from screenshots. Screenshot page: https://apps.apple.com/gb/app/id284876795
- Store snapshot: App Store (UK) 4.8 / 5, 284k ratings; installs not shown on App Store. Date: 2026-12-30. [https://apps.apple.com/gb/app/id284876795]
- Confidence: MEDIUM for status/privacy label/rating (read directly from listing); LOW for offline and account.

### Airbnb
- Category / what it is: Marketplace for vacation rentals, hotels, and local experiences/services, plus a trip-management view.
- Status: Available on iOS (US listing: version 26.51.1, released Dec 18 [year not shown], developer Airbnb, Inc., requires iOS 18.0+). Android NOT VERIFIED (Play fetch failed). [DOC, https://apps.apple.com/us/app/airbnb/id401626263, read 2026-12-30]
- Business model: Free app; marketplace service fees (not verified on a fee page). In-app purchases not shown. No subscription price seen. [DOC listing]
- Account required? NOT VERIFIED explicitly; booking, messaging and shared itineraries evidently need an account (listing describes group messaging and trips). [DOC listing]
- Ads / tracking (Apple label): No "Data Used to Track You" section on the page. Data Linked to You: Purchases, Financial Info, Location, Contact Info, User Content, Search History, Browsing History, Identifiers, Usage Data, Diagnostics, Other Data. [DOC, same URL]. Play data-safety: NOT VERIFIED.
- Offline: Listing says the day-by-day Trips view is "available offline", with check-in details [DOC listing]. Search snippets describe check-in times, instructions and entry codes being available offline and note it likely depends on viewing them while online first; one user-report in a snippet said it failed offline (single anecdote, UNVERIFIED) [press/REVIEW, https://thenextweb.com/news/airbnb-updates-its-ios-app-to-give-you-offline-access-to-your-messages-and-itineraries, date not shown]. Searching, booking, messaging live need internet (inferred, UNVERIFIED).
- Key features relevant to a traveller:
  - Day-by-day trip view offline, with check-in details [DOC]
  - Shared itineraries and group messaging [DOC]
  - Bookable extras: car rental, grocery delivery, luggage storage (availability varies) [DOC]
  - Local experiences (food tours, classes); 80+ search filters [DOC]
- Strengths: Offline trip view with entry/check-in info is directly useful on the move (DOC claim; not tested).
- Weaknesses / recurring complaints: NOT VERIFIED (0 reviews read).
- Design traits: Not examined. Screenshot page: https://apps.apple.com/us/app/airbnb/id401626263
- Store snapshot: App Store (US) 4.8 / 5, 704K ratings, 2026-12-30. Installs not shown.
- Confidence: MEDIUM (listing read directly); LOW for offline reliability.

### Booking.com
- Category / what it is: Online travel agency app: hotels, flights, car rentals, taxis, attractions.
- Status: Available on iOS (US listing: version 72.3, Dec 14, copyright 2026, seller Booking.com B.V., size 506.8 MB, iOS 17.0+). Android NOT VERIFIED. [DOC, https://apps.apple.com/us/app/booking-com-hotels-travel/id367003839, read 2026-12-30]
- Business model: Free app; commission-based (not verified on a source page). No in-app purchases listed. [DOC listing]
- Account required? NOT VERIFIED. Listing mentions "My Bookings"-style management and mobile-only discounts, which typically require sign-in (UNVERIFIED). 2014 note says you can import a booking using booking number and PIN [press, https://www.iclarified.com/34930/bookingcom-app-update-makes-it-easier-to-manage-your-bookings, date shown in snippet is ambiguous].
- Ads / tracking (Apple label): Data Used to Track You: Identifiers. Data Not Linked to You: Identifiers (Device ID) for developer advertising/marketing, analytics and app functionality. No "linked to you" section on the page. Developer-declared, "not verified by Apple". [DOC, same URL]. Play data-safety: NOT VERIFIED.
- Offline: Only older sources (2013-2014 update notes found via search) say bookings are saved to device for offline viewing of confirmation, details and directions. **Current behaviour NOT VERIFIED**; the current listing does not claim offline. [REVIEW/press, 2013-2014]
- Key features relevant to a traveller:
  - Paperless confirmations and booking changes on the go [DOC]
  - Free cancellation at most properties; in-app chat with properties; support in 40+ languages [DOC]
  - Checkout reminders and Google Maps directions option (iClarified headline, https://www.iclarified.com/40430/bookingcom-app-gets-checkout-reminders-google-maps-option-for-directions, date shown in snippet "May 14, 2026" but may be page crawl date) [press, MEDIUM-LOW]
- Strengths: NOT VERIFIED beyond feature breadth.
- Weaknesses / recurring complaints: NOT VERIFIED (0 reviews read).
- Design traits: Not examined. Accessibility: developer has not indicated supported features (listing). Screenshot page: URL above.
- Store snapshot: App Store (US) 4.8 / 5, 2.3M ratings, 2026-12-30.
- Confidence: MEDIUM for label/rating; LOW for offline and account.

### Skyscanner
- Category / what it is: Flight, hotel and car-hire metasearch/comparison with price alerts and a Saved list.
- Status: Available on iOS (version 7.221, Dec 8 [year not shown], seller Skyscanner Limited, iOS 17.0+, English plus 34 languages). Android NOT VERIFIED. [DOC, https://apps.apple.com/app/skyscanner/id415458524, read 2026-12-30]
- Business model: Free; listing shows "Advertising" under "Contains". Revenue model (referrals) not verified. [DOC listing]
- Account required? Saved list and price alerts require a Skyscanner account; alerts emailed to account address [DOC, https://www.skyscanner.net/news/skyscanner-saved-list, date not shown]. Searching without an account: NOT VERIFIED.
- Ads / tracking (Apple label): Data Used to Track You: Identifiers, Usage Data. Data Linked to You: Purchases, Location, Contact Info, Identifiers, Usage Data, Diagnostics. Listing declares in-app advertising. [DOC, same URL]. Label varied by storefront in search snippets (NOT cross-checked). Play data-safety: NOT VERIFIED.
- Offline: NOT VERIFIED. A comparison tool is online by nature; no source found for offline saved results.
- Key features relevant to a traveller:
  - Price alerts via bell icon; saving a flight auto-creates an alert [DOC]
  - Saved list for flights/hotels [DOC]
  - Accessibility: Larger Text up to 200% declared [DOC listing]
- Strengths: NOT VERIFIED beyond listing.
- Weaknesses / recurring complaints: A search snippet mentioned that some reviews report saved searches not syncing across devices (secondhand, UNVERIFIED). 0 reviews read directly.
- Design traits: Not examined. Screenshot page: URL above.
- Store snapshot: App Store (US) 4.8 / 5, 507K ratings, 2026-12-30.
- Confidence: MEDIUM for label/rating; LOW for offline.

### PackPoint
- Category / what it is: Packing-list generator based on trip length, destination weather and activities.
- Status: Available on iOS (listing id896337401: version 2.1.1, "17h ago"; previous 2.1.0 on Nov 12; release note fixes an iOS 26 scrolling issue; seller Wawwo, copyright "© PackPoint"). A separate older "PackPoint Premium Packing List" listing (id953333522) also exists, priced $2.99 per a search summary (UNVERIFIED by direct fetch). Android: a Play listing URL exists (com.YRH.PackPoint) per search results but its content could not be read; status NOT VERIFIED. [DOC, https://apps.apple.com/app/packpoint-packing-list/id896337401, read 2026-12-30]
- Business model: Freemium. Free download with in-app purchases: Premium Package $2.99; Manage default activities and list items $0.99; TripIt Integration $0.99 (US App Store, 2026-12-30). [DOC listing]. Premium adds multi-stop trips (each stop with own dates and weather, one list) per 2.1.0 notes. [DOC listing]
- Account required? NOT VERIFIED. Listing does not mention accounts.
- Ads / tracking (Apple label): Data Linked to You: Location, User Content, Search History, Identifiers, Usage Data, Diagnostics; purposes listed as App Functionality (Coarse Location, Device ID, Product Interaction, Crash and Performance Data). No "used to track you" section reported. Developer-declared. [DOC listing]. Play data-safety: NOT VERIFIED.
- Offline: **Not mentioned on the listing.** One low-quality third-party page said "limited offline functionality" (UNVERIFIED, discount). Weather-based list generation presumably needs a connection (inference, UNVERIFIED).
- Key features relevant to a traveller:
  - List built from trip length, weather, activities, business/leisure, international [DOC]
  - Reorder items, hide checked items, swipe-to-remove, quantities, "Repeat Basics" and "Laundry" options [DOC]
  - Reminders: **not mentioned on the listing** (NOT VERIFIED)
  - TripIt integration (paid add-on) [DOC]
- Strengths: Cheap one-time-style IAPs rather than subscription (price list above). Subjective quality NOT VERIFIED.
- Weaknesses / recurring complaints: NOT VERIFIED (0 reviews read).
- Design traits: Not examined. Screenshot page: URL above.
- Store snapshot: App Store (US) 4.7 / 5, 2.5K ratings, age 4+, 2026-12-30.
- Confidence: MEDIUM for pricing/label; LOW for offline, reminders, accounts.

### Flighty
- Category / what it is: Live flight tracker with delay alerts, predictions, Live Activities and a personal flight log ("Passport").
- Status: Available, **Apple platforms only**: iPhone (iOS 18+), iPad, Mac (macOS 15+), Apple Vision, Apple Watch. "We don't currently have plans for an Android version"; Android waitlist exists. Version 4.12.7 ("5d ago"; 4.12.5 Dec 19, 4.12.4 Dec 9), developer Flighty LLC, Editors' Choice. [DOC, https://apps.apple.com/us/app/flighty-live-flight-tracker/id1358823008 and https://flighty.com/help/supported-platforms (page date shown Dec 10, 2026), read 2026-12-30]
- Business model: Free app with in-app purchases (US App Store, 2026-12-30): Pay-As-You-Go $4.99; Pro Annual $59.99; Flexible Monthly $9.99; Annual Family $119.00; Flexible Monthly Family $15.99; Lifetime $299.00; Lifetime Family $449.00; Add Family to Lifetime $199.00. [DOC listing]. Official pricing page (date shown Dec 10, 2026) shows Monthly $4.99 and Annual $59.99; **monthly price conflicts with the App Store ($9.99)**; possibly the page's "$4.99" is the weekly/pay-as-you-go option. Flagged as a discrepancy. [DOC, https://flighty.com/pricing]. Flighty's help centre says Lifetime Family is no longer available to new buyers (via search summary, UNVERIFIED by direct fetch) while the App Store listing still showed it.
- Free vs Pro: Free: unlimited flight tracking with live data, Flighty Passport, Flighty Friends. Pro adds: alerts 1-2 hours before airlines notify, Live Activities, unlimited Passport history, calendar sync and import from email/TripIt, Airports delay trends and forecasts, gate and flight predictions, Connection Assistant. "Pro is free on your first flight", no trial needed. [DOC, https://flighty.com/pricing and listing]
- Account required? NOT VERIFIED directly. Privacy label lists Email Address, Name, Phone Number and User ID linked for App Functionality, which suggests an account/sign-in (inference).
- Ads / tracking (Apple label): No "used to track you" section reported. Data Linked to You: Analytics (User ID, Product Interaction); App Functionality (Email Address, Name, Phone Number, User ID). Location may be used when app is not open. Developer-declared. [DOC listing]. No ads declared on page. Play: N/A (no Android app).
- Offline: NOT VERIFIED. Live tracking is network dependent by nature; offline viewing of saved flights not documented in sources read.
- Key features relevant to a traveller (flight tracking):
  - Delay, cancellation alerts and delay reasons; gate and delay predictions [DOC listing]
  - Live tracking with ground/proximity radar [DOC listing]
  - Assistants for morning-of updates, check-in, connections and when to leave [DOC listing]
  - Live Activities and lock-screen widgets (Pro) [DOC]
  - Flighty Friends: share flight status with family/friends [DOC]
  - Calendar sync, TripIt sync, email forwarding to add flights [DOC]
  - Passport: personal flight map and travel log [DOC]
  - Airport Intelligence: delay trends and forecasts (Pro) [DOC]
- Strengths: Strongest flight-tracking specialist in this group per Apple Editors' Choice badge (DOC) and 4.8 rating (171K). Independent reviews not read.
- Weaknesses / recurring complaints: Apple-only; price ($299 lifetime, $59.99 per year) is high versus alternatives (price fact only; complaints NOT VERIFIED, 0 reviews read).
- Design traits: Not examined. Screenshot page: URL above.
- Store snapshot: App Store (US) 4.8 / 5, 171K ratings, Travel chart #27, 417.5 MB, 2026-12-30.
- Confidence: HIGH for price/platform/features (two official pages), MEDIUM for privacy; LOW for account and offline.

---

## Not verified / gaps
- All Google Play data (ratings, installs, data-safety, update dates) for all six apps: Play fetches failed (truncated or 404). Apple labels only.
- Zero user reviews or independent reviews were read; complaint sections are therefore NOT VERIFIED for every app. Do not treat the absence of complaints as evidence.
- Account requirements: not stated on any listing; only Skyscanner (saved/alerts) has a source.
- Offline: confirmed only by listing claim for Airbnb (itinerary). Tripadvisor (2014 source only), Booking.com (2013-14 sources only), Skyscanner, PackPoint, Flighty: NOT VERIFIED currently.
- PackPoint reminders, offline use, and Android status; PackPoint website fetch failed (connection refused).
- Flighty monthly price discrepancy between flighty.com/pricing ($4.99) and the App Store ($9.99); Lifetime Family availability unclear.
- Tripadvisor, Airbnb, Booking.com in-app purchases: not stated; assume none but UNVERIFIED.
- Tripadvisor/Booking "paid tiers": no subscription tier found for either (not a positive confirmation that none exists).

## Emerging or notable alternatives found
- **Aviate (Android flight tracker, launched 2026-07-27)**: Android answer to Flighty; Material 3 design; free basic tracking; Pro: $1.99 per week, $39.99 per year, $199.99 lifetime; offline and account not stated. [https://9to5google.com/2026/07/27/aviate-androids-answer-to-flighty-is-now-available-to-download/, 2026-07-27, DOC/press]. Also byAir (Android/iOS/Watch/Wear OS, synced account) per search snippet, UNVERIFIED.
- **Sherpa Travel Requirements / eVisa**: Entry-requirement engine covering "220 destinations and 10 categories", eVisa/eTA for 87+ countries, mostly embedded in airline/operator booking flows; traveller pricing not stated. [https://www.joinsherpa.com/products/travel-restrictions, date not shown (2026 footer)]
- **IATA Travel Centre / Timatic**: Airline-grade travel document rule database; browser-based; offline not confirmed. [https://www.iata.org/timatic, date not shown]
- **Zendocs (iOS)**: Visa/document checker with an offline mode to download visa details (search snippet; not fetched, UNVERIFIED). [https://apps.apple.com/ng/app/zendocs/id6739364380]
- **Offline emergency-number apps (QuickHelp, SOS Global Emergency Numbers, TripWhistle Global SOS)**: free apps that show local emergency numbers by GPS country detection; QuickHelp (iPhone only) bundles numbers, phrases and embassy info and states all features work without cell service. Innovation relevant to offline-first positioning; numbers can go stale. [https://apps.apple.com/ca/app/quickhelp/id6745365291, https://apps.apple.com/app/id1051063556, https://apps.apple.com/app/id839654331; dates not shown; found via search summary, not directly fetched]
- Not covered (no results found): travel eSIM apps and boarding-pass wallets as products; a follow-up search is needed.
