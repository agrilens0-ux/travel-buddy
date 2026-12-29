# 07. Technical feasibility, cost and licensing of ten capability areas

Research date: **2026-12-30** (every "accessed" date below is this day). Read-only research; no source file, Gradle, adb or git write was used. This is not legal advice: licence and policy points are flagged for the owner and a lawyer.

Context read first: `docs/KNOWN-LIMITS.md`, `docs/SIZE-AND-SPEED.md`, `docs/OFFLINE-MAPS.md`, `docs/OFFLINE-ROUTING-SPIKE.md`, `docs/audit/10-RELEASE-READINESS.md`, `docs/audit/06-PERFORMANCE-REPORT.md`. Repo facts used here: arm64 APK about 71 MB (libs 54.9 MiB); `targetSdk = 36`; no background location on purpose; WorkManager only (no exact alarms, no wake locks); Whisper engine `.so` download is a Play P0 (CMP-003); two libraries not 16 KB aligned (CMP-002); about 1,370 hard-coded English strings; BRouter spike measured 25 to 254 MB tiles; Get ready map downloads limited to 3,000 tiles / 50 MB by the free tile host.

Labels: **CONFIRMED** = read on an official page on 2026-12-30. **SECONDARY** = read in a search summary or a non-official page. **UNVERIFIED** = could not be confirmed here (stated from general knowledge or not found). **ESTIMATE** = my reasoning, must be measured. Note: the research tool returned summaries of pages, not the raw pages, so wording marked CONFIRMED is the summary's reading of the page.

## Verdict table

| # | Area | Verdict | Main constraint |
|---|---|---|---|
| 1 | On-device AI | USE WITH CARE | Only as an optional enhancement: Gemini Nano (ML Kit GenAI) / Apple Foundation Models cover a minority of phones; self-shipped Gemma is a 2.6 GB download. BYO-key stays the universal path. |
| 2 | Document understanding | USE (scanner, OCR, barcode, own BCBP + MRZ parsers); AVOID Entity Extraction as a dependency | Entity Extraction is beta, Play-services model download; parse boarding passes and MRZ with our own tested code. |
| 3 | Offline routing / transit | USE WITH CARE for road routing (BRouter extracts); AVOID in-app offline public transport | No licensed, small, serverless transit data source; owner must host extracts. |
| 4 | Country knowledge packs | USE WITH CARE | CIA World Factbook was shut down in Feb 2026; Wikivoyage is CC BY-SA (share-alike); need an owner-hosted pack channel. |
| 5 | Connectivity and travel data | USE (airports, tz, rates, holidays as static/daily data); AVOID eSIM | Open-Meteo free tier is non-commercial only; eSIM APIs are reseller products with payments. |
| 6 | Safety platform features | USE WITH CARE (prepare and hand off only) | No third-party API for SOS, ELS, Check In or satellite messaging. |
| 7 | Context awareness | USE WITH CARE (shortcuts, widgets, tiles, foreground signals); AVOID background geofencing | Background location needs a Play declaration and contradicts the "no background watching" decision. |
| 8 | Accessibility and localisation | USE (do accessibility now; plan string migration) | About 1,370 strings plus shared iPhone test vectors; real effort, but no technical blocker. |
| 9 | NFC / QR / barcode | USE for QR and barcodes; AVOID ePassport NFC chip reading | Chip reading is LGPL code, entitlement/permission friction, and the most sensitive data the app could touch. |
| 10 | Storage and battery | n/a (estimates, section 10) | Big items are models and maps, always user-started over Wi-Fi. |

---

## 1. On-device AI

### What is possible
- **Android, Gemini Nano through ML Kit GenAI (AICore).** The ML Kit GenAI family runs on-device through AICore: Prompt API (`GenerativeModel`, text and image input, typed output, streaming), Agentic workflows, Summarization, Proofreading, Rewriting, Image Description, Embeddings, Decisions (Alpha), plus speech recognition, speech translation and text-to-speech (CONFIRMED, https://developers.google.com/ml-kit/genai and https://developer.android.com/ai/gemini-nano). The Prompt API core (`com.google.mlkit:genai-prompt`) is stated as GA; prefix/session caching, structured output and function calling are Experimental (CONFIRMED, https://developers.google.com/ml-kit/genai/prompt/android).
- **Limits (CONFIRMED, https://developers.google.com/ml-kit/genai/prompt/android/get-started):** Android API 26+; Kotlin 2.0+; not supported on devices with an unlocked bootloader; no model size stated; `checkStatus()` returns AVAILABLE / DOWNLOADABLE / DOWNLOADING / UNAVAILABLE; the context limit is "typically 4,000 tokens" for input plus output; avoid outputs over 4K tokens; up to 10 images per request; per-app inference quota. Other pages: all APIs except Embeddings are foreground use (background calls can fail with `BACKGROUND_USE_BLOCKED`) and battery quota errors exist (CONFIRMED, https://developers.google.com/ml-kit/genai).
- **Device list:** the device tables are per Gemini Nano version ("Gemini Nano 2, 3, 4" per the overview page) and I could not read them. A search summary names Pixel 9 series, Honor Magic V5/7, iQOO 13, Motorola Razr 60 Ultra under one label (SECONDARY). Samsung support not confirmed (UNVERIFIED). Treat this as a flagship-only, minority population today; device share is UNVERIFIED.
- **Model delivery:** AICore manages download and updates of Gemini Nano, so the app pays no APK or disk cost for it (CONFIRMED, https://developer.android.com/ai/gemini-nano). AICore has no direct internet access; downloads go through Private Compute Services (CONFIRMED, same page).
- **Terms:** "ML Kit GenAI API Additional Terms of Service" apply and the developer is responsible for the safety of the client and user experience (CONFIRMED, same page, https://developers.google.com/ml-kit/genai-terms not opened, content UNVERIFIED).
- **Android, self-shipped small open models.** Google's LiteRT-LM (the page at the old MediaPipe LLM Inference URL redirects to a LiteRT-LM style page listing Gemma family, `.litertlm` files, Android/iOS/web/desktop, GPU and NPU) (CONFIRMED, https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference/android). Whether the legacy MediaPipe LLM Inference API is deprecated: UNVERIFIED (the page showed no deprecation notice). Plan on LiteRT-LM, not the old API.
- **Gemma 4 sizes (CONFIRMED, https://developers.google.com/edge/litert-lm/models/gemma-4):** E2B 2.58 GB, E4B 3.65 GB file size. Peak memory (MB): E2B 1733 CPU / 676 GPU on Galaxy S26 Ultra, 607 CPU on iPhone 17 Pro; E4B 3283 CPU / 710 GPU on S26 Ultra, 961 CPU on iPhone 17 Pro. Decode speed (tokens per second): E2B 47 CPU / 52 GPU on S26 Ultra, 25 CPU / 56 GPU on iPhone 17 Pro; E4B 18 / 22 on S26 Ultra, 10 / 25 on iPhone 17 Pro. These are 2026 flagship numbers; mid-range and older phones will be slower (ESTIMATE). The page gives no quality benchmarks and no language list: translation quality of a 2B model for low-resource languages is UNVERIFIED and should not replace ML Kit Translate.
- **Licence:** Gemma 4 is Apache-2.0 (CONFIRMED, litert-lm page above; also Google Open Source Blog, SECONDARY, https://opensource.googleblog.com/2026/03/gemma-4-expanding-the-gemmaverse-with-apache-20.html). Older Gemma models use the custom Gemma Terms of Use: redistribution requires passing on the use restrictions, a copy of the agreement and a notice file (CONFIRMED, https://gemma.ai/resources/terms/). Do not ship pre-Gemma-4 weights without that.
- **Play for On-device AI (beta)** can host models free of charge: AI packs up to 1.5 GB each, 4 GB cumulative app size, install-time / fast-follow / on-demand, device targeting by RAM or SoC, requires AGP 8.8+; AI packs may contain models only, no code or native libraries; models must be used only by your own apps; downloads over 200 MB wait for Wi-Fi or ask consent (CONFIRMED, https://developer.android.com/google/play/on-device-ai). The Play AI Delivery library is `0.1.1-alpha01` (alpha, CONFIRMED same page). A 2.58 GB model fits in two packs. This only works if the app is distributed through Play (today the APK is handed out directly, per SIZE-AND-SPEED.md).
- **iPhone, Apple Foundation Models framework (CONFIRMED, https://developer.apple.com/documentation/FoundationModels/detecting-available-apple-foundation-models.md):** built-in system model, no app download, inference free of cost (Apple newsroom, SECONDARY, https://www.apple.com/uk/newsroom/2025/09/apples-foundation-models-framework-unlocks-new-intelligent-app-experiences/). On iOS 26.x: AFM 2 / 2.1 Core, 4K context. On iOS 27: AFM 3 Core (3 billion parameters; 4K context in 27.0 to 27.1, 8K from 27.2 on A17 Pro, A18, A18 Pro, A19 and M2 and later) and AFM 3 Core Advanced (20 billion parameters, 8K) on iPhone 17 Pro / Air and later. Eligible iPhones: 15 Pro and Pro Max, 16 family, 17 family (CONFIRMED, same page). Availability states: `deviceNotEligible`, `appleIntelligenceNotEnabled` (iOS 26 only: in iOS 27 it is on by default and cannot be turned off), `modelNotReady`. Languages and regional availability: see Apple's support page (not opened, UNVERIFIED). A Private Cloud Compute model also exists but needs an entitlement and has a daily quota: it is a server path, so it breaks the "no server, nothing leaves the phone" story; AVOID.
- **Core ML / custom models on iPhone:** Apple's page references running a custom "Core AI" model inside a Foundation Models session (CONFIRMED mention only; details UNVERIFIED). Bundled Core ML models are normal; downloaded model files are the grey area below.

### Cost
Size: Gemini Nano and Apple model cost the app 0 bytes (OS-managed, but they use the user's storage, not ours). Self-shipped Gemma 4 E2B: 2.58 GB download, 0.7 to 1.7 GB RAM while running. Battery: inference is heavy; GenAI APIs enforce a per-app battery quota (CONFIRMED). Permissions: none beyond INTERNET for the download.

### Play and App Store policy
- Play, Device and Network Abuse: "an app may not download executable code (such as dex, JAR, .so files) from a source other than Google Play"; code in a VM or interpreter with only indirect access to Android APIs is excluded (CONFIRMED, https://support.google.com/googleplay/android-developer/answer/9888379). Every example is executable code. **The page does not say whether data-only model files are covered** (CONFIRMED gap). So "models are data, not code" is consistent with the text but not stated; I found no explicit Play statement either way (UNVERIFIED). Safest route: Play AI packs (Google's own mechanism, CONFIRMED) or, if self-hosting, ship the inference runtime inside the APK and download only the weights file, with a pinned SHA-256 (the repo already does this pattern for Whisper, and the Whisper `.so` is the part Play forbids).
- App Store 2.5.2: apps may not "download, install, or execute code which introduces or changes features or functionality" (CONFIRMED, https://developer.apple.com/app-store/review/guidelines/). Whether a downloaded model counts is not answered by Apple on the pages I could find; the two forum threads in the search gave no official answer (UNVERIFIED). Using the OS model (Foundation Models) avoids the question completely.
- App Store 5.1.2(i): disclose and get explicit permission before sharing personal data with third-party AI (CONFIRMED). On-device inference does not share; the existing BYO-key cloud AI does, so keep its consent screen.
- App Store 1.2 (apps that generate content, including AI content creation apps) may require filtering and reporting tools (CONFIRMED mention); relevant if free-form chat is added.

### Maturity and reliability
ML Kit GenAI Prompt: GA but device-gated, quota-gated, foreground only; behaviour differs by Nano version (use `getBaseModelName()` per search summary, SECONDARY). Apple: stable since iOS 26, new model generation in iOS 27. Gemma/LiteRT-LM: new, fast-moving, GPU/NPU paths vary by chip (ESTIMATE).

### Feasibility
Android: feasible for an opt-in "smart helper" on supported phones; self-shipped model feasible but heavy. iOS: easiest of all on iPhone 15 Pro and newer.

### Recommendation: **USE WITH CARE**
Design every AI feature as "works without AI; better with it". Candidate uses where 4K tokens are enough: summarise a booking text, rewrite a polite phrase, classify a pasted message, structured extraction. Probe `checkStatus()` / `availability` at runtime and hide the feature when UNAVAILABLE (the Google page itself says to hide UI). Do not ship a 2.6 GB model by default; offer it only as a Wi-Fi-only, user-started download with size shown, checksum pinned, and only after Play policy is confirmed with Play support for the chosen delivery route. Keep BYO-key as the cross-device fallback. Do not use LLMs for safety-critical facts (embassy numbers, visa rules, drug doses): quality is unverified.

---

## 2. Document understanding on device

### What is possible
- **ML Kit Document Scanner:** minSdk 21; needs 1.7 GB total RAM or it returns `UNSUPPORTED`; JPEG and/or PDF output; page limit and gallery import controls; about 300 KB app size; the models, logic and UI flow are downloaded by Google Play services, so "users might have to wait" on first use (CONFIRMED, https://developers.google.com/ml-kit/vision/doc-scanner/android). It does not need the CAMERA permission on the app (page silent, UNVERIFIED but the scanner runs in Play services). Works offline after first download (page silent: UNVERIFIED). Android only; iPhone uses VisionKit `VNDocumentCameraViewController` (UNVERIFIED, not fetched).
- **Text recognition v2:** bundled adds about 4 MB per script per architecture, unbundled about 260 KB; Latin, Chinese, Devanagari, Japanese, Korean (CONFIRMED, https://developers.google.com/ml-kit/vision/text-recognition/v2/android). The app already bundles Latin (10.5 MiB native library per the size report). Keep bundled so first scan works offline.
- **Barcode scanning:** bundled about 2.4 MB, unbundled about 200 KB; formats include PDF417, Aztec, QR, Data Matrix (CONFIRMED, https://developers.google.com/ml-kit/vision/barcode-scanning/android). Boarding passes use PDF417, Aztec or QR (IATA BCBP carries the same text in each; page silent on boarding passes, so that mapping is from the IATA guide, SECONDARY). The app already uses `play-services-code-scanner` (needs Play services).
- **Entity Extraction:** beta (`16.0.0-beta6`), "no SLA", may break compatibility; Android API 23+; about 5.6 MB static base assets; per-language models downloaded with `downloadModelIfNeeded()`; examples show date-time, flight number, money (CONFIRMED, https://developers.google.com/ml-kit/language/entity-extraction/android). A 2020 Google post says 11 entity types and 15 languages (SECONDARY, https://developers.googleblog.com/2020/12/announcing-the-newest-addition-to-mlkit-entity-extraction.html). Full type list not read (UNVERIFIED). Apple side: `NSDataDetector` (dates, addresses, phone numbers, links) is built into iOS and needs no download (UNVERIFIED, not fetched).
- **IATA BCBP (Resolution 792):** the barcode text is a fixed-width ASCII string: a mandatory block (format code `M`, number of legs, passenger name, e-ticket indicator, PNR, from/to airports, carrier, flight number, Julian date, compartment, seat, check-in sequence, passenger status) then optional conditional blocks (SECONDARY, https://airportfyi.com/guides/airport-technology/mobile-boarding-passes/). The implementation guide (Version 7 PDF) is on iata.org (CONFIRMED to exist, https://www.iata.org/contentassets/1dccc9ed041b4f3bbdcf8ee8682e75c4/2021_03_02-bcbp-implementation-guide-version-7-.pdf); the normative text is sold by IATA (SECONDARY). The Julian date has no year: infer the year from today. A boarding pass barcode contains the passenger name and PNR (and sometimes frequent-flyer number): treat as sensitive and keep it in the encrypted database only. Writing our own parser is about 150 lines (ESTIMATE) and carries no licence cost; the Rust `iata_bcbp` crate exists as a cross-check (SECONDARY).
- **Passport MRZ:** ICAO Doc 9303 parts 3, 4 (TD3, two lines of 44 characters) and 5 (TD1, three lines) are free PDFs on icao.int (CONFIRMED to exist, https://www.icao.int/publications/Documents/9303_p3_cons_en.pdf). Check digits use a 7-3-1 weighted modulus 10 (SECONDARY, vendor blog), so an OCR read can be self-verified. OCR accuracy of ML Kit on MRZ fonts: UNVERIFIED (no benchmark found). The OCR-B MRZ text can be read by the bundled Latin recognizer; our own parser plus check digits turns that into a reliable field read.
- **Booking confirmations (hotel, rail, car hire emails and PDFs):** no universal format. Realistic offline route: Document Scanner or file picker -> text recognition or PDF text -> regex and rules for dates, PNR, flight number -> user confirms. Entity Extraction can help with dates and flight numbers but is beta. schema.org email markup (`FlightReservation`) exists in some emails but we do not read email (privacy), UNVERIFIED relevance.

### Cost
Size: scanner about 0.3 MB; Entity Extraction about 5.6 MB plus per-language downloads; barcode bundled 2.4 MB (already partly present). Permissions: CAMERA (already declared), no new ones. Battery: foreground, short bursts.

### Policy gotchas
Passport and boarding-pass images are identity data: keep encrypted, exclude from any cloud path unless the user turns on BYO-key AI with the existing consent; declare in Play Data safety "collected: no" only while nothing leaves the device (the BYO-key path does send, so describe it). App Store: purpose strings for camera and photo library.

### Maturity
Document Scanner and Text Recognition: stable. Barcode: stable. Entity Extraction: beta. BCBP and MRZ: stable standards.

### Android / iOS
Android: all feasible. iOS: VisionKit scanner, Vision text recognition, AVFoundation/Vision barcode, `NSDataDetector`: all feasible with no third-party dependency (UNVERIFIED in detail; standard platform capabilities, not fetched).

### Recommendation: **USE** for scanner, OCR, barcode, own BCBP and MRZ parsers; **AVOID** depending on Entity Extraction (use it only as an optional helper behind a feature flag, or skip it).

---

## 3. Offline routing and public transport

### What is possible
- **Engines:**
  - BRouter: MIT, about 0.4 MB dex, tested on a PC (repo `docs/OFFLINE-ROUTING-SPIKE.md`, MEASURED): 30 km routes in 1 to 3 s warm, heap under 32 MB. Data: weekly planet segments 25 to 254 MB per 5x5 degree tile; custom small extracts (2 to 10 MB per city region) are an ESTIMATE, not built. Hosting is the blocker.
  - Valhalla: MIT; designed for low-memory tiled graphs and offline use; supports multimodal and transit routing as stated design goals; community Android (Kotlin) and iOS (Swift) wrappers exist; platform support lists Android and iOS (CONFIRMED, https://valhalla.github.io/valhalla/). Tile sizes not stated (UNVERIFIED). It is C++ with JNI; adds native libraries (and must be 16 KB aligned).
  - GraphHopper: Apache-2.0; offline/Android routing "no longer officially supported"; supports GTFS public transit; needs a recent JVM (the README says Java 25, CONFIRMED, https://github.com/graphhopper/graphhopper) which is not a phone target. Graph build on a PC.
  - Ferrostar (navigation SDK): BSD-3-Clause, Android (MapLibre Compose) and iOS (Swift) (SECONDARY, https://github.com/stadiamaps/ferrostar). Offline operation not confirmed (UNVERIFIED). It adds turn-by-turn UI on top of a routing source; the routing source is still the hard part.
  - OsmAnd: public transport routing from OSM data, avoid-mode options; no real-time arrivals; offline operation of the transit router not explicitly confirmed (SECONDARY, https://docs.osmand.net/docs/user/navigation/routing/public-transport-navigation).
  - Organic Maps: public transport routing was added in 2026 (subway, light rail, bus, tram; beta June 2026, improvements by November 2026); live timetables still missing; offline transit behaviour not confirmed (SECONDARY, https://organicmaps.app/news/2026-06-15/organic-maps-beta-satellite-imagery-public-transport-routing-new-search-and-more/ and https://alternativeto.net/news/2026/7/organic-maps-adds-satellite-imagery-public-transport-routing-alternate-routes-and-more/). Its data files carry their own data licence and branding conditions (repo `docs/OFFLINE-MAPS.md`, CONFIRMED 2026-11-29).
- **GTFS static data:** the Mobility Database lists over 6,000 feeds (GTFS, GTFS Realtime, GBFS) in more than 99 countries; free access; catalog licence not stated; each feed has its own licence and it is the user's job to check (CONFIRMED / SECONDARY, https://mobilitydatabase.org/about and https://mobilitydatabase.org/terms-and-conditions). Licences vary (agency-specific open licences, ODbL, none declared). Redistributing a derived routing pack means complying per feed: a per-city legal review (ESTIMATE of effort: hours per feed).
- **Transitland:** free plan 10,000 REST queries per month, commercial use allowed on the free plan per Interline, attribution required to transit.land/terms; Professional is paid (SECONDARY, https://www.transit.land/plans-pricing/ and https://interline.io/transitland/plans-pricing/). Its own terms page returned HTTP 403 to my fetch, so source-feed redistribution terms are UNVERIFIED. The API is online only: it breaks offline-first and needs a key (a secret in an app with no server).
- **Transitous (community MOTIS instance):** a free community-run international routing service; docs describe running a local instance (container, feed import, OSM extract, about half an hour on powerful hardware), not an in-app offline use; API usage policy and rate limits not stated on the page (CONFIRMED, https://transitous.org/doc/). Online use from an app: ask its maintainers first (UNVERIFIED terms).
- **No-server reality:** to route transit offline the phone needs a time-dependent graph from GTFS + OSM for each city, built by a PC pipeline and hosted somewhere. Without owner-controlled hosting and a rebuild cadence (schedules change often) it cannot be done honestly.

### Cost
Road routing with BRouter: under 1 MB APK, 2 to 10 MB per city extract (ESTIMATE) or 25 to 254 MB per tile (MEASURED, brouter.de hobby server: do not hot-link from many phones). Battery: a route is a few seconds of CPU; follow-me navigation is continuous GPS (the app already has a time-limited guidance service). Permissions: location (existing).

### Policy gotchas
ODbL attribution and share-alike for derived OSM databases (OSM, Geofabrik; per repo doc). Do not claim turn-by-turn unless built and tested (repo doc says so). Play: foreground location service types must be declared (CONFIRMED policy page 9888379); the app already has them.

### Maturity
BRouter: mature, single maintainer. Valhalla and GraphHopper: mature on servers; mobile embedding is community-supported. Transit: Organic Maps just entered it (beta in 2026).

### Android / iOS
Android: BRouter (Java) runs as is. iOS: BRouter is Java, so it needs a port or Valhalla/Ferrostar (Swift package); no shared engine across both platforms except Valhalla (C++). That is a real cost for "one feature on both".

### Recommendation
- Offline **road** routing: **USE WITH CARE**, only after the owner has storage for small extracts; until then keep the "open in Organic Maps / other maps app" hand-off (already shipped). Since Organic Maps now has transit routing, the hand-off also covers transit for free (offline behaviour UNVERIFIED).
- In-app offline **public transport**: **AVOID**. Data licences per feed, rebuild cadence, no hosting, no iOS parity.

---

## 4. Offline country knowledge packs

### Sources and licences
| Source | Licence / terms | Status | Size |
|---|---|---|---|
| Wikivoyage (text) | CC BY-SA 4.0 for current text (some older text under 3.0); attribution required; all redistributed and derivative works of the text must be CC BY-SA 4.0 (SECONDARY, https://en.wikivoyage.org/wiki/Wikivoyage:Copyleft and the Wikivoyage copyright page) | Live, community | English dump `pages-articles.xml.bz2` 133,409,953 bytes dated 2026-12-01 (CONFIRMED, https://dumps.wikimedia.org/enwikivoyage/latest/). Kiwix app default Wikivoyage download is about 1 GB with images (SECONDARY, https://en.wikivoyage.org/wiki/Wikivoyage:Kiwix). Per-country pack after trimming: ESTIMATE 0.1 to 2 MB text only. |
| CIA World Factbook | Was public domain; **shut down**: the CIA article dated 2026-02-04 says "the World Factbook has sunset" and does not say whether the data stays available (CONFIRMED, https://www.cia.gov/stories/story/spotlighting-the-world-factbook-as-we-bid-a-fond-farewell/). Last official full zip archive was 2020; copies on Internet Archive and GitHub (SECONDARY, https://www.npr.org/2026/02/07/nx-s1-5702494/cia-world-factbook-dead). | Frozen, no updates | Unknown |
| US State Dept travel advisories | RSS at `https://travel.state.gov/_res/rss/TAsTWs.xml` (SECONDARY). US government works are normally public domain: the only statement I found was a third-party listing, so UNVERIFIED officially. | Live | Small (text) |
| UK FCDO foreign travel advice | GOV.UK Content API returns JSON per country at `https://www.gov.uk/api/content/foreign-travel-advice/<country>`, no authentication, "beta software" (SECONDARY, https://www.gov.uk/api/content/foreign-travel-advice). GOV.UK content is under Open Government Licence v3 "except where otherwise stated"; scraping allowed if robots.txt is followed (CONFIRMED, https://www.gov.uk/help/reuse-govuk-content). Whether travel advice is covered by the OGL: not stated (UNVERIFIED). | Live | Small |
| CDC travel health | Most CDC website information is public domain with listed exceptions (CONFIRMED text via search, https://cdc.gov/other/agencymaterials.html); Yellow Book print edition is a commercial book from Oxford University Press (SECONDARY): reuse of its text UNVERIFIED. WHO licence not checked (UNVERIFIED). | Live | Small |
| Wikidata / Wikimedia APIs | Wikimedia analytics API data under CC0 (SECONDARY); API requires a descriptive User-Agent, blocks without one, authenticated requests get higher limits (SECONDARY, https://www.mediawiki.org/wiki/Wikimedia_APIs/Access_policy). Wikidata main data licence: CC0 per general knowledge, not confirmed here (UNVERIFIED). | Live | n/a |
| Plug types, driving side, voltage, tipping, emergency numbers | No single reputable CC0 source found. Candidates: Wikidata properties (driving side, calling code, emergency telephone number; CC0 UNVERIFIED), the app's own fact-checked table (`docs/factcheck/emergency.md` already exists). Tipping and vaccination are advice, not facts: do not auto-import. | n/a | Tiny (a few KB per country as JSON) |

### How to ship and update without a server
1. **In the APK:** a curated JSON per country (plugs, driving side, emergency numbers, currency, voltage, tipping range) from fact-checked sources with a "last checked" date: about 100 to 200 KB for about 200 countries (ESTIMATE). This is the only update-free path with a trustworthy audit trail; updates ride on app releases.
2. **Optional downloadable packs** (Wikivoyage text trimmed to the country or city, advisories snapshot): needs a static file host the owner controls (GitHub Releases per repo doc `OFFLINE-MAPS.md`: 2 GiB per file; Cloudflare R2 free tier: ESTIMATE, owner action). A tiny signed `index.json` (version, size, SHA-256, licence) lets the app check for updates with one HTTPS request on Wi-Fi via WorkManager, in line with the existing daily rates sync (see section 10). Sign the index and pin a public key in the app, otherwise a changed hosting account could push content (the app already pins SHA-256 for Whisper).
3. **Live advisory fetch:** direct from gov.uk / travel.state.gov when online, cached; keep "as of date" visible. Do not present advisories as the app's own words.

### Licence consequences
Wikivoyage text in the app triggers CC BY-SA 4.0: attribution page with authors link, and a pack of that text must itself be offered under CC BY-SA 4.0. That is fine for a free app, but it should not be mixed into a proprietary database without thought (UNVERIFIED legal view: ask a lawyer whether embedding text next to proprietary UI is a "collection" or an "adaptation"). Images in Wikivoyage have per-file licences: do not bulk-ship them.

### Maturity and reliability
Wikivoyage coverage is uneven and sometimes stale; advisories change daily; the Factbook is frozen at its last state. Show source and date for every fact.

### Android / iOS
Identical: JSON and Markdown files, a shared index format, same parser. Best shared-asset candidate between the two apps.

### Recommendation: **USE WITH CARE**
Start with the curated bundled facts table and live-fetched advisories with attribution. Add Wikivoyage packs later only with the CC BY-SA attribution flow built in. Remove any plan that depends on the CIA Factbook as a living source.

---

## 5. Connectivity and travel data

| Item | Terms and facts | Verdict |
|---|---|---|
| Airports: OurAirports | Public domain; credit appreciated, not required; no accuracy guarantee; data dump updated nightly; `airports.csv` 12,795,249 bytes, `countries.csv` 24,583, `regions.csv` 485,515 (CONFIRMED, https://ourairports.com/data/) | USE. Trim to IATA airports with name, city, country, lat/lon, timezone: ESTIMATE 0.3 to 1 MB. |
| Airports/airlines: OpenFlights | ODbL (share-alike for public derived databases, attribution), routes "of historical value only" since 2014, airline data from 2012, DST data approximate, "not suitable for navigation" (CONFIRMED, https://openflights.org/data.php) | AVOID for routes and airlines (stale; ODbL). Airline names only with care. |
| Time zones | IANA tz database, latest 2026f released 2026-10-27 (CONFIRMED, https://www.iana.org/time-zones). The page does not state the licence (UNVERIFIED here; widely described as public domain). Updates reach phones through the OS vendor. | USE the platform `java.time` / `TimeZone` (Android) and Foundation (iOS). Do not ship own tzdata; accept that very new rule changes arrive with OS updates. |
| Public holidays | Nager.Date moved to https://nagerholidays.com (redirect; terms not read: UNVERIFIED). GOV.UK Bank Holidays JSON API covers UK nations only (CONFIRMED, https://www.gov.uk/help/reuse-govuk-content). | USE WITH CARE: ship a small static table for the top destinations with "check locally" wording; religious and regional holidays shift. |
| Exchange rates | ECB euro reference rates: 29 currencies against the euro, published about 16:00 CET on working days, "for information purposes only", use for transactions strongly discouraged; licence text on a separate page not read (CONFIRMED, https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html). open.er-api.com (ExchangeRate-API open access): no key, daily update, rate limited, requires a visible attribution link "Rates By Exchange Rate API" (SECONDARY, https://www.exchangerate-api.com/docs/free). Frankfurter: terms not fetched (UNVERIFIED), coverage claims conflict between sources (SECONDARY). | USE WITH CARE: one daily fetch of one table per device is within fair use. Keep the "approximate, not a bank rate" wording. Choose the source by its published terms at build time and record it in CREDITS. |
| Weather: Open-Meteo | Free API is **non-commercial only**: no subscriptions, no ads; tip jars allowed. Limits under 10,000 calls per day, 5,000 per hour, 600 per minute, 300,000 per month; data under CC BY 4.0; per IP address and per application; commercial use needs a paid plan (CONFIRMED, https://open-meteo.com/en/terms). | USE WITH CARE: fine for a free, ad-free app. A paid tier, ads, or in-app purchase changes the answer (Standard plan needed). Cache per city per day; cache so offline shows last forecast with its time. |
| eSIM | Airalo Partner API: REST API, "no upfront costs or subscription fees"; v1 retires in 2027 with migration help from 2027-01-01 (SECONDARY, https://developers.partners.airalo.com/ and https://www.airalo.com/partner-with-us/api-partners). It is a reselling programme with payments, customer support and an API secret (cannot be held safely in an app with no server). GSMA remote SIM provisioning and Play policy on eSIM purchases not checked (UNVERIFIED). | AVOID building purchase flows. At most a static, non-affiliate "how to choose an eSIM" tip and an `ACTION_MANAGE_NETWORK` style settings shortcut (UNVERIFIED API detail). |

Gotchas: Play Data safety must list network requests that carry location (weather by coordinates). Round coordinates to about 2 decimals before sending (about 1 km; ESTIMATE of privacy benefit) so a request does not reveal the exact hotel.

### Recommendation: **USE** (airports, time zone from the OS, rates, weather with the non-commercial constraint) and **AVOID** eSIM resale and OpenFlights routes.

---

## 6. Safety-related platform features

### What third-party apps may use
- **Android Emergency Location Service (ELS):** ELS is a supplemental location service for emergency calls; the documentation is for partners in emergency services; it works only with the default phone dialler (SECONDARY, https://developers.google.com/android/els/fundamentals). **No hook for ordinary apps.**
- **Android Safety Check / Personal Safety:** no developer API found (UNVERIFIED; the search for it returned only unrelated SafetyNet material).
- **Android satellite:** `SatelliteManager` is public since API 36 but only exposes `registerStateChangeListener` and the manifest property `PROPERTY_SATELLITE_DATA_OPTIMIZED`; the state listener needs `READ_BASIC_PHONE_STATE` or `READ_PHONE_STATE` or carrier privileges; devices need `FEATURE_TELEPHONY_SATELLITE` (CONFIRMED, https://developer.android.com/reference/android/telephony/satellite/SatelliteManager). So an app can (a) show "satellite connection available", (b) mark itself as optimised for low-bandwidth satellite data. It cannot send messages or SOS itself.
- **Apple:** Emergency SOS, Check In (iOS 17, in Messages) and Messages via satellite are system features; I found no third-party API (SECONDARY, https://support.apple.com/guide/personal-safety/ips56b5bc469/web; an Apple Developer Forums thread got no official answer, https://developer.apple.com/forums/thread/812977). Treat as UNVERIFIED but assume none.
- **Apple policy:** App Store 5.1.5: "Location-based APIs shouldn't be used to provide emergency services" (CONFIRMED, guidelines page); 1.4.1 medical apps get more scrutiny and need a doctor reminder; 1.7 criminal reporting needs local law enforcement involvement (CONFIRMED).
- **What the app can do:** pre-fill an SMS or call intent (already does: "the messages app opens with the text ready and you press send", KNOWN-LIMITS.md), show local emergency numbers, show the lock-screen medical card (already), share live location with trusted people through the user's own tools, a check-in timer implemented as a local reminder with the user's contacts notified by the user (already has check-in jobs per repo audit).

### Cost, permissions, gotchas
Anything that promises to call for help automatically, or to detect a crash or fall, is a safety claim with liability and store scrutiny. Phone state permission for satellite status is a new sensitive permission: probably not worth it.

### Recommendation: **USE WITH CARE**: "prepare and hand off" features only (numbers by country, medical card, one-tap share, offline emergency phrases). **AVOID** claims or flows that imply the app contacts emergency services or works as a safety net. Re-check the Android Safety Check and Apple Check In developer pages before any roadmap line that names them.

---

## 7. Platform capabilities for context awareness (without tracking)

| Capability | Facts | Verdict |
|---|---|---|
| Geofencing (Android) | Limit 100 per app per user; needs `ACCESS_FINE_LOCATION` plus `ACCESS_BACKGROUND_LOCATION` on Android 10+; recommended radius 100 to 150 m minimum; latency usually under 2 min, 2 to 3 min under background limits, up to 6 min when stationary; geofences live in Play services and must be re-registered after reboot; depends on network location (CONFIRMED, https://developer.android.com/develop/sensors-and-location/location/geofencing). | AVOID as a default. Needs Play background-location declaration. |
| Play background location review | Requires the declaration form, demo video and prominent in-app disclosure; core-functionality test; rejection risk higher if the feature could work in the foreground; may block updates or remove the app if unapproved (SECONDARY, https://support.google.com/googleplay/android-developer/answer/9799150). | The existing "no background location" choice avoids this review. |
| Geofencing (iOS) | `CLMonitor` / region monitoring: 20 regions (forum, SECONDARY); reports of unreliable events since iOS 18; Apple suggests 1 update per 3 to 5 minutes; needs network for timely reports (SECONDARY, https://developer.apple.com/forums/thread/736099). | AVOID. Needs "Always" authorisation, which Apple reviews against 5.1.5 relevance. |
| Activity Recognition (Android) | Transition API needs runtime `ACTIVITY_RECOGNITION` on Android 10+; system does the detection to save battery (SECONDARY, https://developer.android.com/develop/sensors-and-location/location/transitions). | AVOID: adds a permission for a gimmick; "are you walking" is not a trip need. |
| Battery state, airplane mode, Wi-Fi / network state | `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` already declared (manifest). Airplane mode via `Settings.Global.AIRPLANE_MODE_ON` (UNVERIFIED, not fetched). Battery via `BatteryManager` (UNVERIFIED, not fetched). Mobile country code from the network is already used ("Free up storage" logic). | USE: cheap, no new permission, supports "you are offline: here is what is saved". |
| Live Updates (Android 16) | `Notification.ProgressStyle` with points and segments; "key use cases include rideshare, delivery, and navigation"; promoted visibility needs the right fields; a search summary says a `POST_PROMOTED_NOTIFICATIONS` permission is needed (SECONDARY) (CONFIRMED API, https://developer.android.com/develop/ui/views/notifications/progress-centric). Eligibility rules for non-ride apps: UNVERIFIED. | USE WITH CARE: a "journey to the airport / flight leg" tracker fits the described use cases; API 36+ only, fall back to a normal ongoing notification. |
| Live Activities (iOS) | From my general knowledge, not confirmed by the fetched page: iOS 16.1+, 8 hours active plus up to 4 hours on the lock screen, 4 KB payload, user can disable (UNVERIFIED; the tool filled the answer from memory). | USE WITH CARE; verify limits on developer.apple.com before design. |
| Quick Settings tile | The official page returned HTTP 500; from memory: `TileService`, API 24, prompt to add via `StatusBarManager.requestAddTileService` on API 33 (UNVERIFIED). | USE: a tile for "Emergency card" or "Show hotel card" is a small, no-permission feature. |
| App Shortcuts | Static/dynamic shortcuts on Android; App Intents / Shortcuts on iOS (UNVERIFIED, not fetched). | USE: long-press shortcuts to "Translate", "Emergency", "Hotel address". |
| Widgets / Wear OS | The app already ships widgets. Geofencing "doesn't make efficient use of power" on Wear, so avoid (CONFIRMED same geofencing page). Wear OS apps and iOS Watch app: UNVERIFIED, not researched. | Widgets USE. Wear OS defer (not researched). |

Privacy note: any location use that is not tied to a visible user action is the thing store reviewers and users read as tracking. The existing pattern (foreground only, banner while app open, time-limited services) is the defensible one.

### Recommendation: **USE WITH CARE**: shortcuts, tiles, widgets, network-state awareness, and a Live Update for a started journey. **AVOID** background geofences and Activity Recognition.

---

## 8. Accessibility and language

### Accessibility
- Compose: set `contentDescription` on images/icons, `null` for decorative; use Material `IconButton` so the touch target is at least 48 dp (Compose also expands small targets); give clickable rows an `onClickLabel`; test with TalkBack on a Play Store emulator or a real phone (CONFIRMED via search summary, https://developer.android.com/develop/ui/compose/accessibility/api-defaults and https://developer.android.com/codelabs/jetpack-compose-accessibility).
- Large text: nonlinear font scaling up to 200 percent on Android 14+ and Dynamic Type on iPhone (UNVERIFIED, not confirmed in this research). The release readiness audit already notes the Android 16 `elegantTextHeight` change for Thai, Arabic and Tamil text.
- VoiceOver patterns in SwiftUI: `accessibilityLabel`, `accessibilityHint`, grouping with `accessibilityElement(children:)` (UNVERIFIED, not fetched).
- Cost: low per screen; high in total because the app has many screens. ESTIMATE: a two-pass audit (automated Accessibility Scanner plus TalkBack walkthrough of the 10 most used flows).

### Localisation infrastructure
- Facts: about 1,370 hard-coded strings in Kotlin (KNOWN-LIMITS.md), `resourceConfigurations += "en"` in the build (SIZE-AND-SPEED.md) which must change, and shared phrase text with the iPhone test vectors (KNOWN-LIMITS.md, old menu names) which means both platforms must change together.
- Android per-app language: Android 13+ `LocaleManager` / AppCompat 1.6+ `AppCompatDelegate.setApplicationLocales` for older versions; declare `android:localeConfig` (or let AGP 8.1+ generate it from resource folders, compileSdk 33+) (CONFIRMED via search summary, https://developer.android.com/guide/topics/resources/app-languages). The repo is on AGP 8.5.2 and targets 36, so this fits.
- Migration effort (ESTIMATE, not measured): 1,370 strings x about 1.5 minutes of semi-mechanical work with tooling is about 35 to 50 hours, plus plurals, format arguments (`%1$s`), string concatenation rewrites, and tests that assert English text. Word order and plurals cannot be solved by concatenation: every sentence built from pieces must be rewritten as one resource with placeholders. Whether Android Studio's "extract string resource" and Lint's `HardcodedText` help with Compose code: UNVERIFIED (`HardcodedText` targets XML layouts; it is not a Compose checker as far as I know).
- Suggested order: (1) add `strings.xml` as the single source for new screens now, (2) migrate by screen starting with Home, Translate, Emergency, (3) turn on pseudo-locales in debug to find truncation, (4) only then add one non-English language. For iPhone, `String Catalog` (xcstrings) is the equivalent (UNVERIFIED, not fetched). Machine-translating the UI with ML Kit Translate is possible but not verified for quality and would put wrong words in safety screens: do not ship machine-translated UI for the Emergency screen without a native review.
- Store listing says English; adding a locale makes store text and screenshots per-language work.

### Recommendation: **USE**. Do accessibility fixes now (low cost, store-visible quality). Do not start localisation before resource-based strings exist for new screens; the migration is large but has no technical blocker.

---

## 9. NFC, QR and barcode

- **QR trip sharing:** already works through `play-services-code-scanner` (no camera permission needed per the repo manifest comment) and group invitation QR. Capacity of a QR code is limited (UNVERIFIED figure, around 3 KB binary at the maximum version): share an index or an encrypted, compressed trip summary, or a rendezvous token plus Nearby sync, not a whole trip with photos. Multi-frame animated QR is possible (ESTIMATE of effort: 2 to 3 days) but unverified for reliability on cheap cameras.
- **eTickets and passes:** QR/Aztec/PDF417 reading as in section 2. Apple `.pkpass` files can be read on iPhone by PassKit (UNVERIFIED, not fetched). Google Wallet has no public "read a user's passes" API for third-party apps (UNVERIFIED). Offer "import from photo / PDF / share-sheet file" instead.
- **ePassport chip reading (NFC):**
  - Android: JMRTD is an open source Java implementation of the ICAO MRTD standards, supporting BAC, PACE (SAC), EAC; licence LGPL (SECONDARY, https://jmrtd.org/about.shtml and https://github.com/tananaev/passport-reader). LGPL for a closed-source app means allowing relinking and shipping licence notices: a real obligation on Android because of how apps are packaged (UNVERIFIED legal detail).
  - iPhone: Core NFC passport reading needs the `com.apple.developer.nfc.readersession.iso7816.select-identifiers` entitlement listing AID `A0000002471001`; community libraries exist (NFCPassportReader on GitHub) with PACE partly unfinished (SECONDARY, https://www.github.com/AndyQ/NFCPassportReader; entitlement and AID UNVERIFIED, the search tool said so).
  - Technical limits: reading needs the MRZ-derived keys (document number, birth date, expiry) first, i.e. the user must scan the MRZ, then hold the phone to the chip; data groups such as fingerprints (DG3) are protected by Extended Access Control and need government-issued certificates, so a normal app cannot read them (general ICAO knowledge, UNVERIFIED here); the face image (DG2) is readable after BAC/PACE.
  - What it gives that MRZ OCR does not: tamper-checking via the Document Security Object needs the issuing country's master list certificates (UNVERIFIED availability). For a travel organiser, MRZ OCR gives the same fields without NFC.
  - Legal / policy: biometric photo and identity data are the highest-risk data class in Play Data safety and GDPR (special category risk for biometrics, UNVERIFIED legal view). Nothing in a travel organiser needs chip data.
- **Recommendation: USE** for QR and barcode features. **AVOID** ePassport NFC chip reading: LGPL, entitlement friction, legal risk, and no user benefit over MRZ OCR. If ever done, make it a separate, clearly opt-in, on-device-only feature after legal advice.

---

## 10. Storage and battery estimates for typical downloads and background work

| Item | Size or cost | Basis |
|---|---|---|
| App itself (arm64 release) | 71.3 MB | MEASURED (SIZE-AND-SPEED.md, second round) |
| Language pack (ML Kit) | about 44 MB each | MEASURED (OFFLINE-MAPS.md section 9, Vietnamese 43.6 MB) |
| Street map 4 km box around hotel | about 23 MB | MEASURED (same) |
| Wide map 80 km box (zoom 0 to 13) | about 25 MB | MEASURED (same) |
| Offline speech models (Vosk) | not restated here | see repo docs |
| Whisper model | 153 or 358 MB (binary MB) + 25 MB engine | MEASURED/pinned (SIZE-AND-SPEED.md); engine download is the Play P0 |
| BRouter tile | 25 to 254 MB per 5x5 degree tile | MEASURED (spike) |
| BRouter small city extract | 2 to 10 MB | ESTIMATE (spike), not built |
| Gemma 4 E2B / E4B | 2.58 GB / 3.65 GB | CONFIRMED (LiteRT-LM page) |
| Gemini Nano / Apple Foundation Models | 0 bytes in the app | CONFIRMED (Android and Apple docs); uses OS storage |
| ML Kit Document Scanner | about 0.3 MB (+ Play services download) | CONFIRMED |
| ML Kit barcode bundled / unbundled | about 2.4 MB / 0.2 MB | CONFIRMED |
| ML Kit Entity Extraction | about 5.6 MB + per-language model | CONFIRMED |
| Text recognition script, bundled | about 4 MB per script per ABI | CONFIRMED |
| Wikivoyage English dump (compressed) | 133.4 MB (whole wiki) | CONFIRMED; per-country text pack ESTIMATE 0.1 to 2 MB |
| OurAirports airports.csv | 12.8 MB raw; trimmed ESTIMATE 0.3 to 1 MB | CONFIRMED raw |
| Curated country facts JSON | about 100 to 200 KB | ESTIMATE |
| Play AI pack limit | 1.5 GB per pack, 4 GB total | CONFIRMED |

Background work and battery (no device measurements exist: the performance report says battery drain is NOT MEASURED, no real phone available):
- Existing: `doc_expiry` daily, `daily_sync` daily on network and battery-not-low, reminder jobs one-shot, no wake locks, no exact alarms, no always-on service (06-PERFORMANCE-REPORT.md).
- Each added WorkManager job should be daily or weaker, network-constrained, and `requiresBatteryNotLow`; a once-a-day fetch of rates, a signed pack index, and advisories can share one worker (one wake-up per day; ESTIMATE of cost: negligible).
- Downloads over 200 MB: use Wi-Fi only by default (Play AI packs also wait for Wi-Fi above 200 MB, CONFIRMED). Check free space first (`logic/FreeSpace` exists).
- On-device LLM inference is the only new feature class that can drain noticeably (GenAI APIs have a battery quota, CONFIRMED); keep it foreground and user-triggered.
- Geofencing, Activity Recognition and continuous GPS are the expensive options and are already excluded or time-limited in the product.
- Before any release claim about battery, measure on at least one real arm64 phone: not done to date.

---

## Roadmap-relevant findings (summary)

1. **The CIA World Factbook is gone** (2026-02-04); do not plan knowledge packs on it.
2. **On-device AI is real but device-gated**: Gemini Nano via ML Kit GenAI (GA Prompt API, about 4K tokens, no unlocked bootloaders, per-app quota, foreground only) and Apple's built-in 3B model (iPhone 15 Pro and later) cost zero app size; self-shipped Gemma 4 is Apache-2.0 but 2.58 to 3.65 GB. Build "AI optional" features, keep BYO-key as fallback.
3. **No third-party API for SOS, Emergency Location Service, Check In or satellite messaging**; Apple 5.1.5 forbids using location APIs to provide emergency services. Safety features must be prepare-and-hand-off.
4. **Offline transit is not buildable honestly without owner hosting and per-feed licence work**; Organic Maps and OsmAnd now do transit routing (2026), so hand-off beats building.
5. **Open-Meteo free tier forbids ads and subscriptions**: any monetisation change needs the paid plan.
6. Play: data-only model downloads are not mentioned in the policy text I could read (only executable code is), but the Whisper `.so` download is already a P0; use Play AI packs or keep runtimes in the APK.

## Open items to verify before committing roadmap lines
Gemini Nano device list and share; Apple Foundation Models language coverage; Play Console answer on downloaded model weights; Transitland and Nager.Date terms (blocked/redirected); Open Government Licence coverage of FCDO travel advice; State Dept RSS terms; Live Activities limits; Quick Settings tile prompt; Entity Extraction type list; ML Kit GenAI additional terms text; WHO and CDC Yellow Book reuse; iOS Core NFC entitlement text.

## Sources (all accessed 2026-12-30 unless stated)

Repo: `docs/KNOWN-LIMITS.md`, `docs/SIZE-AND-SPEED.md`, `docs/OFFLINE-MAPS.md` (sources read 2026-11-29), `docs/OFFLINE-ROUTING-SPIKE.md` (2026-12-06), `docs/audit/10-RELEASE-READINESS.md` (2026-12-29), `docs/audit/06-PERFORMANCE-REPORT.md` (2026-12-29).

Area 1
- https://developers.google.com/ml-kit/genai
- https://developers.google.com/ml-kit/genai/prompt/android
- https://developers.google.com/ml-kit/genai/prompt/android/get-started
- https://developer.android.com/ai/gemini-nano
- https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference/android
- https://developers.google.com/edge/litert-lm/models/gemma-4
- https://gemma.ai/resources/terms/ (old Gemma terms)
- https://opensource.googleblog.com/2026/03/gemma-4-expanding-the-gemmaverse-with-apache-20.html (secondary)
- https://developer.android.com/google/play/on-device-ai
- https://support.google.com/googleplay/android-developer/answer/9888379
- https://developer.apple.com/documentation/FoundationModels/detecting-available-apple-foundation-models.md
- https://www.apple.com/uk/newsroom/2025/09/apples-foundation-models-framework-unlocks-new-intelligent-app-experiences/
- https://developer.apple.com/app-store/review/guidelines/ (read to character 100,000 of 114,387)

Area 2
- https://developers.google.com/ml-kit/vision/doc-scanner/android
- https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- https://developers.google.com/ml-kit/vision/barcode-scanning/android
- https://developers.google.com/ml-kit/language/entity-extraction/android
- https://developers.googleblog.com/2020/12/announcing-the-newest-addition-to-mlkit-entity-extraction.html
- https://www.iata.org/contentassets/1dccc9ed041b4f3bbdcf8ee8682e75c4/2021_03_02-bcbp-implementation-guide-version-7-.pdf (found by search, not opened)
- https://airportfyi.com/guides/airport-technology/mobile-boarding-passes/ (secondary)
- https://www.icao.int/publications/Documents/9303_p3_cons_en.pdf (found by search, not opened)

Area 3
- https://valhalla.github.io/valhalla/
- https://github.com/graphhopper/graphhopper
- https://github.com/stadiamaps/ferrostar (secondary)
- https://docs.osmand.net/docs/user/navigation/routing/public-transport-navigation (secondary)
- https://organicmaps.app/news/2026-06-15/organic-maps-beta-satellite-imagery-public-transport-routing-new-search-and-more/ (secondary)
- https://mobilitydatabase.org/about and https://mobilitydatabase.org/terms-and-conditions
- https://www.transit.land/plans-pricing/ and https://interline.io/transitland/plans-pricing/ (secondary; transit.land/terms returned 403)
- https://transitous.org/doc/

Area 4
- https://dumps.wikimedia.org/enwikivoyage/latest/
- https://en.wikivoyage.org/wiki/Wikivoyage:Copyleft (secondary)
- https://en.wikivoyage.org/wiki/Wikivoyage:Kiwix (secondary)
- https://www.cia.gov/stories/story/spotlighting-the-world-factbook-as-we-bid-a-fond-farewell/
- https://www.npr.org/2026/02/07/nx-s1-5702494/cia-world-factbook-dead (secondary)
- https://travel.state.gov/_res/rss/TAsTWs.xml (secondary)
- https://www.gov.uk/api/content/foreign-travel-advice and https://www.gov.uk/help/reuse-govuk-content
- https://cdc.gov/other/agencymaterials.html (secondary)
- https://www.mediawiki.org/wiki/Wikimedia_APIs/Access_policy (secondary)

Area 5
- https://ourairports.com/data/
- https://openflights.org/data.php
- https://www.iana.org/time-zones
- https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html
- https://www.exchangerate-api.com/docs/free (secondary)
- https://open-meteo.com/en/terms
- https://developers.partners.airalo.com/ and https://www.airalo.com/partner-with-us/api-partners (secondary)

Area 6
- https://developers.google.com/android/els/fundamentals (secondary)
- https://developer.android.com/reference/android/telephony/satellite/SatelliteManager
- https://support.apple.com/guide/personal-safety/ips56b5bc469/web (secondary)
- https://developer.apple.com/forums/thread/812977 (secondary)

Area 7
- https://developer.android.com/develop/sensors-and-location/location/geofencing
- https://support.google.com/googleplay/android-developer/answer/9799150 (secondary)
- https://developer.apple.com/forums/thread/736099 (secondary)
- https://developer.android.com/develop/sensors-and-location/location/transitions (secondary)
- https://developer.android.com/develop/ui/views/notifications/progress-centric
- https://developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities (tool answered from memory: UNVERIFIED)
- https://developer.android.com/develop/ui/views/quicksettings-tiles (HTTP 500)

Area 8
- https://developer.android.com/guide/topics/resources/app-languages
- https://developer.android.com/develop/ui/compose/accessibility/api-defaults
- https://developer.android.com/codelabs/jetpack-compose-accessibility

Area 9
- https://jmrtd.org/about.shtml and https://github.com/tananaev/passport-reader (secondary)
- https://www.github.com/AndyQ/NFCPassportReader (secondary)

Pages that failed or redirected: transit.land/terms (403), en.wikivoyage.org reuse page (404), `developer.android.com/develop/ui/views/quicksettings-tiles` (500), `date.nager.at` (301 to nagerholidays.com, not followed), Play policy answer 16553144 and the IATA programme page (404).
