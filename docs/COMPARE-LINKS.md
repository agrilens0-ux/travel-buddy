# Flights and hotels (Compare), Layer 1: links

Page key `Compare` (title "Flights and hotels"). Opens from the Trip dashboard tile, the Trip list, "Hotels in ..." / "Flights to ..." on a Place, and "Compare flights and hotels" on a Trip planner result. Explore keeps its five sub-tabs.

## Layers
1. Deep links with the search typed in (this layer). Opened only by a tap, one at a time, with `ACTION_VIEW` (no Custom Tabs dependency, so the default browser). No network call, no prices shown.
2. Live prices read inside the app (later engine). Plug-in points below.
3. Optional official cached prices (later).

## Code
- `logic/compare/CompareModels.kt`: `CompareQuery` (the one query every layer reads), `Airport`, `City`, `PlaceLink`, `CompareData`, `CompareFlags.LIVE_PRICES`.
- `logic/compare/CompareSearch.kt`: airport and city search (accent folding, aliases, ranking: code, city, other name, airport name, words; India first).
- `logic/compare/CompareLinks.kt`: `validate`, `buildLinks(kind, query, sites, today)`, placeholders, `isSafeUrl`.
- `logic/compare/ComparePrefill.kt`: active trip, Plan flight items, Place and Planner entry points, history rule (last 5).
- `data/CompareStore.kt`: last 5 searches (`tm_compare`, key `recent`; in the backup whitelist and the wipe list; the decoy gets an in-memory copy) and the asset loaders.
- `ui/CompareScreen.kt`, `ui/CompareState.kt` (`CompareForm`/`CompareHolder` keep the form for the app process, `CompareBus` hand-off, `CompareLiveSlot`).
- Assets `assets/compare/`: `airports.json` (rows: iata, name, city, country, cc, rank 0-4, aliases), `cities.json` (name, area, country, cc, aliases, population in thousands), `places.json` (the 102 Places -> hotel text and airport), `sites.json` (name, group, prefilled, url, urlRet, note; lists flights, hotels, flightsBackup, hotelsBackup).
- Data is rebuilt by `docs/compare/tools/build_compare_data.py` (needs the COMPARE reference project's airports.json and places.json; nothing is downloaded).

## Placeholders
Flights: FROM TO FROM_L TO_L FROM_CC TO_CC INTL INTL_YN DEP DEP_DDMMYYYY DEP_YYMMDD DEP_DDMM DEP_DMY DEP_DMY_DASH DEP_YYYYMMDD DEP_MDY ADULTS and the same RET_* ones (only in `urlRet`). Hotels: DEST DEST_SHORT DEST_KAYAK DEST_SLUG IN OUT IN_LONG OUT_LONG NIGHTS ADULTS. Text values are percent-encoded (space is %20). A unit test checks every template uses only these names.

## Honesty
The page never shows a price and never says "best price". A row says "opens the search for you" (the link carries the search), "opens the outbound flight; add the return on the site" (round trip, site has no return link) or "opens the home page: type your trip".

## Site templates: how far they were checked
The templates come from the COMPARE project's `sites.json`. On 2026-12-03 a web check could only confirm that the home pages of Vio, Gotogate, Via.com, Almosafer, HappyFares, Expedia and Air India Express are up; bot-blocking made deep-link formats impossible to confirm. Treebo was changed to a home page link (its query format was not found). Not confirmed, to test by hand on a phone: EaseMyTrip, Wego, Agoda flights, Jetcost, Opodo and eDreams (older `#results/...` link style), HappyFares (no `?`), Yatra (the path is the domestic one), ixigo hotel slugs (Kayak and Momondo hotels redirected a name-only link to the hotels start page on the emulator, so they open the start page). A link that fails still opens the right site.

## Extension points for Layer 2 (live prices)
- Turn on `CompareFlags.LIVE_PRICES`; the "Live prices" card appears above "Open on websites".
- Set `CompareLiveSlot.content = { query -> ... }` (a `@Composable (CompareQuery) -> Unit`) from app start. It is called only when the form is valid. `CompareHolder.get(decoy).query` is the current query anywhere else.
- Validate with `CompareLinks.validate`, reuse `CompareLinks.flightVars/hotelVars` for site-specific URLs, `CompareStore.sites(ctx)` for the site list (a `prefilled` site with a template is a candidate for reading).

## Layer 2 is built
See `docs/COMPARE-LIVE.md` (how it works, limits, how to fix a parser) and `docs/compare/LIVE-TEST-LOG.md` (real runs). `CompareFlags.LIVE_PRICES` is now true and `CompareLiveSlot.content` is set in `TravelMateApp`.

## iPhone
The same page exists on iPhone (Trip > Flights and hotels, also from Home and a Place, and from the Trip planner): `ios/TravelMate/CompareView.swift`, logic in `ios/TravelMateCore/Sources/TravelMateCore/Compare/` (`CompareLinks`, `CompareSearch`, `ComparePrefill`), data from the same `assets/compare` files. The link tests are the same as Android's (`CompareLinksTests.swift`). Links open in Safari only when tapped, one at a time.
