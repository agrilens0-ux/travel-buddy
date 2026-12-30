# 15. Technical performance benchmarking

## Travel Buddy: what was actually measured (2026-12-30)
Build: **release (R8-minified), versionName 0.23.0 (35)**, signed. Device: Android emulator `tm`, x86_64, Android 16, **2 GB RAM, software GPU**. This is **not a real phone**; absolute numbers are indicative only, ratios between runs are the useful part. n is small.

| Measure | Result | Method | Label |
|---|---|---|---|
| Release APK size | **68,270,136 bytes (about 65 MB)** | file size | MEASURED |
| Debug APK size | 105,151,613 bytes (about 100 MB) | file size | MEASURED (not what users get) |
| Cold start to first frame | **6,194 ms, 3,150 ms, 4,274 ms** (median 4.3 s) | `am start -W` after `force-stop`, 3 runs, 40 s apart | MEASURED, emulator |
| Warm start (app in background) | **331 ms, 342 ms** (2 valid runs; one run printed no value) | `am start -W` after Home key | MEASURED, emulator |
| Memory after cold start, idle on Home | **75.7 MB PSS**, 171 MB RSS, Java heap 5.3 MB, native heap 9.4 MB | `dumpsys meminfo` | MEASURED, emulator |
| Unit tests | 1,296 run, 0 failures, 2 skipped | Gradle 8.7, JDK 17 | MEASURED |
| 16 KB page alignment of native libraries (Android 15+ requirement) | 22 of 22 aligned (release) | script on the APK | MEASURED (earlier round) |
| Battery use | **NOT MEASURED** (an emulator cannot measure it) | | NOT VERIFIED |
| Scrolling smoothness, jank | **NOT MEASURED** (software GPU would mislead) | | NOT VERIFIED |
| Low-end device behaviour | **NOT TESTED** | | NOT VERIFIED |
| Network use | By design nothing is sent until a button is pressed; **not packet-captured** | code review only | NOT VERIFIED |

Important observation: the debug build on the same emulator took **25 to 30 seconds** to open its data ("Opening your data…"), the release build about **4 seconds**. Debug timing must never be quoted as user experience.

## Competitor figures that exist (all third-party or store; none measured by us)
| App | Download size seen | Source and date | Tracker count (static scan) | Label |
|---|---|---|---|---|
| Google Translate | about 50 MB | APKMirror, per research file I | 0 | third-party |
| Google Maps | about 73 MB | APKMirror | 1 | third-party |
| Organic Maps | 62 to 66 MB (about 62 MB on F-Droid) | F-Droid and APKMirror | 0 | third-party |
| TripIt | about 103 MB | APKMirror | 6 | third-party |
| Wanderlog | about 104 to 112 MB | APKMirror | 12 | third-party |
| Splitwise | about 110 to 133 MB | APKMirror | 2 | third-party |
| Booking.com (iOS) | 506.8 MB | App Store listing | NOT VERIFIED | DOC |
| Flighty (iOS) | 417.5 MB | App Store listing | NOT VERIFIED | DOC |
Source file: `research/I-gap-fill-offline-size-privacy.md`. Tracker counts come from Exodus Privacy reports of 2023 to 2024 and were read from search snippets, so treat them as MEDIUM-LOW. Android sizes vary by device (split APKs), iOS sizes are the App Store "size" field; do not compare across platforms.

**Reading:** Travel Buddy's release APK (65 MB) is in the same band as Google Maps and Organic Maps and smaller than TripIt, Wanderlog and Splitwise **as listed by a third-party mirror**. This is a sizing comparison only, it is not a quality statement. Travel Buddy's installed size grows with language packs and map areas (the Offline Center shows it).

## What cannot be said yet
Startup, memory, battery, jank, network use and low-end behaviour of competitors were never measured. Any claim that Travel Buddy is faster or lighter than a competitor would be **unsupported**.

## Reproducible benchmark procedure (for the real-phone round)
Use one mid-range and one low-end Android phone (record model, Android version, free storage, battery health, brightness, airplane mode on or off), apps installed from the stores, signed in only where an account is unavoidable, same Wi-Fi.
1. **Cold start:** `adb shell am force-stop <pkg>`; wait 10 s; `adb shell am start -W -n <pkg>/<activity>`; record TotalTime; 10 runs; report median and worst.
2. **Warm start:** Home key, wait 5 s, repeat; 10 runs.
3. **Memory:** after 60 s idle on the first screen: `adb shell dumpsys meminfo <pkg>` (TOTAL PSS); again after the 30 tasks of doc 09.
4. **Jank:** `adb shell dumpsys gfxinfo <pkg> reset`, scroll the main list for 30 s, `dumpsys gfxinfo <pkg>` and record the percentage of janky frames. Real GPU only.
5. **Battery:** `adb shell dumpsys batterystats --reset`, run a 30-minute scripted session (translate 10 phrases, 3 map views, add 5 expenses), then `dumpsys batterystats <pkg>` or Battery Historian; same brightness; screen on.
6. **Network:** run through a capture proxy or `adb shell dumpsys netstats` per UID for the same session; list hosts contacted. Travel Buddy should show none until a button is pressed.
7. **Offline start:** airplane mode, repeat 1 and 2.
8. **Low storage and low RAM:** repeat 1 with 1 GB free.
Never publish a result without the device, date and number of runs.
