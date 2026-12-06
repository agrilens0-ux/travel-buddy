# Bigger offline maps for Travel Buddy: research and plan

Written 2026-11-29. Sources were read on that date. "Verified" means I read it in the source. "Estimate" means from memory or general knowledge and must be measured before we rely on it.

## 0. What the app does today

- Map: MapLibre with the OpenFreeMap "liberty" style. Saved areas use MapLibre offline regions, kept under the provider's limits (3,000 tiles, 50 MB, 4 requests at a time). That is about one city district, not a city or a country.
- Routing: online only (routing.openstreetmap.de, OSRM foot and car).
- Places (Nearby): online only (Overpass mirrors). Only the last list is kept.
- Saved places (pins): kept on the phone. Already has GPX export of the walking trail and a geo: link to any maps app ("Turn-by-turn in my maps app", and "Get Organic Maps").

## 1. Organic Maps: what we may and may not reuse

Read: README.md, NOTICE, DATA_LICENSE.txt in github.com/organicmaps/organicmaps (master). Verified.

| Part | Licence | What it means for us |
|---|---|---|
| Source code | Apache-2.0 | Can be reused, with licence text and NOTICE kept. Compatible with a free public app. |
| Data files (.mwm maps, .twm terrain, .bin) | Separate "Data License" (DATA_LICENSE.txt). They are ODbL Produced Works, mixed with Wikipedia text (CC BY-SA), LiDAR (CC BY 4.0), SRTM, Copernicus and others | Using or redistributing them needs a visible credit "Map data (c) OpenStreetMap and Organic Maps" with links, in About and the main menu. No removing the branding or white-labelling without written permission (legal@organicmaps.app). The text does not say a third-party app may download them from Organic Maps' servers. |
| Servers (download CDN) | Not covered in the files I read. README says to contact legal@organicmaps.app "for white-labeling or using Organic Maps' servers" | We must not point Travel Buddy at their download servers. Not allowed unless they say yes in writing. |
| Name and logo | No trademark policy found in these files | Do not use the name or icons as ours. Icons in the repo are partly copyright My.com B.V. (NOTICE). We may name the app as a link target ("Open in Organic Maps"). |
| Third-party libraries in the repo | Their own licences (3party/, Qt for desktop is LGPL/GPL) | Matters only if we embed the engine. |

Conclusion: we may link to Organic Maps and hand places to it. We should not copy their map files or servers. We may study and reuse code (Apache-2.0) but it is a huge C++ engine.

## 2. Ways to give bigger offline maps

### (a) Protomaps / PMTiles regional files with MapLibre

- MapLibre Native Android supports PMTiles from version 11.7.0. A file on the phone is read with `pmtiles://file:///absolute/path.pmtiles`. Assets inside the APK (`pmtiles://asset://`) are not supported. PMTiles sources do not use MapLibre's offline-region download or cache, so the file must be on disk. Verified from the MapLibre Native Android docs (maplibre.org/maplibre-native/android/examples/data/PMTiles/) via search result summary. Our build uses MapLibre android-sdk 11.13.5 (app/build.gradle.kts), which is newer than 11.7.0, so no upgrade is needed (not tested on a device).
- Data: Protomaps daily planet builds at maps.protomaps.com/builds, about 120 GB, zoom 0 to 15, an ODbL Produced Work, OSM attribution required. Verified (docs.protomaps.com/basemaps/downloads). The docs discourage hotlinking the planet file and advise copying it to your own storage.
- A regional file is cut from the planet with the `pmtiles extract` command, which uses HTTP range requests, so only the needed bytes move. Each extra zoom level roughly doubles size, so `--maxzoom` is the size dial.
- Sizes (estimate, measure with `pmtiles extract --dry-run`): one big city to zoom 15 about 30 to 150 MB. A small country to zoom 14 about 200 to 600 MB. A big country is several GB: too big for a phone download by default.
- The style must match the Protomaps tile schema, so we need a Protomaps style (open source, `@protomaps/basemaps`) instead of OpenFreeMap "liberty". Different look; fonts and icons (glyphs, sprites) must also be bundled for offline use.
- Hosting without a server of our own: a GitHub Release asset can be up to 2 GiB each, no limit on total size or bandwidth (verified, docs.github.com about-releases), range requests work on release downloads, and the user presses Download so it is not hammering anyone. Check GitHub's acceptable-use terms again before relying on it for many GB per month.
- Effort: medium (2 to 4 days): download manager with resume, storage and delete UI, new style, glyphs and sprites, attribution. Value: high. This is the best way to a real "city/region offline" map that keeps our MapLibre screen.
- Risk: MapLibre pmtiles on older phones not tested; style change; our hosting choice.

### (b) MBTiles or other free vector tiles

- MapLibre Native Android has no built-in `mbtiles://` source (I did not find one; estimate). It would need a local tile server inside the app. PMTiles is the simpler path.
- OpenFreeMap and OpenMapTiles hosts forbid bulk download in their terms. The current 3,000 tile rule is exactly that. Do not scrape them for bigger areas.

### (c) "Open this place in Organic Maps" (geo: intent)

- Organic Maps is free and open source and handles `geo:` links (documented by the project; not tested by me, no device with it here). It then gives offline maps, offline search and turn-by-turn.
- Already in Travel Buddy: Directions.open (geo: link) and Directions.getOfflineApp (store page). This round adds a button on the Maps screen for the spot under the + mark.
- Effort: done. Value: very high for the money (zero). Weak point: it is another app; the user must download its country map first.

### (d) Embedding Organic Maps' core

- C++ engine with its own map format and renderer, a full build system, large JNI surface. Apache-2.0 for code but the data licence and the Organic Maps attribution rules apply, and rebranding needs written permission. App grows by tens of MB. Effort: weeks, high risk. Not recommended.

## 3. Offline routing

| Engine | Licence | Data per area | Effort | Quality |
|---|---|---|---|---|
| BRouter | MIT (verified, README) | .rd5 tiles of 5x5 degrees, generated weekly at brouter.de/brouter/segments4/ (estimate: 20 to 300 MB per tile, more in Europe). The maintainer has said he may limit downloads (3 TB a month), so we must not hot-link. Can be made from a Geofabrik extract | Medium to high: BRouter is Java so it runs on Android; it has an HTTP server mode and its own app. Using it as a library inside ours is possible but not documented in what I read | Very good for walking and cycling, good for car. Profiles are editable |
| GraphHopper | Apache-2.0 | Graph folder built from a .pbf (estimate: city 10 to 60 MB, country hundreds of MB). Must be built with the same library version | High. Official Android support was dropped after 1.0; later versions need work and hit memory and storage-access limits (forum reports, unverified) | Good for car, walk and bike |
| Valhalla | MIT | Routing tiles (estimate: country 100 MB to several GB) | High: C++ with JNI; used by some apps | Very good, with turn instructions and many profiles |
| OSRM | BSD-2 | Large preprocessed files, designed for servers with lots of RAM | Not suitable on a phone | Fast on servers |
| Organic Maps router | Apache-2.0, inside the engine | Part of the .mwm (the route data comes with the country map) | Only by embedding the engine (see 2d) or by handing off | Good car, walk, bicycle |

Recommendation: do not build offline routing in-app yet. Hand off to Organic Maps (zero effort). If an in-app one is wanted later, BRouter (MIT, Java) with our own small extracts is the most realistic.

## 4. Offline place search

Two ways:

1. Fetch from Overpass once when the user saves an area, and keep the result in the app (done in this round for the same food, bars, hospitals, pharmacies, ATMs, transport and police kinds that Nearby already shows, up to 5 km around the area, stored in the area's own small file in app storage). Costs one request per saved area. The Overpass guideline is under 10,000 queries and 1 GB a day per user, as a rule of good manners (OSM wiki, Overpass API; the main server may change this). We use the existing mirrors, one question per saved area, and the existing 1 minute spacing.
   - Limits: shows only the kinds listed; no free-text search by name yet; a busy server can fail (the user is told).
2. Pre-built index (SQLite FTS) of all named places per city or region, built on the PC from a Geofabrik extract (download.geofabrik.de, ODbL, data free to use with attribution; regional files are updated daily; I did not find a written fair-use number, so download once per build) with osmium or a small script, then hosted as a GitHub Release asset (each file under 2 GiB, no total or bandwidth limit per the docs). The app downloads the index for the area. Gives real offline name search and addresses. Index size (estimate): city 2 to 10 MB, country 50 to 300 MB. Effort: medium (a build script plus a download and search screen). Cost: nothing. Must ship the OSM credit with it (ODbL: keep the share-alike for the database and mention Map data (c) OpenStreetMap contributors).

## 5. Recommended order (value for effort)

1. Hand off to Organic Maps / any maps app for offline routing and big country maps. Done. Zero cost, no licence problems.
2. Save the nearby places with each offline map area (this round). Small, safe.
3. GPX/KML import and export of saved places (this round) so places can move to and from Organic Maps.
4. PMTiles city and region packs hosted as GitHub Release assets, shown on the Maps screen as "Download a city" (about 2 to 4 days; sizes 30 to 150 MB per city). Biggest gain for the in-app map; needs the Protomaps style, glyphs and sprites. First step: a one-day prototype with one city file in a debug build.
5. SQLite FTS place index from Geofabrik for the same cities (2 to 3 days).
6. Offline routing in-app with BRouter on the same city files (a week or more). Only if users still ask after step 1.
7. Do not embed Organic Maps' engine.

## 6. Credits and licences to record

See docs/CREDITS.md. Always show "Map data (c) OpenStreetMap contributors" (link to openstreetmap.org/copyright). If Organic Maps files are ever used, also "Map data (c) OpenStreetMap and Organic Maps" with links, and ask legal@organicmaps.app first.

## 7. Sources (accessed 2026-11-29)

- https://github.com/organicmaps/organicmaps (README.md, NOTICE, DATA_LICENSE.txt, raw files on master)
- https://docs.protomaps.com/basemaps/downloads
- https://maplibre.org/maplibre-native/android/examples/data/PMTiles/
- https://github.com/abrensch/brouter (MIT)
- https://discuss.graphhopper.com/t/offlne-routing-on-android/9176 (Android support after 1.0)
- https://download.geofabrik.de/ (ODbL, daily extracts)
- https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases (2 GiB per file)
- https://wiki.openstreetmap.org/wiki/Overpass_API (usage guideline)

## 8. Not verified

I did not check: exact file sizes for any PMTiles, rd5, graph or mwm file; Valhalla and OSRM licences (from memory); whether Organic Maps handles our exact geo: link format on a real phone; pmtiles actually rendering on a device with our build; Geofabrik's written terms; GitHub's acceptable-use limit for heavy asset traffic.

## 9. Get ready and Way back: measured sizes (2026-12-06, Hanoi, emulator, real download from OpenFreeMap)

| What | Tiles (my count) | Estimate shown before | Real size on the phone |
|---|---|---|---|
| Vietnamese language pack (ML Kit) | n/a | 45.0 MB | 43.6 MB (45.5 MB seen while downloading) |
| Street map, 4 km box around the hotel, zoom 0-15 | 47 | 12.2 MB (old formula) | **22.8 MB** (new formula: about 24 MB) |
| Wide map, 80 km box (40 km around the hotel), zoom 0-13 | 479 | 29.8 MB (old formula) | **25.1 MB** (new formula: about 25 MB) |
| World, zoom 0-5, 1,365 tiles | 1,365 | 29.7 MB | **went over 50 MB and was stopped** by the app's own 50 MB rule |

- The old estimate (200 KB a tile) was low for dense city tiles and high for open land. The new numbers: 450 KB a tile for a street-level city area, 46 KB a tile for a wide coarse area, both plus a 3 MB base. They come from two real runs in one city, so they are an estimate for other places (a quiet town is lighter, the centre of a big city can be heavier). The real size is shown when the download ends.
- **A world map is not cheap**: zoom 0-5 is over the 50 MB per-download rule, so Get ready does not save one. Lower zooms (0-3: 85 tiles, 0-4: 341 tiles) were not measured in time; `GetReady.includeWorld` and `GetReady.worldMaxZoom` are the switches if someone measures them. Without it the map outside the saved areas is blank offline, and Way back says so in one line.
- Two map downloads are needed (street detail and wide area), each user-started and inside 3,000 tiles and 50 MB. The wide area is 40 km around the hotel (the Way back distance plus 10 km if that is more than 30 km).
- A 30 km position is inside the wide area (40 km), at zoom 13 at most: roads and town names, not building detail.
