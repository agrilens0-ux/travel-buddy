# 04. Design system (PROPOSAL, not implemented, not approved)

Status: **draft to be finalised after the owner picks a direction** (`03-DESIGN-CONCEPTS.md`). Values below are the *common skeleton* that works for all three concepts, with per-concept values marked. Nothing here is in the code yet. Where it says "today", it describes what the app already has so the work builds on it.

## 1. What exists today (verified in code)
- `ui/theme/Theme.kt`: `Brand` palette (Obsidian `#08080A`, Gold `#D8B768`, GoldDeep, GoldBright, Ivory, Card `#121217`), a **dark** Material 3 colour scheme only (no light scheme), Cormorant Garamond for headings.
- `ui/theme/Spacing.kt`: `Space` tokens Xs 4, S 8, M 12, L 16, Xl 24 dp. Used about 405 times, but about 794 raw `.dp` numbers are still hard-coded in `ui/`.
- Shared components: `AppCard` (about 223 uses), `ScreenHeader`, `PageIcons`, `HintText`, `SwitchRow` (13 settings rows). About 66 raw `Card(` uses and 102 hard-coded `Color(0x...)` uses in 28 UI files bypass the tokens.
- Buttons: about 133 `Button`, 144 `OutlinedButton`, 399 `TextButton` calls with mixed sizes and shapes.
- Icons: Material icons; 74 icons are decorative (`contentDescription = null`) and only 4 icons carry a description.

## 2. Colour (roles, not just swatches)
Roles (all concepts): `background`, `surface`, `surfaceRaised`, `border` (must reach 3:1 against the surface), `textPrimary`, `textSecondary`, `accent`, `onAccent`, `success`, `warning`, `danger`, `info`.

| Role | A Concierge (dark) | B Intelligence (dark) | C Minimal (light / dark) |
|---|---|---|---|
| background | `#0E1626` | `#0D1216` | `#FAFAF7` / `#0B0C0F` |
| surface | `#16213A` | `#141D23` | `#FFFFFF` / `#15171B` |
| accent | `#C9AA6B` | `#2DD4BF` | `#1F5EFF` / `#7FA2FF` |
| danger | `#E57373` (large red button `#8E2A2A`) | `#FF8A80` | `#D92D20` / `#FF8A80` |
| border | raise from today's 2.1:1 to at least 3:1 | same | same |

Rules: text 4.5:1 minimum (7:1 for body on Home and SOS), large text 3:1, meaning never by colour alone (word or icon always), danger red used **only** for emergencies and destructive actions, the gold gradient (today's primary button) replaced by one flat accent in B and C. Measured today: Ivory on Obsidian 17.9:1, Gold on Obsidian 10.4:1, grey secondary text 10.6:1 (all pass); the card outline `#4F4A3C` on `#121217` is **2.1:1 and fails** the 3:1 rule for component boundaries.

## 3. Typography
Scale (sp): Display 34, Title 26, Heading 20, Body 16 (C: 18), Label 14, Caption 12 (never below 12). Line height 1.4 for body. Numbers (money, times) use tabular figures.
- A: Cormorant Garamond for Display and Title, Roboto for the rest.
- B: one sans (Inter or Roboto Flex).
- C: one sans, larger steps.
All must scale with the system font size up to 200 percent without clipping (to be tested, see `07-RESPONSIVE-LAYOUT-AUDIT.md`). New font files must carry an open licence and be listed in Credits.

## 4. Spacing, grid and layout
- 4 dp base unit; the existing `Space` tokens stay (4, 8, 12, 16, 24) and 32 and 48 are added for screen sections and hero blocks.
- Phone: one column, 16 dp side margin (C: 20). Tablet and landscape: content column capped at 600 dp and centred; Menu and Settings may use two panes later (not part of the first pass).
- Touch target at least 48 dp (C: 56 for primary actions, 64 for SOS).
- Bottom bar 4 tabs, label always visible, 64 dp tall, safe against gesture navigation.

## 5. Shape, elevation, borders
Corner radii: small 8, medium 14, large 20 (C: 22). No elevation on dark themes (use a slightly lighter surface); one soft shadow allowed on the primary microphone button. Border 1 dp at 3:1 contrast.

## 6. Components (what the system would contain)
Buttons: Primary (one per screen), Secondary (outlined), Tertiary (text), Danger, Icon button 48 dp. Cards: Plain, Action (tappable with chevron), Status (number, bar, state word), Hero (Next). Inputs: text field with label above and visible error text. Selection: Switch row (label, one-line help, whole row tappable; extends today's `SwitchRow` to the remaining ~16 switches), segmented tabs for Maps|Nearby|Discover and Expenses|Split|Currency, chips. Feedback: Snackbar, dialog (confirm destructive), banner (offline, shown once as a small chip not a full-width box), empty state (icon, one sentence, one button), loading (skeleton or spinner with words), error. Lists: two-line row with leading icon and trailing chevron. Page header: one `ScreenHeader` with title, one-line purpose, optional help.

## 7. Iconography
One style (rounded outline, 24 dp), consistent weight. Meaningful icons get descriptions; decorative ones stay silent. Custom icons only where a Material icon cannot say it (compass with N and S already exists). No emoji as icons (the Phrasebook flags and a few card headings do today).

## 8. Motion
Durations: 100 to 150 ms for feedback, 200 to 300 ms for transitions, never more than 400 ms. Respect the Android "remove animations" setting. Allowed: fade and shared-axis slide between tabs, microphone pulse while listening, number count-up on Money totals. Not allowed: parallax, looping decoration, anything that delays an emergency action.

## 9. Voice and content
Plain words at about grade 6, one idea per sentence, verbs on buttons ("Save expense", not "Submit"), no jargon (say "Offline" not "No connectivity"), same word for the same thing everywhere (today "Offline Center", "Offline", "Maps and Navigation", "Download" are used loosely). Reassure before warning: "Works with no signal" first, problems second. Numbers always with currency and unit.

## 10. Accessibility rules baked into the system
Contrast as in section 2; targets as in section 4; every icon button has a spoken label; every row that is a switch is one tap target with a role; focus order follows reading order; text never in images; states announced (selected, on or off, error); reduced motion; works with a screen reader and with 200 percent font. Target after the pass: accessibility score from 55 to at least 80 of 100 (to be re-measured, not assumed).

## 11. Theme plan
Today: dark only. Concept C needs a light theme and a "follow phone" setting; A and B can stay dark and add a light theme later. The setting would sit in All settings; default follows the choice made by the owner.

## 12. How it would be built (after approval)
1. Add tokens (colour roles, type scale, radii, durations) to `ui/theme/`, keeping the existing `Space` object.
2. Rebuild the shared components (`AppCard`, `ScreenHeader`, buttons, `SwitchRow`, banner, empty state) on the tokens; this changes most screens at once at low risk.
3. Move screens one by one; replace raw `Color(0x...)` and raw `Card(`; add content descriptions.
4. Each step: build, unit tests (1,289), screenshot before and after, emulator check, fix, then the next step. Gradle stays 8.7, JDK 17.

---
## What is implemented (2026-12-30)
Colour roles: dark and light `ColorScheme`, `BrandNow` accent colours that follow the theme, `onGold` ink, `Brand.Emergency` red, `DarkScope` for always-dark panels. Spacing tokens unchanged (`Space`). Components: `EmptyState`, `SegmentedTabs` (existing), `SwitchRow` (existing, 13 of 30 rows). Layout: landscape rail and 640 dp column. Setting: Appearance (Dark default, Light, Auto), stored in `tm_look`, kept on wipe. Tests: `ThemeContrastTest` (7 contrast guards), `ThemePrefsTest`. Not implemented from this document: the 32 and 48 dp spacing steps, a single button set, tabular figures, reduce-motion, the rest of the type scale.
