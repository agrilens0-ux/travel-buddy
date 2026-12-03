# Flights and hotels, Layer 2: live prices read inside the app

Private audience only (the client and people given the APK). The app opens a few travel websites in an off-screen WebView on the phone, reads the page text, turns it into rows and merges them. Nothing is sent to us. Built on the spike (`docs/compare/SPIKE-REPORT.md`) and the COMPARE reference project (`docs/PORTING.md`). Real outcomes of the first runs: `docs/compare/LIVE-TEST-LOG.md`.

## What the traveller sees
Compare page, "Live prices" card (decoy mode never shows it): a gold "Compare prices" button. First use shows a plain-words consent (reads the websites on this phone, nothing is sent to us, some sites may refuse, 15 to 30 MB, Wi-Fi recommended, "Use mobile data" switch, default Wi-Fi only). While it runs: progress bar, seconds, one row per site (reading, ok N rows, no prices and why, blocked, skipped with reason, paused) and Cancel. Results as each site finishes, merged and re-sorted live: sort chips (Cheapest, Fastest, Best mix / Cheapest, Top rated), filters (non-stop, hide separate tickets, departure band, airline / hotels only, found on 2+ sites, minimum stars when a source gives stars), per row "Open <site>" buttons that open the matching Layer 1 link. "Incomplete results" warning when fewer than 4 flight or 2 hotel sources answered. "Search again" ignores the 30 minute results. "Sources and Wi-Fi" sheet: each source on/off (saved), mobile data, "tell me when done" (generic notification, background only), per-site state ("asked 2 of 3 times this hour", "paused for about N min") and a link button. Home and the Trip page show a "Comparing prices, 3 of 5" chip while a search runs; it opens the Compare page. Text always says prices were read from the websites a moment before the shown time and may differ at checkout; never "best price" or "guaranteed".

Flights are always read for ONE adult, one way, outbound leg only (a return date is ignored for the live prices and the page says so); hotels use the guests and nights typed.

## Code (package `com.travelmate.app.compare`)
- `parsers/FlightParsers.kt`, `HotelParsers.kt`: pure Kotlin, page text lines to rows. Google Flights, Skiplagged (hidden-city cards left out), Booking.com Flights, HappyFares, Trip.com; OYO, FabHotels, Treebo, Booking.com, Airbnb. `Rows.kt` (rows, `Txt` helpers: airline and hotel keys, rupees). `Merge.kt`: the merge, sorts, filters and price check of COMPARE (identical rules). `Guards.kt`: sanity checks (minimum rows, destination on the page, INR price ranges, "no results" and robot-page detection, foreign currency is never mixed in: a page in USD is shown as "prices are in USD, not rupees: not shown", and the page classifier).
- `Sources.kt`: the sources, applicability (HappyFares domestic only; OYO, FabHotels, Treebo India only), search URLs, cache key. `LiveSettings.kt` (consent, mobile data, source switches, notify; file `tm_compare_live`, in the backup except the consent, in the wipe list). `Politeness.kt` (3 requests per site per hour, 30 minute pause after a block, 1.5 s between starts; persisted in `tm_compare_polite`, kept on a wipe on purpose).
- `SiteReader.kt` (off-screen WebView, desktop user agent, private session each time, no images, fonts, media or ad scripts, polls `innerText` every 500 ms, scrolls and clicks "load more"), `SearchManager.kt` (application-scoped, own scope, StateFlow, 2 sites at once, 40 s per site, 60 s per search, results saved after every site in `files/compare_live/last.json`, 30 minute cache, cancel only by the user), `KeepAliveService.kt` (foreground service `dataSync`, notification through `PrivateNotif`, generic text; started from the visible app, stopped when the search ends, a refusal by Android is ignored: the search still runs while the app is open), `LiveState.kt` (state and saved form).
- `ui/CompareLiveUi.kt`: the card, dialogs and the chip. Plugged in through `CompareLiveSlot` (set in `TravelMateApp`) and `CompareFlags.LIVE_PRICES = true`.

## Rules that must not change
No evasion: no fingerprint changes, proxies or captcha help. A site that shows a robot or block page is left alone for 30 minutes (persisted) and the UI says "blocked: open the link instead" with a button to its Layer 1 link; no retry after a block. The only retry is ONE for an empty Booking.com page. Never more than 3 requests per site per hour per phone. Sites are opened only inside a search the user started.

## Limits
- One address asked often gets refused: the 3 per hour rule means a 4th search within the hour shows "cooling down" for the sites that were used 3 times. That is on purpose.
- Page formats change without notice. The fallback is always the Layer 1 link. Soft refusals (empty page, another city) are caught by the guards, not shown as prices.
- Airbnb is off by default (homes, not hotels). Google Hotels, eDreams and Cleartrip are not live sources.
- Data per search: flights about 16 MB (all five sites), hotels about 9 MB (measured, see the log).

## How to fix a broken parser
1. Reproduce on a debug build: every read keeps its page text in `files/compare_live/debug_<id>.txt` (debug builds only: `adb shell run-as com.travelbuddy.app cat files/compare_live/debug_gf.txt`). Ids: gf, sk, bkf, hf, trip, oyo, fab, treebo, bk, abb.
2. Copy that text to `app/src/test/resources/compare/pages/<site>-<route>.txt` and add a test in `CompareRealPagesTest.kt` with the rows you expect (check them by eye against the text).
3. Fix the parser until the test and the shared COMPARE fixtures (`CompareSharedFixturesTest`) pass.
4. If the same fix is needed in the COMPARE project, make it there first and keep both fixtures in step (PORTING.md).
