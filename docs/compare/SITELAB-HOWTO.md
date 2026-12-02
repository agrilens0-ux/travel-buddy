# Site Lab: how to run the price-reading test on your phone

Site Lab is a small test app (about 2 MB). It opens flight and hotel websites in a hidden browser on YOUR phone and records which ones show readable prices, which ones block, and how long and how much data each takes. Nothing is booked, nothing is logged in, no personal data is read or sent. The only thing you send is the result file, and only if you choose to share it.

The file to install is `TravelBuddy-sitelab-debug.apk` (in this folder). It is a **test build** signed with a throw-away debug key. It is NOT the Travel Buddy app and does not touch it; it installs next to it as a separate app called "Site Lab".

## 1. Install

1. Copy `TravelBuddy-sitelab-debug.apk` to the phone (USB, Drive, WhatsApp to yourself).
2. Open it from the Files app. If Android asks, allow "Install unknown apps" for that app, then tap Install.
3. Open **Site Lab**. Allow notifications if asked (only needed for the background test).

The APK contains code for ordinary 64-bit and 32-bit phones; it has no native libraries, so it runs on any Android 8 or newer.

## 2. Run it on Wi-Fi

1. Connect to your normal home Wi-Fi.
2. On the **Home** tab choose: **Both**, **Standard (2)**, **2** sites at once.
3. Tap **Run survey**. The **Search** tab opens and fills in live: site, route, state (PRICE = prices found, FORM = only a search form, BLOCK = the site refused us, ERR = error page, BLANK = empty page, NOLD = did not load), seconds, number of prices found, lowest price.
4. It takes about 25 to 35 minutes for everything. You can switch tabs, rotate the phone or use other apps; it keeps going. If you can, keep the phone charging and leave the app open on the Search tab: that gives the cleanest result. (Part of this test is how it behaves in the background, so also try leaving it once.)
5. When the Search tab header says **Done**, go to the **Other** tab and tap **Share results**. Choose WhatsApp / Gmail / Drive and send it to me. Two files go out: a text table and a JSON file with every detail.

## 3. Run it again on mobile data

Turn Wi-Fi off, use your mobile data (Jio / Airtel / Vi), and do the same again. A survey uses roughly 150 to 250 MB in total (the table has an MB column per site), so use a plan with enough data. Websites often treat mobile-data networks differently from Wi-Fi, which is exactly what we want to see. In the Share message, please say which network (Wi-Fi or Jio/Airtel/Vi) the run was on.

## 4. Please do not

- Do not press Run survey more than about once an hour. Each site is opened at most 3 times an hour (the app enforces this and skips a site that already had 3), and if a site blocks us the app leaves it alone for the rest of that run. This is on purpose: we do not want to annoy these sites or get your phone's address limited.
- Do not install it on other people's phones for a "test" without telling them what it does.

## 5. What happens to the data

Results stay in the app until you tap Share. Share only sends what the app shows (site names, states, seconds, the lowest price found, a short piece of each page's text). Uninstall the app to remove everything.

## For me (developer): reading the result

The JSON has one entry per site and route with `state`, `seconds`, `prices`, `minPrice`, `rxBytes` (bytes downloaded while that site ran; shared when two sites run together), `requests`, `blockedRequests` (images, fonts, ads skipped to save data), `textHead` and, for PRICES, `sampleRows` and `fullText` (up to 20000 characters of page text, used to prove a parser is possible).
