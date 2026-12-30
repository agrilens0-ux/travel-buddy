# 09. Visual quality scorecard (BEFORE any redesign)

**How to read this.** These are the author's judgements from emulator screenshots in the empty-data state plus the code, not measurements and not user research. No score is perfect and none is "proven". Two columns could not be fairly tested and are fixed at a neutral value so they do not flatter or punish: **Interaction (I) = 5 of 10** (no device feel, haptics or animation checked) and **Responsive (R)** is scored only from the 150 percent and 200 percent text tests and code review (3 of 5 unless a problem was seen). Real-phone, TalkBack and tablet results are NOT included.

Columns: H hierarchy /10, C colour and type /10, S spacing /10, Con consistency /10, Cnt content /10, U usability /15, A accessibility /10, I interaction /10 (neutral), R responsive /5, P premium feel /10.

| Screen | H | C | S | Con | Cnt | U | A | I | R | P | Total /100 |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Welcome (first run) | 9 | 9 | 8 | 8 | 8 | 13 | 6 | 5 | 3 | 9 | **78** |
| Compass | 8 | 8 | 7 | 7 | 8 | 12 | 6 | 5 | 3 | 8 | **72** |
| Money: Expenses | 8 | 8 | 7 | 8 | 8 | 13 | 6 | 5 | 3 | 7 | **73** |
| Menu | 8 | 8 | 8 | 8 | 8 | 12 | 6 | 5 | 3 | 7 | **73** |
| Privacy and storage | 8 | 8 | 7 | 7 | 8 | 12 | 6 | 5 | 3 | 7 | **71** |
| Show this to a local | 7 | 8 | 7 | 7 | 8 | 12 | 7 | 5 | 3 | 7 | **71** |
| Translate: Speak | 8 | 8 | 7 | 7 | 6 | 11 | 6 | 5 | 3 | 8 | **69** |
| Ready to go? | 7 | 7 | 7 | 7 | 7 | 11 | 6 | 5 | 3 | 7 | **67** |
| Home | 6 | 8 | 6 | 7 | 7 | 10 | 6 | 5 | 3 | 7 | **65** |
| Maps | 7 | 7 | 7 | 7 | 6 | 10 | 6 | 5 | 3 | 6 | **64** |
| Currency | 7 | 7 | 7 | 7 | 6 | 10 | 6 | 5 | 3 | 6 | **64** |
| All settings | 7 | 7 | 7 | 7 | 7 | 11 | 5 | 5 | 3 | 5 | **64** |
| SOS | 6 | 7 | 7 | 7 | 8 | 10 | 6 | 5 | 2 | 5 | **63** |
| Compare (flights, hotels) | 6 | 7 | 6 | 6 | 5 | 8 | 5 | 5 | 3 | 5 | **56** |
| Take me back | 5 | 7 | 6 | 6 | 5 | 9 | 5 | 5 | 3 | 5 | **56** |

**Average of these 15 screens: 67 of 100.** Highest: Welcome 78. Lowest: Compare and Take me back 56.

Why the low ones are low: SOS loses points because an emergency page should be the most obvious page in the app and its main button is soft pink with an unclear hierarchy and poor landscape use. Compare opens with three errors before any input. Take me back is a wall of text with several competing buttons. Home loses on hierarchy because it tries to answer everything at once.

## Not scored (no fair evidence)
Documents (secure screen, black), Group and Time (opened Home), all screens with real data (plan, trip, expenses list, saved places, map with an area), widgets, notifications, lock screens, tablet and landscape layouts, the 39 pages not listed above (the inventory shows them, but they were not individually scored).

## Targets after the redesign (a goal, not a result)
Average 80 or more on the same 15 screens, no screen under 70, accessibility column from 6 to 8 or more. These must be re-scored on the finished screens with the same method, with the TalkBack and real-phone columns filled in, before any claim is made.

---

# AFTER the first redesign round (2026-12-30)

Same 15 screens, same method, same author, same neutral Interaction = 5 (still not tested on a device). Changes counted: Offline chip, red 64 dp SOS buttons, stronger outlines, one-line clocks, slim Home attention row, theme-aware colours with a light option, backspace icon and bigger keypad keys, empty states with icons, landscape side rail and readable-width cap, compact headers at large text. Screens that only gained the chip or the theme option moved by 1 to 3 points; the screens that were actually restructured (SOS, Home, Expenses) moved most.

| Screen | Before | After | Main reasons |
|---|---|---|---|
| Welcome (first run) | 78 | **80** | light option, landscape and width handling |
| Expenses | 73 | **78** | backspace icon, 52 dp keys, header no longer breaks at 200% text |
| Compass | 72 | **75** | chip, spacing, landscape |
| Menu | 73 | **75** | chip, landscape rail |
| SOS | 63 | **75** | red 64 dp buttons, clearer hierarchy, usable in landscape |
| Privacy and storage | 71 | **73** | chip, outlines |
| Home | 65 | **73** | one-line clocks, slim attention row; trip card and all shortcuts on the first screen |
| Show this to a local | 71 | **72** | chip, landscape |
| Speak | 69 | **72** | chip, outlines (the first-run language dialog is unchanged) |
| Ready to go? | 67 | **70** | chip, outlines |
| All settings | 64 | **70** | Appearance card, stronger outlines (17 raw switches still unlabelled) |
| Maps | 64 | **67** | chip |
| Currency | 64 | **67** | chip, outlines |
| Compare | 56 | **58** | chip only (still opens with three red errors) |
| Take me back | 56 | **58** | chip only (still a wall of text) |

**Average: 67 before, 71 after (+4).** The goal in the first scorecard was 80, which is **not reached**. Reasons: Interaction is held at 5 until a device test, accessibility cannot move far without a TalkBack pass (still 5 to 7 of 10), and Compare, Take me back and the Speak first-run dialog were not redesigned. Highest now: Welcome 80. Lowest: Compare and Take me back at 58.
