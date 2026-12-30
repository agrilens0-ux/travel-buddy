# 05. Screen-by-screen plan (PROPOSAL, applies after a direction is chosen)

Nothing here is built. Each row says what would change, **without** adding or removing a feature and without changing the four tabs. Work order is by how often a screen is used and how badly it scored in `09-VISUAL-QUALITY-SCORECARD.md`. Each wave ends with a build, the 1,289 unit tests, before and after screenshots, an emulator check and a re-score; nothing is pushed without approval.

## Wave 0: foundation (touches every screen at low risk)
Tokens (colour roles, type scale, radii), rebuild `AppCard`, `ScreenHeader` (add a compact one-line variant), one `PrimaryButton`/`SecondaryButton`/`TextAction`, `SwitchRow` for the remaining 17 switches, Offline notice becomes a small chip (full box only when an action is needed), border contrast to 3:1, page title shown in the top bar on pushed pages and the correct tab highlighted, reduce-motion support. If the owner chooses Concept C or the hybrid: add the light theme and a follow-phone setting.

## Wave 1: the first minute and the emergencies
| Screen | Problem now | Planned change | Score now |
|---|---|---|---|
| Home | Crowded, no first question | One greeting line, one "Next" card (plan, or "Start a trip"), 4 big actions (Translate, Show a local, Way back, Add expense), status line only when something needs attention. Clock card shrinks to a line. Extra cards stay available under "More on Home" | 65 |
| SOS | Soft pink button, kit looks ordinary | Full-width red Call button (64 dp) with the number, medical card and "Say it" as large secondary actions, readable in landscape | 63 |
| Welcome | Already good | Keep; explain why the language is asked | 78 |
| Speak (first run) | Language dialog over a blocked page | Inline "Choose your language" card instead of a dialog; the orb stays visible | 69 |
| Menu | Hidden "More:" link | Show the hidden pages as rows; group into Safety, My stuff, Settings | 73 |

## Wave 2: daily use
Money (Expenses, Insights, Currency): keep the keypad; give empty states an icon and a button; numbers get tabular figures; "Del" becomes a backspace icon. Translate (Talk, Type, Camera, Languages): same orb language, consistent bars and result cards. Explore (Maps, Nearby, Places, Guide, Planner): make the second tab row visible, an offline map placeholder that explains itself. Notes.

## Wave 3: trip tools
Take me back, Plan, Meetings, Clients, Ready to go, Packing, Compare, Documents, My trips, Trip hub: shorter text, one primary action per page, validation only after input, consistent empty states.

## Wave 4: settings and help
All settings, Backup and security, Privacy and storage, AI settings, Offline Center, Help pages: one list style, switches as labelled rows, long legal text in a readable column (about 600 dp, 16 sp, 1.4 line height).

## Wave 5: edges
Widgets (Quick buttons, Next plan), app shortcuts, notifications and the lock-screen emergency card use the same colours and type; landscape side rail; tablet column cap. These are the least tested areas today and need real-device checking.

## Never changed by the design work
Features, encryption, PIN and recovery behaviour, wipe rules, shared iPhone data formats, phrase and money data, Gradle 8.7, JDK 17.

---
## Status at the end of round 1 (2026-12-30)
- Wave 0 (foundation): done: colour roles and the light scheme, theme-aware brand colours, Offline chip, border contrast, compact header at large text, light option (Appearance setting, Dark stays the default). Not done: unified button set, the remaining 17 switches, reduce-motion.
- Wave 1: Home (one-line clocks, slim attention row; kept the owner's configurable shortcut grid instead of fixed big buttons), SOS (red 64 dp buttons) done. Not done: inline language card instead of the first-run dialog on Speak; Menu "More" link; first-minute explanation of why a language is asked.
- Wave 2: Money keypad (icon, bigger keys) and empty states with icons (Notes, Clients, Meetings, Insights, Passwords) done. Not done: Explore second-tab-row visibility, offline-map placeholder text.
- Wave 3 (trip tools): chip and theme only. Compare still shows three errors before input; Take me back still long text.
- Wave 4 (settings and help): Appearance card added; the rest unchanged.
- Wave 5: landscape rail and width cap done; widgets, notifications and the lock-screen card were not changed or re-checked.
