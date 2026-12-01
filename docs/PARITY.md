# Android and iPhone: same to same

Rule: the two apps must behave the same. The way we keep that true:
1. The rules live in plain logic on both sides (Kotlin and Swift).
2. Android generates golden examples (`docs/ios/*-vectors.json`); the Swift code must reproduce every one on a cloud Mac.
3. For groups it also works the other way: Swift generates `docs/ios/swift-vectors.json`; the Android tests must open and reproduce it.

Status as of 2026-11-28. "Same" means proven by the shared examples. "Screens" means the iPhone screen exists but was only compiled and unit-tested on a simulator, never tapped through or run on a real iPhone.

| Feature | Android | iPhone | Same behaviour proven by |
|---|---|---|---|
| Group: IDs, invitation, encrypted update file, merge, who pays whom | yes | yes + screens | both directions (test-vectors.json and swift-vectors.json) |
| Group: share by file (WhatsApp, AirDrop...) between Android and iPhone | yes | yes | both directions |
| Group: QR scan | yes | yes (compiled only: the simulator has no camera) | |
| Group: Sync nearby (no internet) | yes (Google Nearby) | no | **cannot be the same across platforms**, see below |
| My details, unique ID | yes | yes + screens | tests on each side |
| Personal expenses, split, settle, report, CSV | yes | yes + screens | money-vectors.json |
| Currency conversion and saved rates | yes | yes + screens | money-vectors.json |
| Documents, expiry reminders, trash, encrypted photos | yes | yes + screens | docs-vectors.json |
| Plan, reminders, calendar file | yes | yes + screens | plan-vectors.json |
| SOS numbers, help phrases, check-in, lost-phone list | yes | yes + screens | safety-vectors.json (lost-phone wording is platform specific) |
| Time, world clock, packing, allowance, medical card, trip modes | yes | yes (allowance screen added) | essentials-vectors.json |
| Home dashboard | yes | partly: clocks, next plan, spending, documents, tips, emergency, what works now (only for features that exist on iPhone) | home-vectors.json |
| Take me back (compass to the hotel, retrace steps, walking trail, GPX) | yes | yes + screens | maps-vectors.json |
| Saved places (hotel, airport, safe place) | yes | yes + screens, travel in backups both ways | maps-vectors.json, swift-vectors.json |
| Directions (free OpenStreetMap routing, saved route, turn-by-turn from GPS) | yes | yes + screens (list view, no map drawing yet) | maps-vectors.json |
| Map with saved places, route and trail, and offline map areas (3,000 tiles / 50 MB rules) | yes | yes + screens (compiled only; never shown on a real map) | offline-plan rules tested in Swift; map drawing untested |
| Nearby places (food, clubs, bars, vegetarian marks, details, open now, own stars and notes, Wikipedia summary) | yes | yes + screens (compiled and unit-tested; never run on a real iPhone) | nearby-vectors.json |
| Phrasebook (80 phrases, stars, own phrases, large display) | yes | yes + screens | translate-vectors.json (phrase lists and rules identical) |
| Saved conversation (search ignoring accents, export, keep-for-days) | yes | yes + screens | translate-vectors.json |
| Notes (save summary or camera text, search, share, delete), Speak and Talk each with their own conversation and "End conversation" with summary (plain, or optional AI), past conversations, notes in backups both ways | yes | yes + screens (compiled only; Speak is push to talk on iPhone) | convsummary-vectors.json (summary texts, note rules, list rules identical) |
| Translate text and camera text | yes (Google offline translator, ~59 languages) | yes + screens (Apple translator, iOS 18+, 19 languages; compiled only) | **cannot be identical**, see below |
| Talk: push to talk, speak the translation | yes (Vosk offline speech) | yes + screens (Apple speech; compiled only) | **cannot be identical** |
| Talk: continuous listening | yes | no | **iPhone limit** |
| AI: ask the guide, what might they mean, plan my day (your own key; privacy preview; economy mode; monthly limit; saved answers) | yes | yes + screens (tested with a fake internet, never with a real key) | ai-vectors.json (scrubber, prompts, plan reader, prices, reply reading identical) |
| Backup and restore (same encrypted file both ways) | yes | yes + screens | security-vectors.json and swift-vectors.json (Android's own reader opens the iPhone backup) |
| PIN lock, duress PIN with empty decoy, erase after wrong PINs | yes | yes + screens | security-vectors.json (PIN hashes identical both ways) |
| Fingerprint/face unlock | check Android | no | |
| Widgets | yes | no | |

## Differences that the platforms force (will not be identical)
- **Sync nearby between an Android phone and an iPhone is not possible with Google Nearby or Apple Multipeer.** Android-to-Android and iPhone-to-iPhone can be done; across platforms we can only share the update file (works today) or later build our own same-Wi-Fi sync on both sides.
- The lost-phone wording names Find My Device on Android and Find My on iPhone.
- Continuous background listening (Talk) is restricted on iPhone; it will work while the app is open.
- iPhone "time-sensitive" notifications need a signed app (Apple Developer account).
- Reminders: Android uses WorkManager, iPhone uses system-scheduled notifications (at most 64 waiting; the app keeps the nearest 60).

## What is not verified anywhere
Real iPhone behaviour (no Apple account, no device): notifications, Keychain, photo picker, location, SMS, share sheet, file import.

## Map provider rules that differ on iPhone
Android limits offline downloads to 4 parallel requests and sends its own name in the User-Agent (the free map provider asks for both). The iPhone map library does not expose either setting, so the iPhone app follows the other rules (user-started, under 3,000 tiles and 50 MB) but not these two. Before publishing the iPhone app, check the provider's terms again.

## Translation differences the platforms force
- Android translates offline with Google's translator (about 59 languages) and listens with Vosk speech models. iPhone uses Apple's translator (iOS 18 or later, 19 languages at the moment) and Apple's speech recognition. The same sentence can read differently, and some languages (for example Bengali, Tamil, Telugu, Marathi, Gujarati, Urdu, Malay, Czech, Swedish) are available on Android but not on iPhone yet.
- Continuous listening (the phone translating a conversation hands-free) is not available on iPhone because iOS limits microphone use in the background; it is push to talk there.
- Language names, the phrase lists, phrase rules, the listening filter and the saved conversation are identical, because they are shared logic.

## AI differences
- Claude on Android goes through Anthropic's official library, which also sets the thinking effort and a server-side "fallback" option. On iPhone Claude is called directly with the plain request, without those two extras. Answers can differ slightly; the privacy preview, limits, saved answers and cost counting are the same.
- Keys live in the Android Keystore on Android and in the iPhone Keychain on iPhone, and are never put in a backup on either.

## Translate pages (Speak, Talk, Chat, Camera) on iPhone
- No Whisper "clearer listening" on iPhone. The HQ microphone opens a sheet that says so, with the Listening quality (Auto / Online / Offline) and Translation quality (Offline / Better / Auto) controls, which do exist. Listening engines on iPhone: Apple online recognition (shown "Online (Apple)"), Apple on-device recognition, and optional Gemini audio listening with the user's own Gemini key (one-time notice). Auto Detect Language works only with Gemini listening (Apple's recogniser must be told the language); the page says so.
- Listening is one phrase per tap (tap, speak, tap again) on Speak, Talk and Chat. Android listens continuously.
- Translation is Apple's on-device translator (iOS 18 and later, a fixed list of 19 languages, each downloaded by iOS the first time). Android's offline packs cover about 59 languages. "Better" translation (the user's AI key, with up to 4 earlier lines as context, 8 s timeout then the phone's translator) is the same as Android; translated text is kept in memory only.
- Live camera translation uses Apple's text reader (Vision) and Apple's on-device translator only; live frames are never sent to an AI. Photos (capture, gallery) may use the AI key when Better or Auto is on. Vision reads fewer scripts than ML Kit; Devanagari and some others may not be read on every iOS version (not verified). The overlay is per recognised line, not per paragraph block.
- "Open in Google Translate" opens the web page (there is no Google Translate app link). Android's language-pack download screens do not exist; iOS asks for a download itself.
