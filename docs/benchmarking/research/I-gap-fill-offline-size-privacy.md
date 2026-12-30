# I. Gap fill: offline limits, pricing, tracker counts, app sizes

Read date for every source: 2026-12-30. Method: WebSearch and WebFetch only (no hands-on testing). Labels follow _BRIEF.md: DOC = official page, REVIEW = independent/third-party article, UNVERIFIED.
Note: official Google/Microsoft/DeepL pages show no publication date ("date not shown", footer only "(c)2026 Google").

## Summary table

| # | Item | Finding | Label | Source |
|---|------|---------|-------|--------|
| 1 | Google Translate offline pack size | Official page says only that files are "small"; no MB figure. NOT VERIFIED (number) | DOC | https://support.google.com/translate/answer/6142473 (date not shown) |
| 1 | Google Translate max languages downloadable | Page states no limit. NOT VERIFIED | DOC | same |
| 1 | Google Translate camera offline | Page: after downloading a language you "may be able" to translate via camera; links to a supported list; not an explicit offline guarantee | DOC | same |
| 1 | Google Translate conversation mode offline | Not mentioned. NOT VERIFIED | DOC | same |
| 2 | Microsoft Translator offline packs | Download packs to translate text offline; camera translation of photos works offline with packs; phrasebook (200+ phrases) offline; single-mic voice needs connection. Sizes and language count NOT VERIFIED on official page | DOC | https://www.microsoft.com/translator/apps/features (date not shown) |
| 2 | Microsoft pack size (historic) | 2016: about 250 MB per language (Engadget); 2018 neural packs "about 50 percent smaller" than the old ones. Current size NOT VERIFIED | REVIEW | https://www.engadget.com/2016/04/08/microsoft-translator-ios-offline-translation/ (2016); https://www.engadget.com/2018/04/18/microsoft-translator-offline-ai/ (2018-04-18) |
| 3 | DeepL mobile offline | Only mention found: "Save important terms for offline access". No evidence of offline translation of new text. Treat as: no offline translation found (absence of evidence, not a confirmed negative) | DOC | https://www.deepl.com/en/android-app (date not shown) |
| 4 | Google Maps offline size limit | Page states no size limit. NOT VERIFIED (number) | DOC | https://support.google.com/maps/answer/6291838 (date not shown) |
| 4 | Google Maps offline navigation | Works only if the entire route is inside the downloaded map; no transit/bicycling/walking directions offline; driving offline has no traffic or alternate routes | DOC | same |
| 4 | Google Maps expiry | Downloaded maps expire and must be updated; period not stated; auto-update tries areas expiring within 15 days on Wi-Fi if enabled; some countries unsupported | DOC | same |
| 4 | Apple Maps offline (iOS 17+) | Needs iOS 17+; gives place hours/ratings, turn-by-turn for driving, walking, cycling, transit, ETAs; Apple Watch use when iPhone nearby; not synced across devices; select areas only; size shown before download; auto-update on by default; no expiry period stated | DOC | https://support.apple.com/en-us/105084 (published 2025-12-15) |
| 5 | OsmAnd free-version limit | Official purchases page: free = limited map downloads, "one selected region" (the first map downloaded sets it); world overview and plugin maps do not count; includes ads. Another OsmAnd doc snapshot said 7 downloads, so the limit rule has changed over time | DOC | https://osmand.net/docs/user/purchases/android/ (date not shown; mentions Christmas sale ending Jan 1) ; secondary: web search result for docs mirror (7 downloads) |
| 5 | OsmAnd prices (US, as shown 2026-12-30) | Maps+ one-time $69.99 (sale $34.99); Maps+ 12-month $14.99 (sale $7.49); Pro $5.99/month or $39.99/year (sale $19.99 first year) | DOC | same |
| 5 | OsmAnd map sizes, Japan | Regional files (list dated 01.12.2026): Tokyo 193.7 MB, Kanto prefectures 50-137 MB each, Kinki 444.7, Kyushu 383.0, Tohoku 355.7, Hokkaido 230.5, Chugoku 250.5, Shikoku 124.3, Chubu prefectures 30-153 MB. The 22 files I read total 3,146.8 MB (download size, my sum). No single nationwide file seen in the part read | DOC | https://download.osmand.net/list.php (listing dated 01.12.2026) |
| 5 | OsmAnd map sizes, France | Split into about 61 files; examples: Ile-de-France 367.5, Brittany 368.9, Normandy 294.5, Bourgogne-Franche-Comte 413.8, Territoire de Belfort 17.6 MB. Community post reports "61 maps / total 9,8 gigabyte" for France (unpacked sizes are larger) | DOC + REVIEW | https://download.osmand.net/list.php (01.12.2026); https://community.openstreetmap.org/t/why-are-the-maps-of-european-countries-in-osmand-becoming-fragmented-more-and-more/145612 (date not shown, 2026 per search snippet) |
| 5 | Organic Maps / CoMaps map sizes (Japan, France) | NOT VERIFIED. Only a weak third-party blog gave "Japan 600 MB" for the MWM format; I do not rely on it. No CoMaps data found | UNVERIFIED | https://osm2cdr.com/en/blog/format-mapsme-mwm-deep-dive/ (low reliability) |
| 5 | Organic Maps cost | Free, open source, no ads, no data collection per F-Droid listing; donations only | DOC/OSS | https://f-droid.org/en/packages/app.organicmaps/ (version 2026.12.23-1-FDroid seen) |
| 6 | Wanderlog free vs Pro | Official FAQ: core plan "document and map" stays free forever; Pro described as premium features but not listed; app stores the plan for offline access (FAQ). Reviews (third-party): Pro $39.99/year (another review: $4.99/month or $50/year), adds offline maps/plans for international use, route optimisation, Gmail scanning, Google Maps export, unlimited AI. Co-founder blog contradicts itself on free offline itinerary vs offline maps. Official Pro price NOT VERIFIED | DOC + REVIEW | https://wanderlog.com/blog/faq (date not shown); https://www.whistleout.com/CellPhones/Apps/wanderlog-group-trip-planning-app ; https://www.endlesstravelplans.com/guides/planning-tools/wanderlog-review (dates not shown) |
| 6 | Wanderlog account | Web tool usable without an account; mobile app account requirement NOT VERIFIED | DOC | https://wanderlog.com/blog/faq |
| 7 | TripIt Pro price | $49 per year, free 30-day trial (App Store listing seen at $48.99/year) | DOC | https://www.tripit.com/uhp/pricing (date not shown) |
| 7 | TripIt offline | "You can even access your itinerary offline"; page does not say free vs Pro difference. Free plan: 3 documents per trip; Pro: 25 | DOC | same |
| 7 | TripIt account | Page does not say explicitly; promotes free account sign-up. Likely required: NOT VERIFIED | DOC | same |
| 8 | Splitwise free limit | Free users can add up to 4 expenses per day; Pro removes it; options: wait for reset, ask a friend, or subscribe | DOC | https://kb.splitwise.com/pro/what-is-splitwise-pro (date not shown); https://feedback.splitwise.com/knowledgebase/articles/2010350-why-am-i-seeing-an-expense-limit |
| 8 | Splitwise Pro price | Not on official pages I could read. Third-party: $4.99/month or $39.99/year (US, per Money Crashers and Activepieces 2026 guide; dates not shown). Official price NOT VERIFIED | REVIEW | https://www.moneycrashers.com/splitwise-review/ ; https://www.activepieces.com/blog/splitwise-pricing-2026-free-vs-pro-costs-and-limits |

## Tracker counts (Exodus Privacy, static analysis; THIRD-PARTY)

Important caveats:
- Exodus states reports come from static analysis of the APK and are "not a proof of activity". A critic (GrapheneOS forum) says Exodus counts only known library signatures. Counts are a rough signal only.
- The reports.exodus-privacy.eu.org pages returned unrelated spam text when fetched directly, so every figure below comes from WebSearch result summaries of the report pages, not from my reading of the page itself. Permission lists could NOT be retrieved except where noted.

| App | Latest report seen | Trackers | Permissions | Source |
|-----|--------------------|----------|-------------|--------|
| Google Translate | v8.16.77, created 2024-09-01 | 0 | NOT VERIFIED | https://reports.exodus-privacy.eu.org/en/reports/493747 |
| Google Maps | v11.67.0701, created 2023-02, updated 2024-07 | 1 (name not shown) | NOT VERIFIED | https://reports.exodus-privacy.eu.org/en/reports/333608 |
| Splitwise | v5.3.7, created 2023-02, updated 2024-07 | 2 (older v4.6.10, 2019-10: 4) | NOT VERIFIED | https://reports.exodus-privacy.eu.org/en/reports/431514 (also /332565) |
| TripIt | v14.0.0, created 2024-12-11 | 6: Adobe Experience Cloud, Apptentive, Google Analytics, Google Tag Manager, Locuslabs, New Relic; 32 permissions incl. background and precise location, contacts, calendar | partial (see left) | https://reports.exodus-privacy.eu.org/en/reports/536521 |
| Wanderlog | v2.141, created 2024-10-31 | 12 (Amplitude named; others not shown); older v2.80 (2023-01): 7 | NOT VERIFIED | https://reports.exodus-privacy.eu.org/en/reports/518873 |
| Organic Maps | Google build 2024.07.29-2, created 2024-08-03 | 0 (earlier 2021-2024 builds also 0); location and network permissions | partial | https://reports.exodus-privacy.eu.org/en/reports/448580 |

Organic Maps permissions (DOC, F-Droid): foreground location (approximate and precise), foreground services, notifications, network, read shared storage, run at startup, keep awake. [https://f-droid.org/en/packages/app.organicmaps/]

Reports are 1-2 years old except Organic Maps (F-Droid page current). Current versions may differ.

## Android APK / download sizes (THIRD-PARTY, APKMirror via search results; Google Play "Download size" not readable)

| App | Size seen | Version / date | Source |
|-----|-----------|----------------|--------|
| TripIt | about 103.5 MB (v15.1.0, uploaded 2025-10-20); v16.0.0 about 103.6 MB (inferred from listing order, unlabeled); v14.0.x about 118 MB; 2021 builds about 22-25 MB | see left | https://www.apkmirror.com/apk/tripit-inc/tripit-travel-organizer/ |
| Wanderlog | 103.77 MB (v2.203) and 112.56 MB (v2.213), 2026; mid-2024 about 162 MB | see left | https://www.apkmirror.com/apk/wanderlog/wanderlog-trip-planner-app/ |
| Google Translate | about 49.81 MB (v10.30.62, uploaded 2026-08-10); about 44.28 MB (v10.29.62, 2026-08-04); per-architecture variants | see left | https://www.apkmirror.com/apk/google-inc/translate/ |
| Google Maps | about 72-75 MB (26.42-26.44 builds, 2026); one outlier 25.44.08 at 222 MB (variant unexplained) | see left | https://www.apkmirror.com/apk/google-inc/maps/ (search results listed as apkmirror ?p= IDs) |
| Organic Maps | 62 MiB (F-Droid v2026.12.23-1); 66.0 MB (F-Droid 2026.12.02-5); Play-style APKs about 122-147 MB per third-party sites | 2026-12 | https://f-droid.org/en/packages/app.organicmaps/ ; https://apkpure.com/offline-organic-maps-hike-bike/app.organicmaps/download |
| Splitwise | 109.70 MB (v26.6.3 and 26.7.3); 132.86 MB (v26.11.3, uploaded 2026-11-26); 130.11 MB (v26.11.1) | see left | https://www.apkmirror.com/apk/splitwise/splitwise/ |

APK size is not the same as Play install size (bundles/splits); sizes shown are for a single APK variant and may exclude later downloaded modules.

## Install counts / Play listing

NOT VERIFIED for all six apps in this pass (no Play listing or AppBrain/APKPure page was readable; AppBrain fetches failed). Use the earlier wave files for Play snapshots.

## Bullets: key takeaways for Travel Buddy benchmarking

- Offline translation: Google and Microsoft offer downloadable packs; neither official page gives a pack size; Microsoft historically about 250 MB then roughly half with neural packs. DeepL mobile: only saved terms offline found.
- Offline maps: Google needs whole route inside the downloaded area, no walking/transit/bicycling offline, and maps expire. Apple (iOS 17+) supports all four modes offline in select areas. OsmAnd free = one region (country) for free; Japan in regional files totals about 3.1 GB, France about 9.8 GB (reported) across about 61 files, so country-level data is large; Organic Maps figures NOT VERIFIED.
- Paywalls: Splitwise free cap 4 expenses/day (official); TripIt Pro $49/yr (official), itinerary offline stated without a Pro condition; Wanderlog offline maps are a Pro feature per third-party reviews (official price NOT VERIFIED).
- Tracker signatures (static, dated): Translate 0, Organic Maps 0, Maps 1, Splitwise 2, TripIt 6, Wanderlog 12.
- Current APK sizes: most competitors about 100-130 MB (TripIt, Wanderlog, Splitwise); Translate about 50 MB; Maps about 73 MB; Organic Maps about 62-66 MB (F-Droid).

## Not verified / gaps

- Google Translate pack size in MB, language-count limit, and offline conversation mode.
- Microsoft Translator current pack sizes, language count, official support page (support.microsoft.com not reached).
- DeepL: negative (no offline translation) not proven by an explicit statement.
- Google Maps numeric offline size limit; expiry period (only the 15-day auto-update window is stated).
- Organic Maps / CoMaps country map sizes (Japan, France).
- OsmAnd current free limit wording differs between doc snapshots (one region vs 7 downloads); France nationwide total only from a forum post.
- Wanderlog official Pro price and official free-vs-Pro list; mobile account requirement.
- TripIt account requirement.
- Splitwise official Pro price.
- Exodus permission lists (except TripIt count, Organic Maps), tracker names for Maps, Splitwise, Wanderlog; reports are 2023-2024.
- Google Play data safety, install counts, Play "download size", AppBrain, Aptoide pages.

## Emerging or notable alternatives found

- CoMaps: Organic Maps fork created June 2025 by former Organic Maps contributors (source: web search summary of Wikipedia/Maps.me coverage; no size data found).
