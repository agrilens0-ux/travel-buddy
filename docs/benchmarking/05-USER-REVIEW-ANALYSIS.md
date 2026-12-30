# 05. User complaint and praise analysis

## What was sampled (and what was not)
**522 reviews read in total** (208 for planners and finance apps, 314 for maps, translation and discovery apps), 2026-12-30, US storefront, recent reviews. Sources: Apple App Store review feed (TripIt 50, Splitwise 50, Lambus 5; the feed returned zero entries for the other apps), Apple listing snippets (86, chosen by Apple, no star ratings), Trustpilot pages (248 with stars). Reddit and Google Play could not be read. Review text was summarised by the fetch tool, so counts are approximate and some are marked `~`. Raw data: `research/G-reviews-planners-finance.md`, `research/H-reviews-maps-translate-discovery.md`.

**These samples are small, recent, partly company-level (Booking, Airbnb, Tripadvisor Trustpilot pages are about the company, not the app) and skew negative (Trustpilot). They are not representative of any app's users or of the market. Treat them as signals to test, not as findings.**

## Recurring complaint themes (counts within the samples)
| Theme | Where it appeared | Count and sample | Affected traveller profiles | Does Travel Buddy have it? |
|---|---|---|---|---|
| Free-tier limit and paywall | Splitwise 14 of 50 (App Store) and 14 of 23 (Trustpilot); Wanderlog 6 of 20 (price, forced trials) | strongest theme in the planner and finance sample | frequent travellers, groups | **No.** Everything is free; the owner's sustainability is the open question |
| Billing surprises (trial turns into a yearly charge, hard to cancel) | iTranslate 17, DeepL 15, MAPS.ME 18 in the 228 Trustpilot reviews (all "SUBSCRIPTION/PRICE" 47 of 228 in maps and translation) | strongest theme in the maps and translation sample | everyone | **No** (no purchases) |
| Paid map download limits, Pro tied to one device | MAPS.ME | several Trustpilot reviews | offline users | **No** |
| Accuracy of information | Citymapper 12, HERE 7 (car-related), TripIt 2 to 4, Wanderlog 4 | about 25 of 314 | all | **Possible**: Travel Buddy shows country facts and phrases that could be wrong; mitigation is sources and dates, but native-speaker review of the phrases is still pending |
| Translation quality | Google Translate 12, DeepL 6, iTranslate 5 | 23 of 314 | communicators | **Unverified**: translation quality was never evaluated; Travel Buddy depends on the same class of engines |
| Slow, crash or black screen | TripIt App Store 10 of 50 (6 of 50 mention a December 2026 update leaving a black screen) | notable but a single release event | all | **Unknown**: no crash data from real users yet; one idle low-memory exit was fixed |
| Login friction (password, email verification) | TripIt Trustpilot 6 of 20 | | | **No** (no accounts) |
| Navigation confusing | Splitwise 6 of 50, Apple Maps, OsmAnd 2 | about 3 to 12 per app | new users | **Partly**: see `07` and `08` (More menu, second tab row) |
| Cluttered or outdated look | TripIt 3 of 50, Google Translate, MAPS.ME, Organic Maps | 3 of 314 listing snippets | | **Was true on Home**; improved in round 1 of the redesign, not re-tested with users |
| Hidden features | Lambus 2 of 5, Organic Maps, Skyscanner | 2 of 314 | | **Yes** (14 pages behind a text link; 12 pages not searchable) |
| Too many steps | Apple Maps, Papago, PackPoint | 3 of 314 | | Partly (settlements behind More: 4 taps) |
| Ads | Splitwise 1 to 2, Apple Maps, DeepL, MAPS.ME | 4 of 314 | | **No** |
| Offline fails | OsmAnd, iTranslate | 2 of 314 | travellers abroad | **Unknown** until real-phone offline tests |
| Battery | Citymapper 1 | 1 of 314 | | Unknown (not measured) |
| Permissions, privacy | CoMaps (background location), Apple Maps, Flighty | about 3 to 4 | privacy-conscious | **No background location permission**; foreground services are user-started |
| Data loss and sync | TripIt 1 to 2, PackPoint, MAPS.ME | 3 to 5 | | Unknown; backup and restore tested earlier on emulator |

## Recurring praise (what users value)
- **Offline maps that work without data and no ads**: Organic Maps, CoMaps, MAPS.ME, HERE, OsmAnd: 11 mentions in 86 listing snippets. This is the closest thing to Travel Buddy's promise and is where it will be compared.
- **Simplicity**: TripIt about 20 of 50, Polarsteps about 9 of 23, Splitwise about 18 of 50, Tricount 7 of 17, Skyscanner 7 on Trustpilot. Users reward apps that do one thing quickly.
- **Free and ad-free**: Tricount 3 of 17, Organic Maps, Microsoft Translator.
- **Design**: Polarsteps 3 of 23, Lambus 2 of 5, Flighty, Citymapper (small counts).

## What this means for Travel Buddy
1. The market's loudest pain is **money surprises** (paywalls, limits, trials). Travel Buddy's "free, no account, no ads" is a real wedge, but the claim must stay honest: optional own-key AI, and the owner must plan for sustainability.
2. Praise for **offline maps and "no ads"** shows the audience Travel Buddy is closest to is the OSM-map crowd, who also expect offline **routing** (a verified Travel Buddy gap: new routes need a server).
3. **Simplicity is rewarded** and clutter is punished: the redesign direction (Home restructure, fewer hidden pages) matches the evidence, but no test with Travel Buddy users exists yet.
4. **Accuracy and translation quality** are the quiet risk: they decide trust, and Travel Buddy has not measured either. A test set (50 phrases per language, native reviewer) is recommended.
5. Do not treat the TripIt December 2026 update crashes as a general trend; it is one release in one sample.
