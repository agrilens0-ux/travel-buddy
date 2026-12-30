# 02. Master UI/UX audit (40 areas)

Date 2026-12-30. Method: 54 emulator screenshots (empty-data state), 150 and 200 percent text, one small-screen and one landscape pass, static review of the Compose code and theme, contrast calculated from the real colour values, and the earlier code audit `docs/audit/05-UI-UX-AUDIT.md` (46 findings). Emulator only, never a real phone, never TalkBack, never with real data loaded. Where a row says Not tested it is a gap, not a pass.

Evidence key: **Seen** = visible in a screenshot. **Code** = from the source. **Measured** = calculated. **Not tested** = needs a device or screen reader.

| # | Area | Evidence | Finding | Impact |
|---|---|---|---|---|
| 1 | Visual hierarchy | Seen | The gold hero header repeats on every pushed page (80 to 100 dp), then the Offline banner adds another block. Real content starts about 230 dp down on Speak, Currency and SOS. | Medium |
| 2 | Typography | Seen, code | Serif Cormorant looks refined at 22 sp and up but is thin at card-title size (Menu, Show a local). Body is 12 to 15 sp; 12 sp is the most common hard-coded size. | Medium |
| 3 | Colour | Seen, measured | Coherent, high-contrast palette (Ivory 17.9:1, Gold 10.4:1). Card outline `#4F4A3C` is 2.1:1 on the card (fails 3:1 for boundaries). Red means error, SOS and ordinary status alike. | Medium |
| 4 | Spacing | Seen, code | `Space` tokens exist (405 uses) but 794 raw `.dp` literals remain. Even on screen; tight above the tab bar on Menu and Currency. | Low |
| 5 | Layout and grid | Seen | Single column, 16 dp margin everywhere. No window-size code at all (tablet, foldable, landscape). | High |
| 6 | Navigation clarity | Seen | Four clear tabs. But a pushed page shows only "Home" or "Back" in the top bar and often highlights the Home tab for Money or Explore content (Packing, Meetings, Clients). Menu, Trip hub and Trip tools are three different "everything else" places. | High |
| 7 | Tab bar | Seen | Good: icons plus labels, always visible, live compass icon. The active pill is subtle on the dark bar. | Low |
| 8 | Home | Seen | Crowded: greeting and clock card, offline notice, suggestion, trip card, shortcut grid. "Do it now" is cut at the fold in the empty state. No single first question. | High |
| 9 | Translate | Seen | Strong single-purpose orb. First visit shows a language dialog over a blank "Download a language first" card, so the first impression is a blocked page. | Medium |
| 10 | Explore | Seen | Two levels of segmented tabs (Maps, Nearby, Discover, then Places, Guide, Planner) plus an "Ask" link; the second row is easy to miss. Offline map is a blank beige square. | Medium |
| 11 | Money | Seen | Best flow: keypad, chips, one Save. Insights and Currency empty states are plain text. "Del" is a word where other keys are glyphs. | Low |
| 12 | Menu | Seen | Clean list with icons and chevrons. A text link beneath it hides emergency card, passwords and privacy. | Medium |
| 13 | Emergency and SOS | Seen | SOS pill on every screen (good). The SOS page leads with a salmon-pink call button (soft for an emergency); the Emergency kit uses gold buttons that look like ordinary actions. | High |
| 14 | Cards and surfaces | Seen | Consistent radius and outline; the many near-black layers are hard to tell apart on cheap screens. | Low |
| 15 | Buttons | Seen, code | One gold gradient primary is clear. 399 text buttons and 144 outlined buttons mean many actions look like gold words ("Open", "Hide", "More: ...") and are not recognisable as buttons. | Medium |
| 16 | Forms and inputs | Seen | Outlined labelled fields. Compare shows three red errors before anything is typed. | Medium |
| 17 | Empty states | Seen | One plain sentence, rarely an icon or an obvious button (Notes, Insights, Clients, Meetings). Honest but flat. | Medium |
| 18 | Loading states | Seen, code | On the emulator nine pages were still on the splash icon at 9 seconds after a cold start. Real-phone speed is unknown. No skeletons. | Medium |
| 19 | Error states | Seen | Plain red sentences that state the next step ("Tap Update rates once while online"). Good wording, weak visual treatment. | Low |
| 20 | Offline communication | Seen | Reassuring wording, but shown as a full-width box on nearly every page, so it becomes noise and costs a quarter of the screen at 200% text. | Medium |
| 21 | Onboarding | Seen | Welcome is attractive and asks one question (name) with Skip. The language dialog that follows does not say why it is asked. | Low |
| 22 | Iconography | Seen, code | Mostly consistent Material filled icons; emoji flags in text. 74 icons are decorative with no description (mostly inside labelled rows; to be checked with a screen reader). | Low |
| 23 | Imagery | Seen | Photos only on Places (Unsplash, licensed). No illustrations; empty states have none. | Low |
| 24 | Motion | Code | 8 animation uses, no reduce-motion check. Not tested on screen. | Low |
| 25 | Interaction feedback | Not tested | Press states, haptics, snackbars not checked on a device. | - |
| 26 | Gestures | Not tested | No gesture-only action found in the code review; not exercised. | - |
| 27 | Accessibility: contrast | Measured | Text passes; component borders fail (see 3). | Medium |
| 28 | Accessibility: targets | Code | 48 dp helper used widely. Small text buttons (Hide, Open) likely under 48 dp; not measured. | Medium |
| 29 | Accessibility: screen reader | Not tested | TalkBack never run. Earlier static estimate 55 of 100. | - |
| 30 | Accessibility: large text | Tested at 150% and 200% | No clipping on 5 pages; text reflows. At 200% the Offline notice fills a quarter of the screen and Home shows almost only the first card. | Medium |
| 31 | Small phone | Tested once | 720 x 1280 at 320 dpi: Expenses and Currency work. Home and SOS captures were blank (still loading), NOT verified. | - |
| 32 | Landscape | Tested once | SOS: chrome leaves about a third of the height, so almost everything needs scrolling. Home and Expenses captures blank, NOT verified. | High |
| 33 | Tablet, foldable | Not tested | No code for it. | - |
| 34 | Dark and light theme | Seen | Dark only. Poor in bright sun; no follow-phone option. | Medium |
| 35 | Content and microcopy | Seen | Plain, honest, reassuring. Some pages are text-heavy (Take me back, Privacy). Terms vary (Offline Center, Offline, saved). | Medium |
| 36 | Component consistency | Code | Duplicate private palettes and `GoldButton`s (Destinations, TripDashboard); 17 raw switches; 66 raw cards; 102 raw colour literals. | Medium |
| 37 | Dialogs and sheets | Seen | Consistent dark card with gold text buttons; destructive confirmations added in the audit round. | Low |
| 38 | Trust and privacy cues | Seen | "Saved on this phone only, encrypted", "Your position never leaves the phone": a real differentiator. | Strength |
| 39 | Brand expression | Seen | Gold and serif is distinctive; compass logo is good. The "Made with love from India" footer repeats on several pages. | Strength |
| 40 | Premium feel | Seen | Hero cards and the orb feel premium; plain list pages (Settings, Help, Offline) feel like a settings app. Quality is uneven. | Medium |

## Top design problems (ranked)
1. **Home tries to say everything** (1, 8). One clear question and one next action would help most.
2. **The Offline notice is always a full box** (20, 30). Make it a small chip, and a full box only when something needs doing.
3. **You lose your place when a page opens** (6): no page title in the top bar, wrong tab highlighted.
4. **No landscape, tablet or large-text thinking** (5, 32, 33).
5. **Emergency does not look like an emergency** (13).
6. **Dark only** (34): poor in sunlight, where travellers are.
7. **Quiet inconsistency** (15, 36, 40): text-only buttons, raw cards and private component copies.

## What is already good (keep it)
Text contrast, the gold and serif identity, the orb on Translate, the Money keypad flow, the SOS pill on every page, honest plain wording, privacy reassurance lines, 48 dp targets in most places, the live compass icon.

## Not judged
TalkBack, real-device speed, bright-sun legibility, tablets, screens with real data (results, charts, maps), widgets, notifications, lock screens, iPhone.

---
## Status of the top problems after round 1 (2026-12-30)
1. Home crowded: improved (73 from 65), not finished. 2. Offline box: fixed (chip). 3. Place lost on pushed pages: reviewed, left as is (Back returns to the right tab; titles are in the page header). 4. No landscape/tablet: landscape fixed, tablet untested. 5. Emergency does not look like emergency: fixed (red 64 dp). 6. Dark only: a Light option now exists (default stays Dark by the owner's decision). 7. Quiet inconsistency: partly (outlines, empty states, theme); text-only buttons and raw cards remain.
