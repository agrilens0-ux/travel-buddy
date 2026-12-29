# 08. Android and iPhone parity matrix (audit 45)

Read-only, 2026-12-29, HEAD `70e64d0`. iOS status comes only from reading Swift source and the docs (`docs/PARITY.md`, `docs/IOS-CATCHUP-SIMPLIFY.md`) and from `grep` over `ios/`. The iPhone app cannot be built or run here, so every iOS cell is **NOT TESTED / BLOCKED**: "present in code" is not "works". CI workflows for iOS exist (`.github/workflows/ios-app.yml`, `ios-core.yml`, `ios-tour.yml`, `lan-cross.yml`) but their results were not available to this audit.

Severity: P0 critical, P1 high, P2 medium, P3 low. Summary: P0 0, P1 0, P2 5, P3 5 (10 in total).

Reading guide for the columns:
- Android: status read from source and from the baseline (unit tests passed on the last run; device behaviour per `docs/` notes, not re-tested here).
- iOS: PRESENT (Swift code found), PARTIAL, ABSENT (searched, not found), UNVERIFIED (could not tell from names alone).
- Vectors: whether a shared `docs/ios/*.json` file pins the behaviour on both sides.

## Parity matrix

| Feature | Android | iOS (read from Swift; NOT TESTED / BLOCKED) | Shared vectors |
|---|---|---|---|
| Navigation: 4 tabs, Menu, page stack, Back | Home, Translate, Explore, Money; Trip is a page; `NavData`, `NavTest`, `NavTargetsTest`, `NavLayoutTest` | PRESENT: `RootView.swift` TabView, `AppNav.swift`, core `Navigation.swift`; the 2026-12 simplification was ported (`docs/PARITY.md` "iPhone tab catch-up") but marked UNVERIFIED there | Partly: `Navigation.swift` tested in `NavigationShortcutsTests`; no vector JSON for tabs |
| Translate: Speak, Two-way (Talk), Type/Chat, Camera, Phrasebook | Present; offline Vosk, optional Whisper, ML Kit translate | PRESENT: `TranslateViews`, `TranslateChatView`, `ConversationViews`, `TranslateCameraView`; speech engines differ (Apple speech vs Vosk/Whisper), documented in PARITY.md | `translate-vectors.json`, `ai-vectors.json`, `convsummary-vectors.json` |
| Explore: Maps, Nearby, Discover (Places, Guide, Planner) | Present | PRESENT: `ExploreKit`, `ExploreMapsView`, `NearbyViews`, `DestinationsView`, `GuideTab`, `ExplorePlanner` | `maps-`, `nearby-`, `destinations-`, `planner-vectors.json` |
| Money: Expenses, Split, Currency, Insights, group settle-up | Present | PRESENT: `ExpensesView`, `CurrencyView`, `InsightsView`, `AllowanceView`, `MoneyPlus.swift`, `SettleText.swift` | `money-`, `ledgers-vectors.json`; `SettleText` wording not in a vector (TST-012) |
| Trip: plan, documents, packing, trips, ready-to-go, pickup card | Present | PRESENT: `PlanView`, `DocumentsView`, `PackingTodoView`, `MyTripsView`, `ReadyToGoView`, `PickupCardView` | `plan-`, `trips-`, `docs-vectors.json` |
| Safety: SOS, emergency kit, check-in, lost phone | Present | PRESENT: `SosView`, `EmergencyKitViews`, `CheckInStoreTests` | `safety-vectors.json`, `essentials-vectors.json` |
| Menu, settings, backup and security, PIN, decoy PIN, wipe | Present; weekly safety copies (`Snapshots`) | PRESENT: `MenuPages`, `SecurityViews`, `PinService`, `BackupService`, `EraseAll.swift`; weekly safety copies not found by name (UNVERIFIED); iOS cannot restart itself after wipe (documented) | `security-vectors.json`; `EraseAllTests`, `WipeCoverageTests` |
| Group money and sync | Google Nearby plus Wi-Fi LAN plus file | PARTIAL by design: LAN sync (`LanSync.swift`) and file/WhatsApp; no Nearby (documented "Do NOT copy") | `lan-vectors.json`, cross-platform CI `lan-cross.yml` |
| Home-screen widgets (Take me back, Quick buttons, Next plan, Currency) | 4 widgets (`widget/Widgets.kt`, `NextPlanWidget.kt`) | ABSENT: no `Widget` string in any Swift file, no WidgetKit target in `ios/project.yml` | None |
| Compass screen | `ui/CompassScreen.kt`, `logic/CompassLogic.kt`, `CompassLogicTest` | PARTIAL: heading is read for Take me back (`PlacesStore.swift:79,90`); no stand-alone compass found (grep for "Compass" in `ios/` returns nothing) | None |
| Live compass icon (Explore tab icon follows heading) | `ui/LiveCompassIcon.kt` | ABSENT (no match) | None |
| Show this to a local | `ui/ShowLocalScreen.kt`, `logic/ShowCards.kt`, `ShowCardsTest` | ABSENT by name (no `ShowCards`, `ShowLocal`); only `EmergencyKitViews.swift` mentions "Show this" in another context. UNVERIFIED | None |
| Keep my trail (time-limited background trail) | `track/LiveShareService.kt`, `logic/LiveShare.kt`, foreground service type location | ABSENT: no `LiveShare` symbol and no background location mode (`Info.plist` has no `UIBackgroundModes`; no `allowsBackgroundLocationUpdates` in the repo) | None |
| Directions (route on the map, next turn, optional voice) | `ui/RouteCard.kt`, `logic/Routing.kt`, `Guidance` | PRESENT: `Routing.url` used in `PlacesStore.swift:99`, `Guidance.progress` in `MapsViews.swift:134`; core `Maps.swift:353` | `maps-vectors.json` covers `Guidance`/`Routing` partly (not checked in detail) |
| Background guidance (speaks and vibrates with the screen off, notification with next turn) | `track/GuidanceService.kt` (foreground service) | ABSENT: no background location capability found, so guidance works only while the app is on screen | None |
| Saved routes ahead of time (hotel to each saved place and back, works offline) | `logic/RouteLibrary.kt`, `RouteLibraryStore`, "Save routes between my places" | ABSENT (no `RouteLibrary` in `ios/`); iOS routes are fetched one at a time and need internet | None |
| Curated phrases | `logic/CuratedPhrases.kt`, `CuratedPhrasesTest` | ABSENT by name (no `Curated` symbol in Swift; `planner-vectors.json` mentions "curated" for planner data, a different thing). UNVERIFIED | None for phrases |
| Phrasebook and phrase of the day | `ui/PhrasebookScreen.kt`, `PhraseOfTheDay.kt` | PRESENT for phrasebook (`ChatStore`, `ToolViews`, `RootView`); phrase of the day described in `docs/IOS-CATCHUP-SIMPLIFY.md` item 6; not found by grep for "PhraseOfTheDay" in Swift. UNVERIFIED | `translate-vectors.json` for phrase data |
| Get ready, Way back, Free up | Present | PRESENT: `GetReadyViews`, `WayBackViews`, `FreeUpViews`, core `GetReady.swift`, `WayBack.swift`, `FreeUp.swift` | `GetReadyWayBackFreeUpTests` (Swift) and `GetReadyWayBackFreeUpTest` (Kotlin); no shared JSON |
| Flights and hotels compare | Present | PRESENT: `CompareView`, `CompareLiveViews`, `SiteReader`, core `Compare/` | `CompareSharedFixturesTest` and Swift `CompareRealPagesTests` |
| Home dashboard cards | Present | PRESENT: `HomeView`, `HomeCardsViews`, core `Home.swift`, `HomeCards.swift` | `home-vectors.json` |
| App version | 0.23.0 (35) | 0.23.0 (35) per `docs/IOS-CATCHUP-SIMPLIFY.md` | n/a |

## Findings

**PAR-001 | audit 45 | P2 | CONFIRMED | `ios/project.yml`, `ios/TravelMate/` (no WidgetKit)**
The four Android home-screen widgets have no iPhone equivalent. `grep -rl Widget ios` returns nothing. Impact: feature gap, the iPhone user loses the one-tap "take me back" and SOS shortcuts that matter when travelling. Fix: a WidgetKit extension with at least Take me back and Quick buttons (needs App Group data sharing and an on-device privacy decision, since the app is locked). Risk: medium; widget data on a lock screen conflicts with the app's "hide details when locked" rule. NOT TESTED / BLOCKED here.

**PAR-002 | audit 45 | P2 | CONFIRMED | `ios/TravelMate/Info.plist` (no `UIBackgroundModes`)**
Background Directions guidance (screen off, spoken and vibrating turns, notification) exists only on Android. On iPhone, guidance code (`Guidance.progress`, `MapsViews.swift:134`) runs only while the app is open, so a walking user with the screen locked gets nothing. Fix: add the `location` background mode with a visible blue bar indicator, `allowsBackgroundLocationUpdates`, AVSpeechSynthesizer for spoken turns; reuse the shared `GuidanceVoice` rules after porting them. Risk: App Store review (justification text for background location) and battery; it must stay user-started and time-limited like Android (10 minutes still, 3 minutes off route). NOT TESTED / BLOCKED.

**PAR-003 | audit 45 | P2 | CONFIRMED | `ios/` (no `RouteLibrary`)**
Saved routes ahead of time are absent, so the "works with no internet at the airport" promise holds only on Android. Fix: port `logic/RouteLibrary.kt` (pure logic, 70 lines, with `RouteLibraryTest` as the spec) into `TravelMateCore`, store entries in a file, and add the button next to the iOS Directions card. Risk: low for the logic; the shared 1 request per second limit for the free OpenStreetMap router must be copied.

**PAR-004 | audit 45 | P2 | CONFIRMED | `ios/` (no `LiveShare`)**
Keep my trail (a visible, user-started, time-limited background trail for emergencies) is absent on iPhone, again because there is no background location mode. This is a safety feature documented for Android in `docs/KNOWN-LIMITS.md` and the manifest. Fix: as PAR-002, plus the trail store (`Crumb`/`Trail` already exist in `Maps.swift`). Risk: as PAR-002.

**PAR-005 | audit 45 | P3 | UNVERIFIED RISK | `ios/` (no "Compass" match), `ui/CompassScreen.kt`, `ui/LiveCompassIcon.kt`**
The compass screen and the live compass icon on the Explore tab have no counterpart by name. iOS already reads heading (`PlacesStore.swift:79,90`) so a port is small. UNVERIFIED because the feature may live under another name. Fix: port `CompassLogic` and a SwiftUI view. Risk: low.

**PAR-006 | audit 45 | P3 | UNVERIFIED RISK | `ui/ShowLocalScreen.kt`, `logic/ShowCards.kt`**
Show this to a local is not found by name on iPhone. Fix: port `ShowCards` data (translated phrases on large cards) and a full-screen card view. Risk: low; cards must use the same wording as Android, so add a vector.

**PAR-007 | audit 45 | P3 | UNVERIFIED RISK | `logic/CuratedPhrases.kt`, `logic/CuratedMore.kt` (593 lines)**
Curated (hand-checked) phrases per language are not found in Swift; iOS phrases come from the shared phrasebook and machine translation. Quality of translations could differ between platforms for the same sentence. Fix: export `CuratedPhrases` as a vector JSON and load it on iOS. Risk: low.

**PAR-008 | audit 45 | P2 | CONFIRMED | `docs/ios/*.json` (22 files)**
None of the new features (compass, Show this to a local, Keep my trail, background guidance, saved routes, curated phrases, live compass icon) has a shared vector, so iPhone cannot be checked against Android for any of them when they are ported, and `docs/PARITY.md` (the main parity record, 72 KB, written per branch) does not list them (grep for "curated", "Show this to a local", "Keep my trail", "saved routes" in `PARITY.md` and `IOS-CATCHUP-SIMPLIFY.md` finds none). Fix: add a short "Android 0.23 features the iPhone lacks" section to `docs/IOS-CATCHUP-SIMPLIFY.md` and one vector file per feature. Risk: none.

**PAR-009 | audit 45 | P3 | CONFIRMED | whole `ios/` tree**
No iOS item could be verified. Everything marked PRESENT above means "Swift code exists", not "works on a phone". The Swift cannot be compiled on this PC, the iOS CI results were not consulted, and `docs/PARITY.md` itself states that several iPhone ports are UNVERIFIED (sections "iPhone catch-up", "iPhone tab catch-up"). Treat the iPhone as BLOCKED for launch until a Mac or the CI run is checked. Risk: launch readiness, not code.

**PAR-010 | audit 45 | P3 | CONFIRMED | `docs/PARITY.md` "Differences that the platforms force"**
Intended differences, listed so they are not reported again: group sync transports (Google Nearby on Android, LAN only on iPhone), speech engines (Vosk and Whisper vs Apple), map provider rules, iOS cannot restart itself after Erase all data, and the iPhone's lock delay default was a fixed 30 s before the catch-up (Android default 2 minutes; check that the port landed, UNVERIFIED).

## What is covered by shared vectors (22 files)
`ai`, `assistant`, `convsummary`, `destinations`, `docs`, `essentials`, `home`, `lan`, `ledgers`, `maps`, `money`, `nearby`, `plan`, `planner` (plus `planner-plans`), `safety`, `security`, `swift-made`, `test`, `tools`, `translate`, `trips`. These are generated by Android tests (17 `*VectorsTest.kt`) and read by `ios/TravelMateCore/Tests`. Behaviour of both platforms is pinned only for these areas, and only as far as TST-011 allows.

## Not covered
- No iOS build, test run or screenshot. All iOS statuses are NOT TESTED / BLOCKED.
- Visual parity (layout, fonts, colours) was not compared; `docs/screens-android*` and the iOS screen-tour CI artifacts were not opened.
