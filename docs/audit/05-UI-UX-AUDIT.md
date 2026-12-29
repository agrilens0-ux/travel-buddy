# 05. UI / UX / accessibility audit (static, read-only)

Date: 2026-12-29. Branch `launch-prep-and-simplify`, HEAD `70e64d0`. Scope: Compose code in `app/src/main/java/com/travelmate/app/ui/` (86 files), `ui/theme/`, `MainActivity.kt`, `ui/MoreMenu.kt`, `ui/ShellBars.kt`, manifest. Read: `docs/NAVIGATION.md`, `docs/qa/SIMPLICITY-AUDIT-2026-12.md`, `docs/audit/00-BASELINE.md`, and a few screenshots in `docs/screens-android-v2/` (they show the old five-tab build, so only used for hierarchy and large-text checks).

## How to read this
- Static review only. No app was run, no Gradle, no adb. Nothing was seen on a screen in this audit.
- CONFIRMED = the code shows it. UNVERIFIED RISK = follows from the code but needs a screen to be sure. PROPOSED ENHANCEMENT = not a defect.
- Severity: P0 critical, P1 high, P2 medium, P3 low.
- "NOT TESTED" means needs on-screen or TalkBack verification (list in section 12).

## Totals

| Severity | Count |
|---|---|
| P0 | 0 |
| P1 | 3 |
| P2 | 19 |
| P3 | 24 |
| Total | 46 |

No P0: nothing found that blocks a launch by itself. The three P1s are an unconfirmed lock-screen layout risk, irreversible deletes with no confirmation, and 25+ settings switches that TalkBack cannot name.

## What is already good (so nobody "fixes" it)
- Text contrast is excellent (section 11). Ivory on obsidian 17.9:1, gold on obsidian 10.4:1, dark ink on gold 9.5:1.
- Tap targets are mostly protected: `touchTarget()` / `Space.MinTouch` appear throughout, `SegmentedTabs` items are 48 dp with `Role.Tab` and `selected` (`theme/Spacing.kt:76-78`), `LabeledCheck` merges box and text into one `toggleable` row (`HomeSetup.kt:169-177`).
- Insets: one `windowInsetsPadding(WindowInsets.safeDrawing)` at the root (`MainActivity.kt:131`) covers status bar, nav bar, cut-out and keyboard. The bottom bar steps aside when the keyboard opens (`MainActivity.kt:459-471`).
- Permission-denied handling is consistent for mic, camera and location: explain, offer "Allow", then "Open phone settings" when blocked (`Where.kt:84-93`, `TalkHub.kt:156-163`, `CameraScreen.kt:301-370`, `PermHelp`).
- A global Offline banner (`MainActivity.kt:479-489`) and Back stepping out one level at a time (`MainActivity.kt:418`).
- Money add flow is a model: custom keypad, one Save, Done key saves, inline error above Save, success line below, form clears after save so a second tap cannot duplicate (`Screens.kt:375-470`).
- Home already hides 7 of 12 cards by default (`logic/HomeCards.kt:20-28`); Safety and Shortcuts cards are locked on.
- Most icon buttons have descriptions (the grep for `IconButton` with a `null` description found none).

---

## Findings

### 01 Visual hierarchy

**UX-001 | 01 | P3 | PROPOSED ENHANCEMENT | Every secondary page | `ui/theme/Theme.kt:144-170`**
Description: `ScreenHeader` is a full-width gradient hero with gold border and a round icon on every pushed page (38 files use it). When a page is opened on top of a tab the top bar shows only "Back to X" (`ShellBars.kt:67-74`), so this header is the only place the page title appears. It is the same treatment as the Home hero (`HomeScreen.kt:343-390`) and the Speak card (`TalkHub.kt:~235`), so nothing marks the one primary action on the page as more important than the header.
Evidence: SOS (`SosScreen.kt:75`): header, then the call buttons. Header takes roughly 80-100 dp above the fold at normal font.
Fix: keep it, but allow a compact one-line variant (no subtitle) for utility pages on small screens. Not urgent.
Risk: low.

**UX-002 | 01 | P3 | CONFIRMED | Speak, permission notes | `TalkHub.kt:365`, `Where.kt:89`, `TalkHub.kt:~345`**
Description: the error colour (red) is used for normal status ("Microphone ON, also with the screen off", `TalkHub.kt:365`), for permission-off notes, and for hints like "needs engine". The SOS pill, genuine errors and calm warnings are all the same red, so red stops meaning "problem".
Fix: add a `Brand.Notice` (amber) tone for "on / be aware" states and keep `error` for failures.
Risk: low, but check contrast of the new tone (the existing amber `0xFFE0A030` is used in 3 places).

**UX-003 | 01 | P3 | CONFIRMED | Translate > Speak | `TalkHub.kt:255-345`**
Description: below the orb the page stacks language pair, result card, five round actions (Play, Copy, Share, Big, Save), an "Options" toggle, then "End and save" and "Say I am using a translator" chips, then earlier lines. The orb is clearly primary, but the page has about 10 controls. Options are already folded, which is the right call.
Fix: none required. If the page is trimmed later, "Share" and "Big" are the least used.
Risk: none.

### 02 Design consistency

**UX-004 | 02 | P2 | CONFIRMED | Places/Destinations and several screens | `DestinationsScreen.kt:91-99, 216-240`, `TripDashboard.kt:321`, `CompareLiveUi.kt:157`, `CameraScreen.kt:585`, `WelcomeScreen.kt:116-118`**
Description: the Destinations file re-declares the whole palette privately (`Obsidian`, `Gold`, `GoldBright`, `Ivory`, `CardColor`, `InkOnGold`, same values as `Brand`) and its own `Chip`, `GoldButton`, `QuietButton`, plus 47 raw `fontSize =` overrides. The gold-gradient primary button is implemented separately in at least six places with different heights (Destinations 52 dp, Welcome 54 dp, Destinations quiet 48 dp), different font sizes (15, 16, 17 sp) and different semantics.
Evidence: `rg "GoldGradient"` hits CameraScreen, CompareLiveUi, DestinationsScreen, HomeCardsUi, PlanScreen, TripDashboard, WelcomeScreen. Two private `GoldButton` functions exist (`DestinationsScreen.kt:227`, `TripDashboard.kt:321`).
Fix: one `GoldButton` / `QuietButton` / `FilterPill` in `ui/theme/` built on `Button` (so role, 48 dp minimum, disabled and ripple come free). Replace the private copies one screen at a time.
Risk: medium (visual regressions on a screen that looks good today). Do after launch unless accessibility fixes (UX-040, UX-041) are done through it.

**UX-005 | 02 | P3 | CONFIRMED | Many screens | 29 files**
Description: 102 hard-coded `Color(0x...)` outside `Theme.kt`. `Color(0xFF1A1405)` (the theme's `onPrimary`) appears 24 times with no token. Status colours are not one set: three greens (`4CD964`, `4CAF50`, `3DDC84`), four reds (`D32F2F`, `E53935`, `E5484D`, plus theme error `FF8A80`), several ambers (`E0A030`, `FFD54F`). Welcome and Pickup use a teal `0xFF053F3C` / `0xFF0B9A8F` on a gold-and-black app (`PickupCardScreen.kt:134`).
Fix: add `Brand.InkOnGold`, `Brand.Success`, `Brand.Notice`; replace by search. Pickup card colours are user-selectable output (white card shown to a driver), so leave those.
Risk: low.

**UX-006 | 02 | P3 | CONFIRMED | Typography | `theme/Theme.kt:69-83`**
Description: only 5 of the 15 Material 3 text styles are customised (headlineMedium, headlineSmall, titleLarge, titleMedium, titleSmall). Body, label and display styles are stock Roboto sizes. 90 raw `fontSize =` and about 80 raw `.sp` values bypass the scale; many are small: bottom-bar labels 11 sp (`MainActivity.kt:473`), photo credit 11 sp (`DestinationsScreen.kt:570`), pickup note 11 sp (`PickupCardScreen.kt:196`), Nearby labels 11 sp (`NearbyScreen.kt:449`), HQ badge 9 sp (`ShellBars.kt:136`), compass N/S 7 sp (`LiveCompassIcon.kt:77-78`).
Fix: define bodyLarge/Medium/Small and label styles explicitly; use `labelSmall` (11 sp) as the floor and avoid anything below it except decorative glyphs.
Risk: low to medium (it shifts text sizes app-wide; check on the 1.3 font screens).

**UX-007 | 02 | P3 | CONFIRMED | Shapes | `theme/Theme.kt:85-89`**
Description: theme shapes are 10/16/24 dp but screens use 13 different `RoundedCornerShape` values (5, 4, 6, 10, 12, 14, 16, 18, 20, 24, 27, 28 dp, and 50%). `Space.Corner` (24) is declared in `Spacing.kt:50` and not referenced by the theme.
Fix: map to small/medium/large plus pill; leave only the intentional ones (pill buttons, 28 dp segmented container).
Risk: low.

**UX-008 | 02 | P3 | CONFIRMED | Dead code and stale comments | `MoreMenu.kt:196`, `Screens.kt:706`, `MainActivity.kt:86`, `WelcomeScreen.kt:167`, `theme/Theme.kt:140`**
Description: `TripHubScreen` is not called anywhere (the trip page is `TripDashboardScreen`); `ScheduleScreen` is imported in `MainActivity.kt:86` and never composed (it also has plain text fields with no number keyboard and raw 8 dp spacing); `Perk()` in the Welcome file is unused. Comments still say "teal" (`Theme.kt:140`, `WelcomeScreen.kt:75`) although the palette is gold. `NavData`'s own header says "four bottom tabs" and `docs/NAVIGATION.md` says both "4 tabs" and "Why five tabs".
Fix: delete the three unused composables and the import; fix comments.
Risk: none (compile will show if anything references them).

**UX-009 | 02 | P3 | CONFIRMED | Naming and icons | `MoreMenu.kt:129-130`, `TalkHub.kt:405`, `ShellBars.kt:96`**
Description: the same place has three names: top-bar button "SOS", Menu row "Emergency numbers", page header "SOS". "Emergency kit" and "Emergency numbers" use the same icon (`PageIcons.Sos`). The Translate tab is "Type" in `NavData` and "Chat" inside the page ("Back to Chat", `TalkHub.kt:405`) and in the old screenshots. The in-app text "Trip > Ready > Notifications allowed" (`SosScreen.kt:~208`) uses a path whose page is called "Ready to go?".
Fix: pick one name each (suggest "SOS" for the page and "Emergency kit" for the card; "Type" or "Chat", not both); give the kit its own icon.
Risk: low; tests that match strings may need updating.

### 03 Spacing and alignment

**UX-010 | 03 | P3 | CONFIRMED | Whole app**
Description: `Space.*` is used about 347 times, but raw dp is still common: 266 `spacedBy(N.dp)` against 197 `spacedBy(Space.*)`, and 247 raw `padding(...)`. Most raw values are 8, 4, 12, 16 (equal to a token) but 6 dp (33 padding, 14 spacing), 10 dp (17), 14, 5, 3, 2 dp are off the scale. Worst files: `DestinationsScreen.kt` (39 raw), `Screens.kt` (25), `NearbyScreen.kt` (17), `PickupCardScreen.kt` (13), `BusinessScreens.kt` (13), `GroupScreens.kt` (12).
Fix: opportunistic. When touching a screen, switch to tokens. No sweep needed.
Risk: none.

**UX-011 | 03 | P3 | CONFIRMED | Welcome | `WelcomeScreen.kt:~100-112, 160`**
Description: the form card floats up with `offset(y = -40.dp)` and the footer with `offset(-24.dp)`. `offset` does not change layout, so a 40 dp empty gap remains below the card, and hero bottom padding is a fixed 64 dp. With a large font the hero grows and the card overlaps differently. Hero spacing (48/64/24/14 dp) is all raw.
Fix: use a negative `padding`/layout offset or a `Box` with `align`, or accept it. NOT TESTED on-screen at large font.
Risk: low.

### 04 Responsive layout

**UX-012 | 04 | P1 | UNVERIFIED RISK | Lock screen | `MainActivity.kt:233-257`**
Description: the PIN screen is a `Column(fillMaxSize().padding(32.dp), Arrangement.Center)` with no scrolling. The root applies `safeDrawing`, so when the keyboard opens the column shrinks to the space above the keyboard. Icon, title, "Locked", the PIN field, the Unlock button, the wait line and the error line (about 300-330 dp at normal font, more at large font) can exceed that in landscape or on a small phone, and with no scroll the Unlock button can end up under the keyboard or off screen. Nothing else in the app can be reached from here.
Evidence: no `verticalScroll` in `LockScreen` (compare `WelcomeScreen.kt:89` which has both `verticalScroll` and `imePadding`).
Fix: add `.verticalScroll(rememberScrollState())` and keep Center via a `Box`; also see UX-035 for Done/Enter.
Risk: low. NOT TESTED (needs an emulator with a PIN set, landscape, font 1.5).

**UX-013 | 04 | P2 | UNVERIFIED RISK | Recovery screen | `MainActivity.kt:267-285`**
Description: same pattern, `Column(fillMaxSize().padding(24.dp))` with three paragraphs and up to three buttons ("Try again", "Yes, erase and start fresh", "Cancel"), not scrollable. At large font the confirm step's Cancel can be unreachable. This screen is the safety net for damaged data, so it should be the most robust one.
Fix: add `verticalScroll`.
Risk: low.

**UX-014 | 04/10 | P2 | CONFIRMED | Navigation bars at large text | `ShellBars.kt:62`, `MainActivity.kt:471-473`, `HomeCardsUi.kt:178`, `HomeParts.kt:134,190`**
Description: the top bar caps font scale at 1.2, the bottom bar at 1.1, and its labels are fixed `11.sp`, so at a system font of 1.5 to 2.0 the tab names stay about 12 dp tall while everything else grows. `docs/screens-android-v2/12-translate-large-text-1.3.png` shows the bar looks the same at 1.3. Senior mode (`textScale`, `MainActivity.kt:422-424`) is applied outside the cap, and the cap then clamps it back down.
Evidence: the cap is deliberate (avoids overflow) but it removes exactly the users who need big text.
Fix: keep the cap but raise to 1.3 and drop the fixed 11 sp in favour of `labelSmall`; consider showing only the selected label with an icon when scale is above 1.3.
Risk: medium (overflow of "Translate" at 360 dp). NOT TESTED.

**UX-015 | 04 | P2 | UNVERIFIED RISK | Second-level tabs | `theme/Spacing.kt:64-65, 82`, `MainActivity.kt:503`**
Description: tabs wrap onto two rows only when the font scale is above 1.15 and there are more than three labels. Money and Explore (three labels each: "Expenses | Split | Currency", "Maps | Nearby | Discover") never wrap and every label is `maxLines = 1, softWrap = false`, so at font 1.5 or more on a 360 dp phone "Expenses" and "Currency" can clip or be cut mid-word.
Fix: wrap when `fontScale > 1.15` for any count above 2 (or use `perRow = 2`).
Risk: low. NOT TESTED.

**UX-016 | 04 | P2 | UNVERIFIED RISK | Top bar with long Back label | `ShellBars.kt:67-74, 87-99`**
Description: the Back control is an unweighted `Row` with a one-line label and no ellipsis, measured before Search, SOS and Menu. A long label ("Back to Help and support", about 24 characters, shown when a Help sub-page is open: `MainActivity.kt:441`) can take most of the width at 1.2x font on a 360 dp phone, and the spacer has weight 1, so Menu and SOS get squeezed or pushed off.
Fix: `Modifier.weight(1f, fill = false)` on the label plus `overflow = Ellipsis`.
Risk: low. NOT TESTED.

**UX-017 | 04 | P2 | UNVERIFIED RISK | Speak "Big" dialog | `TalkHub.kt:228-232`**
Description: the full-screen-style translation is an `AlertDialog` whose text is a fixed `28.sp` with `lineHeight 36.sp` and no scrolling. A long sentence at 28 sp (and more at font 1.3) is taller than the dialog and cannot be scrolled; the Close button is below it.
Fix: wrap `text` in `verticalScroll`, or use the same auto-sizing approach as `ShowLocalScreen.kt:94-110`.
Risk: low. NOT TESTED.

**UX-018 | 04 | P3 | UNVERIFIED RISK | Landscape and large screens**
Description: no use of `WindowSizeClass`, `screenWidthDp` or orientation anywhere except fixed-orientation pickup card (`PickupCardScreen.kt:119`); manifest sets no `screenOrientation`, so the app rotates, but every screen is a single full-width column with 16 dp side padding. On a 600 dp+ tablet or a foldable text lines get very long; in landscape the 4 dp-gapped top bar plus tab block plus bottom bar leave little height (the orb page scrolls). Only `qa-compare-landscape.png` exists as landscape evidence.
Fix: cap content width (e.g. `widthIn(max = 640.dp)` centred) in `MainActivity.kt:478`; consider a navigation rail only if tablets matter.
Risk: low. NOT TESTED.

### 05 Theme and polish

**UX-019 | 05/10 | P2 | CONFIRMED | Text field borders | `theme/Theme.kt:66`**
Description: `outline = 0xFF4F4A3C` is the border of every `OutlinedTextField` (142 of them). Contrast on the obsidian background is 2.27:1 and on cards 2.11:1, below the 3:1 WCAG 1.4.11 minimum for boundaries of input controls. The card border (`Gold` at 16 percent alpha, `Theme.kt:128`) is 1.35:1 but is decoration, so fine.
Fix: raise `outline` to about `0xFF8A8268` (about 4.8:1 on obsidian). Keep `outlineVariant` for dividers.
Risk: low (borders get brighter, check it still looks calm).

**UX-020 | 05 | P3 | PROPOSED ENHANCEMENT | Always dark | `theme/Theme.kt:91`**
Description: the theme ignores the phone's light/dark setting by design ("Always the dark gold look"). `lightColorScheme` is imported and unused. A dark theme is hard to read in strong sun, which is a normal travel situation; there is no brightness-friendly alternative.
Fix: none needed for launch. If asked for later, a light scheme needs every one of the 102 hard-coded colours (UX-005) tokenised first.
Risk: n/a.

**UX-021 | 05 | P3 | CONFIRMED | Tiny glyphs and low-contrast fine print | `LiveCompassIcon.kt:77-78`, `ShellBars.kt:131-140`, `DestinationsScreen.kt:570`**
Description: the Explore tab icon draws "N" and "S" at 7 sp inside a roughly 24 dp icon, which cannot be read (the commit history says it was added deliberately). The HQ badge on the Translate mic is 9 sp and overlaps the mic glyph (visible in `docs/screens-android-v2/02-translate-speak.png`). Photo credits are 11 sp at about 3.4:1 (ivory at 40 percent alpha on black, `DestinationsScreen.kt:570`).
Fix: drop the letters (the compass needle is enough) or make them 9 sp minimum on a larger icon; raise credit alpha to 0.65.
Risk: low.

### 06 Navigation

**UX-022 | 06 | P2 | CONFIRMED | Opening a page from another page | `MainActivity.kt:353-366`, `SosScreen.kt` (many `onOpen`)**
Description: `open()` always replaces the whole page stack with one page (`setStack(listOf(d.page))`, line 362) and, for Trip pages, also changes the underlying tab to Home (`g = indexOf(...).coerceAtLeast(0)`, line 360). So from SOS, "Add a contact" (needed before "Tell someone where I am" works: `SosScreen.kt:~126`), "My documents" and "Police nearby" open the target with Back going to the tab, not back to SOS. The user finishes adding a contact and must find SOS again. The same happens from many cards (Nearby, Search results, Emergency kit). Menu pages and the Trip list do it right through `openFromMenu` / `openFromTrip` (line 346-349).
Fix: give `open()` a variant that appends to the stack when the current page is a pushed page (`stack.isNotEmpty()`), and use it for `onOpen` callbacks inside pushed pages.
Risk: medium (Back behaviour is relied on by tests; check `NavData` tests).

**UX-023 | 06/07 | P2 | CONFIRMED (design trade-off) | SOS reachability | `MainActivity.kt:220, 303-310, 452-455`; `WelcomeScreen.kt`**
Description: SOS (top bar, `showSos = page != "SOS"`) is on every normal page, including pushed pages and Camera. It is not reachable from: the Welcome screen, the PIN lock screen, the data recovery screen, the decoy session (no top bar, tab row only), and full-screen overlays (Show this to a local, Pickup card, Hotel card). The Quick widget has an SOS button, but it opens the app, so it hits the PIN first. The lock-screen emergency card exists only if the traveller switched it on (`Emergency kit`, `cardOn`), so a new user in trouble before setup, or a person who finds a lost phone, has no in-app route.
Fix: decisions for the owner. Low-cost options: on the lock screen add a quiet "Emergency numbers" text button that shows only the local emergency numbers (no private data); mention the lock-screen card in Welcome step 2.
Risk: low for the numbers screen; it must show no personal data.

**UX-024 | 06 | P3 | CONFIRMED | Tab switching | `MainActivity.kt:473, 496-506`**
Description: tapping any bottom tab (even the current one) sets `s = 0` and clears the stack, so a trip from Translate > Camera to Explore and back lands on Speak, not Camera. In Money the fourth tab "Insights" appears in the strip only while open, so the tab block changes width and labels jump.
Fix: remember the last sub-tab per tab (a small `rememberSaveable` list). Reselecting the current tab to reset is fine.
Risk: low.

**UX-025 | 06 | P3 | CONFIRMED | `docs/NAVIGATION.md`**
Description: the document is out of date. It opens with "4 tabs" and then says "Why five tabs"; it lists Money as "Expenses | Group | Currency | Insights" (the UI shows "Expenses | Split | Currency" with Insights only through Expenses > More); it lists Explore as five equal choices (UI: Maps, Nearby, Discover with Places/Guide/Planner under it); Translate "Talk" is labelled "Two-way". The iPhone copy follows this doc.
Fix: update the doc.
Risk: none.

**UX-026 | 06 | P3 | CONFIRMED | `OpenRequest` | `ui/BatchB.kt:54-62`, `MainActivity.kt:396-401`, `MoreMenu.kt:75-85`**
Description: widgets and shortcuts open pages through the in-memory `OpenRequest` (action `com.travelmate.app.OPEN`, extras `tm_group`, `tm_sub`). It works after unlock and after Welcome because the pending value survives until `Shell` runs. An unknown page name is not reported: `NavData.resolve` falls back to the requested tab or Home. In the decoy the request is dropped silently (by design). Not exported through an intent-filter (only VIEW for `travelbuddy://trip` and content JSON, SEND images), so no external app can use it.
Fix: none needed. If a page is renamed, add a test that every widget `tm_sub` still resolves (there is a unit-test suite; check it covers widget targets).
Risk: none.

**UX-027 | 06 | P3 | PROPOSED ENHANCEMENT | Predictive back**
Description: no `enableOnBackInvokedCallback` in the manifest (grep returned no match), so the in-app page stack gets no Android 15 predictive-back preview. `BackHandler` itself works.
Fix: add the attribute and test that `BackHandler` still behaves.
Risk: low; behavioural change on Android 13+.

### 07 User journeys (code walk)

**First-time user (Welcome > first translation).** `Shell` shows `WelcomeScreen` once. Step 1: name (Continue shows "Please enter your name." only after tapping, `GroupRepo.kt:46`), "Skip for now" always available. Step 2: country, "Get me ready" starts a trip and a background download (`WelcomeScreen.kt:118-136`), "Not now" skips. Then Home. Tap Translate > Speak: if the language pack is not on the phone, a card "Download a language first" with a button (`TalkHub.kt:~225`). Four taps to a first translation when the pack is ready. Good.
**Frequent traveller.** Home "Do it now" shortcuts and the locked Safety card; Back from any tab goes to Home. Good. Losing the sub-tab when switching tabs is the main friction (UX-024).
**Business traveller.** See UX-029.
**SOS.** Top bar one tap; page leads with Call buttons; texting requires a saved contact, set in a different Menu page (UX-022).

**UX-028 | 07 | P2 | UNVERIFIED RISK | First translation right after Welcome | `WelcomeScreen.kt:118-136`, `TalkHub.kt:225-232`**
Description: "Get me ready" says the language and map download on Wi-Fi and "keeps going when the app is closed", then drops the user on Home. Opening Translate > Speak a minute later shows "Download X first" with a Download button and no mention that a download is already running, so a first-time user may think it failed, tap Download (a second job), or conclude the app does not work. The Welcome copy also says it "downloads on Wi-Fi": on mobile data nothing happens and the user is not told.
Evidence: the missing-pack card (`TalkHub.kt:225`) is driven only by "pack installed", not by download state.
Fix: when a Get Ready job is active for that language, show "Downloading X (N%)" in place of the button. Show the Wi-Fi condition once on Home trip card.
Risk: low. NOT TESTED (needs a fresh install on an emulator with network).

**UX-029 | 07/08 | P2 | CONFIRMED | Business traveller | `logic/HomeCards.kt:26`, `HomeScreen.kt:672-678`, `SettingsHub.kt`, `TripDashboard.kt:234`**
Description: the Business features (Meetings, Clients, business expense flag) switch on only after choosing trip style "Business". That choice is the "Trip style" Home card, which is hidden by default and sits under "More on Home" (`defaultHidden = true`). The Welcome page does not ask, and All settings offers only the Senior toggle. A business user will not see Meetings or Clients unless they open "More on Home" and notice a small card.
Fix: add one line to Welcome step 2 or to the trip form ("Trip style: Holiday / Business / Family / Solo") and keep the Home card. Cheap, high value.
Risk: low.

### 08 Discoverability

Where things are hidden today:

| Feature | Where | Verdict |
|---|---|---|
| Emergency kit (medical card, lock-screen card), Emergency numbers | Menu > "More" toggle, also SOS page button | Too hidden for safety items (UX-030) |
| Language packs | Menu > More; Download buttons in Translate | OK, the need arises in context |
| Passwords, Privacy and storage, Country essentials, Time and calls, Destination facts, Travel tools, My travels, AI settings | Menu > More | OK, rarely used |
| Compass, Show this to a local, Offline Center, My details, Notes, Backup and security, All settings, Help | Menu main list (8 rows) | Good |
| Insights, Who pays whom, Summary, Report | Money > Expenses > "More" dropdown (`Screens.kt:263-278`) | Hard to find (UX-031) |
| Trip style (Business/Family/Solo) | Home > "More on Home" | Too hidden (UX-029) |
| Home cards: Next up, Money today, Offline readiness, Near me, Trip style, This month, Tips and battery saver | "More on Home" / "Edit home" | OK, one line explains it |
| Phrases, History, Emergency | Fixed row under every Translate page | Good |
| Places, Guide, Planner | Explore > Discover strip | OK |
| Flights and hotels, Documents, Packing, Ready, My trips, Pickup card | Trip page from Home trip card | OK |
| Search, SOS, Menu | Top bar everywhere | Good |

**UX-030 | 08 | P2 | CONFIRMED | Menu | `MoreMenu.kt:168-186`**
Description: the Menu shows 8 of 19 entries and hides 11 behind a text button whose label is a list of nouns ("More: emergency card, passwords, privacy, language packs, time and facts"). The main list has Compass and Show this to a local but not Emergency kit or Emergency numbers. The toggle looks like a row of text, not an expander, and it is `rememberSaveable` so it collapses again after process death.
Fix: put Emergency kit in the main list (replace Compass or add), and label the toggle "Show all (11 more)" with an expand chevron.
Risk: low; there are tests of the Menu structure, check them.

**UX-031 | 08 | P3 | CONFIRMED | Money more menu | `Screens.kt:263-278`, `MainActivity.kt:503`**
Description: four features (Who pays whom, Summary, Report, Insights) live in a `DropdownMenu` behind "More ▾" in the Expenses page. The "Summary" is also reached by tapping the totals strip. Insights shows a fourth strip label only while open. Not in the decoy.
Fix: acceptable. If usage is low, none. If Insights should be found, show it in the Summary page.
Risk: none.

### 09 Interaction and feedback

**UX-032 | 09 | P1 | CONFIRMED | Irreversible deletes with no confirmation | `Screens.kt:784` (saved password), `SafetyScreen.kt:250` (emergency contact), `DocumentsScreen.kt:490` ("Delete for good" of a document and its photo)**
Description: one tap deletes the item. A saved password cannot be recovered; deleting the trusted contact silently breaks "Tell someone where I am" and a running safety check-in (`SosScreen.kt:~235` has a branch for this exact case, which shows the delete is a known hazard); "Delete for good" erases a passport or visa photo that was safely in the trash for the grace period. The Delete button sits beside Copy/Show/Call, 8 dp from a frequently tapped one.
Evidence: the expense, note, chat-history, map-area, planner and group-member deletes all use a dialog (`Screens.kt:241-253`, `NotesScreen.kt:79`, `GroupScreens.kt:387`), so these three are the exception.
Fix: reuse the existing `AlertDialog` pattern ("Delete this password?" with the name; "Delete {contact}?"; "Delete for good? This cannot be undone").
Risk: low.

**UX-033 | 09 | P2 | CONFIRMED | Other one-tap deletes | `BatchA.kt:239` (days abroad entry), `BusinessScreens.kt:131` (meeting), `BusinessScreens.kt:247` (client), `GroupScreens.kt:641, 706` (group expense, notice), `MapScreen.kt:716` (saved place, including a hotel pin), `MapScreen.kt:737` ("Delete all from other countries", offline maps), `TakeMeBackScreen.kt:219` ("Clear trail"), `Screens.kt:726, 734` (schedule, unused)**
Description: same as UX-032 at lower stakes; the map bulk delete removes large downloaded data and the hotel pin is what "Take me back" points to. Only the group expense gives a follow-up note.
Fix: confirm bulk and data-bearing deletes (map bulk delete, hotel pin, client, meeting); an Undo snackbar is a lighter option for the rest.
Risk: low.

**UX-034 | 09 | P2 | CONFIRMED | SOS feedback is off screen | `SosScreen.kt:75-287`**
Description: every action on the SOS page (call failed, SMS app opened "check it says Sent", trail started or stopped, check-in stopped, card saved) writes to one `msg` string rendered as the last item of a long `LazyColumn` (`SosScreen.kt:287`), below the medical card and the lost-passport and lost-phone cards. The user taps "Text Anna" and sees nothing; the important note "I cannot see whether it is sent" is at the bottom.
Fix: show `msg` in a `Snackbar` or in a sticky strip under the header; also `liveRegion` (UX-042).
Risk: low.

**UX-035 | 09 | P2 | CONFIRMED | PIN entry | `MainActivity.kt:241-248`, `MainActivity.kt:203-216`**
Description: the PIN field has no `KeyboardOptions`: it opens the full text keyboard, silently drops non-digits (`filter(Char::isDigit)`), and has no Done action, so the keyboard's Enter key does nothing. When "erase after N wrong PINs" is on (opt-in, `PinStore.kt:82`), the user gets only "Wrong PIN." until the data is gone: no "N tries left" warning. Message on erase: "Too many wrong PINs. Data erased."
Fix: `KeyboardType.NumberPassword`, `ImeAction.Done` with `keyboardActions = onDone { submit }`; when `wipeLimit > 0` show "X tries left" from the 2nd wrong attempt.
Risk: low. The remaining-tries text must not reveal anything on the decoy path (it must be identical).

**UX-036 | 09 | P2 | UNVERIFIED RISK | Welcome "Get me ready" | `WelcomeScreen.kt:116-139`**
Description: the button has no pressed/working state and the click handler launches a coroutine that saves a trip and starts the worker before `onDone()`. A double tap before `onDone` removes the Welcome can create two "Trip to X" trips and two downloads. Same pattern for "Continue" (harmless: saves the profile twice).
Evidence: `scope.launch { ... TripActions.save(...); GetReadyWorker.start(...) ; Welcome.markDone(ctx); onDone() }` with no guard.
Fix: a `var busy` flag set before launch, button `enabled = !busy`.
Risk: low. NOT TESTED.

**UX-037 | 09 | P3 | CONFIRMED | Error text | `BatchB.kt:102,117`, `Checks.kt:136`, `GroupScreens.kt:78`, `InsightsScreen.kt:97,107`, `MyTripsScreens.kt:226`, `CameraScreen.kt:328`, `OfflineCenter.kt:170`, `MapScreen.kt:416,435,670`**
Description: about 25 messages append `e.message` or `e.javaClass.simpleName` (for example "Could not make the PDF: java.io.IOException ..."). Many others are written well ("I cannot see whether it is sent", "Download Hindi first (button below)"). The raw ones are unreadable to travellers and give no next step.
Fix: a small `friendly(e)` mapper (no space, no permission, no network, other) and keep the raw text for the crash/report log.
Risk: low.

**UX-038 | 09 | P3 | CONFIRMED | Loading states | ui-wide**
Description: only 13 files use a progress indicator. Elsewhere loading is a bare line of text ("Loading..." in `SearchScreen.kt:82`, "Loading your plan..." `HomeScreen.kt:491`, "Translating..." `CameraScreen.kt:274`). Button busy states exist in 23 places (`enabled = !busy`) but not in Welcome (UX-036), Safety check-in start, or Passwords save (the form clears so a second tap is harmless there).
Fix: small shared `BusyLine` (text + 16 dp spinner) to replace bare text; not urgent.
Risk: none.

### 10 Accessibility

**UX-039 | 10 | P1 | CONFIRMED | Switch rows with no label for TalkBack | about 25 of 29 `Switch(` uses, for example `SettingsHub.kt:98,112,141`, `SettingsScreen.kt:84,208`, `SosScreen.kt:162,273`, `TakeMeBackScreen.kt:214`, `StorageScreen.kt:165`, `OfflineCenter.kt:206`, `GetReadyUi.kt:143`, `DocumentsScreen.kt:463,467`, `CompareLiveUi.kt:174,379,383,420`, `PlanForm.kt:243`, `PlanScreen.kt:310`, `PlannerPickers.kt:130`, `TravelToolsScreen.kt:122`, `EmergencyKitScreen.kt:158,255`**
Description: the pattern is `Row { Column { Text(title); Text(hint) }; Switch(...) }`, with no `toggleable` and no merged semantics. TalkBack lands on the 48 dp switch and says only "Switch, on/off" with no name; the title and hint are read as separate stops. These switches control critical things: Senior mode, wipe-related lock options, safety check-in, location trail, wallet lock. Only `ReadyToGoScreen.kt:163` sets a description. Sighted users also can only hit the small switch, not the whole row.
Evidence: contrast with `LabeledCheck` (`HomeSetup.kt:169-177`) and `FilterChip` rows, which are done properly.
Fix: one shared `SwitchRow(title, hint, checked, onChange)` using `Modifier.toggleable(role = Role.Switch)` on the Row and `Switch(onCheckedChange = null)`; replace the uses.
Risk: low; do this first among a11y fixes.

**UX-040 | 10 | P2 | CONFIRMED | Clickable without Role or state | about 79 of 115 `clickable` calls have no `role`: `DestinationsScreen.kt:216-223` (filter chips: selected state is gold fill only, 38 dp high), `:227-239` (GoldButton/QuietButton, 52/48 dp), `CameraScreen.kt:574, 585`, `CountryGuideView.kt:61` (expand/collapse card), `NotesScreen.kt:112`, `PhrasebookScreen.kt:125`, `SearchScreen.kt:86,97`, `TalkPage.kt:422`, `TranslateScreen.kt:174,218`, `TravelToolsScreen.kt:68`, `MyTripsScreens.kt:539`**
Description: TalkBack announces these as plain text with "double tap to activate", not as "button" / "selected" / "expanded". The Destinations chips and the expand rows convey state by colour or by a changing chevron only.
Fix: add `role = Role.Button` (or `selectable(role = Role.Tab/RadioButton)` for chips, `Modifier.semantics { stateDescription = ... }` for expand rows). Reuse the shared components from UX-004 to fix several at once.
Risk: low.

**UX-041 | 10 | P2 | CONFIRMED (size from code) | Touch targets under 48 dp | `ShellBars.kt:93` (SOS pill 40 dp min height), `TalkHub.kt:302` (play original, `IconButton(Modifier.size(36.dp))`), `DestinationsScreen.kt:219` (38 dp chip), `:577` (40 dp), `Screens.kt:697-698` (Send to group, Delete 40 dp), `CompareLiveUi.kt:208` and `CompareScreen.kt:259` (40 dp rows)**
Description: the SOS button is the one control that most needs a generous target, and it is 40 dp min height, about 36 dp of text plus padding. A fixed `size(36.dp)` on an `IconButton` overrides the built-in 48 dp minimum.
Fix: SOS `defaultMinSize(minHeight = 48.dp)`; remove the 36 dp size or wrap in a 48 dp touch box.
Risk: low; the top bar height (56 dp) already fits a 48 dp SOS. NOT TESTED on screen.

**UX-042 | 10 | P2 | CONFIRMED | No headings and no live announcements | grep: 2 uses of `heading()`, 0 of `liveRegion`**
Description: `ScreenHeader`, `SectionTitle` and `AppCard(title)` (`Theme.kt:133,165,175`) are plain `Text`, so TalkBack users cannot jump between sections of a long page (Home, Menu, SOS, Settings have 8 to 15 sections). Success and error lines ("Saved: ...", "Check-in stopped.", the form error above Save) appear without an announcement, so a blind user taps Save and hears nothing.
Fix: add `Modifier.semantics { heading() }` in those three components (one change, whole app), and `liveRegion = LiveRegionMode.Polite` on a shared `StatusText` used for message lines.
Risk: low.

**UX-043 | 10 | P3 | UNVERIFIED RISK | Bottom bar labels | `MainActivity.kt:473`**
Description: `NavigationBarItem(icon = { Icon(gr.icon, gr.name) }, label = { Text(gr.name) })` gives the icon a description equal to the label, which TalkBack may read twice ("Home, Home"). The Explore icon is a custom `LiveCompassIcon` with no description of its own.
Fix: pass `null` as the icon description.
Risk: none.

**UX-044 | 10 | P3 | CONFIRMED | Full-screen overlays | `ShowLocalScreen.kt:94`, `PickupCardScreen.kt:134`, `HotelBackCard.kt:172`**
Description: the whole overlay is one `clickable(onClick = onClose)` with no label, so TalkBack users hear the text and "double tap to activate" but not that it closes; there is a hint line "Tap anywhere to close" in 12 sp grey.
Fix: `onClickLabel = "Close"` and a visible Close button.
Risk: low.

**UX-045 | 10 | P3 | UNVERIFIED RISK | SOS control and small controls | `ShellBars.kt:90-94`, `SosScreen.kt:183-186`**
Description: the SOS pill has a good description ("SOS, emergency help") but is a `Surface(onClick)` with no explicit `Role.Button`; the safety check-in length uses text buttons "−" and "+" (reads as "minus"/"plus" or nothing), without "Shorter / Longer".
Fix: set `role = Role.Button` on the SOS semantics and add descriptions to the +/- buttons.
Risk: none. NOT TESTED with TalkBack.

### States (empty, loading, success, error, offline, permission denied)

**UX-046 | all | P3 | CONFIRMED | State consistency**
Description: summary of what exists:
- Empty: mostly `HintText` with a clear next step ("No passwords yet. Tap Add a password...", `Screens.kt:~772`). Good. The Speak result placeholder and earlier-lines card are fine.
- Loading: inconsistent, see UX-038.
- Success: inline text in primary colour under the control (Money) or a dialog (Trip import), or the bottom `msg` (SOS, UX-034). No snackbars anywhere.
- Error: red text near the control (Money, Welcome) or at the bottom of the page (SOS); raw exceptions in some places (UX-037).
- Offline: one global banner plus per-feature messages ("Your saved list is still here", Nearby); consistent enough.
- Permission denied: consistent for mic, camera, location (see good list). Notification-permission text in SOS points to a page by a path that no longer matches page names (UX-009).
Fix: introduce a shared message component (UX-042 + UX-034) and one convention: success under the control in primary, error under the control in error colour.
Risk: low.

---

## 11. Contrast (computed, WCAG 2.x)

| Pair | Ratio | Verdict |
|---|---|---|
| Ivory `F4F2EC` on obsidian `08080A` (body text) | 17.87 | pass |
| Ivory on card `121217` | 16.68 | pass |
| onSurfaceVariant `C9C3B3` on card | 10.62 | pass |
| onSurfaceVariant on surfaceVariant `1D1D25` | 9.52 | pass |
| Gold `D8B768` on obsidian / card | 10.38 / 9.69 | pass |
| Dark ink `1A1405` on gold (buttons, selected tab) | 9.50 | pass |
| Dark ink on darkest gradient stop `B88A2E` | 5.86 | pass |
| Error `FF8A80` on obsidian | 8.77 | pass |
| onError `2B0A07` on error (SOS call buttons) | 8.00 | pass |
| Offline banner text on secondaryContainer | 12.85 | pass |
| White on hero gradient start `3A2F14` | 13.15 | pass |
| White 80 percent (hero subtitles) on `3A2F14` / mid stop | 8.99 / 11.68 | pass |
| Gold on hero `3A2F14` | 6.82 | pass |
| SOS pill border (error at 70 percent) vs obsidian | 4.68 | pass (non-text 3:1) |
| Mic OFF tint (onSurfaceVariant at 70 percent) | 5.88 | pass |
| Red heart / compass N `E53935` on obsidian | 4.73 | pass |
| **Input outline `4F4A3C` on obsidian / card** | **2.27 / 2.11** | **fail 3:1 non-text (UX-019)** |
| Photo credit (ivory 40 percent on black), 11 sp | 3.39 | fail 4.5:1 for small text (UX-021) |
| Disabled gold button text (`661A1405` on gold) | 2.28 | allowed (disabled), but looks nearly invisible |
| Card border gold 16 percent vs card | 1.35 | decorative, fine |

Not computed: text over photos in Places (depends on image; a bottom gradient is used, `DestinationsScreen.kt:250`), Camera overlays. NOT TESTED.

## 12. Needs on-screen or TalkBack verification (NOT TESTED)
1. UX-012, UX-013: lock and recovery screens in landscape, small phone, font 1.5, keyboard open.
2. UX-014, UX-015, UX-016: tab and top-bar layouts at font scale 1.5 and 2.0 on a 360 dp and a 320 dp screen, Business and Senior modes, with a long Back label.
3. UX-017: a long Speak translation in the "Big" dialog.
4. UX-028, UX-036: fresh install, Welcome to first Speak, double-tap on "Get me ready".
5. UX-039 to UX-045: TalkBack pass over Settings, SOS, Home, Menu, Money; Switch Access; real SOS pill target size.
6. UX-018: tablet / foldable / landscape on Home, Money, Speak.
7. Camera and Places overlay text contrast over real images.
8. Anything involving the microphone, camera, real GPS, notifications from the lock screen (no real phone available, per baseline).

## 13. Suggested order of work
1. UX-032 (three confirm dialogs), UX-039 (`SwitchRow`), UX-042 headings/live region (one component change), UX-012/013 (add scroll), UX-035 (PIN keyboard).
2. UX-041 (SOS 48 dp), UX-022 (Back from SOS flows), UX-034 (SOS feedback), UX-019 (outline colour), UX-029 and UX-030 (business style and Emergency kit placement).
3. Everything P3 as housekeeping when a screen is touched.
No redesign is proposed. The structure (four tabs, Menu, SOS in the top bar) is sound and should stay.
