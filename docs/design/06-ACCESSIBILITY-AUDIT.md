# 06. Accessibility audit

Date 2026-12-30. Emulator and code only. **TalkBack, Switch Access, colour-blind simulation and real users were NOT tested.** Earlier static score in `docs/audit/05-UI-UX-AUDIT.md`: 55 of 100. This file adds measured contrast and an on-screen large-text test.

| Check | Result | Evidence |
|---|---|---|
| Text contrast (Ivory, Gold, grey on dark) | Pass: 17.9:1, 10.4:1, 10.6:1 | Computed from `Theme.kt` |
| Dark ink on gold button | Pass 9.5:1 | Computed |
| Red error `#FF8A80` on black | Pass 8.8:1 | Computed |
| Component borders (card outline) | **Fail** 2.1:1 (needs 3:1) | `#4F4A3C` on `#121217` |
| Meaning by colour alone | Mostly fine (words accompany colour); red carries several meanings | Screenshots |
| Text size | Body 12 to 15 sp; 12 sp most used hard-coded size | Code |
| Font 150% and 200% | No clipping on Home, Expenses, SOS, Menu, Currency; text reflows. Offline notice plus header take up to half the first screen at 200% | `screens/responsive/font15`, `font20` |
| Touch targets | 48 dp helper widely used; small text buttons (Hide, Open, More) probably under 48 dp, not measured | Code, screenshots |
| Screen-reader labels | 74 icons decorative, 4 explicit descriptions, 81 semantics uses, 17 raw `Switch` still without a labelled row (13 fixed earlier). NOT run with TalkBack | Code |
| Focus order and grouping | Not tested | - |
| Reduce motion | No check of the system animation setting | Code |
| Keyboard and switch access | Not tested | - |
| Right-to-left | `supportsRtl=true`; Arabic or Hebrew layout NOT tested | Manifest |
| Colour-blind | Not tested | - |

## What any redesign must do
Raise borders to 3:1; one meaning per colour; body text 16 sp minimum and nothing below 12 sp; 48 dp targets (56 primary, 64 SOS); labelled icons; one-tap labelled rows for every switch; honour reduce-motion; run TalkBack on a real phone before claiming any accessibility score.

## Update after the redesign round (2026-12-30)
Done: control outlines raised to about 4.7:1 (tested in `ThemeContrastTest`), light and dark text pairs tested at 4.5:1 or more, SOS white-on-red 5.0:1 (tested), keypad keys 52 dp with a spoken label on the backspace key, Close button on the Home attention row has a spoken label, large-text bug fixed ("More" split in two), subtitle dropped at large text, SOS buttons 64 dp.
NOT done: 17 raw switches still without a labelled row, small text buttons not measured, **TalkBack never run**, reduce-motion not honoured, colour-blind and right-to-left not tested. Do not quote an accessibility score; it needs a real-phone TalkBack pass.
