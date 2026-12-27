# iPhone catch-up: the Android simplification

For an iOS engineer who has not seen the Android diff. Android range: `git diff ba6f8f6..HEAD` on `launch-prep-and-simplify`. The iPhone app only got version 0.23.0 (35), `PrivacyInfo.xcprivacy` and one offline-map fix. Paths below are in `ios/TravelMate/` unless stated. Effort: S under half a day, M about a day, L several days.

## 1. Goal

Make the app simple and WhatsApp-like. Few choices per screen, one obvious next step, and anything rarely used folded behind a single "More" or "Options" tap. Nothing was removed: every page still exists and every old link still lands. Android did this by cutting the bottom bar to four tabs, folding secondary cards, making first run two short steps, and trimming the Menu to six rows. The iPhone should follow, but only the changes below. Behaviour and data formats stay the same unless a row says otherwise.

## 2. Changes

| # | What Android does now | Where on iPhone | Effort |
|---|---|---|---|
| 1 | Four bottom tabs: Home, Translate, Explore, Money. Trip is no longer a tab. It is a page opened from the trip card on Home (the card ends with the line "Open my trip: plan, documents, packing ›"). Back from a page inside it returns to the trip page, then Home. Old links to `Trip` open the trip page over Home. | `RootView.swift` (TabView lines 16-28, the Trip tab page near line 324), `AppNav.swift`, `HomeView.swift` trip card. Core: `TravelMateCore/.../Navigation.swift` (`tabNames`, resolve to `.page(TRIP_HUB)`). | L |
| 2 | Explore strip shows three choices: Maps, Nearby, Discover. Discover opens a second small strip: Places, Guide, Planner. Page names are unchanged. | Explore tab host in `RootView.swift` (`MainTab`), `ExploreKit.swift`, `ExploreMapsView.swift`. | M |
| 3 | First run is two steps. Step 1 asks only for your name ("Continue", or "Skip for now"). Step 2 asks "Where are you going?" with a country picker and "Get me ready" (or "Not now"). "Get me ready" creates a trip named "Trip to <Country>" (active), sets all Translate pairs to English to the country's main language (`FirstPair.tripLanguage`), marks the first pair done, and starts the language and map download (Wi-Fi only by default, runs in the background). Phone and email move to My details. | `WelcomeView.swift`, `TripsModel.swift` and `TripFormView.swift` (create trip), `GetReadyViews.swift` and `ReadyGather.swift` (download), `TranslateTabParts.swift` (pair prefs). | M |
| 4 | New-trip form asks two things: where (country) and when (dates). Name is optional and defaults to "Trip to <Country>". Cities, travellers, adults/children, trip style, hotel and notes sit behind "More details: name, cities, who is going, hotel". Editing an existing trip shows everything. Error text is "Pick where you are going." | `TripFormView.swift`. | S |
| 5 | Home Ready card shows ONE next step, the title reads "Next step · N of M ready" (or "All set. Everything important is ready."), and a "N more to check" button opens Trip > Ready. | `HomeView.swift` section 5 "Ready to go" (line about 282-302). | S |
| 6 | New Home card "Phrase of the day": one phrase a day from the 80-phrase book, chosen by `epochDay % count`, translated into the trip language, with a "Say it" button. Shown only if the trip has a country and that language pack is already on the phone. Never an empty card. | `HomeView.swift`, `HomeCardsViews.swift`. Phrase book: `TranslateViews.swift` (`PhrasebookView`). | M |
| 7 | "Home time" is a quiet text link "+ Add home time" instead of a button. Header also simplified. | `HomeView.swift` header. | S |
| 8 | Translate: the mode "Talk" is now labelled "Two-way" (Speak = one sentence, Two-way = conversation between two people). The ids and links stay "Talk". Phrases, Emergency and a History icon are the one shared row on every Translate page. | `TranslateTabParts.swift` (labels near lines 124, 162, 174), `ConversationViews.swift`, `TranslateHubView` in `TranslateViews.swift`. Core: `Navigation.swift` label function. | S |
| 9 | Type screen: one round gold button at the right of the input. It is a mic when the box is empty, a stop square while dictating, and a Send arrow once text is typed. The last-result row has Copy and Share icons. Chat extras (End and save, Speak aloud, Slow voice, Listening choices) live in one "Options" menu chip. | `TranslateChatView.swift`, `TranslateEngine.swift`. | M |
| 10 | Speak: Slow voice, Read aloud and Auto detect language fold under one "Options: slow voice, read aloud, auto detect" row. Voice checks show only when a problem exists ("No X voice on this phone"); the full list is behind "Check voices and offline use". Extra typed-text options are behind "More options". Tapping a phrase card speaks it. | `TranslateTabParts.swift`, `TranslateEngine.swift` views, `TranslateCameraView.swift` (Camera also shows only problems). | M |
| 11 | Money strip has three choices: Expenses, Split, Currency. Insights opens from the Expenses "More" menu; its name shows in the strip only while open. | `ExpensesView.swift`, `MoneyOverviewCard.swift` (`MoneyStrip`), `InsightsView.swift`. Core `Navigation.swift` `moneySubs`. | M |
| 12 | Expenses has three modes in the switch: Add, History, More. More is a dropdown with Who pays, Summary, Report and "Insights: charts by category". Report text is plainer. Mode enum today is `add, history, pays, summary, report`. | `ExpensesView.swift` (`Mode` at line 75). | M |
| 13 | "Who pays whom" comes first inside Who pays: transfers with "Mark paid" for each, a "Send a reminder message" button, and a link "Friends without the app? Split a bill". Daily allowance is folded under "More: daily allowance". | `ExpensesView.swift`, `AllowanceView.swift`. | S |
| 14 | Currency: convert first. Rates, saved pairs, quick prices, tip calculator and "Card, ATM or exchange desk?" sit behind one "More: rates, saved pairs, quick prices, tip, card or cash" row. | `CurrencyView.swift`. | S |
| 15 | Groups: the Join screen reads the clipboard. If it holds a valid invitation for a group you are not in, it shows an "Invitation found" card ("<leader> invited you to <group>") with one Join button and the note "Found in the message you copied. Nothing is sent anywhere until you tap Join." Join/AlreadyIn open the group. "More: my unique ID" is folded. | `GroupViews.swift` (`GroupListView`, `JoinGroupSheet`), `GroupStore.swift`. iOS clipboard read triggers the paste banner on iOS 16+, so use `UIPasteboard.hasStrings` first and read on a user tap, or use `PasteButton`. | M |
| 16 | Inside a group, only "send an update in WhatsApp (or any app)" is shown. Other sync methods are under "More ways to sync" (auto-open while a sync runs). Group options (new group code, Leave) are under "More options". Latest-expenses empty text: "No expenses yet. Tap Add an expense above to start." | `GroupViews.swift` (`GroupDetailView`, `InviteSheet`), `LanSyncView.swift`. | S |
| 17 | Menu: six rows (My details, Notes, Safety, Offline, All settings, Help) and a toggle "More: emergency card, passwords, privacy, language packs, time and facts" that shows the rest. Section "Offline Center" became "Travel tools". "Kit" is called "Emergency kit"; "SOS" is "Emergency numbers"; "Settings" in AI is "AI settings". Core test now expects sections `Me, Safety and backup, Travel tools, Settings, Help and support`. | `RootView.swift` `MenuView` (line 302), `MenuPages.swift`. Core: `Navigation.swift` (`MoreMenuData`, `sections`). | M |
| 18 | Lock delay setting "Locks N after you leave the app" with choices 30 sec, 2 min, 5 min, 15 min, under Settings > Lock (behind "More"). Android default is 2 minutes. The camera/picker window is 5 minutes whatever you choose. Stored in prefs `grace_ms`; an invalid value falls back to the default. iPhone today is a fixed 30 s. See section 3. | `SecurityViews.swift` (line 53 text), `MenuPages.swift` (line 215 text), `UnlockView.swift`, scene-phase code in `TravelMateApp.swift`. Core: `Security.swift` `LockGrace`. | M |
| 19 | Backup and security page order: Encrypted backup first. The reminder switch ("Remind me to back up"), backup-check, crash and reminder-check cards move below. App lock cards, emergency numbers and the help card sit behind "More: emergency numbers, help card, safety copies". | `SecurityViews.swift` (Backup Section at line 78 comes after the PIN section), `EmergencyKitViews.swift`. | S |
| 20 | SOS page: check-in, lost passport and lost phone sit under "More: check-in, lost passport, lost phone". An active check-in stays visible. Notification permission is asked when a check-in starts. | `SosView.swift`. | S |
| 21 | PIN wording: "duress PIN" became "decoy PIN" everywhere (field "Decoy PIN (4-12 digits, different from app PIN)", "Decoy PIN saved/removed", "That PIN is already your decoy PIN. Choose a different one.", "App PIN removed (and the decoy PIN with it)."). Section title "App lock (PIN) and decoy PIN". | `SecurityViews.swift` lines 55-65, `PinService.swift`, `UnlockView.swift`, `Security.swift` messages. | S |
| 22 | Amounts with 3 or more decimals (regex `\d{1,12}[.,]\d{3,}`) get: "Amounts are kept to 2 decimals. Round it, for example 12.35 instead of 12.345." Other bad input: "Enter a valid amount, like 12.50". Same rule in the group expense form. | `ExpensesView.swift` line 363, `GroupViews.swift` `ExpenseForm`. Core: add a `tooManyDecimals` next to the splitter. | S |
| 23 | Folds ("More" / "More options") added on: Documents options, Passwords add form ("Add a password" button), Meetings tips, Clients export, My details ID, past trips, Packing and to-do (luggage weight, templates, clear list), Plan (calendar export, clear past), Guide day-plan extras, Offline Center ("More: saved files and free up space"; storage scan only on request), Settings ("More: economy mode and monthly limits", "More: way back, units, app language"), Maps Offline Map panel ("Save this area for offline", data and space options under More options). | `DocumentsView.swift`, `ToolViews.swift`, `NotesViews.swift`, `PackingTodoView.swift`, `PlanView.swift`, `GuideTab.swift`, `MenuPages.swift`, `MapScreen.swift`, `MapsViews.swift`, `FreeUpViews.swift`. | L (many small edits) |
| 24 | Small behaviour changes. Maps first opens at the traveller's last known position, else the saved hotel (not the whole world). The empty Route preview card is dropped. Search loads its tables only after two typed characters. Explore holiday data downloads on a button only, never automatically. Nearby: "Update places" button sits right under the category tiles. Notes: tap a card to open it. Trip dashboard: the third "Ready to go?" tile is dropped before and during the trip. Plainer empty states in My trips, Search and Ask. | `MapScreen.swift`, `SearchManager.swift`, `ExploreKit.swift`, `NearbyViews.swift`, `NotesViews.swift`, `TripDashboardView.swift`, `MyTripsView.swift`. | M |

### Do NOT copy (Android-only)

- Google Nearby sync (the "Nearby" method in "More ways to sync"). Keep the iPhone's own LAN sync (`LanSync.swift`, `LanSyncView.swift`) in the fold. Wi-Fi sync details (ports, permissions, the "Wi-Fi sync" status text) are platform specific: reuse only the fold, not the wording or logic.
- Vosk offline speech (listening choices, "Choose clearer listening", engine downloads). iPhone uses Apple Speech. The "Listening choices" entry in Options has no iPhone equivalent.
- Edge-to-edge insets (`safeDrawing`), target SDK 35, the release-signing guard, `GetReadyWorker`, the Android notification permission prompt, the text-to-speech "engine not ready" fix. All Android platform work.
- Credits and known-limits docs are already shared in `docs/`. The "3-decimal currencies" limit also applies on the iPhone.

## 3. Shared test vectors

Android tests read files in `docs/ios/`, and the Swift tests in `ios/TravelMateCore/Tests/` read the same files. If iPhone behaviour changes, the file and both sides change together.

- `docs/ios/security-vectors.json` (Android `SecurityVectorsTest.kt`, Swift `SecurityVectorsTests.swift`) pins the lock rule at 30 s normal and 5 min external. Android kept the 30 s constant (`LockGrace.NORMAL_MS`) as the shared value, and the 2 minute default lives in `DEFAULT_MS` with prefs. To make the iPhone default 2 minutes, either keep vectors at 30 s and test the choice separately (as Android's `LockGraceChoiceTest` does), or regenerate the vectors with the new default and change `LockGrace.normalMs` in `Security.swift` in the same commit.
- Navigation: Android `NavLayoutTest.kt` now expects `tabNames == [Home, Translate, Explore, Money]` and the menu sections above. The Swift mirror is `Navigation.swift` with `NavigationShortcutsTests.swift`; update both when rows 1 and 17 land. If a vector file contains tab lists or menu sections, regenerate it with the Android generator.
- Money and amounts: add the 3-decimal message to a vector if it is checked (`money-vectors.json`). `Splitter.tooManyDecimals` is the Android function.
- No change needed: backup (`TMB1`), pin hash, ledgers, trips, translate vectors. Row 3 touches the pair prefs but not their stored format on iPhone.

## 4. Suggested order

1. Text-only: rows 8 (Two-way label), 21 (decoy PIN), 22 (3-decimal message), 7 (home time link).
2. Single-view folds: rows 14, 13, 19, 20, 16, 5, 4, then the smaller folds in row 23.
3. Menu (17) and Money strip/modes (11, 12).
4. Translate Options and the Type send button (9, 10).
5. Lock delay (18) with the vector decision in section 3.
6. Groups clipboard join (15).
7. First run (3) and Phrase of the day (6).
8. Explore strip (2), then four tabs with Trip as a page (1), last because it touches navigation everywhere and the shared Navigation tests.
9. Row 24 as time allows.

## 5. Cannot be verified without a Mac

- Anything that compiles or runs Swift: all rows. Run `swift test` in `ios/TravelMateCore` and the Xcode UI tests in `ios/UITests` after each step.
- Clipboard invitation: the iOS paste prompt (iOS 16+) and `PasteButton` behaviour need a device.
- First-run download in the background (`BGTask` or `URLSession` background session) keeps going after the app closes only on a real device.
- Tab bar with four items, VoiceOver order and Dynamic Type of the new folds, round Send/mic button hit size (44 pt).
- Lock grace on scene-phase changes, including the camera/picker 5-minute window.
- Phrase of the day speech uses `AVSpeechSynthesizer` voices that are installed per device.
