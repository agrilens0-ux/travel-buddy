# Flights and hotels, Layer 2: live prices read inside the app

Private audience only (the client and people given the APK). The app opens a few travel websites in an off-screen WebView on the phone, reads the page text, turns it into rows and merges them. Nothing is sent to us. Built on the spike (`docs/compare/SPIKE-REPORT.md`) and the COMPARE reference project (`docs/PORTING.md`). Real outcomes of the first runs: `docs/compare/LIVE-TEST-LOG.md`.

## What the traveller sees
Compare page, "Live prices" card (decoy mode never shows it): a gold "Compare prices" button. First use shows a plain-words consent (reads the websites on this phone, nothing is sent to us, some sites may refuse, 15 to 30 MB, Wi-Fi recommended, "Use mobile data" switch, default Wi-Fi only). While it runs: progress bar, seconds, one row per site (reading, ok N rows, no prices and why, blocked, skipped with reason, paused) and Cancel. Results as each site finishes, merged and re-sorted live: sort chips (Cheapest, Fastest, Best mix / Cheapest, Top rated), filters (non-stop, hide separate tickets, departure band, airline / hotels only, found on 2+ sites, minimum stars when a source gives stars), per row "Open <site>" buttons that open the matching Layer 1 link. "Incomplete results" warning when fewer than 4 flight or 2 hotel sources answered. "Search again" ignores the 30 minute results. "Sources and Wi-Fi" sheet: each source on/off (saved), mobile data, "tell me when done" (generic notification, background only), per-site state ("asked 2 of 3 times this hour", "paused for about N min") and a link button. Home and the Trip page show a "Comparing prices, 3 of 5" chip while a search runs; it opens the Compare page. Text always says prices were read from the websites a moment before the shown time and may differ at checkout; never "best price" or "guaranteed".

Flights are always read for ONE adult, one way, outbound leg only (a return date is ignored for the live prices and the page says so); hotels use the guests and nights typed.

## Code (package `com.travelmate.app.compare`)
- `parsers/FlightParsers.kt`, `HotelParsers.kt`: pure Kotlin, page text lines to rows. Google Flights, Skiplagged (hidden-city cards left out), Booking.com Flights, HappyFares, Trip.com, Cleartrip, eDreams; Google Hotels (rupee amounts only); OYO, FabHotels, Treebo, Booking.com, Airbnb. `Rows.kt` (rows, `Txt` helpers: airline and hotel keys, rupees). `Merge.kt`: the merge, sorts, filters and price check of COMPARE (identical rules). `Guards.kt`: sanity checks (minimum rows, destination on the page, INR price ranges, "no results" and robot-page detection, foreign currency is never mixed in: a page in USD is shown as "prices are in USD, not rupees: not shown", and the page classifier).
- `Sources.kt`: the sources, applicability (HappyFares domestic only; OYO, FabHotels, Treebo India only), search URLs, cache key. `LiveSettings.kt` (consent, mobile data, source switches, notify; file `tm_compare_live`, in the backup except the consent, in the wipe list). `Politeness.kt` (3 requests per site per hour, 30 minute pause after a block, 1.5 s between starts; persisted in `tm_compare_polite`, kept on a wipe on purpose).
- `SiteReader.kt` (off-screen WebView, desktop user agent, private session each time, no images, fonts, media or ad scripts, polls `innerText` every 500 ms, scrolls and clicks "load more"), `SearchManager.kt` (application-scoped, own scope, StateFlow, 2 sites at once (3 at once was tried: Booking.com Flights came back empty 2 of 2 times), 40 s per site, 60 s per search for the light sites plus 30 s when a heavy one (`late`) is in the list; heavy sites run after the light ones, results saved after every site in `files/compare_live/last.json`, 30 minute cache, cancel only by the user), `KeepAliveService.kt` (foreground service `dataSync`, notification through `PrivateNotif`, generic text; started from the visible app, stopped when the search ends, a refusal by Android is ignored: the search still runs while the app is open), `LiveState.kt` (state and saved form).
- `ui/CompareLiveUi.kt`: the card, dialogs and the chip. Plugged in through `CompareLiveSlot` (set in `TravelMateApp`) and `CompareFlags.LIVE_PRICES = true`.

## Rules that must not change
No evasion: no fingerprint changes, proxies or captcha help. A site that shows a robot or block page is left alone for 30 minutes (persisted) and the UI says "blocked: open the link instead" with a button to its Layer 1 link; no retry after a block. The only retry is ONE for an empty Booking.com page. Never more than 3 requests per site per hour per phone. Sites are opened only inside a search the user started.

## Limits
- One address asked often gets refused: the 3 per hour rule means a 4th search within the hour shows "cooling down" for the sites that were used 3 times. That is on purpose.
- Page formats change without notice. The fallback is always the Layer 1 link. Soft refusals (empty page, another city) are caught by the guards, not shown as prices.
- Airbnb, eDreams, Cleartrip and Google Hotels are OFF by default (switch on in Sources). Reasons below.
- Data per search: flights about 16 MB (all five sites), hotels about 9 MB (measured, see the log).

## How to fix a broken parser
1. Reproduce on a debug build: every read keeps its page text in `files/compare_live/debug_<id>.txt` (debug builds only: `adb shell run-as com.travelbuddy.app cat files/compare_live/debug_gf.txt`). Ids: gf, sk, bkf, hf, trip, ct, ed, oyo, fab, treebo, bk, gh, abb. Debug builds also have `DebugCompareReceiver` (src/debug): `adb shell "am broadcast -n com.travelbuddy.app/com.travelmate.app.compare.DebugCompareReceiver -a com.travelmate.app.DEBUG_COMPARE --es kind flights --es from BOM --es to DEL --es dep 2026-12-23 --es only ed,ct"` starts a search without the screens (hotels: `--es kind hotels --es dest Goa --es destFull 'Goa, India' --es in D --es out D`); it switches consent and mobile data on and the sources not in `only` off. Use it for live checks, and mind the 3 per hour rule.
2. Copy that text to `app/src/test/resources/compare/pages/<site>-<route>.txt` and add a test in `CompareRealPagesTest.kt` with the rows you expect (check them by eye against the text).
3. Fix the parser until the test and the shared COMPARE fixtures (`CompareSharedFixturesTest`) pass.
4. If the same fix is needed in the COMPARE project, make it there first and keep both fixtures in step (PORTING.md).

## One-time unlock (sites that show a robot check)
Some sites show the hidden reader a robot check. The traveller can unlock such a site ONCE: the row says "Unlock" (or "Unlock again"), which opens a VISIBLE in-app browser (a dialog, `ui/UnlockScreen.kt`) with the search filled in. The traveller passes the site's check himself like on any phone, waits for prices and taps Done. The app keeps that site's own cookies (`compare/UnlockStore.kt`, file `tm_compare_unlock`) and re-reads only that site at once (`SearchManager.afterUnlock`); later searches read it by themselves like the other sources, with the kept cookies put back into the hidden WebView (`SiteReader`, only for sites in `UnlockSites`).

Rules: the app never clicks, solves or hides a check; the visible browser uses the same user agent as the hidden reader (a pass belongs to the browser that earned it) and the app does nothing else to it. Cookies are only read and given back for the site's own domains (`UnlockSite.owns`, tested), never for another site or a third party. The file is in the erase-all list (`WipeList.prefs`), not in the backup (BackupSettings is a whitelist; Android backup is off). Decoy mode has no live card, so it never reaches this. Politeness is unchanged (3 requests per site per hour, 30 minute pause after a block, no retry); the only exception is that Done lifts the pause of THAT site (a person just passed its check), and a new block starts a new pause. A site that refuses the kept pass is marked and the row says "Unlock again"; other sites carry on. Sources sheet: per site "Unlocked N days ago" / "Needs a one-time unlock" / "Unlock expired", an Unlock button and "Forget unlock" (which also switches the site off). Sites that need an unlock are OFF by default, so a site nobody unlocked is never asked. A search cannot start while the unlock browser is open (the cookie jar is shared by all WebViews).

Limits: only cookies are kept (not localStorage; the shared WebView storage is wiped as before). A pass can stop working at any time (the site decides).

### What was measured (2026-12-03, ONE emulator, Android 16 / WebView 134, home broadband in India; debug lab `UnlockLabActivity`, not in release builds)
Method: one hidden read without unlock (control), then the visible browser, Done, one hidden read with the kept cookies. Reads obey Politeness. The emulator cannot pass a human captcha, so "needs a person" means untested.

| Site | Hidden read without unlock | Visible browser | Hidden read after unlock | Verdict |
|---|---|---|---|---|
| Kayak | 56 prices, NOT blocked (control read 1 minute after) | loaded results, no check | 56 prices | unlock not needed on this day; parser written and tested (50 cards) |
| Momondo | 56 prices, not blocked | not tested | not needed | parser (same engine) |
| Yatra | empty page (0 chars) | Akamai "Challenge Validation" with a countdown passed by itself after about 20 s, then results | page with prices strip, 78 prices, but no flight cards in the hidden desktop layout within 12 s | unlock works and is what made the page appear; cards not parsed, no parser |
| ixigo | HTTP 403 "too many requests" | results loaded | still HTTP 403 with the kept cookies | cookies alone do not carry the pass: unlock FAILED for the hidden reader |
| Skyscanner | "Are you a person or a robot?" | "Press and hold" captcha | not tested | needs a real person: UNVERIFIED |
| EaseMyTrip | "Oops no flights found" (not a robot page) | same, spinner | not tested | template/route problem, not verified |
| Goibibo | empty | HTTP 504 | not tested | site error, not verified |
| MakeMyTrip, Cleartrip, Google Hotels | not blocked on this day (197, 27, 19 prices) | not needed | not needed | no unlock needed that day; no parser added here (Cleartrip and Google Hotels belong to the other branch) |
| Agoda | page without prices (form) | not tested | not tested | needs the form to be driven: not supported |

How long a pass lasts: see the end of this section (filled in from the 30 and 60 minute re-reads).

## Sources added on 2026-12-03 (all read on the emulator by the app itself, desktop user agent, home broadband in India, no block page seen)
Tested live = a search started through the app (debug receiver), page text saved as a test fixture, parser unit-tested on it. The emulator is not a phone; the phone's address may be treated differently.

| Source | Kind | Default | Data | Live result | Notes |
|---|---|---|---|---|---|
| eDreams | flights | off | about 15 MB | OK in 3 of 3 tries: BOM-DEL 28 rows (twice), DEL-GOI 14 rows; 18 to 38 s (the slow one ran next to other sites) | Heavy, read last. Prices were 25 to 35% above the other sites in the spike, so it rarely wins; it lists nearby airports as cards (BOM to HDO): only the asked airport pair is kept. "Per passenger" price, taxes and fees not verified as included. |
| Cleartrip | flights | off | about 4 MB | Not reliable: 0 of 3 gave 2 or more usable rows (BOM-DEL twice, DEL-GOI once: the page showed one card, or stayed empty, then called "too few"/"empty page"). The spike saw a full list in 3 of 6 reads. | Two layouts seen (with and without city lines); both parsed from saved text; the full-list layout comes from the spike's read, the live pages are saved as `-sparse` fixtures that must be called "too few". Cards from other airports are dropped. |
| Google Hotels | hotels | off | about 2 MB (measured 2.2 MB) | Page read in 3 of 3 tries (Goa, Mumbai, Jaipur): INR prices, 16 to 18 hotel cards. Rows from the final parser: see the unit tests on the Goa and Mumbai texts (18 rows for Goa). | Nightly price in rupees as Google shows it (taxes not stated; per-night is Google's default but was not checked against another site). The sponsored block at the top is advertising and is not read. If Google answers in dollars or with no results, nothing is shown (guards). |

Not added: Agoda (spike 0 of 6, the search link is not honoured), Accor (3 of 6, never verified as real results), Kayak family, ixigo, Skyscanner, MakeMyTrip and others (blocked or form only in the spike). No site was retried after a block; none blocked in these runs.

Time: all seven flight sources at once (2 at a time) were not timed in the final setup; with 3 at once the seven took 84 s on the emulator and three light sites failed, so it went back to 2. Light five alone at 3 at once: 46 s.
