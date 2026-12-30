# 17. SWOT analysis

Based on the evidence of this folder. Statements marked (U) are not verified.

## Strengths
- **No account, no ads, no analytics, no backend** by design and by code; matches Organic Maps on privacy and beats cloud-account planners on that dimension (docs 16, 05).
- **Whole-app offline design**: money, documents, safety cards, notes, translation packs, saved maps and routes in one app; competitors usually offer offline in one domain (maps, translation or itinerary).
- **Emergency and local-help features** (SOS one tap away, Show this to a local in 8 languages, Take me back with GPS only, lost-child and allergy cards): no equivalent found in the 34 apps reviewed (sample-limited).
- **Encryption and lock model**: SQLCipher, sealed notes, PIN, decoy PIN, wipe.
- **Free, with no paywall**, in a market where the loudest complaint is billing (doc 05).
- **Breadth** (141 capabilities, 107 fully supported) with a 4-tab structure.
- **Original identity** (compass mark, brass, serif) and a tested dark and light theme.
- **Measured engineering health**: 1,296 unit tests pass, 16 KB page alignment, release APK 65 MB, warm start 0.33 s on the emulator.

## Weaknesses
- **Never tested on a real phone** by anyone but the developer; no field crash data, no user test, no TalkBack run (doc 14).
- **Feature gaps**: no booking import, no public transport, no offline routing for new routes, no flight tracking, no entry-requirement checker, no calendar import, no remote group sync (docs 03, 18).
- **Discoverability**: 14 pages behind a text link; search misses 12 pages; settlements and Insights hidden (doc 08).
- **English-only interface**; 10 hand-written phrase languages unreviewed by native speakers.
- **iPhone app behind Android**; catch-up needs a Mac.
- **Third-party dependencies** (map tiles, routing, exchange rates, weather with an open commercial-licence question).
- **Solo-developer capacity** and a long to-do list (owner items: privacy policy, store listing, signing, content review).
- **Content accuracy risk** (country facts, phrases, emergency numbers) with no independent reviewer.
- **Density and plainness** on some secondary pages (doc 11 lowest scores).

## Opportunities
- **Billing fatigue**: paywalls and trials dominate complaints about Splitwise, iTranslate, DeepL, MAPS.ME (doc 05). A transparent free tier is attractive.
- **Offline-first and OSM audience** praising Organic Maps and CoMaps; no-ads, no-tracking positioning.
- **Underserved moments**: arrival, getting lost, medical or allergy situations abroad, language barrier at pharmacies, border and hotel desks.
- **Business and family travellers** who need documents, expenses and safety in one place.
- **Competitor churn**: TripCase gone, Sygic split from Tripomatic, Tricount export removed, MAPS.ME owner changes, Organic Maps fork. Users looking for stable alternatives (U: evidence is news and listings, not user numbers).
- **Android-first travellers** where Flighty is not available (Aviate is a young competitor).
- **Cheap fixes with visible payoff**: search coverage, Menu regrouping, Money visibility.

## Threats
- **Giants**: Google Maps, Google Translate and Apple apps are free, polished and preinstalled; Apple Maps now has offline maps and Apple Translate has offline languages (listing and support page).
- **Free alternatives with larger communities** (Organic Maps, OsmAnd, Tricount, Spliit).
- **Platform rules**: Google Play target SDK and foreground-service declarations, Apple review, microphone and location disclosures.
- **Third-party service limits**: weather licence forbids ads and subscriptions; free routing and rate services can change.
- **Cost of maintenance** of content, languages and two platforms.
- **Fast-moving on-device AI translation** from OS vendors could erode the translation advantage.
- **Trust**: privacy claims need an independent review to be credible at scale.
