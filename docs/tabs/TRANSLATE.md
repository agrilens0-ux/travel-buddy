# Translate tab: walkthrough, changes, checklist (Android, 2026-12-08)

Branch `android/tab-translate` (from `ios-integration`). Owner's goal: maximum benefit, no confusion, easy to use and understand without explanation, fast interface. Screenshots: `docs/tabs/translate/` (540 px wide copies of real emulator screens). iPhone changes are listed in `docs/PARITY.md` (section "Translate tab pass"); no iOS file was touched.

How it was tested: one headless private AVD (copy of `tm` settings, own port 5700, fresh data, debug build `-PtestIdSuffix=.tt -Pwithx86`), a first-time user path from a clean install, online and then offline (airplane mode on, Wi-Fi and data off). The emulator has no microphone and no real camera: speech and camera recognition were NOT tested for real, only the logic and screens around them.

## 1. First-time-user walkthrough (before changes)

Taps are counted from Home. "Translate" in the bottom bar opens Speak (first second-level tab), so Speak is 1 tap away.

| # | Job | Taps from Home | What happened | Unclear words / dead ends / slow |
|---|---|---|---|---|
| 1 | Type a sentence and hear it | Translate, Chat = 2, type, send = 4 | With no Hindi pack (the default pair is English to Hindi, so every new user starts here) the send button was dead: nothing happened, only a red line "Hindi not on this phone yet." | DEAD END (QA item). "Download" then opened the Language packs page that did NOT list Hindi (it listed Vietnamese, Thai, Japanese...): a second dead end. Mic button in Chat was called "Speak", the same word as the Speak tab. |
| 2 | Speak and get text | Translate, orb = 2 | Download-first card sat under the big mic card, below the fold (QA item). First tap asks for the microphone and then notifications (two system dialogs in a row). | "Understanding English with ..." wording used "Offline model", "Whisper", "engine". |
| 3 | Two-way conversation | Translate, Talk, Start Conversation = 3 | Clear: two mics, You (gold) and Them (grey). "Start Conversation" was under a 3-row checklist, far below the mics. | Missing-pack card again under the fold. |
| 4 | Menu or sign with the camera | Translate, Camera = 2, then Capture = 3 | Camera permission dialog opens at once (good: one tap to allow). With no permission: clear card "Allow the camera..." and Gallery still works. Offline: reads and translates on the phone. | Japanese, Chinese, Korean, Hindi readers are Google modules; the app declares them so Play services fetches them, NOT verifiable on the emulator. |
| 5 | Save and find a phrase | Save: Speak, Save button. Find: Translate, Chat, Phrases = 3 | The phrasebook opened on "Saved" with nothing in it (QA item): looks empty and broken. Phrases is a chip hidden in a row of chips in Chat. | "Save" is refused with a plain message when neither language is English (honest, kept). |
| 6 | Change the language pair | tap a language = 2 | A plain dropdown of 59 names, A to Z, no search, no memory of what you used. | You scroll 59 names to find Japanese. |
| 7 | Download a language for offline | Chat, Download = 3, then Download = 4 | Button said "Downloading... tap to cancel" with no progress for minutes (QA item). | Cannot tell stuck from working. |
| 8 | See and clear history | Translate, Chat, History chip = 3; Clear all is at the bottom | "Clear all" deleted Speak, Talk and Chat history with one tap and no question. | DESTRUCTIVE, no confirmation. |
| 9 | Use it offline | same as online | Works: offline banner, translation, phrasebook, listening line "On this phone". "Open in Google Translate" stayed on screen offline (QA item), and the connectivity watcher kept saying online after airplane mode (see bug 6). | Dead link offline. |
| 10 | Fix a wrong translation or listening | Voice arrow in Chat, or the HQ mic in the top bar | Listening choices exist and work (Automatic, Online, On this phone; Google or Gemini; clearer listening), but they were worded "Auto/Online/Offline", "Online engine", "Offline model", "Whisper". There is no "try this one again with better translation" action on a message. | Jargon; no direct fix action: see proposal 5. |

States looked at (screenshots): empty (01, 04), loading (14), error / no pack (01, 08, 11), offline (19 to 24), no mic permission (22), no camera permission (13), large text 1.6 (27 to 29), dark (the only theme: black and gold), long text (bubbles wrap, max width 310 dp), RTL (see unverified list).

## 2. What changed (before / after)

| Area | Before | After |
|---|---|---|
| Language picker (Speak, Talk, Chat, Emergency phrases) | A menu of 59 names | A list with a search box; the last 4 languages you used first ("Recent"), then English, then packs on the phone, then the rest; each row says "Works offline" or "Needs download". Rule `LangPick` (tested). Screens 02, 03b |
| Under the pair | nothing | One line: "Works offline" or "Needs download: Hindi" (quiet until the pack list is read, so it never flashes) |
| Missing pack on Speak and Talk | Card under the fold, button "Choose a language" | Card is the first thing on the page, button names the language: "Download Hindi" (screens 01, 11) |
| Chat send with missing pack | Dead button | Button stays live and says: "Download Hindi first (tap Download), then send again. After that it works with no internet." Quick phrases do the same (screen 08) |
| Language packs page | Did not list the language you just asked for | Top card "Needed for Speak, Talk and Chat" lists exactly the missing languages of the three pairs (defaults count), then the rest (screen 09) |
| Pack download | "Downloading... tap to cancel" | "Downloading Hindi 42%... tap to cancel" (percent from the same disk watcher Get ready uses; about 30 MB when the phone gives no total; never 100 before done) and "Waiting for internet..." when offline (screens 14, 15) |
| Phrasebook | Opened on empty "Saved" | Opens on Basics unless something is saved (screens 17, 18) |
| Open in Google Translate | shown offline | hidden offline (19, 20), back online (30) |
| Listening words | "Auto / Online / Offline", "Online engine", "Offline model", "Clearer listening (high accuracy, Whisper)", "Choose Gemini or Whisper listening", Chat mic "Speak" | "Automatic / Online / On this phone", "Online listening by", "On this phone, works offline", "Clearer listening (on this phone)", "Choose clearer listening", Chat mic "Voice". Translation block: "On this phone / Better (AI) / Automatic" (screen 25) |
| Talk | "Start Conversation" below the checklist | directly under the two mics |
| Speak result | Play, Copy, Share, Save | Play, Copy, Share, Big (full-screen text), Save |
| Chat bubbles | small text only | full-screen button on the translation bubble (40 sp) |
| Chat history | Clear all with one tap | asks "Clear all history?" first (Delete everything / Keep it) |
| Chat Voice button | label cut at large text | wider (fits at 1.6 times) |
| Speed | whole page redrew with every microphone level reading while listening (Chat dictation, Talk) | level is read only inside the orb |
| Offline detection | stayed "online" after airplane mode (the Google Translate link and offline hints did not update) | `onLost` now means offline (see bug 6) |

## 3. Bugs

1. Chat send with a missing pack gave no message: FIXED (verified on emulator, screen 08).
2. Phrasebook opened on the empty Saved tab: FIXED (rule `PhrasebookStart`, tested; screens 17, 18).
3. "Open in Google Translate" shown offline: FIXED (verified).
4. Language pack download showed no progress: FIXED (percent shown on emulator, 9 to 99 percent, screen 14).
5. Camera translate for Japanese, Chinese, Korean, Hindi offline: the manifest already declares the four OCR modules (`com.google.mlkit.vision.DEPENDENCIES`); Play services fetches them in the background. NOT verifiable on the emulator (no modules before first use): UNVERIFIED, needs a real phone with Play services.
6. NEW: the "Download Hindi" button led to a page that did not offer Hindi: FIXED (needed languages first).
7. NEW: connectivity state used `activeNetwork` inside `onLost`, which can still name the lost network, so screens stayed "online" after airplane mode: FIXED (verified: link hidden offline, shown online again).
8. NEW: "Clear all" history had no confirmation: FIXED.
9. NEW (own regression, found by testing): the first version of the full-screen icon on the Chat bubble was clipped; moved beside the time line: FIXED.

Unit tests added: `app/src/test/java/com/travelmate/app/TranslateTabTest.kt` (missing-pack message, recent languages, picker order and search, phrasebook start tab, needed languages, download percent text). `ListenChoiceTest` and `TalkLogicTest` updated for the plainer names. `:app:testDebugUnitTest` is green.

## 4. Final checklist per screen

| Screen | Result | Notes |
|---|---|---|
| Translate shell (4 tabs, HQ mic, Menu) | Pass | 4 second-level tabs, wrap to two rows at 1.6 times text |
| Speak | Fixed, Improve | Download first, Big button, plain listening line. Improve: two permission dialogs on first mic tap (proposal 3) |
| Talk | Fixed | Start Conversation under the mics; download first |
| Chat | Fixed | Send message, Voice, full-screen, wider Voice button. Improve: Phrases, History, SOS are chips in a scroll row (proposal 1) |
| Language picker | Fixed | search, recent, badges |
| Language packs | Fixed, Improve | Needed card and progress. Improve: installed packs are only listed when unused in this country (proposal 4); Download buttons still tappable offline (they explain themselves) |
| Phrasebook | Fixed | opens on Basics |
| Emergency phrases (SOS sheet) | Pass | uses the new picker; works with a pack offline |
| History (Chat) | Fixed | confirm before Clear all |
| Camera | Pass, Unverified | permission states clear; recognition not testable here |
| Listening dialog (HQ mic) | Fixed | plain wording |
| Gemini key and Better translation | Pass | clear "needs your AI key" message (QA online); wording "Better (AI)" |
| Large text 1.6, dark | Pass, Fixed | tabs wrap, Voice button fixed |
| Offline | Pass, Fixed | translation, phrasebook, listening line, banner |
| RTL | Unverified | no Arabic or Hebrew pack was downloaded in this run |

## 5. Proposals for the owner (NOT done: structure or product decisions)

1. DONE 2026-12-08 (branch android/proposals-1). Second-level tabs and chips. Before: `Speak | Talk | Chat | Camera`, with Phrases, History, SOS (Emergency phrases) as chips inside Speak, Talk and Chat. After: `Speak | Talk | Type | Camera` ("Chat" suggests a messaging app; "Speak" and the Chat mic were confusing), plus one fixed row under the tabs on every page: `Phrases | History | Emergency`. Same pages, fewer places to look. (Matches simplicity audit item 1.)
2. DONE 2026-12-08. First-run language pair. Before: English to Hindi for everyone (so the first tap on any page is a "download Hindi" lesson). After: ask once, "Which language will you hear most?" with the trip country's language pre-chosen, or start with English to the language of the active trip.
3. DONE 2026-12-08 (notification permission asked after Speak listened in the background). One permission moment. Before: first mic tap shows the microphone dialog and then a notification dialog. After: ask for the microphone only; ask for notifications only when "Keep listening with the screen off" is used.
4. DONE 2026-12-08. Language packs page order. Before: Downloads, Suggested, Prepare, Offline speech, Clearer listening, Other packs. After: "On this phone" (installed packs with size and Delete) first, then "Needed", then Prepare; Offline speech and Clearer listening collapsed under "Listening".
5. NOT APPROVED, later. A direct "fix this translation" action. Before: only settings. After: long-press a bubble (or a small "Try better" button) to translate it again with Better (AI) when a key is set, or open in Google Translate when online.
6. NOT APPROVED. Exact pack size. Google's downloader gives no total, so the percent uses about 30 MB. If the owner wants exact numbers the app must host or verify the pack list itself (out of scope, needs a server).

## 6. Not verified (and why)

- Real microphone listening (Google online, on this phone, Gemini, clearer listening): the emulator has no mic. Only the screens and logic around it were exercised (permission, denied state, status lines).
- Real camera recognition, including Japanese, Chinese, Korean and Hindi offline readers (Play services module download).
- Spoken output (text to speech): the Talk checklist reported voices present, nothing was heard.
- RTL languages (Arabic, Hebrew) layout: not run. The new picker and pair line use start/end aware components, but this is a code statement, not a test.
- Airplane mode is set with `cmd connectivity airplane-mode`; Wi-Fi and data were also switched off.
- iPhone: not touched, not built. Needs the changes in `docs/PARITY.md`.

## 7. Screenshot index (`docs/tabs/translate/`)

01 Speak, no pack (final layout) | 02 language picker | 03b picker, no match | 08 Chat send with missing pack | 09 Language packs with the "Needed" card | 10 phrasebook, no pack | 11 Talk, no pack | 12, 13 camera permission and denied | 14 pack downloading with percent | 15 pack done | 16 Chat online (this is the FIRST build: the full-screen icon was clipped, bug 9) | 17 phrasebook opens on Basics | 18 phrasebook offline | 19, 20 Chat offline (no Google Translate link) | 21 Speak offline | 22 mic denied | 23 Language packs offline | 24 camera offline | 25 listening sheet | 26 Chat history | 27 Chat at 1.6 times text (final build, bubble and Voice button fixed) | 28, 29 Speak and Talk at 1.6 (before the Voice fix, unchanged pages) | 30 Chat back online (link returns) | 31 Clear all history asks first.
