# Live test log: price comparison inside the Android app

Date 2026-12-03. Debug build of branch `android/compare-live`, emulator `tm_live` (x86_64, Android 16, WebView 134, created for this test, deleted afterwards), real internet over the PC's home broadband in India (the same address as the spike), Wi-Fi network on the emulator. Not a real phone, not mobile data. Device clock 07:43 to 08:30 (IST). All requests below were made by the app itself through its search flow and counted by its politeness rule (3 per site per hour): I did not clear app data to reset the counters.

## Searches run (and what each site returned)

| Time | Search | Site | Result |
|---|---|---|---|
| 07:46 | Flights BOM-DEL one way 24 Dec | Google Flights | ok, 52 rows, 3.8 s |
| | | Booking.com Flights | ok, 15 rows, 13.7 s |
| | | Skiplagged | ok, 51 rows (after 3 scrolls), 20.7 s |
| | | HappyFares | ok, 10 rows, 4.8 s |
| | | Trip.com | ok, 3 rows (first version also read an app-banner line "Download" as an airline: fixed), 13.5 s |
| 07:52 | Hotels Goa 24 to 27 Dec (3 nights, 2 guests), run while the user changed tabs, rotated twice and pressed Home | FabHotels | ok, 4 rows, 5.2 s |
| | | OYO | ok, 20 rows, 6.9 s |
| | | Treebo | ok, 13 rows, 9.0 s |
| | | Booking.com | ok, 15 rows, 10.5 s |
| 08:00 | Hotels Goa again ("Search again") and Cancel after 3 s | FabHotels, OYO | started, cancelled by the user (what was read before stays; first version lost the old list when cancelled early: fixed so the earlier results come back) |
| 08:02 | Hotels Goa again | all four | ok (same row counts) |
| 08:03 | Hotels Goa again (4th for OYO and FabHotels in the hour) | OYO, FabHotels | not asked: "paused: cooling down for about 50 min (3 searches an hour per site)" with an "Open link" button; Treebo and Booking.com ran |
| 08:11 | Flights DEL-GOI one way 24 Dec, font scale 1.3 | Google Flights 16 rows (8.7 s), Skiplagged 13 rows (16.4 s), Booking.com Flights 15 rows (12.3 s), Trip.com ok (15.1 s) | ok |
| | | HappyFares | page loaded (97 flights found, 24 s) but 0 rows: this route's cards are connecting flights (an extra line between flight code and time, "1 change") and the first parser did not know them. The app said "no prices: no prices could be read (the page may have changed)" with an Open link button: the honest message worked. Fixed, page text saved as a fixture |
| 08:19 | Flights DEL-GOI again (3rd per site) after the fixes | all five | ok: Google 14, Skiplagged 51, Booking.com Flights 15, HappyFares 6, Trip.com 3 rows; airline names clean ("Air India", "IndiGo", ...) |
| 08:29 | Hotels Jaipur 24 to 27 Dec with Airbnb switched on | OYO, FabHotels, Treebo, Booking.com | paused (3 of 3 used that hour): screen said so, no hang, no crash |
| | | Airbnb | ok, 20 rows, 6.8 s, 5.4 MB (this read showed the list summary `Flat in X, ₹N` only, no "for 3 nights" text; the app treats ₹N as the total for the stay as the spike's full cards did: not proven for this page form) |

No site showed a robot or block page in these runs, so the live "blocked" status itself was not seen (it is unit-tested with the real block texts of the spike; the paused-after-refusal screen is the same as the rate-limit pause shown above). The first full flight search merged 5 sources into rows per airline with "Cheapest on: HappyFares ₹..., Booking.com Flights ₹..." and one Open button per site (screenshots).

## Data, time and memory per search (measured)
- Flights, 5 sites at 2 at a time: 35 to 41 s, about 16 MB (app download counter for the whole search, images and fonts blocked). Per site (one at a time in the spike): Google 1.4, Skiplagged 1.2 to 4.7, Booking.com Flights 3.2 to 7, HappyFares 3 to 5, Trip.com 6.9 to 9 MB.
- Hotels, 4 sites: 19 s, about 9 MB.
- Airbnb alone: 5.4 MB, 6.8 s.
- Memory was not re-measured; the spike numbers stand (about 430 MB total for 2 sites at once).

## Behaviour checks
- Search keeps going when the user changes tab, rotates (twice) or presses Home: same process id (7906) throughout the hotel search, all four sites finished, results shown on return. The search lasted only about 17 s, so the "20 s in the background" part was short; a longer test with the foreground service was only done in the spike (8 minutes).
- Home and the Trip page show "Comparing prices, 4 of 5" while a search runs (screenshot).
- Results survive an app restart: saved file shown with "Prices read at 7:52 AM (7 minutes ago), saved from the last search"; a new search of the same query within 30 minutes returns the saved results without any request.
- Cancel works and the old results come back when nothing new was read.
- Airplane mode: "No internet connection. Connect to Wi-Fi or mobile data and try again." at once, no search started, no hang (screenshot).
- Font scale 1.3: card, chips and rows readable, buttons wrap, nothing cut.
- Consent dialog shown on first use (screenshot).
- Bugs found live and fixed: (1) foreground service stopped before Android delivered the start crashed the app ("did not then call startForeground") when a search ended at once because every site was paused; (2) Trip.com banner read as an airline; (3) HappyFares connecting flights; (4) Booking.com "Air India, operated by Air India Express" and Google "Air India ExpressAir India" polluted airline names; (5) Cancel lost the earlier list; (6) paused sites lost their earlier rows; (7) Sources sheet did not scroll.

## Not verified
- A real phone, mobile data (the Wi-Fi-only refusal is coded and uses the same check as downloads, but the emulator network is unmetered so it was not seen), the decoy mode (the card is not shown and the manager refuses, by code only), a live block page, a Booking.com empty-page retry (never happened), days-apart stability, the foreground notification text on a lock screen, the finished-search notification, long background time, Android versions other than 16, 2 GB phones, return trips (prices are outbound one way only by design), price accuracy against checkout.
