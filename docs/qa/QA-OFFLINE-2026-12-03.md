# Offline QA, Travel Buddy 0.21.0, 2026-12-03/04

Tester: automated QA agent on a private headless AVD (copy of `tm`, port 5640, 3 GB, Android 36.1, no SIM, 1 GB free storage).
Builds: signed release `TravelBuddy-64bit.apk` (v0.21.0, id `com.travelbuddy.app`) for cold start, first run and lock; debug `-PtestIdSuffix=.off -Pwithx86` for everything else (screenshots).
Method: prepared with internet (Japanese and Vietnamese packs, Japanese Vosk speech, Whisper Light + engine, one 21.8 MB map area, trip "Japan Trip" with two plan events, one document, one expense), then `svc wifi disable`, `svc data disable`, airplane mode on, and re-tested. Then back online, and a download cut mid-way.

Legend: Pass = works offline as promised. Fixed = bug found and fixed on this branch (commit named). Improve = works but confusing, not changed. Bug = not fixed. N/T = could not test here.

## Results

| # | Area | Check | Result | Notes |
|---|------|-------|--------|-------|
| 1 | Prep | Language packs, Vosk, Whisper, map area downloads online | Pass | Japanese 60 MB, Vietnamese; Vosk Japanese 94 MB; Whisper Light 180 MB incl. engine; map 21.8 MB |
| 2 | Offline banner | "Offline. Your data, saved languages, maps, phrases, answers and reminders all still work." on every tab, instantly | Pass | Disappears within seconds when online returns, no restart |
| 3 | Translate text (Chat) | English to Vietnamese with no internet | Pass | "Ga xe lua o dau" in a few seconds (screenshot) |
| 3a | Translate Chat | Sending with a missing pack (Hindi) | Improve | Nothing happens on Send; only the standing "Hindi not on this phone yet" line explains it |
| 3b | Translate Chat | Reply bubble is cut when keyboard is open | Improve | Small window, bubble clipped under the "Open in Google Translate" row |
| 3c | Translate Chat | "Open in Google Translate" link shown while offline | Improve | Cannot work offline; hide or grey it when offline |
| 4 | Speak / Talk voice | Offline engines | N/T | Headless emulator has no microphone input. UI states shown correctly: "Understanding English: On this phone. No internet, so listening is done on this phone." |
| 4a | Listening line | "Understanding English with On this phone." | Fixed | Commit "Listening line reads ...": now "Understanding English: On this phone." |
| 5 | Camera translate | Capture and OCR of Latin text offline | Pass | Reads on the phone, "No text found" for the empty virtual scene |
| 5a | Camera translate | Japanese, Chinese, Korean, Hindi (Devanagari) readers offline | Fixed | Showed "Could not read the photo: Waiting for the text optional module to be downloaded. Please wa..." (jargon, and a dead end offline). These readers are Google Play services modules fetched on first use. Fixed by declaring the modules in the manifest so Play services fetches them when online, and by plain wording. Needs a device with Play services to confirm the pre-fetch; verify on a real phone after install |
| 6 | Phrasebook | Offline, Japanese and Vietnamese | Pass | Opens on the empty "Saved" tab; **Improve**: open on Basics when there are no saved phrases |
| 7 | Maps | Saved area renders offline | Pass | identical to online (screenshot) |
| 7a | Maps | Pan or zoom outside the saved area | Fixed | Was a completely blank cream square with no message. Now a card: "No map is saved for this spot, so it shows blank offline. Zoom out, or go back to a saved area." with Zoom out and Go to saved map. Verified on device |
| 7b | Maps | World view offline | Pass | Bundled world map shows to about zoom 5 |
| 7c | Maps | Search | Pass | Only saved places; text says so plainly |
| 7d | Maps | Opening Maps does not jump to the saved area | Improve | Always starts at world view; the "Offline, 1 saved map" chip does not say where it is. The new Go to saved map button helps only once zoomed in |
| 7e | Maps | Saved area country tag | Improve | Tagged with the country the phone is in when saving (shows "United States" for an Indian map on the emulator). Saving a Japan map from home tags it with the home country |
| 7f | Maps | GPX, Map Tools, route | N/T | Not exercised (no GPS fix reached the app on this emulator) |
| 8 | Nearby | Offline text | Pass | "You are offline. The saved list below is still available. Press update while online to save places." |
| 8a | Nearby | "Learn about this area" button greyed with no reason | Fixed | Now says "You are offline. Tap this while you have internet and the notes are kept for later." |
| 9 | Places (destinations) | List, detail, photos offline | Pass | Photos and text are bundled |
| 10 | Guide | Country guide offline | Pass | "Works offline, already on your phone" |
| 10a | Guide | Ask AI with no key | Pass | Plain "Add your key in AI settings" (online AI N/T: no key) |
| 11 | Planner | Create plan offline | Pass | Built-in curated plan |
| 12 | Trip, My plan | Add and view activity offline | Pass | **Improve**: default start time is the phone clock (e.g. 01:00) but is read as destination time; and "1900" is rejected, "19:00" needed ("Use a time like 14:30" is a fair message) |
| 13 | Trip, Documents | Add and list offline | Pass | Encrypted store works offline |
| 14 | Ready check | Offline items | Pass / Fixed | Language pack, offline speech, itinerary show correctly. "Offline maps: Not done" was wrong when the map was saved while at home (country tag = home) even if it covered the hotel. Fixed: a saved map also counts if it contains the hotel pin |
| 14a | Ready check | Weather | Pass | "No forecast saved yet. Could not get the forecast. Try again with a connection." |
| 15 | Packing | Suggest list, weights | Pass | Offline |
| 16 | Money | Expenses offline | Pass | Add, totals; **Improve**: "Enter what it was for" appears far below the field; the What for field is required |
| 16a | Money | Converter offline | Pass | "Rates updated today (4 Dec 2026)", 1,000 JPY = 6.22 USD. **Improve**: offline it could say "saved rates" explicitly |
| 17 | SOS | Offline numbers | Fixed | With no network the app only knows the phone's home region, so SOS in Japan (airplane mode) showed United States 911 while Destination facts showed Japan 110/119. Now a button offers the active trip country's numbers. Still not automatic by design (a traveller at home planning a trip must not get foreign numbers) |
| 18 | Take me back | Offline page | Pass | Clear: "GPS only: no internet, map or signal needed", states what is not available (turn-by-turn, no saved map). Compass/GPS N/T (no fix) |
| 19 | Menu pages | Destination facts, Help, All settings, Backup and security offline | Pass | "Offline: showing what is saved on the phone." |
| 20 | Offline Center | Sizes and states | Pass | 400.2 MB used, 780 MB free. Rows have real sizes. **Improve**: language rows say "About 52.0 MB (shared with English)" for each pack, so two packs show 104 MB (an average, honest "About") |
| 20a | Offline Center | Map row showed "us" | Fixed | Now the country name |
| 20b | Offline Center | Language Get more page "Back to Speak" although opened from Offline Center | Improve | Back goes to Speak |
| 21 | Downloads offline | Tapping Download for a pack | Fixed | Said "This phone is not on an unmetered Wi-Fi right now... or tick the box above" (wrong advice when there is no internet at all) and "Failed: No internet connection..." Now "No internet right now, so downloads will not start. Languages already on this phone keep working." and "Could not download. There is no internet right now..." |
| 21a | Download cut mid-way | Airplane mode during a Korean pack download | Fixed / Improve | The button said "Downloading... tap to cancel" with no hint for up to 5 minutes. Now reads "Waiting for internet... tap to cancel". The 5 minute internal give-up is unchanged |
| 22 | Recovery | Back online without restart | Pass | Banner gone, Nearby offline line gone, downloads allowed again |
| 23 | Reminders | WorkManager reminder with airplane mode on | Pass | "Reminder test" plan reminder posted at the exact time offline |
| 24 | Backup file | Create encrypted backup offline | Pass | 6 KB `.tmb` written to Downloads. Restore N/T this run |
| 25 | Erase all | Wrong-PIN wipe | N/T live; code reviewed | `AppDb.wipeReal` is fully local, cancels WorkManager jobs, clears prefs/files/notifications. Downloaded packs, Vosk, Whisper and maps are kept on purpose (stated in `WipeList`) |
| 26 | App lock | Release build, PIN, offline | Pass | System unlock prompt, then app opens offline |
| 27 | First run offline | Fresh release install in airplane mode | Pass | Onboarding, Home, Chat all work; "Hindi not on this phone yet" |
| 28 | Online-only features | Compare (Flights and hotels), Gemini listening, currency refresh, Places photos | Partly N/T | Compare and Gemini belong to the online QA branch. The saved-rate converter and bundled photos work offline. Compare has "No internet connection. Connect to Wi-Fi or mobile data and try again." in code (not exercised on screen) |
| 29 | Crash report | "The app closed unexpectedly last time" | Improve | Appeared after the emulator killed the app during heavy load (ANR record). Honest wording, but a first-run user sees it on Home |
| 30 | Cold start | Release v0.21.0, loaded emulator with two other AVDs and Gradle | Measured | 2.0 to 2.5 s to the unlock prompt (release, warm file cache), debug 3.1 to 3.7 s to Home. First start after install on this PC took 5 to 11 s |
| 31 | Battery | Offline idle | Pass (indirect) | No polling found; reminders use WorkManager. No measurable drain test possible on an emulator |

Counts: 31 groups, Pass about 22, Fixed 10, Improve 14 (several rows hold more than one), Bug (unfixed) 0, N/T 5.

## Unfixed items and how to reproduce

- Translate Chat, Send with a missing language pack gives no message: Translate, Chat, pick Hindi without the pack, type text, Send.
- Phrasebook opens on the empty Saved tab: Translate, Chat, Phrases.
- Map starts at world view, not at the saved area: airplane mode, Explore, Maps.
- Saved map tagged with the phone's country not the map's country: save a map while in country A that covers country B. Ready check is now correct if the map covers the hotel.
- Default plan time uses the phone clock: Trip, My plan, Add activity.
- Offline Center language sizes are an average, not per pack.
- Camera pre-fetch of Japanese/Chinese/Korean/Hindi readers needs confirming on a real phone with Play services (the emulator build does not have the modules before first use).

## What was not tested

Microphone based listening (Vosk, Whisper, Google), compass and GPS (no fix reached the app), GPX import, restore from backup, live erase, real notification wake-up under Doze, battery, Gemini and Compare online-only text on screen, group sync, and anything needing a SIM.

## Screenshots

`docs/qa/offline/`: chat offline, saved map, blank map before and after the fix, phrasebook, places, trip page.
