# 01. Competitor inventory

Researched 2026-12-30 (read-only, documentation based; nothing installed or tested hands-on). Full per-app facts and URLs: `research/A` to `E`. Store snapshots are Apple App Store (US) because Google Play pages were unreadable. "Alive" means a current store listing with a recent update was seen.

## Direct competitors (34 products reviewed)
| Group | App | Status found | Model | Notes (source files) |
|---|---|---|---|---|
| Trip planners | TripIt | Alive (iOS v21.2.0) | Free + Pro about $49/yr | 4.8 (315K); Pro adds alerts; account needed for the forwarding model (A) |
| | Wanderlog | Alive | Freemium, Pro about $40/yr (store lists several tiers) | 4.9 (37K); offline gating contradictory across sources (A) |
| | **TripCase** | **Discontinued** (reported April 2025, third-party pages, MEDIUM) | n/a | Replace with Folio Wallet, mTrip (A) |
| | Polarsteps | Alive | Free + Plus $9.99/mo or $34.99/yr | 4.9 (11K); route tracking offline (A) |
| | Tripsy | Alive, Apple only | Subscription (messy tier list) | 4.7 (5.9K) (A) |
| | Sygic Travel = **Tripomatic** | Alive; renamed back Nov 2024, same product | Freemium; offline maps are Premium | 4.6 (3.3K) (A) |
| | Lambus | Alive | Freemium; per-trip, annual or lifetime | offline trip is Pro (A) |
| Maps | Google Maps | Alive | Free | Offline: only if whole route inside saved map; no walking or transit offline (I) |
| | Apple Maps | Alive | Free | Offline maps iOS 17+, select areas, driving/walking/cycling/transit listed; does not sync devices (I) |
| | Organic Maps | Alive; **forked as CoMaps in 2025** | Free, no ads, no data collected | about 62 MB on F-Droid (B, I) |
| | CoMaps | Alive (fork) | Free | (B) |
| | MAPS.ME | Alive, owned by Convexity Holdings | Free + ads + PRO | billing complaints in reviews (B, H) |
| | OsmAnd | Alive | One region free; Maps+ $69.99 one time or $14.99/yr | Japan files 3.1 GB across 22 regions read (I) |
| | HERE WeGo | Alive | Free | transit in 1,900+ cities (B) |
| | Citymapper | Alive (Via, 2023); markets NOT VERIFIED | Free / subscription | (B) |
| | Rome2Rio | Alive (Omio) | Free with ads | (B) |
| Translation | Google Translate | Alive | Free | Offline packs free, size "small" (no MB figure), 0 trackers (C, I) |
| | DeepL | Alive | Free + paid | no offline translation found (C, I) |
| | Microsoft Translator | Alive; multi-device conversation retired | Free | offline packs for text, camera, phrasebook (C, I) |
| | iTranslate | Alive | Freemium, about $99.99/yr | billing complaints (C, H) |
| | **SayHi** | **Likely discontinued** (forum posts only, LOW) | n/a | (C) |
| | Papago | Alive | Free | (C) |
| Finance | TravelSpend | Alive | Free + Premium $4.99 / $24.99 / $59.99 lifetime | account status NOT VERIFIED (D) |
| | Splitwise | Alive | Free (4 expenses/day) + Pro about $39.99/yr | conversion is Pro; ads (D, I) |
| | Tricount | Alive (bunq) | Free, "no ads, no limits" (vendor); export removed | (D) |
| | Settle Up | Alive | Free with ads; Premium $3.99/mo | (D) |
| | XE Currency | Alive | Free | now money-transfer focused (D) |
| | Wise | Alive | Free app, fees | bank-style account, not comparable (D) |
| Discovery | Tripadvisor | Alive | Free | 4.8 (284K UK); offline claim is from 2014, NOT VERIFIED now (E) |
| | Airbnb | Alive | Free | Trips view "available offline" (E) |
| | Booking.com | Alive | Free | 4.8 (2.3M); offline NOT VERIFIED (E) |
| | Skyscanner | Alive | Free with ads | saved flights need account (E) |
| | PackPoint | Alive | Free + Premium $2.99 | offline not mentioned (E) |
| | Flighty | Alive, **Apple only** | Free + Pro $59.99/yr, $299 lifetime | store and site prices conflict (E) |

## Emerging, open-source and specialised alternatives found
TREK (self-hosted offline PWA, AGPL), TRIP (self-hosted, no telemetry), Avventura (offline-first, unverified), Folio Wallet, mTrip, Aviate (Android flight tracker, 2026), Sherpa and IATA Timatic (entry requirements), QuickHelp, SOS Global, TripWhistle (offline emergency numbers), Spliit and Cospend (open-source expense splitting), Mapy.com, Magic Earth, Firefox Translations / Bergamot (on-device translation), Apple Translate. Source files: A to E.

## Design benchmarks (not competitors)
Apple Wallet, Apple Weather, Airbnb, WhatsApp, Google Photos, Things 3, Notion, Duolingo, Headspace, Revolut, Uber, Linear: principles in `research/F-design-benchmarks.md`; see `06`.

## Coverage statement
The brief asked for at least 30 relevant competitors: 34 direct products plus 12 design benchmarks and about 18 alternatives were researched at documentation level. The depth is uneven: for each app the store snapshot and price are usually verified, offline and account details often are not, and user reviews exist for only 15 apps (see `05`).
