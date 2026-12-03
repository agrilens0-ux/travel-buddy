# Price comparison spike: can the Android app read flight and hotel prices on the phone?

Date: 2026-12-03. Branch `android/compare-spike`. Module `:sitelab` (app id `com.travelbuddy.sitelab`, debug-signed, 2.1 MB APK). Raw data: `spike-results-2026-12-03.json`. Owner instructions to run the same test on a real phone: `SITELAB-HOWTO.md`.

## 0. What was measured, and what was NOT

Measured: an off-screen `android.webkit.WebView` (desktop Chrome user agent, 1400x900 layout, JS and DOM storage on, private session per run, images/fonts/media/ad scripts blocked, `document.body.innerText` polled every 500 ms) opened 28 flight sites and 33 hotel sites for India routes. No evasion of any kind: no fingerprint changes, no proxy, no captcha help, no retry after a block (a blocked site is left alone for the rest of the survey), at most 2 sites at once, 1.5 s or more between starts, at most 3 requests per site per hour (enforced in the app and remembered across restarts).

Test conditions, honestly:
- ONE emulator (x86_64, Android 16 / API 36.1, WebView 134), on the PC's home broadband in India (Google showed "Panvel, Maharashtra / Mumbai" as the location). Not a real phone, not mobile data.
- Official survey = 3 cycles started 04:54, 05:54, 06:54 (device clock), exactly 60 minutes apart, over about 2 h 20 min. **You asked for repetitions days apart: that was not possible in one day and was not done.** All three repetitions are the same afternoon, from one address.
- Earlier the same day (03:15 to 04:30) I made development runs against the same sites (1 to 3 requests per site) while fixing the classifier. Sites that blocked "on the first official run" may therefore already have been counting those earlier requests. Dev runs are not in the success rates.
- Routes actually covered: flights BOM-DEL, DEL-DXB, DEL-GOI (return trip; most sites got the one-way link, see notes), hotels Goa, Dubai, Mumbai (India-only chains). DEL-BLR, BLR-HYD, Jaipur and Delhi are in the app's "All" set but were NOT run. Dates: departure 2026-12-17 (14 days ahead), return 2026-12-24, hotel 17 to 20 Dec, 2 adults (flights 1 adult).
- Network noise: 10 runs failed with `ERR_NAME_NOT_RESOLVED` on sites that loaded fine minutes earlier (Airbnb x2, Hostelworld x2, Trivago x2, Zostel, goSTOPS, Agoda, Cleartrip). That looks like emulator/host DNS trouble, not the sites. They are counted as failures in the raw rate and called out below.
- Prices were not compared against what the site charges at checkout. "Readable" means the page text has price-like amounts in a result list.

## 1. Survey results

`succ` = runs classed PRICES / runs (official phase, 3 cycles, routes as above; home-page-only sites ran once per cycle). `s` = median seconds per run. `MB` = data downloaded: the number in bold is measured with ONE site at a time (exact); otherwise it is the median of the official runs where two sites overlap, so it can be up to about 2x too high.

Group A = prices readable reliably (>= 80%); B = opens as a link only (we can build a prefilled link or open the home page, but cannot read prices reliably today); C = drop (blocked outright or no value even as a link).

### Flights

| Site | Group | succ | s | MB | What the page did |
|---|---|---|---|---|---|
| Google Flights | A | 6/6 | 5 | **1.4** | Full result list with times, airline, price, nonstop/duration |
| HappyFares (domestic only) | A | 6/6 | 7 | **3.0** | Full list incl. flight numbers; no return-trip link |
| Skiplagged | A | 5/6 | 11 | **1.2** | List with times/airline/price; one run gave an empty list; only ~6 cards in the page at a time |
| Trip.com | A | 6/6 | 14 | **6.9** | Redirects to its mobile layout (`/m/`), still lists times, two prices, airline |
| eDreams | A | 6/6 | 13 | **14.5** | Full list; heaviest page; also lists nearby airports (BOM to HDO) |
| Booking.com Flights (`flights.booking.com`) | A | 5/6 | 12 | **3.2** | 15 options with times, airline, `INR` price; one empty page |
| Cleartrip | B (borderline) | 3/6 | 15 | **3.7** | 59 prices and good rows when it loads; 2 empty pages, 1 DNS error |
| Kayak | B | 0/1 | 16 | 7.1 | "Security Check" page. (One dev run at 03:19 had read 29 prices.) Left alone after the block |
| Momondo | B | 0/1 | 15 | 6.7 | "Security Check" (same engine as Kayak) |
| Cheapflights | B | 0/1 | 15 | 9.6 | "Security Check"; also the US site: prices were dollars, not rupees |
| ixigo | B | 0/1 | 11 | 5.2 | "Oops...too many requests!" page |
| Skyscanner | B | 0/1 | 11 | 1.3 | "Are you a person or a robot?" captcha |
| MakeMyTrip | B | 0/6 | 15 | 0.4 | Page body is just `200-OK` |
| Goibibo | B | 0/6 | 15 | 0.2 | Empty page, title "Challenge Validation" |
| Yatra | B | 0/6 | 15 | 3.8 | Empty page, title "Challenge Validation" (one dev run passed the challenge and read 25 prices) |
| EaseMyTrip | B | 0/1 | 12 | 6.0 | Cloudflare "Just a moment" |
| Agoda Flights | B | 0/6 | 15 | 6.6 | Search form only, no results |
| Akasa Air, Air India, SpiceJet, Air India Express, Singapore Airlines, Qatar Airways, IndiGo | B | 0/3 each | 17 to 40 | 2 to 23 | Home page or booking form only: prices need the form to be driven (not attempted). IndiGo one empty page; AI Express and Qatar had load timeouts |
| Kiwi.com | C | 0/6 | 15 | 3.6 | "Something went wrong" error page behind a cookie box, every run, even with fixed slugs |
| Expedia | C | 0/1 | 11 | 5.4 | "Bot or Not?" |
| Emirates | C | 0/1 | 15 | 0.5 | HTTP 403 even for the home page |
| Vietjet website | C | 0/3 | 40 | 4.6 | Home page only; no India routes to compare |

### Hotels

| Site | Group | succ | s | MB | What the page did |
|---|---|---|---|---|---|
| OYO (India only) | A | 6/6 | 7 | **1.4** | Card list with name, area, rating, price, taxes |
| FabHotels (India only) | A | 6/6 | 4 | **0.9** | Card list, price per night for 2 guests |
| Treebo (India only) | A | 6/6 | 5 | **2.3** | Card list, total incl. tax for the stay |
| Airbnb | A- | 4/6 | 5 | **5.5** | 20 stays with prices; the 2 misses were DNS errors, so 4/4 when the network was up. Homes, not hotels |
| Booking.com | A- | 4/6 | 6 | **3.6** | Up to 67 cards with price, taxes, rating; 2 empty pages (one in the tab test, one official), so 67% |
| Google Hotels | B | 0/6 | 19 | 6.9 | Official runs got "No results" with currency USD (a soft refusal, no robot page). The two dev runs at 03:29 and 03:49 had read 27 and 18 prices with the cheapest site per hotel. Unreliable |
| Accor | B | 3/6 | 18 | 5.3 | Mixed (prices, form, empty); not verified as real results |
| Hostelworld | B | 3/6 | 31 | 3.6 | Hostels only, prices in euros; 2 DNS errors |
| Momondo Hotels | B | 3/6 | 40 | 4.0 | Link ignores the city and shows the generic `/stays` page: template is stale (needs Kayak's city id) |
| Kayak Hotels | B | 0/6 | 40 | 5.7 | Same stale link |
| ixigo Hotels | B | 3/6 | 15 | 3.6 | Shows Delhi hotels whatever city is in the link (needs ixigo's city id): wrong destination |
| Agoda | B | 0/6 | 17 | 7.5 | Direct search link not honoured: lands on the home page. Needs the form to be driven (PORTING.md recipe) |
| Vio, Trip.com Hotels | B | 0/3 each | 15 to 21 | 3.5 to 4.2 | Home page form only (need driving) |
| MakeMyTrip Hotels, Goibibo Hotels, Cleartrip Hotels, Yatra Hotels, EaseMyTrip Hotels, Tripadvisor, Trivago, Zostel, goSTOPS, Taj, Lemon Tree | B | 0/3 each | 3 to 30 | 0.1 to 6 | Home pages (no prefilled link exists); Goibibo Hotels and MMT often empty; Trivago, Zostel, goSTOPS had DNS errors in 1 to 2 runs |
| IHG | B | 0/6 | 37 | 5.2 | Form only, timeouts |
| Hotels.com, Expedia Hotels | C | 0/1 | 21 to 32 | 1.3 | "Bot or Not?" |
| Skyscanner Hotels | C | 0/1 | 17 | 1.4 | Captcha |
| Marriott | C | 0/1 | 11 | 3.7 | "Access Denied" |
| Hilton | C | 0/1 | 11 | 3.5 | HTTP 403 |
| Hyatt | C | 0/1 | 22 | 3.1 | HTTP 429 |

Block behaviour: 14 sites showed a robot or rate-limit wall on the FIRST official request (Kayak, Momondo, Cheapflights, ixigo, Skyscanner, Skyscanner Hotels, EaseMyTrip, Expedia, Hotels.com, Expedia Hotels, Marriott, Hilton, Hyatt, Emirates). None was retried. Several of them (Kayak family, ixigo, Yatra, Google Hotels, Booking.com, Cleartrip) were readable in an earlier dev run the same day, so they are borderline sites that tolerate a few requests per address and then refuse: exactly the pattern to expect from one home address after about 5 requests in 2 hours. Soft refusals (empty page, "No results") are harder to spot than robot pages.

### Pass rule from the plan (>= 4 flight and >= 3 hotel sources answering in >= 80% of runs)

- Flights: **MET.** 6 sources (Google Flights, Skiplagged, Trip.com, eDreams, HappyFares for domestic, Booking.com Flights), 83% to 100%.
- Hotels: **met on the letter, not in spirit.** OYO, FabHotels and Treebo are at 100%, but each shows only its own chain in India. The two broad sources are just under: Booking.com 67% and Airbnb 67% (100% when the network worked), and Google Hotels, the best hotel source on paper, got 0/6 in the official runs. A hotel comparison that has to include Dubai or branded hotels is NOT supported by this evidence.
- Caveat on both: one address, one afternoon, no real phone.

## 2. Group A: proof that a real parse is feasible, and recipes (PORTING.md style)

All page text first has U+00A0, U+202F (Google puts a narrow no-break space before AM/PM) and U+2009 turned into plain spaces. "Lines" = `innerText` split on newlines. Currency regex used: `(₹|Rs\.?|INR|US\$|\$|€|£|AED)\s?(\d{1,3}(,\d{2,3})+|\d{2,7})`; price-bucket filter lines ("Under ₹1,500", "₹1,501 - ₹2,000"), "off/cashback/instant/coupon/save/fee" lines are skipped.

### Flights

| Site | Search link | Wait for | Interactions | Read with | Pitfalls |
|---|---|---|---|---|---|
| **Google Flights** | `https://www.google.com/travel/flights?hl=en&curr=INR&q=` + `One way flights from BOM to DEL on 2026-12-17` (return: `Flights from X to Y on D1 through D2`) | 5 or more prices and 4 or more `h:mm` times; first read at ~5 s, 1.4 MB | none for the first pass | lines. A row is `6:00 AM | BOM | 8:10 AM | DEL | ₹6,584 | Nonstop2 hr 10 minIndiGo | -17% emissions`. Next-day arrivals read `12:50 AM+1`; unsold rows read `Price unavailable`. Duration and airline are glued: regex `(Nonstop\|\d stops?)(\d+ hr)?( \d+ min)?(.+)`. 55 results on the page, about 6 priced rows plus the rest after scrolling | text shows "Loading results" and "Fetching results" at first (first read can hold 1 row). The booking-options step (click a row) was NOT tested here. Needs `hl=en` |
| **HappyFares** (domestic) | `https://www.happyfares.in/flights/origin=BOM&destination=DEL&onward=17-12-2026&return=&type=DOMESTIC&class=ECONOMY&adult=1&child=0&infant=0&...` | generic rule, 6 to 16 s | none | lines. A card is `Air India | AI-2576 | 21:30 | BOM (T: 2) | 02h : 15m | 23:45 | DEL (T: 3) | Non-stop | Airbus A321 | ₹7,591 | ₹7,391 | Lock this fare | ₹200 instant off`. First price struck through, second charged; the "₹200 instant off" line is a discount, not a fare. A 7-day price strip (`Thu, 17 Dec 6,369`) is also on the page | no return link (the app used the one-way link) |
| **Skiplagged** | `https://skiplagged.com/flights/BOM/DEL/2026-12-17` | generic rule (about 6 priced cards), 11 s | scroll 2500 px x 4, read after each | lines. Card: `10:35 PM | BOM | 12:45 AM | +1 | DEL | Nonstop | 2h 10 min | Air India | ₹7,901 | Select flight from BOM at 10:35 PM to DEL at 12:45 AM` | virtualised list: only a few cards exist at once; 1 of 6 runs returned an empty list |
| **Trip.com** | `https://in.trip.com/flights/showfarefirst?dcity=bom&acity=del&ddate=2026-12-17&triptype=ow&class=y&quantity=1` | generic rule, 14 to 22 s, 6.9 MB | none needed | lines. Card: `06:00 | 2h 10m | 08:10 | BOM T2 | DEL T1 | ₹ 7,469 | ₹ 7,657 | IndiGo | Airbus A321neo` (two prices; PORTING.md says the lower is the fare with taxes, not verified here) | the page redirects to the mobile layout `/m/...`; "Discounted fare" lines between cards |
| **eDreams** | `https://www.edreams.in/travel/#results/type=O;dep=2026-12-17;from=BOM;to=DEL;internal=false;adults=1;children=0;infants=0;cabin=ECONOMY` | generic rule, 13 to 27 s, 14.5 MB | scroll 2500 px x 3 | lines. Card: `· Akasa Air | 18:35 | 2h 25' | Direct | 21:00 | Mumbai (BOM) | Delhi (DEL) | Hand luggage | Only 3 tickets left! | ₹8,853 | Per passenger | Select` | heaviest page; lists nearby airports as separate rows; prices were 25 to 35% above the other sites |
| **Booking.com Flights** | `https://flights.booking.com/flights/BOM.AIRPORT-DEL.AIRPORT/?type=ONEWAY&adults=1&cabinClass=ECONOMY&from=BOM.AIRPORT&to=DEL.AIRPORT&depart=2026-12-17&currency=INR` | `Flight option 1 of N` and an `INR` price, 11 to 12 s, 3.2 MB | none | lines. Card: `Flight option 2 of 15 | ... | 6:00 AM | BOM | · | Dec 17 | Direct | 2h 10m | 2 hours 10 minutes | 8:10 AM | DEL | · | Dec 17 | IndiGo | Saver | INR6,940 | View details` | price is written `INR6,940` with no space; 1 of 6 runs empty |

### Hotels

| Site | Search link | Wait for | Interactions | Read with | Pitfalls |
|---|---|---|---|---|---|
| **OYO** | `https://www.oyorooms.com/hotels-in-goa/?checkin=17/12/2026&checkout=20/12/2026&guests=2&roomConfig[]=2` | text `Book Now`, 7 s, 1.4 MB | scroll 3000 px x 2 | lines. Card ends at `Book Now`: `... | WIZARD MEMBER | ₹1998 | ₹11671 | 80% off | + ₹290 taxes & fees · per room per night | View Details | Book Now`; name 2 lines above the rating (`4.5 | (792 Ratings)`) | India only; members' price flag; Regex needs `\[`/`\]` escaped on Android |
| **FabHotels** | `https://www.fabhotels.com/hotels-in-goa?checkIn=2026-12-17&checkOut=2026-12-20&adults=2` | text `Select rooms`, 4 s, 0.9 MB | scroll | lines. Card: `FabHotel Prime Rendezvous Beach Resort | Donapaula | •97.6 km from city center | 3.9 | /5 | 1949 ratings | ... | 40% off | 1 night, 2 guests | ₹4,417 | ₹2,518 | + | ₹302 | Taxes and fees | Select rooms` | first amount struck, second charged, taxes after `+`; 74 hotels, about 10 cards in the first read |
| **Treebo** | `https://www.treebo.com/hotels-in-goa/?checkin=2026-12-17&checkout=2026-12-20&roomconfig=2-0` | 4 or more `reviews/night/taxes` tokens and 5 prices, 5 to 26 s, 2.3 MB | scroll | lines. Card: `Treebo Green Village Resort with Pool | North Goa | 4.7 ✭ | 428 Ratings | COUPLE FRIENDLY | ₹10,938 | 68% off ₹34,681 | Incl. tax for 3 nights` | price is the TOTAL for the stay; filter panel comes first (skip its `Under ₹1500` lines) |
| **Booking.com** | `https://www.booking.com/searchresults.html?ss=Goa%2C%20India&checkin=2026-12-17&checkout=2026-12-20&group_adults=2&no_rooms=1&selected_currency=INR&order=price` | text `See availability`, 6 to 13 s, 3.6 MB | scroll 3000 px x 2, `load more results` | lines. Card ends at `See availability`: `Hotel Near Calangute Beach | Opens in new window | Calangute Show on map | Scored 3.0 | 3.0 | Review score | 9 reviews | Double Room | ... | 3 nights, 2 adults | ₹ 2,160 | Price ₹ 2,160 | +₹ 108 taxes and fees | See availability`; discounted cards show `Original price ₹ 3,600. Current price ₹ 2,880.` | price is for the whole stay; about 1 run in 3 gave an empty page |
| **Airbnb** | `https://www.airbnb.co.in/s/Goa%2C%20India/homes?checkin=2026-12-17&checkout=2026-12-20&adults=2` | 5 or more prices, 5 to 24 s, 5.5 MB | none | lines. `Showing 20 stays. | Flat in Calangute, ₹9,600 | ₹9,600 | Flat in Arpora, ₹7,587 | ₹7,587 ...` | only 20 stays per read; whether ₹9,600 is per night or the 3-night total was not verified; homes, not hotels |
| Google Hotels (B, not reliable) | `https://www.google.com/travel/search?hl=en&curr=INR&q=hotels in Goa, India from 17 December 2026 to 20 December 2026 for 2 adults` | `₹` amounts, ~10 to 15 s | none | lines, when it works: `ibis Styles Goa Calangute | ₹6,300 | Booking.com | 4.7/5 | (23.7K) | · 3-star hotel` (name, price, cheapest site, rating) | 0/6 in the official runs ("No results", USD): do not rely on it |

## 3. Tab-safe search proof (SearchManager)

`SearchManager` (`sitelab/.../SearchManager.kt`) is an `object` initialised in `Application.onCreate`. It owns the `SiteReader` (and so every WebView, created from the application context), runs on its own `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` and publishes a `StateFlow<SurveyState>`. The Activity only collects the flow; its own coroutines are cancelled in `onDestroy`, the search is not. Rows are also autosaved to `files/results/*.json` after every finished site.

Test (hotels, 16 jobs, 2 sites at once, same PID 11385 throughout; log lines `RUN site=` counted from logcat):

| Time | Action | Finished runs | PID |
|---|---|---|---|
| 03:49:19 | start, Search tab | 2 | 11385 |
| 03:49:23 | tap Home tab | 2 | same |
| 03:49:27 | tap Other tab | 3 | same |
| 03:49:34 | back to Search tab | 4 | same |
| 03:49:39 | rotate to landscape (`user_rotation 1`; Activity is recreated, no `configChanges`) | 4 | same |
| 03:49:44 | rotate back | 5 | same |
| 03:50:05 | press Home, wait 20 s | 8 | same |
| 03:50:21 | Settings app open 15 s | 10 | same |
| 03:50:26 | return to the app | 10 | same |

Result: all 16 jobs finished, none cancelled or failed because of the UI changes; the table after rotation and after returning shows the same live rows (`screens/tab_03_landscape.png`, `screens/tab_04_returned.png`). A run is at most ~40 s, so this proves the screen-change cases, not long background time.

### What happens in the background (measured with a harmless probe, not travel sites)

The probe loads example.com, runs a 1 s JS timer and a 5 s `fetch` of `gstatic.com/generate_204`, and polls every 500 ms (logs: `screens/soak_*.txt`).

| Case | Result |
|---|---|
| App goes to background (Home), screen ON, charging, no foreground service | Network fetches stop about 10 s after Home. JS timers and the 500 ms poll keep going for about 55 to 60 s more. At about 75 to 80 s after Home Android's cached-app freezer freezes the app AND the WebView renderer (`isFrozen=true`); nothing runs until the user comes back. So: a search can lose its network within seconds of leaving the app and is fully frozen after about 1.3 min |
| Screen OFF, unplugged, forced deep Doze (`deviceidle force-idle`), no service | Same: fetches stop right after screen-off, process frozen about 50 s later, nothing for the remaining 6+ min |
| Same Doze test with a **foreground service type dataSync + ongoing notification** | Ran the whole 8 minutes: polls every 504 ms the whole time, JS ticks 1:1 with seconds (451 in 451 s), 90 fetches OK and 0 errors, through screen-off and deep Doze |

Honest limits: this is one emulator on Android 16. Real phones differ a lot (Xiaomi, Oppo, Vivo, Samsung kill or freeze background apps more or less aggressively than stock Android; battery saver; Android 12 to 15 freezer behaviour is different). The foreground-service result needs to be repeated on real phones.

### Recommended design

1. Keep `SearchManager` exactly as built: Application-scoped, owns the WebViews, StateFlow out. Screens never own WebViews. Persist partial results after every site (already done) so a killed process can show what it had.
2. Start the `dataSync` foreground service when a search starts (it must be started while the app is visible: Android 12+ forbids starting it from the background) and stop it when the search ends. Notification text "Checking prices (3 of 6 sites)". Without it the search is safe against tab switches, rotation and short app switches (tested) but not against leaving the app for more than about a minute.
3. Per-site hard timeout 40 s (measured median 5 to 15 s) and a whole-search budget of about 60 s, so the service is short-lived. Android 15 limits `dataSync` services to 6 h per day, far above this.
4. Show results as each site finishes; never block on slow sites. At most 2 sites at once (3 WebViews cost 150 MB more and gave no time saving worth it).
5. Resume UX: if the OS killed the process, show the last saved results with their age.

## 4. Phone-fit measurements (emulator, so treat as order of magnitude)

Peak memory (`dumpsys meminfo` PSS, sampled every 4 s, app process + the WebView sandboxed renderer; all WebViews of the app share ONE renderer process):

| Sites at once | App process | Renderer | Peak total |
|---|---|---|---|
| 1 | 137 MB | 265 MB | 402 MB |
| 2 | 137 MB | 293 MB | 430 MB |
| 3 | 141 MB | 454 MB | 595 MB |

The WebView provider's own processes (about 94 MB + 112 MB) are shared system-wide and not counted. The app process is large partly because this is a debug build on an emulator. Conclusion: 2 at once fits a 3 GB phone; 1 to 2 is safer for 2 GB phones.

CPU / battery: with 2 sites at once, `top` showed the app at 33 to 58% of one core and the renderer at 7 to 73% of one core (the machine has 4 cores), so about 0.5 to 1.3 cores busy during a search, short bursts. **Battery drain could NOT be measured** (the emulator has no real battery); a search is comparable to opening 5 to 10 heavy web pages, and the foreground service adds little on top of that. Measure on a real phone.

Time: one site 4 to 26 s (A sites: Google Flights 5 s, FabHotels 4 s, OYO 7 s, Booking 6 s, Skiplagged 11 s, Booking Flights 12 s, eDreams 13 s, Trip.com 14 s). A whole 6-flight-source search at 2 at a time is about 35 to 45 s; 5 hotel sources about 30 s. A full 85-job survey took 14 min.

Data (WebView traffic, images and fonts blocked; measured one site at a time; about 15 to 30 image/font/ad requests per page were blocked): per search, flights A sites 1.4 (Google) + 3.0 (HappyFares) + 1.2 (Skiplagged) + 6.9 (Trip.com) + 14.5 (eDreams) + 3.2 (Booking Flights) = **30 MB, or 16 MB without eDreams**; hotel A sites 1.4 + 0.9 + 2.3 + 3.6 + 5.5 = **14 MB**. The full survey (85 loads, both kinds) downloaded **178 MB** (netstats, uid total, cycle 3). On mobile data a search costs 15 to 45 MB: that has to be shown to the user and be opt-in.

## 5. Sources recommended for live prices

Flights (build in this order): Google Flights (also gives airline's own and agency booking options once the click-through step is built: not tested here), Skiplagged, Booking.com Flights, HappyFares (domestic only), Trip.com. eDreams is optional (14 MB, expensive). Each needs a Kotlin parser written against the row formats in section 2 and fixtures from the `fullText` samples in the JSON; per-site waits and the generic "5 prices and times" rule are already in `SiteReader`/`Classifier`.
Hotels: OYO, FabHotels, Treebo (India chains, cheap and stable), Booking.com (add retry-later when the page is empty), Airbnb (only if homes are wanted, and verify per-night vs total). Google Hotels needs a re-test on a real phone before any decision; Agoda, Vio and Trip.com Hotels need their search forms driven (PORTING.md recipes) before they are worth anything.
Everything else: deep link only (layer 1).

## 6. Risks

- Blocking is the main risk. 14 sites refused on their first official request; the borderline ones (Kayak group, ixigo, Yatra, Cleartrip, Booking, Google Hotels) tolerate a few requests and then refuse or soft-refuse. The customers' phones are separate addresses (often shared mobile-data addresses, which sites treat as busier), so results will differ both ways. No evasion is built or recommended.
- Soft refusals (empty page, "No results", wrong city) look like valid pages; the app needs the destination check and a minimum-rows rule (both in `SiteReader`) to avoid showing wrong data.
- Page formats change without notice; every parser needs a fixture and a "format changed" state shown to the user, and the deep link as fallback.
- Terms of service of these sites are not reviewed here; automated reading may be against them. Private audience only, no resale, rate limits kept.
- The desktop user agent has a Chrome version from the installed WebView but the client-hint headers still say mobile/WebView; some sites may react to that.
- 15 to 45 MB per search on mobile data and about 400 MB peak memory while searching.
- Foreground service needed to survive more than about a minute in the background; a user who force-stops the app or a phone with an aggressive battery manager can still kill it.

## 7. What was not tested

The owner's real phone and network (Jio/Airtel/Vi mobile data, home Wi-Fi), days-apart stability, real battery drain, OEM background killers, Android versions other than 16, 2 GB phones, 32-bit phones, other cities of the plan (Jaipur, Delhi hotels; DEL-BLR, BLR-HYD), proper return-trip search (only the DEL-GOI return was run, and almost every site got the one-way link), Google Flights "booking options" click-through, Agoda/Vio/Trip.com Hotels form driving, price accuracy against checkout, and parsing into structured rows in Kotlin (only shown to be feasible from the text samples).

## 8. Link templates found stale or wrong

- Kiwi.com: slugs `mumbai-india`, `delhi-india`, `bengaluru-india`, `hyderabad-india`, `goa-india` (from COMPARE `kiwi.js`) load a page that says "something went wrong".
- Kayak/Momondo hotels `/hotels/Goa,India/IN/OUT/2adults`: redirects to the generic `/stays` page (needs the `-c<id>` city code).
- ixigo hotels `?city=Goa`: shows Delhi results; needs a city id.
- Google Hotels: the `hl=en&curr=INR` parameters are dropped on redirect; the page then showed USD.
- Cheapflights links go to the US site (dollars).
- Trip.com flights link redirects to a mobile layout under `/m/`.
- Agoda hotels `search?textToSearch=` link opens the home page, not results.
- Marriott, Hilton, Accor, IHG, Hyatt prefilled search links are untested (blocked, blank or form): the formats used are best guesses.
