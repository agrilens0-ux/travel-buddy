# 10. Release readiness: store compliance, licensing, release engineering

Audit date: 2026-12-29. Branch `launch-prep-and-simplify`, HEAD `70e64d0`, version 0.23.0 (build 35). Audits 46 to 49 (audit 50 is `09-REAL-DEVICE-TEST-PLAN.md`).
Read-only audit: no source file was edited, no Gradle, adb or emulator was run. Official pages were fetched on **2026-12-29** (every "accessed" date below). This is not legal advice: licensing items are flagged for the owner and a lawyer, not decided.

Labels: CONFIRMED = checked in this repo or on an official page today. UNVERIFIED = could not be verified here (page did not render, needs a Mac, a device, or a build). OWNER ACTION = only the owner can do it.
Severity: P0 blocks release, P1 high, P2 medium, P3 low.

## Summary

| Severity | Count |
|---|---|
| P0 | 3 |
| P1 | 13 |
| P2 | 19 |
| P3 | 14 |
| Total | 49 |

Three P0 items stop a Google Play release of this build today: target API 35 is below the level Play has required since 2026-08-31 (CMP-001), two native libraries are not 16 KB aligned and Play stops accepting such updates on 2027-02-01 (CMP-002), and the optional Whisper feature downloads a native `.so` from GitHub, which Play policy forbids (CMP-003).

How CONFIRMED the ELF facts are: I read the program headers of every `.so` in the existing `app/build/outputs/apk/release/app-release.apk` (71,823,767 bytes, built 2026-12-29 23:00) with a small read-only Python script. This is the real current build, not a guess.

---

## Audit 46. Google Play

### CMP-001 | audit 46 | P0 | CONFIRMED | `app/build.gradle.kts:37`, `:15`
**Target SDK 35 is below the current Play requirement (36).**
Evidence: official page https://developer.android.com/google/play/requirements/target-sdk (accessed 2026-12-29): "Starting August 31 2026: New apps and app updates must target Android 16 (API level 36) or higher to be submitted to Google Play." An extension to 2026-11-01 existed and has also passed. Existing apps at 35 stay available to new users (needs 35 or higher), but any new app or update must be 36. `targetSdk = 35` at line 37; the comment at line 15 ("Google Play requires new uploads to target API 35 or higher (checked 2026-12-27)") and `docs/LAUNCH-CHECKLIST.md` section C ("Target SDK 35 (Play requirement)") are stale. This is a new app, so it falls in the "new apps" rule.
Action: raise `targetSdk` to 36 and re-test. Android 16 changes for apps that target 36 (source https://developer.android.com/about/versions/16/behavior-changes-16, accessed 2026-12-29): edge-to-edge opt-out removed (app already handled 35, re-check); predictive back on by default and `onBackPressed` no longer called (check every `BackHandler` and the PIN/lock screens); orientation and resizability limits ignored on screens of 600 dp and wider (tablets, foldables: check layouts); `elegantTextHeight` ignored (Thai, Arabic, Tamil text). Needs AGP upgrade first (RLS-001). Update the stale comment and checklist.

### CMP-002 | audit 46 | P0 | CONFIRMED | release APK `lib/arm64-v8a/libsqlcipher.so`, `lib/arm64-v8a/libimage_processing_util_jni.so`
**Two native libraries are 4 KB aligned, not 16 KB aligned.**
Evidence: https://developer.android.com/guide/practices/page-sizes (accessed 2026-12-29): "all apps targeting Android 15 (API level 35) and higher must support 16 KB memory page sizes on 64-bit devices on Google Play. Starting February 1, 2027, if your app updates don't support 16 KB memory page sizes, you won't be able to release these updates." That is 34 days from today. ELF LOAD alignment found in the current release APK: `libsqlcipher.so` = 4096, `libimage_processing_util_jni.so` = 4096 (CameraX 1.3.4, `app/build.gradle.kts:147-150`). All other arm64 libraries read 16384: libandroidx.graphics.path, libjnidispatch (JNA), liblanguage_id_l2c_jni, libmaplibre, libmlkit_google_ocr_pipeline, libsherpa-onnx-jni (this is the 696-byte placeholder, not the real engine, see CMP-003), libtranslate_jni, libvosk.
Zetetic says SQLCipher for Android supports 16 KB pages from 4.6.1 (https://www.zetetic.net/blog/2025/06/26/sqlcipher-for-android-16kb-page-size-support/, found through search 2026-12-29; blog text not opened, so the version number is UNVERIFIED in detail). The app uses `sqlcipher-android:4.5.6` (`app/build.gradle.kts:131`). CameraX version that fixes `image_processing_util`: UNVERIFIED (check the CameraX release notes; 1.3.4 is not aligned).
Also not checked: zip alignment of the `.so` entries (`zipalign -c -P 16 4`), which needs Android SDK build-tools 35+ and was not run. AGP 8.5.2 is above the 8.5.1 minimum named by the page, so it is expected to be fine.
Action: upgrade `sqlcipher-android` to a 16 KB build and `camera-*` to a release that ships aligned libraries; rebuild; re-run the ELF check on the new APK/AAB; run `bundletool dump config | grep alignment` (expect `PAGE_ALIGNMENT_16K`); boot an Android 15+ 16 KB emulator image or Pixel 8/9 developer toggle and open the app. SQLCipher upgrade must be tested against an existing encrypted database from build 35 (same-file open, no re-key) before shipping, because users with data must not lose it (see RLS-004).

### CMP-003 | audit 46 | P0 | CONFIRMED (code) / policy text CONFIRMED | `app/src/main/java/com/travelmate/app/speech/WhisperNative.kt:27-92`, `app/build.gradle.kts:96-100`, `docs/SIZE-AND-SPEED.md` "Clearer listening"
**The optional "Clearer listening" feature downloads a native library (`libsherpa-onnx-jni.so`) from GitHub at run time and loads it with `System.load`.**
Evidence: Google Play Device and Network Abuse policy, https://support.google.com/googleplay/android-developer/answer/9888379 (accessed 2026-12-29): "an app may not download executable code (such as dex, JAR, .so files) from a source other than Google Play." The exception is code that runs inside a VM or interpreter with indirect API access (for example JavaScript in a WebView), which a native `.so` is not. The SHA-256 pin, read-only file and size check make it safe technically but do not change the policy. The Whisper model weights are data (not code), which is a different case.
Related, Apple: Review Guideline 2.5.2 (https://developer.apple.com/app-store/review/guidelines/, accessed 2026-12-29) forbids downloading code that introduces or changes features. I did not find an iOS equivalent of this download in `ios/` (grep for engine downloads found none); UNVERIFIED on a Mac.
Action (owner decides): (a) ship the Play build without this engine and hide the feature; or (b) deliver the engine through Google Play itself (put the library inside the AAB, or in an on-demand dynamic feature module; whether Play accepts a dynamic feature module for this is UNVERIFIED here, confirm in Play documentation); or (c) keep the download only for a non-Play (direct APK) channel. Ask Play support if unsure. The 25 MB saved by the current design returns under (b).

### CMP-004 | audit 46 | P1 | CONFIRMED | `app/src/main/java/com/travelmate/app/compare/KeepAliveService.kt:50`, `getready/GetReadyRunner.kt:194`, `AndroidManifest.xml:140-149`
**No `onTimeout` handler for `dataSync` foreground services, which time out after 6 hours on targetSdk 35 and higher.**
Evidence: https://developer.android.com/about/versions/15/behavior-changes-15 (accessed 2026-12-29): dataSync services get 6 hours in total per 24 hours; the system calls `Service.onTimeout(int,int)` and "make sure to call `stopSelf()` within a few seconds. (If you don't stop the app right away, the system generates a failure.)" After the limit a new dataSync start throws `ForegroundServiceStartNotAllowedException`. `grep onTimeout` over `app/src/main/java` finds nothing. Two dataSync users: price comparison `KeepAliveService`, and WorkManager's `SystemForegroundService` for Get ready downloads. Whether WorkManager 2.9.1 (`app/build.gradle.kts:166`) implements `onTimeout` itself: UNVERIFIED (I believe it was added in a later 2.x release; check the release notes).
Likelihood is low (a comparison or a download is minutes, not 6 hours), but a stuck download over bad hotel Wi-Fi is the realistic case. Google also advises user-initiated data transfer jobs for explicit user downloads.
Action: implement `onTimeout` in `KeepAliveService` (stop, notify); update WorkManager if needed; consider a test with the app-compat flag for timeouts.

### CMP-005 | audit 46 | P1 | OWNER ACTION | Play Console > App content
**Foreground service declarations (4 types in the manifest).**
Evidence: https://support.google.com/googleplay/android-developer/answer/13392821 (accessed 2026-12-29). For each type used by apps targeting 34+ Play asks: description, user impact if interrupted, a link to a video of the user steps that start it, and a use case. Per type video rules: location = user starts location sharing or active navigation; microphone = user actively records or gives voice commands; dataSync = a user action that starts a download, backup, upload or sync (not fully automatic). Manifest: microphone `ConversationService` (`AndroidManifest.xml:125-128`), location `GuidanceService` (`:130-133`, directions guidance), location `LiveShareService` (`:135-138`, the "Keep my trail" service despite its class name), dataSync `KeepAliveService` (`:140-143`) and WorkManager `SystemForegroundService` (`:146-149`). All are `exported=false` and user started (verified in code comments and `startForegroundService` call sites).
Action: record four short screen videos on a real device (Conversation, Directions with screen off, Keep my trail with Stop button, Get ready download) and fill the form. Notes for the form: location services need a runtime location permission granted before start (page); no `ACCESS_BACKGROUND_LOCATION` (CMP-008). Update the privacy policy with one sentence on the on-phone trail (checklist A10).

### CMP-006 | audit 46 | P1 | OWNER ACTION | `docs/PRIVACY-POLICY.md:5-7`, `docs/TERMS.md`, `app/src/main/assets/help/privacy.md`
**Privacy policy not publishable: placeholders, DRAFT banner, no public URL, incomplete.**
Evidence: Play Data safety page (https://support.google.com/googleplay/android-developer/answer/10787469, accessed 2026-12-29): every developer "must complete the form and link a privacy policy, even if the app collects no user data." Policy still has `[OWNER NAME]`, `[CONTACT EMAIL]`, `[Confirm any local age rule]`. Checklist A1, A2 already say this. Additional gaps found now, beyond A2: the policy table lists no tile requests (OpenFreeMap sees IP address and the map area viewed), no Overpass mirrors (four public servers, `nearby/Nearby.kt:76-77`), no routing server (start and end coordinates go to routing.openstreetmap.de, `logic/Routing.kt:28`), no model downloads (alphacephei.com, huggingface.co, GitHub), no weather coordinates (rounded to 0.01 degree, `logic/WeatherLogic.kt:15`), no ML Kit "metrics" notice that ML Kit terms require (see LIC-013), no Google Play services Nearby, no price-comparison websites. The sentence "Your location ... is not sent to us" is true, but start and end points of a route do leave the phone to a third party; say so plainly.
Action: owner fills placeholders, adds the missing rows, lawyer reviews, publish at a stable HTTPS URL, put the same URL in Play, App Store and in-app (`assets/help/privacy.md` must match `docs/PRIVACY-POLICY.md`).

### CMP-007 | audit 46 | P2 | OWNER ACTION | Play Console > Data safety
**Data safety answers: what the form turns on.** Rules from the page above: data processed only on device need not be declared; data sent off the device must be declared even if held only briefly in memory ("ephemeral" is declared but not shown on the listing); SDK-collected data counts; "optional" only if every user can skip it; answer whether all data is encrypted in transit (all endpoints in code are `https://`; I found no `http://` request URL except the XML namespace `http://www.topografix.com`); answer the deletion question.
Mapping (owner confirms; I do not decide):
- Approximate or precise location: leaves the phone as route start/end (routing.openstreetmap.de), as the viewed area (Overpass, tiles, Wikipedia geosearch) and rounded to 2 decimals (Open-Meteo). Whether a user-requested transfer to a third-party public service is "collected" or "shared" under Play's definitions is the owner's call; the page says user-initiated transfers to service providers are generally not "sharing", but they still leave the device. Options: declare location as collected (ephemeral, optional, app functionality), or document why not.
- App activity / other user-generated content: text sent to an AI provider only when the user adds their own key (optional). Text sent to the provider "after personal details are removed": that claim must be true in code (not audited here).
- Device or other IDs: none found; no ad ID permission in the manifest.
- Photos and audio, contacts, financial info, health (medical card), messages: stay on device (the app opens the SMS app; see CMP-009). Backup file is user exported, encrypted AES-GCM.
- Google Play services / ML Kit: Google collects usage metrics from ML Kit (https://developers.google.com/ml-kit/terms, accessed 2026-12-29). Check Google Play SDK Index guidance for ML Kit and Nearby when filling.
- Encryption in transit: yes (TLS). Deletion: no accounts; data is on the phone; "Erase all data" and uninstall.
Evidence of mismatch risk: `docs/LAUNCH-CHECKLIST.md` A2 (policy and form must come from the same final text).

### CMP-008 | audit 46 | P3 | CONFIRMED | `AndroidManifest.xml` (whole file)
**Background location: not requested.** No `ACCESS_BACKGROUND_LOCATION` (checked: 22 permissions, none is background location). Location is used only with a visible foreground-service notification started by a tap. No Play background-location declaration or video is required for that permission. Source for the permission rule: https://developer.android.com/about/versions/11/privacy/location (linked from the target-SDK page, not opened separately; UNVERIFIED in detail). The location foreground service types still need the declaration in CMP-005. Note `docs/KNOWN-LIMITS.md` "Way back" says it never watches in background: consistent.

### CMP-009 | audit 46 | P3 | CONFIRMED | `logic/SosLogic` / `logic/Modes.kt:97`, `ui/SosScreen.kt:73`, `ui/EmergencyKitScreen.kt:243`, `ui/HomeScreen.kt:621`
**SMS: no declaration needed.** The app builds `smsto:` with `Intent.ACTION_SENDTO` and `sms_body`; no `SEND_SMS`, `READ_SMS`, `RECEIVE_SMS` or call-log permission is in the manifest. https://support.google.com/googleplay/android-developer/answer/10208820 (accessed 2026-12-29) lists the restricted SMS and call-log permissions and says the SMS Intent is the compliant alternative. Keep it this way; never add `SEND_SMS` later without a declaration. The store text must not say the app "sends" a message by itself (KNOWN-LIMITS already says the user presses send).

### CMP-010 | audit 46 | P3 | CONFIRMED | whole app
**Account deletion: not applicable.** https://support.google.com/googleplay/android-developer/answer/13327111 (accessed 2026-12-29): the requirement applies to apps that let users create an account; offline-only accounts are out of scope. The app has no accounts. In the Data safety deletion question and the policy, say: data is only on the phone, deleted by "Erase all data" or uninstall. Note: the group feature uses a shared key and a group "invitation", not an account.

### CMP-011 | audit 46 | P2 | OWNER ACTION | Play Console > App content
**Content rating, target audience, and other App content forms.** Content rating questionnaire is required for every app; unrated apps "may be removed" (https://support.google.com/googleplay/android-developer/answer/9859455, accessed 2026-12-29). Also complete target audience (the policy's "Children" paragraph has an unfilled "[Confirm any local age rule]"; choose 13+ or 18+ audience deliberately, because choosing under-13 brings the Families policy), ads declaration (none), government apps, financial features declaration (expense tracker: not a financial service, but answer honestly), and any Health apps declaration for the medical card and emergency kit: whether Play requires the Health declaration for this app is UNVERIFIED (the form appears in App content; read its wording and answer).

### CMP-012 | audit 46 | P1 | OWNER ACTION | https://support.google.com/googleplay/android-developer/answer/14151465
**New personal developer account: closed test gate.** Accessed 2026-12-29: personal accounts created after 2023-11-13 need a closed test with at least 12 testers opted in for at least 14 days before they can apply for production access (review usually within 7 days). Whether the owner's account is personal or an organisation account, and its creation date, is not known. Developer identity verification steps for new accounts: the page links separate articles that I did not read: UNVERIFIED. Plan at least 3 to 4 weeks from first upload to public launch. The 12 testers should be real people (use the plan in `09-REAL-DEVICE-TEST-PLAN.md`).

### CMP-013 | audit 46 | P3 | CONFIRMED | `AndroidManifest.xml:7-42`
**Permission inventory for Play review.** No restricted permission (SMS, call log, all files access, `QUERY_ALL_PACKAGES`, background location, exact alarms, `SYSTEM_ALERT_WINDOW`) is declared. Sensitive but ordinary: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `RECORD_AUDIO`, `CAMERA` (feature `required=false`), `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` (receiver does not start a foreground service; `BootReceiver` only re-schedules; Android 15 forbids boot receivers starting location or microphone services). `BLUETOOTH_SCAN` has no `neverForLocation` flag (line 25) while `NEARBY_WIFI_DEVICES` has it (line 26), so Android 11 and lower still ask for location for Bluetooth scanning; this is explained in the manifest comment. Backup rules exclude all data (`data_extraction_rules.xml`, `allowBackup=false`); good. One exported activity (the launcher) carries three VIEW/SEND filters: `travelbuddy://trip` link, `content://` JSON, `image/*` send: input from other apps is untrusted, covered by the security audits, not here.

### CMP-014 | audit 46 | P2 | UNVERIFIED | `docs/LAUNCH-CHECKLIST.md` "Sync nearby"
**Android 16 local-network protection.** Android 16 documents a Local Network permission to gate LAN access, opt-in now and "will be enforced at a later Android release" (https://developer.android.com/about/versions/16/behavior-changes-16, accessed 2026-12-29). Wi-Fi group sync uses LAN sockets, and the app already declares `NEARBY_WIFI_DEVICES`. The page says granting `NEARBY_WIFI_DEVICES` restores access during the opt-in phase. Current enforcement status on Android 16 and 17 devices: UNVERIFIED. Test Wi-Fi sync on Android 16/17 with `adb shell am compat enable RESTRICT_LOCAL_NETWORK com.travelbuddy.app` and with Nearby devices permission denied.

---

## Audit 47. Apple App Store (nothing here was built or run: there is no Mac)

### CMP-020 | audit 47 | P1 | UNVERIFIED | `ios/project.yml`
**Xcode 26 / iOS 26 SDK required for uploads.** https://developer.apple.com/support/upcoming-requirements/ (accessed 2026-12-29): since 2026-04-28 uploads must be built with Xcode 26 or later and an iOS 26 SDK; since 2026-09-09 iOS apps must target iOS 13 or later (project uses 17.0, fine). The project was never built (checklist section B "iPhone"), so compile status with Xcode 26 is unknown. `MapLibre` is `from: 6.0.0` (unpinned upper bound) at `project.yml:11`: pin the resolved version in the lockfile and record it.

### CMP-021 | audit 47 | P1 | OWNER ACTION | `ios/project.yml:38-52`, `docs/LAUNCH-CHECKLIST.md` A3
**Export compliance (AES-GCM backups, documents, group files).** The key `ITSAppUsesNonExemptEncryption` is not set (confirmed: `grep` of `project.yml` and `Info.plist`). I do not decide the answer. Facts from Apple (https://developer.apple.com/help/app-store-connect/manage-app-information/overview-of-export-compliance, accessed 2026-12-29): App Store Connect asks about encryption on each submission unless the Info.plist key is set; two outcomes, "no documentation required" or "documentation required"; the developer is responsible for a wrong exemption claim; France is separately controlled. The detailed exemption wording on https://developer.apple.com/documentation/security/complying-with-encryption-export-regulations did not render in my fetch: UNVERIFIED, read it yourself.
Options to put to the owner and an export lawyer: (1) claim an exemption and set the key to `false`, if counsel agrees that the encryption is covered by one (for example limited to user data inside the app, or standard/Apple-provided); note the app also exchanges AES-GCM encrypted updates between users' phones, which counsel must look at; (2) set `true` and file documentation (self-classification, annual report) before release; (3) leave the key unset and answer the questionnaire at every upload (works, slows releases, does not remove the legal question). The same legal question applies to the Android build for US export rules; Play has no equivalent form.

### CMP-022 | audit 47 | P2 | CONFIRMED (declared) / UNVERIFIED (complete) | `ios/TravelMate/PrivacyInfo.xcprivacy`
**Privacy manifest.** Present: tracking false, no tracking domains, collected data types empty, three required-reason categories. Cross-check against Swift code: `systemUptime` at `DocumentsView.swift:12` (category SystemBootTime, reason `35F9.1`, declared); `volumeAvailableCapacityForImportantUsageKey` at `ExploreMapsView.swift:305`, `MapScreen.swift:101`, `MoneyPlusSupport.swift:71` (DiskSpace, `E174.1`, declared); UserDefaults (`CA92.1`, declared). No file-timestamp API usage found by `grep` (`attributesOfItem` is used only for `.size` at `MoneyPlusSupport.swift:59`). Reason codes meaning came from the Apple page text that did not render, so the code-to-reason mapping is from my background knowledge: UNVERIFIED, check https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api. Whether `35F9.1` fits (the value is used as an elapsed clock) is plausible. Open items: (a) MapLibre iOS and TravelMateCore dependencies must ship their own manifests and signatures: not checkable here; (b) `NSPrivacyCollectedDataTypes` is empty while the app sends location-derived requests and optional AI text off the phone: the manifest and the App Privacy label must be consistent (CMP-023); (c) run Xcode "Generate Privacy Report" on the archive.

### CMP-023 | audit 47 | P2 | OWNER ACTION | App Store Connect > App Privacy
**App Privacy nutrition label.** Apple (https://developer.apple.com/app-store/app-privacy-details/, accessed 2026-12-29): "collect" means data leaves the device and is accessible to you or partners for longer than needed to serve the request in real time; on-device-only processing is not collection; data sent and discarded at once need not be declared; third-party SDK data must be included; a public privacy policy URL is required. Candidate items to decide: coordinates to routing, Overpass and weather services (is it retained by those servers beyond the request? the app cannot know: owner decides, likely declare Location "not linked to you, not used for tracking, app functionality"); optional AI text to the user's chosen provider; Google ML Kit is not on iOS (Android only), so iOS has no Google SDK metrics. Do not publish the label before CMP-006 is fixed. Apple also requires answering the updated age rating questions (upcoming-requirements page, deadline 2026-01-31 passed): do it in App Information.

### CMP-024 | audit 47 | P3 | CONFIRMED | `ios/project.yml:45-50`
**Permission strings say "TravelMate" while the app is called "Travel Buddy"** (`INFOPLIST_KEY_CFBundleDisplayName`). Strings present: microphone, speech recognition, photo library, camera, location when in use, Face ID, plus `NSLocalNetworkUsageDescription` and `NSBonjourServices` (`Info.plist`). They are specific, which Review Guideline 5.1.1(ii) asks for ("purpose strings clearly and completely describe your use"). Rename to "Travel Buddy". The location string lists "SOS, a check-in message, directions and nearby places": keep in step with what the iOS code does. No `NSLocationAlways...` keys and no `UIBackgroundModes` (see CMP-025).

### CMP-025 | audit 47 | P2 | CONFIRMED | `ios/TravelMate/Info.plist`
**Background location: none on iOS.** No always-authorization string, no `UIBackgroundModes`, no `allowsBackgroundLocationUpdates` anywhere in `ios/`. So "Keep my trail" and screen-off directions are Android-only today. Guideline 2.5.4 (https://developer.apple.com/app-store/review/guidelines/, accessed 2026-12-29): background services only for intended purposes such as location. If parity is added later, it needs the background mode, an always/when-in-use justification, and a review note. Store listing must not promise screen-off guidance on iPhone.

### CMP-026 | audit 47 | P2 | OWNER ACTION | store listing, SOS screens
**Emergency wording.** Guideline 5.1.5: "Location APIs shouldn't be used to provide emergency services or autonomous control over vehicles, aircraft, and other devices". Guideline 1.4.1: apps that could give inaccurate information or be used for diagnosis get more scrutiny. The SOS feature composes a message with location for contacts and shows machine-translated emergency phrases and a medical card. Keep listing text and in-app disclaimers clear that it does not call emergency services, does not replace them, and that translations are machine generated (KNOWN-LIMITS already says this). Put a short reviewer note in App Review information. Play has equivalent "misleading claims" concerns: same wording.

### CMP-027 | audit 47 | P3 | OWNER ACTION
**Apple account tasks:** Apple Developer Program enrolment, bundle id `com.travelbuddy.app` registered, signing (project.yml uses `CODE_SIGNING_REQUIRED: NO` and identity "-", so a real team and provisioning must be set), privacy policy URL, support URL, age rating answers, App Review notes (no login needed), TestFlight with 3 to 5 people (checklist). `ITSAppUsesNonExemptEncryption` per CMP-021.

### What cannot be verified without a Mac
Xcode 26 build and `swift test`; the privacy report; framework signatures and manifests of MapLibre; permission prompts behaviour; Face ID, speech recognition, local network prompt and Bonjour sync; keyboard/keychain behaviour; TestFlight processing errors (for example ITMS-91xxx privacy manifest codes: code names from my memory, UNVERIFIED); whether the iOS app really never downloads code (CMP-003); app size; screen layouts (the iPhone UI still has the old five-tab layout, `docs/IOS-CATCHUP-SIMPLIFY.md`).

---

## Audit 48. Legal and licensing (flag for owner and lawyer, no legal decisions)

Inventory (data and services found in code; no Nominatim or other geocoder is used: `grep` for nominatim, photon, geocode finds nothing, CONFIRMED):

| Item | Where | Terms source (accessed 2026-12-29) | Result |
|---|---|---|---|
| Map tiles OpenFreeMap | `maps/MapOffline.kt:19-27` | https://openfreemap.org/tos/ | LIC-004 |
| Routing routing.openstreetmap.de | `logic/Routing.kt:28`, `ui/RouteCard.kt:110,199` | https://github.com/Project-OSRM/osrm-backend/wiki/Demo-server | LIC-001 |
| Weather api.open-meteo.com | `logic/WeatherLogic.kt:15`, `ui/BatchA.kt:65` | https://open-meteo.com/en/terms | LIC-002 |
| Exchange rates open.er-api.com | `money/RateStore.kt:97-98` | https://www.exchangerate-api.com/docs/free | LIC-006 |
| Places: Overpass mirrors (4) | `nearby/Nearby.kt:76-77` | not fetched | LIC-005 |
| Wikipedia text and geosearch | `nearby/Wiki.kt` | not fetched (CC BY-SA 4.0 per CREDITS) | LIC-011 |
| Live price comparison (WebView reads travel sites) | `compare/*` | site terms not read | LIC-003 |
| ML Kit Translate, OCR, language id, code scanner; Play services Nearby | `build.gradle.kts:135-151,173-175` | https://developers.google.com/ml-kit/terms | LIC-013 |
| Vosk library and 22 small models | `speech/VoskModels.kt:30-38` | https://alphacephei.com/vosk/models | LIC-010 |
| sherpa-onnx, Whisper weights (huggingface csukuangfj) | `speech/WhisperModels.kt`, `WhisperNative.kt` | CREDITS only | CMP-003 |
| SQLCipher 4.5.6 | `build.gradle.kts:131` | https://www.zetetic.net/sqlcipher/license/ | LIC-007 |
| ZXing core 3.5.3 | `build.gradle.kts:172` | https://github.com/zxing/zxing/blob/master/LICENSE | LIC-008 |
| MapLibre Native, OkHttp, Room, WorkManager, CameraX, Compose, JNA | `build.gradle.kts` | CREDITS | LIC-009 |
| Anthropic SDK and OpenAI, Gemini, Groq, custom endpoints (user key) | `ai/Provider.kt:13-14`, `ai/Backends.kt` | not fetched | LIC-015 |
| Font Cormorant Garamond (OFL 1.1) | `res/font` | CREDITS | LIC-012 |
| Photos: Unsplash, Wikimedia Commons | CREDITS | CREDITS | LIC-011 |
| Airports OurAirports (public domain), cities GeoNames (CC BY 4.0) | CREDITS | CREDITS | listed, no finding |
| Embassy/official pages (links, gov sites) | `logic/` | not fetched | links only |

### LIC-001 | audit 48 | P1 | CONFIRMED (terms) / OWNER ACTION | `logic/Routing.kt:28`, `ui/RouteCard.kt:110,199-206`
**routing.openstreetmap.de is a demo server: reasonable non-commercial use, at most 1 request per second, no guarantees.**
Evidence: OSRM wiki "Demo server", sponsored by FOSSGIS, https://github.com/Project-OSRM/osrm-backend/wiki/Demo-server (accessed 2026-12-29): "restricted to reasonable, non-commercial use-cases", do not exceed 1 request per second; no uptime promise; the German FOSSGIS usage policy it links was not read (UNVERIFIED). The OSM wiki (https://wiki.openstreetmap.org/wiki/Open_Source_Routing_Machine, accessed 2026-12-29) points commercial users to other providers.
Code: single user request is fine; "Save routes between my places" loops with `delay(1_000)` and stops on 429 or 5xx (good, `RouteCard.kt:199-206`); User-Agent `TravelMate/0.8 (Android; directions)` has no contact address. The risk is aggregate: every installed phone hits one volunteer server, and the app's directions feature depends on it.
Action: owner decides (a) stay on demo server only while the app is small, non-commercial and rate-compliant, add a contact URL/email to the User-Agent, ask FOSSGIS in writing; (b) host or buy routing before public launch; (c) add a "directions are busy" fallback (exists for 429). If the app is ever monetised, use (b).

### LIC-002 | audit 48 | P1 | CONFIRMED / OWNER ACTION | `logic/WeatherLogic.kt:15`, `ui/BatchA.kt:65`, `docs/LAUNCH-CHECKLIST.md` A4
**Open-Meteo free tier is non-commercial; the required credit is not shown with the forecast.**
Evidence: https://open-meteo.com/en/terms (accessed 2026-12-29): free API is for non-commercial use; apps "that have subscriptions or display advertisements" are commercial; private or non-profit apps with no subscriptions or ads and voluntary donations/tip jar are non-commercial; fewer than 10,000 calls per day (also 5,000 per hour, 600 per minute, 300,000 per month); data under CC BY 4.0; operator may block abusers. The page does not address mobile apps specifically (stated). The app is free with no ads (TERMS #2), so it fits today; any later subscription, ad or paid tier changes that. Attribution: `CREDITS.md` has the line, but a code search for "Open-Meteo" in UI code finds only the data URL comments and one sentence on the Storage page (`ui/StorageScreen.kt:178`), no visible "Weather data by Open-Meteo.com" next to the forecast. CC BY needs attribution; the checklist already says "not checked". Calls go from each user's own phone, so the 10,000-per-day limit is per IP, not for all users together (the page says limits apply per IP address and per application: ambiguity, UNVERIFIED for many users).
Action: add the credit text under the forecast; keep the free-forever promise or buy a plan.

### LIC-003 | audit 48 | P1 | UNVERIFIED | `compare/SiteReader.kt:87`, `compare/Sources.kt`, `compare/KeepAliveService.kt`, `AndroidManifest.xml:32-34`
**Live price comparison reads third-party travel websites inside a WebView on the phone (hotel and flight sites such as Booking.com, OYO, FabHotels and others).** `docs/CREDITS.md` says "The page only opens other companies' websites ... This app shows no prices from them", but the code, the manifest comment and the foreground service describe reading prices from those pages with a desktop user agent. The two statements contradict each other. Whether this violates those sites' terms of use (automated access, scraping), whether it is a Play "Deceptive behavior / Intellectual property" concern, and whether trademark use of their names is permitted: not verified, no terms were read. Flag for lawyer. Action: lawyer review of each source's terms; correct CREDITS and the privacy policy to say what actually happens; decide whether to ship the feature in the first release (it is the main reason for the dataSync service and for CMP-004).

### LIC-004 | audit 48 | P2 | CONFIRMED | `maps/MapOffline.kt:45-70`, `docs/KNOWN-LIMITS.md` "Get ready"
**OpenFreeMap rules for offline use: the code follows them; one reading needs checking.** ToS (https://openfreemap.org/tos/, accessed 2026-12-29): each download at most 3,000 tiles and 50 MB, at most 4 parallel requests (or MapLibre's default), native apps send a unique User-Agent, larger areas are split into "separate downloads, each started by the user"; no SLA; may be discontinued without notice; no automated data collection except offline downloads; the page does not address commercial use or attribution wording (attribution wording in CREDITS comes from the OpenFreeMap site, not this page). Code: 3,000 cap, 4 parallel, UA `TravelMate/0.1 (Android offline maps)`. Issues: (1) "Get ready for this trip" starts two or three downloads (2 km street map, 40 km wide map, airport map) from one button tap. Whether that counts as "each started by the user" is the owner's call; safest is to ask the operator (info@openfreemap.org is on the ToS page) or to start each separately. (2) The UA string says version 0.1 and is not unique to your contact. (3) No SLA: if the free service stops, maps fail; keep the dependency documented. MapLibre's attribution button is enabled (only the logo is turned off at `ui/MapScreen.kt:240`, `ui/WayBackUi.kt:210`), so the OSM/OpenMapTiles credit stays in the map UI by default; check on a device that the text shows.

### LIC-005 | audit 48 | P2 | UNVERIFIED | `nearby/Nearby.kt:76-77`
**Overpass public mirrors.** Four community servers (overpass.openstreetmap.fr, overpass.private.coffee, overpass-api.de, overpass.kumi.systems) are tried in turn. Each has its own fair-use rules; none was read. Action: read each policy, keep a polite User-Agent with contact (current `TravelMate/0.1 (Android; nearby places)`), cache results (the app saves nearby places with offline areas), avoid retrying all four on error.

### LIC-006 | audit 48 | P2 | CONFIRMED | `money/RateStore.kt:97-98`, `ui/CurrencyScreen.kt:295`, `assets/help/credits.md`
**Exchange rates: attribution is required and is missing from the credits page.** https://www.exchangerate-api.com/docs/free (accessed 2026-12-29): open access endpoint needs attribution "on the pages you're using these rates with the link below" ("Rates By Exchange Rate API"), is rate limited (HTTP 429, lifts after 20 minutes), updates once a day, and commercial use is allowed; caching allowed, redistribution not. Code shows the credit as text on the Currency screen (a link is asked for: is it tappable? UNVERIFIED). `docs/CREDITS.md` and `assets/help/credits.md` contain no mention (`grep -i exchange` finds nothing), and `docs/PRIVACY-POLICY.md` says only "a public rates service". Action: add provider name and link to credits and policy; check the app refreshes at most daily (WorkManager daily job per SIZE-AND-SPEED; fine).

### LIC-007 | audit 48 | P2 | CONFIRMED / OWNER ACTION | `docs/CREDITS.md` SQLCipher row, `assets/help/credits.md`
**SQLCipher: licence is BSD-style and requires attribution in the app.** https://www.zetetic.net/sqlcipher/license/ (accessed 2026-12-29): Community Edition is BSD-style; "requires attribution and reproduction of license grants in the application interface" (notice reachable from an About or licensing screen); components it includes (SQLite public domain, OpenSSL, others) carry their own notices. This resolves checklist A5 for SQLCipher: the row's "confirm" can become "BSD-style, notice required". Action: paste Zetetic's required notice and the OpenSSL notice (check what libcrypto version the 4.5.6 AAR contains: UNVERIFIED) into the in-app credits.

### LIC-008 | audit 48 | P3 | CONFIRMED | `docs/CREDITS.md` ZXing row
**ZXing is Apache-2.0** (https://github.com/zxing/zxing/blob/master/LICENSE, accessed 2026-12-29; the file also contains a BSD-style jai-imageio section). This closes checklist A5 for ZXing. Update the row; Apache-2.0 requires a copy of the licence and NOTICE to travel with the app.

### LIC-009 | audit 48 | P3 | OWNER ACTION | `assets/help/credits.md:73-85` (library table)
**Apache-2.0, BSD and LGPL notices.** Credits state "the full licence texts are at the links". Apache-2.0 asks that recipients get a copy of the licence; BSD asks that notices are reproduced. A link may or may not be enough: lawyer. JNA is dual licensed LGPL-2.1+/Apache-2.0 and the credit chooses Apache-2.0: record that choice. Google Play services libraries have their own notices (optional `play-services-oss-licenses` plugin: not used; UNVERIFIED if needed). Easiest fix: generate one full notices file at build time and show it in Help.

### LIC-010 | audit 48 | P2 | UNVERIFIED | `speech/VoskModels.kt:30-38`, `docs/CREDITS.md`
**Vosk models: per-model licences are not credited.** The Vosk library is credited (Apache-2.0). The 22 downloaded models are not listed. The model page (https://alphacephei.com/vosk/models, accessed 2026-12-29) says most are Apache-2.0 but some models by other authors are AGPL, LGPL, GPL, MIT or CC-BY-NC-SA (non-commercial). The app's list names small models only (for example `vosk-model-small-cs-0.4-rhasspy`, an MIT-labelled Rhasspy model per the page, and `vosk-model-small-vn-0.4`, `-ko-`, `-ar-`, `-uk-v3-small`, `-gu-`, `-te-`); the page lines I could confirm do not cover every one of them, so the licence of each of the 22 is UNVERIFIED. The download comes from the author's own site, not from the app's. Action: record each model's licence from its model page, check none is non-commercial, and add a model table to the credits. No checksum for these downloads (KNOWN-LIMITS).

### LIC-011 | audit 48 | P3 | UNVERIFIED | `docs/CREDITS.md:140-184`
**Photos and Wikipedia text.** Wikimedia photos (CC BY, CC BY-SA, CC0) need author, licence and link: present in the table and said to be on each place page. Check on a device that the credit is visible for every one of the Commons photos; the CREDITS table has 38 rows and the app ships 89 photos: the other 51 are presumably Unsplash (licence allows use without permission, no credit required) but this is UNVERIFIED. One row has a truncated author field ("serengeti": "...Feel free to use my photos, but p"). CC BY-SA 4.0 Wikipedia text is shown with a link; share-alike obligations for combined works: lawyer. Photos: Unsplash licence does not allow selling unmodified copies; not applicable.

### LIC-012 | audit 48 | P3 | OWNER ACTION
**Font Cormorant Garamond (OFL 1.1)**: embedding and redistribution are allowed with the licence text accompanying the font. The credit names the licence; include the licence text file with the font in credits. Not sold separately: fine.

### LIC-013 | audit 48 | P2 | OWNER ACTION | `docs/PRIVACY-POLICY.md`
**ML Kit terms require you to tell users about Google's ML Kit metrics processing.** https://developers.google.com/ml-kit/terms (accessed 2026-12-29): "You are responsible for informing users of your app about Google's processing of ML Kit metrics data"; ML Kit contacts Google servers for bug fixes, updated models and accelerator compatibility; usage metrics are collected; input data stays on the device. The privacy policy and Data safety form must say this (CMP-006, CMP-007). The terms also incorporate the Google APIs Terms of Service.

### LIC-015 | audit 48 | P3 | OWNER ACTION | `ai/Provider.kt`, `docs/TERMS.md` #6
**Optional AI with the user's own key.** The user pays and accepts the provider's terms (TERMS #6 says so). Anthropic SDK 3.13.0 (Apache-2.0). Check each provider's current usage policy for apps that forward user text (the code removes "personal details" first: verify, since the privacy policy relies on that claim). Custom endpoint field (`ui/SettingsScreen.kt:114`) lets the user type any URL; ensure it is https only. Provider terms not fetched.

### LIC-016 | audit 48 | P3 | OWNER ACTION
**OpenStreetMap data cached on the phone (ODbL).** Nearby places are stored with offline areas (CREDITS). ODbL attribution is given. Whether the stored sets form a "derivative database" that triggers share-alike, and what the credit must say next to routing lines: lawyer. Hotel, airline and booking site names and links (`compare/`): trademark use for identification only: lawyer with LIC-003.

---

## Audit 49. Release engineering

### RLS-001 | audit 49 | P1 | CONFIRMED | `build.gradle.kts:2`, `gradle.properties:7`, `gradle/wrapper/gradle-wrapper.properties`
**Build tools are older than the SDK they must target.** AGP 8.5.2, Kotlin 2.0.20, Gradle 8.7, compile SDK 36 with `android.suppressUnsupportedCompileSdk=36` (silencing the "AGP does not support this compileSdk" warning). Targeting 36 (CMP-001) with an AGP that predates API 36 is possible but untested and unsupported (AGP 8.5 officially tops out at 34: UNVERIFIED this session). Also `gradle-wrapper.properties` in the working tree is modified to 9.7.1 by the VS Code extension (baseline says the committed 8.7 must stay): any upgrade must move AGP and Gradle together deliberately, not by an editor.
Action: upgrade AGP, Kotlin, KSP, Room, Compose BOM (2024.09), CameraX together on a branch; re-run unit tests (1,274), the minified instrumented tests, and the checks in CMP-002. Room 2.6.1 and Compose BOM 2024.09.00 are old but not blocking.

### RLS-002 | audit 49 | P1 | CONFIRMED / UNVERIFIED | `app/build.gradle.kts:41-49`, `docs/SIZE-AND-SPEED.md`
**No Android App Bundle has ever been built or inspected; the docs describe hand-out of APKs.** `SIZE-AND-SPEED.md` says "The APK is handed out directly (not through Play)"; Play requires an AAB (this is Play's rule, known; official page not fetched today: UNVERIFIED). The `bundleRelease` guard exists (`build.gradle.kts:74-77`) but no AAB output is in `app/build/outputs` (only apk folders). Checks to run on the first AAB: `bundletool dump config` (page alignment), size per device via `bundletool get-size total`, check that `abiFilters arm64-v8a` (`:49`) makes Play exclude 32-bit-only phones (accepted trade-off; the build supports `-Puniversal`), check `resourceConfigurations "en"` does not remove strings from libraries needed for non-English UI of Google components, install from Play internal testing on real phones.
64-bit: CONFIRMED, all native code is in `lib/arm64-v8a` (read from the APK). Play's 64-bit requirement is therefore met; the 32-bit exclusion is the cost. Size: APK is 71.8 MB (71,823,767 bytes), consistent with docs (69.4 to 72 MB); Play's compressed download will be somewhat smaller; AAB limits not verified here (UNVERIFIED, I recall 200 MB compressed per base module: check). 16 KB alignment may add a little size.

### RLS-003 | audit 49 | P1 | OWNER ACTION | `docs/SIGNING.md`
**Update path for people who already hold a directly handed-out APK.** SIGNING.md says every build is signed with one permanent key and the APK was handed to clients. If the owner enrols in Play App Signing with a new Google-generated key, Play will re-sign with a different certificate and those phones cannot update from Play without uninstalling (which erases data). Play lets the owner upload an existing key as the app signing key when creating the app (mechanism known; official page not fetched today: UNVERIFIED, read "Use Play App Signing" in Play Console help before the first upload). Decide before the first upload: (a) enrol the existing key as the app-signing key (keeps update continuity), or (b) new key, tell existing users to back up and reinstall (backup restore exists, KNOWN-LIMITS lists what it omits). Also: SIGNING.md says the key and `keystore.properties` sit on one PC, and the properties file stores the password in plain text inside the project folder; make the two backups (SIGNING.md step 1). I did not read or print any key file or password. `git ls-files` shows no keystore or properties file tracked; `.gitignore` excludes them (CONFIRMED).

### RLS-004 | audit 49 | P1 | CONFIRMED | `data/AppDb.kt:11-15,47-187`
**Database upgrades have thin automated protection.** Room version 14, `exportSchema = false` (so no schema JSON files exist; `app/schemas` is absent), 13 hand-written migrations 1 to 14, no destructive fallback (good: no silent data loss, but an unmigratable database fails to open; `AppDb.probe` turns that into a message). The only upgrade test is `androidTest/.../UpgradeDeviceTest.kt`, which builds a version 10 database by hand and opens it; it is an instrumented test that is not run on this PC, and it does not cover 1 to 9 or 11 to 13 individually. No `MigrationTestHelper` use anywhere. Risk matters because phones with build 35 or earlier hold real user data, and CMP-002 requires changing the SQLCipher version.
Action: turn on `exportSchema = true` with `room.schemaLocation` and commit the schema files; add `MigrationTestHelper` tests for each step and the full chain; add a test that opens a real encrypted database file made by build 35 with the upgraded SQLCipher; keep the UpgradeDeviceTest and run it in the beta cycle; test restore of a backup made by an older build.

### RLS-005 | audit 49 | P2 | CONFIRMED (rules) / UNVERIFIED (behaviour) | `app/proguard-rules.pro`
**R8 rules: reflection users.** Reviewed each: Room is code generated by KSP (no reflection keep needed); SQLCipher kept (`net.zetetic.database.**`, `androidx.sqlite.**`); Vosk and JNA kept whole with member rules (`:9-12`), which JNA needs (finds classes by name); MapLibre kept whole (`:36`); ML Kit kept whole (`:38`, bigger than necessary but safe); sherpa-onnx kept (`:2`); WorkManager workers kept; Anthropic SDK relies on its own consumer rules and Jackson annotation attributes (`:18`) plus `-dontwarn` for missing classes (`:19-24`). `-dontwarn com.anthropic.**` and `com.fasterxml.jackson.**` hide missing-class warnings, which could hide a real missing class at run time. `docs/SIZE-AND-SPEED.md` records tests of Vosk, SQLCipher, MapLibre, ML Kit under minify and a Home-screen check of the release build; it also says the optional AI path (Anthropic and Jackson) was covered "only by the instrumented tests above, not by hand on the release build". Risks: AI chat and day planner on the release build; Whisper loading after R8; Google Nearby; QR scanner; widgets; boot receiver. Action: manual release-build run of every feature once (the real-device plan does this), upload `mapping.txt` (Play takes it from the AAB), add native debug symbols (`ndk.debugSymbolLevel`: Play uses them for native crash reports; option name from memory, UNVERIFIED), keep `-keepattributes SourceFile,LineNumberTable` (already present).

### RLS-006 | audit 49 | P2 | CONFIRMED | `app/build.gradle.kts:38-39`, `ios/project.yml:39-40`
**Versioning is manual and duplicated.** `versionCode` default 35, `versionName` "0.23.0" are edited by hand; iOS repeats `MARKETING_VERSION 0.23.0` and `CURRENT_PROJECT_VERSION 35`. Play needs a strictly higher `versionCode` for every upload including internal testing, and its limit is 2,100,000,000. `-PtmVersionCode` override exists; use it in a release script and print the result. With arm64-only the single APK/AAB covers all; if `-Puniversal` or arm32 builds are ever uploaded together, versionCodes per ABI must be arranged. Action: one script or a `version.properties` to set both platforms; tag each released commit.

### RLS-007 | audit 49 | P2 | CONFIRMED | whole build
**Reproducibility.** No dependency lock files or `gradle/verification-metadata.xml` (the `gradle` folder holds only `wrapper`). Versions are pinned in the build file, but `play-services-*` and transitive ones resolve at build time. The build downloads the sherpa AAR from GitHub at configuration time if it is absent (`build.gradle.kts:103-113`), checked against a pinned SHA-256 (good) but a network failure or a removed release breaks a clean build; the 260 KB classes jar is committed (good). Release was built from a working tree with an uncommitted change (wrapper) and the repo contains many `.claude/worktrees/*` copies with their own jniLibs stubs (clutter; make sure none ends up in the release). No CI exists. Action: build the release from a clean checkout of a tag; enable Gradle dependency locking and verification; record the exact AGP, JDK 17 and SDK build-tools used.

### RLS-008 | audit 49 | P2 | CONFIRMED | `app/build.gradle.kts:72,74-78`
**Signing safety.** Positive: keys are read from `keystore.properties` or `TB_*` environment variables, never hard-coded; `bundleRelease` is refused without a key. Weak: `assembleRelease` without a key silently signs with the debug key and only logs a warning (`:72,78`); a debug-signed APK can never be updated by the real one (comment at `:70-71`) and could be handed out by mistake. Action: make `assembleRelease` fail too unless `-PallowDebugSignedRelease` is passed; verify every handed-out file with `apksigner verify --print-certs` against the fingerprint in SIGNING.md (as SIGNING.md describes). Never print the properties file in logs.

### RLS-009 | audit 49 | P2 | CONFIRMED | `docs/LAUNCH-CHECKLIST.md` C, `app/build.gradle.kts:15`
**Documentation drift that can mislead the owner:** target SDK "Play requirement" (CMP-001), "APK handed out directly" versus Play AAB (RLS-002), checklist test count 1,231 versus baseline 1,274, SIGNING.md "about 75 MB" versus 71.8 MB, release steps do not mention the 16 KB check, the foreground-service videos or the 12-tester closed test. Update the checklist after this audit.

### RLS-010 | audit 49 | P2 | OWNER ACTION
**Crash and vitals visibility.** The app has an in-app crash report only. Play vitals will show crash and ANR rates once users exist; there is no native crash symbol upload or remote crash collection (by design: no analytics). Decide how beta testers send reports (the in-app report plus screenshots), and who reads Play Console vitals daily during rollout (staged 5, 20, 100 percent per checklist D4). Thresholds for acceptance are in `09-REAL-DEVICE-TEST-PLAN.md`.

### RLS-011 | audit 49 | P3 | CONFIRMED | `app/build.gradle.kts:56`
**Test-only `applicationIdSuffix` flag exists.** `-PtestIdSuffix` changes the application id; a release built by accident with it would be a different app. Print the final applicationId at the end of the release script and check it equals `com.travelbuddy.app`.

### RLS-012 | audit 49 | P3 | CONFIRMED | `AndroidManifest.xml:59`
**Label and strings: the app label is hard-coded "Travel Buddy" and the package namespace is `com.travelmate.app`** (never shown). Fine; but code comments, user-agents and permission strings still say TravelMate (CMP-024). Cosmetic.

---

## Owner checklist (things only the owner can do)
1. Fill the privacy policy and terms (name, email), have a lawyer review, publish at a public HTTPS URL, then align Data safety and App Privacy with it (CMP-006, 007, 023).
2. Decide the Whisper download question (CMP-003), the export compliance option (CMP-021), the routing and weather plan (LIC-001, 002), the price-comparison legal review (LIC-003).
3. Create or check the Play Console account: personal or organisation, identity verification, 12-tester 14-day closed test (CMP-012). Create Apple Developer account, bundle id, signing.
4. Decide signing continuity: Play App Signing with the existing key or a new one (RLS-003). Make two off-site backups of the key (SIGNING.md).
5. Record the four foreground-service videos and fill the declaration (CMP-005); fill content rating, target audience, ads, health and financial declarations (CMP-011).
6. Store listing: English only, no claim of emergency service, no claim of iPhone screen-off guidance, honest limits (checklist "Known limits"), screenshots, support email (CMP-026, 027).
7. Give a Japanese speaker the phrases (checklist A9) and finish the lawyer items for photos, ODbL, hotels and airline names.

## Unresolved release blockers (as of 2026-12-29)
P0: CMP-001 (target 36), CMP-002 (16 KB: SQLCipher and CameraX), CMP-003 (downloaded `.so`).
P1 before public launch: RLS-001 (toolchain), RLS-002 (first AAB), RLS-003 (signing continuity), RLS-004 (migration tests), CMP-004 (dataSync onTimeout), CMP-005 (FGS videos), CMP-006 (privacy policy), CMP-012 (closed test gate), CMP-020 and CMP-021 (iOS SDK and export answer, only if iPhone is shipped), LIC-001, LIC-002, LIC-003.
All real-device checks in the plan (nothing in the app has run on a physical phone yet, `docs/audit/00-BASELINE.md`).

## Sources (all accessed 2026-12-29)
- https://developer.android.com/google/play/requirements/target-sdk
- https://developer.android.com/guide/practices/page-sizes
- https://developer.android.com/about/versions/15/behavior-changes-15
- https://developer.android.com/about/versions/16/behavior-changes-16
- https://support.google.com/googleplay/android-developer/answer/9888379 (Device and Network Abuse)
- https://support.google.com/googleplay/android-developer/answer/13392821 (foreground service declaration)
- https://support.google.com/googleplay/android-developer/answer/10787469 (Data safety)
- https://support.google.com/googleplay/android-developer/answer/10208820 (SMS and call log)
- https://support.google.com/googleplay/android-developer/answer/13327111 (account deletion)
- https://support.google.com/googleplay/android-developer/answer/9859455 (content rating)
- https://support.google.com/googleplay/android-developer/answer/14151465 (closed testing, new personal accounts)
- https://developer.apple.com/support/upcoming-requirements/
- https://developer.apple.com/app-store/review/guidelines/ (first 100,000 of 114,387 characters read)
- https://developer.apple.com/app-store/app-privacy-details/
- https://developer.apple.com/help/app-store-connect/manage-app-information/overview-of-export-compliance
- https://openfreemap.org/tos/
- https://github.com/Project-OSRM/osrm-backend/wiki/Demo-server
- https://wiki.openstreetmap.org/wiki/Open_Source_Routing_Machine
- https://open-meteo.com/en/terms
- https://www.exchangerate-api.com/docs/free
- https://www.zetetic.net/sqlcipher/license/
- https://github.com/zxing/zxing/blob/master/LICENSE
- https://alphacephei.com/vosk/models
- https://developers.google.com/ml-kit/terms
- https://www.zetetic.net/blog/2025/06/26/sqlcipher-for-android-16kb-page-size-support/ (via search result only)

Pages that did not render and are therefore UNVERIFIED: Apple "Describing use of required reason API", "Complying with Encryption Export Regulations", "Privacy manifest files".
