# Launch checklist: Travel Buddy 0.23.0 (build 35)

Status written 2026-12-28 from the branch `launch-prep-and-simplify`. Three groups:
**A** needs the owner, **B** needs real devices, **C** engineering that is done or left.
Nothing below was run on a real phone. Everything marked "tested" was tested on an Android 16 emulator only.

## A. Only the owner can do these (blockers)

| # | Item | Why it blocks | What to do |
|---|---|---|---|
| A1 | Privacy policy and Terms: owner name and contact email | `docs/PRIVACY-POLICY.md` and `docs/TERMS.md` still contain `[OWNER NAME]`, `[CONTACT EMAIL]` and a DRAFT banner. Google Play and the App Store both need a public policy URL. | Fill in the two placeholders, have a lawyer review, publish at a public URL, link it in the store listings. The same texts are shown inside the app (Menu > Help). |
| A2 | Privacy policy completeness | It does not name the optional AI providers (Anthropic, OpenAI, Gemini, Groq), the live price comparison, ML Kit and Google model downloads, or Bluetooth/Wi-Fi group sync. The store data-safety forms cannot be answered accurately without this. | Add a short paragraph for each, then answer Play "Data safety" and Apple "App Privacy" from the final text. |
| A3 | Apple export compliance | The app encrypts backups, documents and group files (AES-GCM). Whether the declaration is "uses non-exempt encryption" is a legal answer. I did not set `ITSAppUsesNonExemptEncryption`. | Decide with a lawyer, then add the key to `ios/project.yml`. |
| A4 | Weather source licence | The free Open-Meteo service is for **non-commercial** use only. | If the app is sold, has ads or is run as a business: buy a commercial Open-Meteo plan or change the weather source. Credit text "Weather data by Open-Meteo.com" must be visible near the forecast (not checked). |
| A5 | Confirm two licences | SQLCipher and ZXing state no licence in their package metadata (`docs/CREDITS.md` marks them "confirm"). | Check https://www.zetetic.net/sqlcipher/license/ and https://github.com/zxing/zxing, then edit the two rows. |
| A6 | Release signing key | Release builds sign with `keystore.properties` (not in git). A Play bundle build now **fails** without it. | Keep `travelbuddy-release.jks` and its password backed up in two places (see `docs/SIGNING.md`). Losing it means no future updates. Use Play App Signing. |
| A7 | Store accounts and listings | Not started. | Google Play Console and Apple Developer accounts, app name, description (say **English only**), screenshots, icon, category, content rating, support email. |
| A8 | Decide the default lock delay for iPhone | Android now defaults to 2 minutes (user can pick 30 s to 15 min). iPhone is 30 s with no setting. | Decide whether iPhone should match (see `docs/IOS-CATCHUP-SIMPLIFY.md`). |
| A9 | Native-speaker review of the curated phrases | The 80 phrasebook sentences have hand-written Japanese in `logic/CuratedPhrases.kt` (the machine translator got "table for two" and "the bill" wrong). It was written by the assistant and not yet checked by a native speaker. Spanish, French, German, Italian, Portuguese, Chinese and Korean tables were added the same way (logic/CuratedMore.kt) and need review too; other languages still use the machine translator. | Have a Japanese speaker check the 80 lines, then add the next languages (Spanish, French, German, Italian, Thai, Korean, Chinese) the same way: one table each, the test checks all 80 are present. |
| A10 | Play permission declarations for "Keep my trail" | The app has a foreground service of type location (SOS > Keep my trail, started only by a tap, visible notification, ends on its own) and the permission FOREGROUND_SERVICE_LOCATION. Play asks for a declaration and a short demo video. It does not use background location permission and never sends text messages by itself (Play restricts SMS permissions). | Fill the Play Console "Foreground service" declaration; update the privacy policy with one sentence on the on-phone trail. |

## B. Needs real devices (not possible on this PC)

Test on at least: one cheap Android phone (3 to 4 GB RAM), one recent Pixel or Samsung, one Android 13 and one Android 15/16 device.

- [ ] Fresh install: Welcome > name > "Where are you going?" > Get me ready. Confirm the language pack and map download finish over Wi-Fi and the Translate pair is correct.
- [ ] Speak, Two-way and Camera translation with the real microphone and camera, with the permission denied once, then allowed.
- [ ] Offline: airplane mode after the downloads. Translate, Phrases, SOS, Documents, Maps (saved area) must all work.
- [ ] GPS: Take me back, Maps start position, Nearby, SOS location text.
- [ ] Sync nearby and Sync on Wi-Fi between two real phones (not testable on emulators; Wi-Fi sync needs the same network or a hotspot).
- [ ] Group flow: create, copy invitation message, friend opens Money > Split and taps Join, exchange updates both ways, check "who pays whom" matches.
- [ ] Notifications: plan reminder, document expiry, safety check-in. Test with battery saver on (check-in and reminders can be minutes late; the check-in screen says so).
- [ ] Backup: create, restore on a second phone. Wrong password. Erase all data. Decoy PIN opens the decoy and shows no real data.
- [ ] Phone PIN prompt: with 2 minutes lock delay the app should not ask again within 2 minutes.
- [ ] Speed: cold start on the cheap phone with the **release** build (emulator median was 1.3 s on this PC; real phones differ).
- [ ] Large text (font scale 1.3 and larger), dark mode, TalkBack on the main path, right-to-left language (Arabic or Hebrew) in Translate.
- [ ] Android 15 or 16 edge-to-edge: every screen clear of the status and navigation bars, with and without gesture navigation.
- [ ] Release build only (not debug): install the Play-style bundle, check nothing is missing after R8 shrinking (Vosk, SQLCipher, MapLibre, ML Kit all load).

### iPhone
- [ ] Needs a Mac with Xcode. Run `xcodegen`, build, run `swift test` for TravelMateCore and the app tests.
- [ ] Apply the changes listed in `docs/IOS-CATCHUP-SIMPLIFY.md` (the iPhone UI still has the old five-tab layout).
- [ ] Add the offline-map tile cap (3,000), User-Agent and 4-request limit on iPhone (Android has them; the MapLibre iOS API was not confirmed here).
- [ ] TestFlight with 3 to 5 real people before submitting.

## C. Engineering state

Done and verified by unit tests (1,231 pass, 0 fail) and/or the emulator:
- Target SDK 35, edge-to-edge insets handled, release signing guard. **CORRECTION 2026-12-29: Google Play now requires target SDK 36 for new apps and updates (since 2026-08-31), and 16 KB native-library alignment from 2027-02-01. See docs/audit/10-RELEASE-READINESS.md (CMP-001, CMP-002, CMP-003).**
- First-run flow, four tabs, simplified Home, Translate, Money, Menu, Maps, Nearby, group join, lock delay choice.
- Credits page lists every bundled library and data service.
- Money: 3-decimal currencies (KWD, BHD, OMR) are refused with a clear message (amounts are kept to 2 decimals; documented in `docs/KNOWN-LIMITS.md`).

Known limits to say honestly in the store listing:
- The app is **English only** (about 1,370 hard-coded strings; moving them to resources is a large separate task).
- Reminders and the safety check-in use the phone's scheduler and can be late in battery saver. They are not exact alarms.
- Sync nearby works between Android phones only; between Android and iPhone use the update file or Wi-Fi sync.
- Real microphone, camera, GPS and Wi-Fi sync have not been tested on a device.

Engineering left (none blocks launch):
- [ ] Move UI text to Android string resources (needed before adding any language).
- [ ] Safety page: split Backup, PIN and Contacts into separate pages (needs a navigation change).
- [ ] Documents: sort by soonest expiry, date picker instead of typing dates, vault lock like the wallet.
- [ ] Search: result type icons. Home and lock-screen widget for the next plan.
- [ ] Annual: raise target SDK each year (Play deadline is in August), re-test notifications and foreground services.

## D. Release steps (once A and B are done)
1. Raise `versionCode` (and `versionName` if needed) in `app/build.gradle.kts`; build with `./gradlew bundleRelease` (needs `keystore.properties`).
2. Upload the `.aab` to Play Console internal testing; install from the Play link on the test phones; repeat group B on that build.
3. Fill Data safety, content rating, permissions declarations (foreground services for microphone and data sync, location, Bluetooth, nearby Wi-Fi, notifications).
4. Staged rollout: 5 percent, 20 percent, 100 percent, watching crash reports (the app has an in-app crash report and Play vitals).
