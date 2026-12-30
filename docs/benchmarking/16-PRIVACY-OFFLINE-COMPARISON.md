# 16. Privacy and offline superiority audit

## Part 1. Travel Buddy privacy claims: verified or not
Verification source: the code, the manifest, the dependency audit (`docs/audit/03a-SECURITY.md`, `03b-PRIVACY.md`) and today's design work. No independent security audit, no network capture of a running release build, and no real-phone test has been done.

| Claim | Status | Evidence |
|---|---|---|
| No mandatory account | VERIFIED (code, Welcome screen: name only, Skip allowed) | Welcome and Settings |
| No advertisements | VERIFIED (no ad SDK in dependencies) | `docs/audit/02b` dependency review |
| No analytics or tracking SDK | VERIFIED in code and dependency list; **not** verified by traffic capture | `03b` |
| No proprietary backend | VERIFIED by architecture (public services only: exchange rates, weather, map and place data, route server, language and map downloads) | `03b`, manifest comments |
| Nothing sent until a button is pressed | Design rule; code reviewed in the audit; **not** packet-captured | `03b` |
| Encrypted local storage | VERIFIED (SQLCipher 4.19.1 AES-256 for the database; notes, conversations, trips and plans sealed with AES-256-GCM; key forgotten on wipe) | `data/TextVault.kt`, unit tests |
| Permission minimisation | VERIFIED for location (foreground only, no background location permission); microphone and camera asked on use | manifest |
| User-controlled location sharing | VERIFIED: "Text my position" opens the messaging app, "Keep my trail" is user-started and ends itself, nothing automatic | code |
| Encrypted backups | VERIFIED (password-protected file) | Backup and security |
| Local group expense sync | VERIFIED (Nearby: Bluetooth and Wi-Fi, encrypted, no internet) | code and earlier emulator tests of the file format; **real-phone sync never tested** |
| Optional cloud AI | VERIFIED: off by default, user's own key, key stored encrypted | AI settings |
| Data portability | PARTIAL: encrypted backup and trip file; no CSV for most data | doc 03 rows |
| Complete user-controlled deletion | VERIFIED: Erase all data removes the database, notes, saved places, map areas and trails; the PIN setting and look settings stay by design | `WipeList`, `WipeCoverageTest` |
| Published privacy policy | NOT DONE: draft only, waiting for the owner | `docs/PRIVACY-POLICY-DRAFT.md` |

## Part 2. What competitors disclose (documentation, never traffic-tested)
| App | Account | Ads | Trackers (third-party static scan 2023 to 2024, MEDIUM-LOW) | Store label summary |
|---|---|---|---|---|
| Organic Maps | No | No | 0 | "No data collected" (App Store) |
| Google Translate | Not required to translate (NOT VERIFIED officially) | No | 0 | NOT VERIFIED |
| Google Maps | Optional | No | 1 | Extensive linked data (App Store) |
| Splitwise | Yes (cloud accounts) | Yes (free tier) | 2 | |
| TripIt | Yes in practice | No | 6 | contact info and user ID linked |
| Wanderlog | NOT VERIFIED | No | 12 | contact info and user ID linked |
| MAPS.ME | NOT VERIFIED | Yes | NOT VERIFIED | Ads, linked data |
| Tricount | Not required to try (DOC) | "No ads" (vendor) | NOT VERIFIED | |
| Skyscanner | Needed for saved flights and alerts | Yes ("Advertising" on listing) | NOT VERIFIED | |
Sources: research B, C, D, E, I.

**Reading:** Travel Buddy is in the same privacy class as Organic Maps and offline Google Translate (no account, no tracker), and better than the cloud-account apps (TripIt, Splitwise, Wanderlog) **on the dimensions measured**. The claim "more private than every competitor" is not supported: Organic Maps is a strong peer, and no traffic captures exist for anyone.

## Part 3. Offline classification of Travel Buddy features
| Class | Features |
|---|---|
| Works completely offline (data on the phone) | Expenses and budgets, notes, documents, packing, plan and reminders, SOS numbers, medical card, Show this to a local, Compass, Take me back (GPS), country essentials, converter, time tools, hand-written phrasebook (10 languages), Home, search, backup |
| Needs a one-time download, then offline | Translation language packs, speech models, camera text packs (Google Play services), offline map areas, saved routes (planned on Wi-Fi), exchange rates (fresh until the next update) |
| Partly offline | Nearby places (list saved, refresh online), weather (cached), group sync (Nearby, same place), Maps (saved areas only) |
| Needs internet | Place and route search for new areas, flight and hotel price comparison, AI guide, exchange-rate refresh, place photos beyond the bundled set |
| Depends on a third-party service | Map tiles and routing, exchange rates, weather (Open-Meteo, commercial-licence question open), Google speech (optional), Overpass or place data, optional AI provider |

## Part 4. Offline user experience compared (documentation only)
- **Google Maps:** offline navigation only if the whole route is inside a downloaded map; no walking, transit or cycling offline; maps expire (research I, official support page). Travel Buddy's Take me back and saved routes are narrower but never expire.
- **Organic Maps and OsmAnd:** full offline routing (DOC). Better than Travel Buddy for planning a new route with no signal.
- **Apple Maps:** offline maps in select areas, not synced across devices (support page dated 2025-12-15).
- **Google Translate:** free offline packs, size "small" (no figure published), camera offline "may be able", conversation offline not stated.
- **Microsoft Translator:** offline packs for text, camera and phrasebook; voice needs a connection.
- **TripIt:** itinerary viewable offline (DOC). **Wanderlog:** contradictory sources. **Airbnb:** Trips view offline (listing).
- **Travel Buddy differences:** the whole app (money, documents, safety cards, notes) is designed to run with no signal, not only maps or translation. That breadth is the verified differentiator.

## Part 5. Honest limits
Real-phone airplane-mode testing is still pending for most features; an offline cold-start benchmark is in the procedure of `15` but not run; third-party tracker counts are static scans.
