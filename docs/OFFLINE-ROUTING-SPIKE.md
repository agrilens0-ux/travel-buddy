# Offline road routing spike (BRouter first), 2026-12-06

Scope: can Travel Buddy route about 30 km by road (hotel to the traveller) fully offline, using free tools and downloaded data? Zero spend, no accounts, nothing published. The repo was not touched. Working files are in `C:\Users\HP\AppData\Local\Temp\spike-routing`.

Labels: MEASURED = I ran it on this PC today. ESTIMATE = reasoned or from memory, not verified.

## 1. BRouter code and APK growth

- Licence: MIT, "Copyright (c) 2019 BRouter contributors" (MEASURED: LICENSE text fetched from the repo; README says "released under an MIT License"). Free to ship with credit and licence text. Latest release at test time: v1.7.10.
- The release zip (6.7 MB, MEASURED) holds three jars:
  - `brouter-1.7.10-all.jar` 2.3 MB: routing plus map creator plus protobuf/osmosis. Do not use.
  - `brouter-1.7.10-ro.jar` 346 KB (138 files): routing only (packages btools.router, mapaccess, codec, expressions, util, server). This is the one to embed.
  - `BRouterApp.1.7.10-release.apk` 3.5 MB: the stand-alone BRouter Android app, shows what a full app costs.
- Dexed with d8 (build-tools 36.1.0, min-api 26), MEASURED:
  - routing-only jar: `classes.dex` = 383 KB raw, 195 KB zipped. That is the real APK growth for the code: about 0.2 to 0.4 MB.
  - all-jar: 2.4 MB dex (not needed).
- Profiles (`car-fast.brf`, `lookups.dat`) are a few tens of KB each (ESTIMATE, not sized exactly). Total growth for code plus 2 or 3 profiles: well under 1 MB. This fits the "under 5 MB" target easily.
- Caveat: the jar has an HTTP server class and the stand-alone app uses a service/AIDL layer. For our app we would call `RoutingEngine` directly with a `RoutingContext`, or run the tiny local server in-process on localhost. The library API is not a documented stable public API (ESTIMATE: needs a small Kotlin wrapper and a day or two of work).

## 2. Data: segment files from brouter.de

HEAD requests on `https://brouter.de/brouter/segments4/` (MEASURED, 2026-12-06):

| Tile | Region | Size |
|---|---|---|
| E105_N20 | N Vietnam / Hanoi / Laos edge | 44.2 MB |
| E100_N10 | S Thailand / Malay / S Vietnam edge | 36.1 MB |
| E75_N25 | North India (Delhi area) | 51.1 MB |
| E70_N20 | W India (Gujarat/Mumbai side) | 25.7 MB |
| E75_N10 | S India | 57.7 MB |
| E10_N50 | Germany | 125.7 MB |
| E5_N45 | France / Alps | 254.2 MB |
| E0_N45 | SW France / Spain edge | 128.6 MB |
| E0_N40 | Spain | 120.6 MB |

- Cadence: the maintainer's README says segments for the whole planet are "generated weekly". All files were stamped 06-Dec-2026 01:03 (map snapshot time, CET), so it matches (MEASURED listing). There is also a `diff/` folder for incremental updates (not examined).
- Etiquette: the README says only "download one or more segments files". I found no explicit rate or usage limit in the README (MEASURED by grep). The existing OFFLINE-MAPS.md notes the maintainer once mentioned a monthly bandwidth cap of about 3 TB (not re-verified by me). Treat brouter.de as a hobby server run by one person: do not hot-link from thousands of phones. I downloaded exactly one tile (E105_N20) and the release zip, nothing else.

## 3. Is a 5x5 tile realistic for "Get ready"?

- Asia tiles: 25 to 60 MB each. That is similar in weight to a normal offline map pack, so it is acceptable if the user taps "download" over Wi-Fi and sees the size first.
- Europe: 120 to 254 MB per tile. Too heavy as a default; needs a clear warning and Wi-Fi only.
- Problem: a tile is a fixed 5x5 degree square (about 550 km x 550 km at these latitudes), not "around the hotel". A hotel near a tile edge may need two tiles (roughly double the data). The router needs every tile the route crosses, so 30 km from a tile edge still works if both tiles are present.
- Custom small extract (40 to 80 km around a hotel): possible in principle (ESTIMATE of result: a few MB, perhaps 2 to 10 MB per city region). How: take a Geofabrik country .pbf (ODbL, needs credit "Contains data (c) OpenStreetMap contributors" and share-alike on the derived database), cut a rectangle with osmium or osmosis (neither is installed here, I did not build one), then run BRouter's map creator (`misc/scripts/mapcreation/process_pbf_planet.sh`, accepts a Geofabrik extract through `PLANET_FILE`). The creator scripts are bash and expect Linux and a lot of RAM for big inputs. NOT TESTED in this spike.
- Hosting without an account: honestly, none that is reliable. Options:
  - GitHub Releases or Pages needs an owner account: out of scope.
  - Hot-linking brouter.de for whole tiles: works today, but it is the maintainer's bandwidth, so only acceptable at small scale and it is a risk.
  - Geofabrik also asks people not to hammer them.
  - Any custom extract hosting (Cloudflare R2, GitHub, S3) needs an account the owner must create. The owner already appears to use Cloudflare tooling, so R2 free tier (10 GB storage, no egress fee) could hold 100+ small extracts: ESTIMATE, owner action required, check current pricing.

## 4. Routing test on the PC (MEASURED)

Setup: JDK 17, `brouter-1.7.10-ro.jar` in server mode (`btools.server.RouteServer`), the one real tile E105_N20.rd5, profile `car-fast`, Hanoi area. CPU i5-12500H, 16 GB, SSD.

| Route | Road length | Time |
|---|---|---|
| Hanoi centre to about 27 km north (straight line about 28 km) | 35.7 km, 38 min drive time | cold JVM+first tile read 1.85 s, then 0.94 s |
| Same start, other end 25 km away | 50.9 km | cold 3.4 s, warm repeats 1.8 s |
| two other 30 to 40 km routes | 39 to 45 km | 1.2 to 1.8 s |

- Cold (first request after JVM start, includes reading and decoding the tile cells): about 2 to 3.4 s. Warm: about 1 to 1.8 s. Output was valid GPX with a track, distance, ascent and time.
- Phone/emulator: ESTIMATE, 2x to 5x slower than this desktop CPU, so roughly 3 to 10 s warm and up to 10 to 15 s cold on a mid-range phone; an x86 emulator with hardware acceleration may be near 2x. Needs a device test before promising anything. Run it off the main thread with a progress spinner and a cancel.
- Output is a polyline (GPX/GeoJSON) with distance and time. BRouter can also emit "voice hints" (turn hints), but that is not what I tested.

## 5. Alternatives (briefly)

| Engine | Licence | Android status | Data per region (ESTIMATE unless noted) |
|---|---|---|---|
| BRouter | MIT (MEASURED) | Java, runs on Android, own app exists (3.5 MB APK, MEASURED) | 25 to 254 MB per 5x5 tile (MEASURED above) |
| GraphHopper | Apache-2.0 | Official Android support dropped after 0.x/1.0; newer versions are heavier, graph must be built with the same library version, memory-mapped graph and storage-access limits | city 10 to 60 MB, country hundreds of MB. Needs a build pipeline (Java, a PC) |
| Valhalla | MIT | C++ with JNI; used by some apps; heavier integration and native libs (adds several MB per ABI) | country 100 MB to GBs; real turn instructions |
| OSRM | BSD-2 | Not for phones (server design, large RAM) | not suitable |
| Organic Maps | Code Apache-2.0; map data is its own .mwm files under ODbL; app's own packaging rules apply | Embedding the C++ engine is big work; hand-off via `geo:` intent already exists in our app and is the zero-effort path | .mwm per country, typically 10 to 300 MB, routing data included |

## 6. Memory on a phone (MEASURED on PC, ESTIMATE for phone)

- BRouter does not load the whole rd5 into RAM. It keeps the file open for random access and decodes only the 32x32-cell "tiles" the search touches, with a small cache.
- Test: same 44 MB tile, 35.7 km route, JVM heap capped with `-Xmx48m` and then `-Xmx32m`: both completed with correct results (warm 0.94 s and 1.03 s). So the heap need for a route this size is under 32 MB (MEASURED, server mode, JVM 17). The whole server process showed about 290 MB of working set at an unconstrained default heap (MEASURED), which is just the JVM not freeing, not a need.
- Phone: ESTIMATE, a 30 km route needs roughly 30 to 60 MB of Java heap. Android per-app heap is typically 192 to 512 MB, so fine. Longer routes (hundreds of km) cost more and are out of scope. Page cache will also be used by the OS for the file, which is free memory.
- Storage: the tile must be in app storage (not inside the APK); the stored size equals the download size. Cannot be compressed further (rd5 is already compact).

## VERDICT

**Can it ship now behind the Way back screen using only the Get ready download? No.**

Why: the existing Get ready download does not carry road data. BRouter needs its own rd5 tile (25 to 60 MB in our Asia markets, 120 to 254 MB in Europe), which is a new, separate download, plus code integration and a device test. The code side is cheap (about 0.2 to 0.4 MB of APK, MIT) and the PC test proves the engine works (1 to 3 s for a 30 km route, under 32 MB heap), but it is not something to slip in as a side effect of Get ready.

Upgrade path, concrete:
1. Add the BRouter routing-only jar (346 KB, dex about 0.4 MB) and the `car-fast` and `trekking` profiles to the app. Write a small wrapper calling `RoutingEngine` off the main thread. Expected APK growth: under 1 MB.
2. Add an optional "Download road data for this area" step (Wi-Fi only, shows the size, resumable, checks free space). First version: direct tile from `brouter.de/brouter/segments4/` for the one tile that contains the hotel (Asia 25 to 60 MB). Keep the traffic low, and credit OpenStreetMap and BRouter. Re-download at most every few months (the source updates weekly, nobody needs that).
3. For production scale: build small 40 to 80 km extracts from Geofabrik with osmium plus BRouter's map creator (a Linux or WSL job, not tested here), expected 2 to 10 MB each (ESTIMATE), and host them on storage the owner controls (needs an owner account, for example Cloudflare R2 free tier). Keep ODbL attribution and share-alike notes.
4. Test on a real phone and an emulator: cold and warm times, memory, airplane mode, tile edge cases, a hotel with no tile, cancelling mid-download.
5. Until then keep the Organic Maps `geo:` hand-off as the working option for directions.

Do not claim turn-by-turn navigation anywhere in the app, store listing or marketing unless it has been implemented and tested. What this spike proves is only a polyline route with distance and time on a PC. Turn-by-turn (instructions, voice, rerouting when off route, GPS following) is a separate feature and was not built or tested.
