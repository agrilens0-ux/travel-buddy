# 03. Three original design concepts (proposals, nothing implemented)

Status: **proposal for the owner to choose from.** No app screen has been changed. The previews below are mock-ups drawn for this document (HTML rendered to PNG, folder `docs/design/concepts/`, sources in `concepts/html/`). They show the same four screens in each concept so they can be compared fairly: **Home, Translate, Money, Emergency**.

What stays the same in all three (hard rules from the brief and from the app's promises):
- Four tabs (Home, Translate, Explore, Money) plus the Menu. No tab is added or removed.
- Every feature, every privacy default (PIN, encryption, wipe, "nothing is sent until a button is pressed") and the iPhone data contracts are untouched. Design changes only colours, type, spacing, layout, motion and wording.
- Offline-first: every concept shows "works with no signal" as a trust signal, not as a warning.
- Original identity. Nothing copies another product's screens, icons or wording. Fonts below are open-licence families already free to bundle (the app already ships Cormorant Garamond, SIL Open Font Licence).

How the mock-ups should be read: they are *directions*, not pixel specifications. They use sample data (Tokyo, "Asha", yen) and system fonts for the render. The Android app would use the real fonts named in each concept. Real-phone rendering has **not** been tested (emulator only), and none of these has been tried with real users.

---

## What the current app looks like today (the baseline all three are compared to)
Dark only: near-black "Obsidian" background, champagne gold accent, serif display headings (Cormorant Garamond) over Roboto body. Cards with a thin outline, gold gradient primary button. It already looks premium in the hero cards. The weak spots found in Phase 1 (`02-MASTER-UI-UX-AUDIT.md`): Home is crowded; the "Offline" banner takes the top of nearly every page; the many sub-page headers all look the same so pages are hard to tell apart; thin 2:1 card borders; serif headings in small sizes are hard to read; many pages are plain lists of text rows; a dark theme only (poor in bright sun); no motion standard; tap targets and text sizes vary.

---

## Concept A: Premium Travel Concierge  
*"A quiet personal assistant who already knows your day."*

![Concept A](concepts/concept-A-overview.png)

**Idea.** Evolution of today's look, taken further. Deep midnight navy instead of pure black, warm brass gold used sparingly, large serif headings, a hero card that always answers "what is next?". Lists are airy rows with hairline dividers, not boxed cards. One gold button per screen.

| Element | Direction |
|---|---|
| Colour | Midnight navy `#0E1626` background, surface `#16213A`, brass `#C9AA6B` accent, ivory text, deep red only for emergencies |
| Type | Serif display (Cormorant Garamond, already bundled) for titles and big numbers; clean sans (Roboto today, or Inter) for body. Minimum body 16 sp |
| Shape and depth | 20 dp hero cards, 14 dp buttons, hairline dividers, soft inner glow on the main action |
| Motion | Slow, gentle fades (250 to 350 ms), the microphone "breathes" while listening |
| Home | Greeting plus time here and at home, one big "Tonight / Next" hero with a single button, then three "Close at hand" rows |
| Emotion | Calm, trusted, grown-up, luxury travel |

**Pros**
- Closest to today's app, so lowest risk and lowest cost; existing users feel at home.
- Strongest brand character (gold and serif) and the most "premium" feel.
- Airy layout suits older travellers and reduces clutter by removing boxes.

**Cons**
- Dark only; unreadable in strong sun unless a light theme is also built.
- Serif display type is beautiful but weaker for quick scanning of small text.
- Gold-on-navy is elegant but low energy; urgent states need extra care so they do not look decorative.
- Less "information at a glance" than B.

**Risk to the app's identity:** low. **Estimated effort:** medium (about 3 to 4 weeks for tokens, 4 tabs and the 12 most used pages).

---

## Concept B: Modern Travel Intelligence  
*"A calm dashboard for a trip in progress."*

![Concept B](concepts/concept-B-overview.png)

**Idea.** A status-led design for travellers who like to see everything at once: small cards with a number, a bar and a one-word state ("Ready 86%", "Spent today", "Offline: all ready", "Battery: fine"). Teal accent on a cool graphite background. Sans-serif throughout, tight and efficient. Colour carries meaning (teal good, amber attention, red problem) and every state also has a word, never colour alone.

| Element | Direction |
|---|---|
| Colour | Graphite `#0D1216`, surface `#141D23`, teal `#2DD4BF`, amber `#F5B83D`, red `#FF8A80` |
| Type | One sans family (Inter or Roboto Flex) with strong weight steps; tabular numbers for money and times |
| Shape and depth | 14 dp cards, 1 dp tinted borders, small status pills, thin progress bars, donut for spending |
| Motion | Quick (150 to 200 ms), numbers count up once, progress bars fill |
| Home | A 2 x 2 status grid (Ready, Spent today, Offline, Battery), "Next up" timeline, one action button |
| Emotion | Capable, informed, in control |

**Pros**
- Turns the app's best hidden strength (it knows readiness, offline state, budget, battery) into the first thing you see.
- Most useful at a glance; best for trips with plans and budgets.
- Sans type and bold numbers are the most readable at small sizes and large font scale.
- Easy to give a true light theme later (teal and graphite both work on white).

**Cons**
- Most dense: risks the very crowding the audit found if not edited hard.
- Looks like a generic "fintech or fitness dashboard"; weakest emotional identity, so the brand needs extra care.
- Several small cards per screen means more tap targets and more text to keep correct.
- Highest implementation effort (new card types, bars, donut, pills).

**Risk to the app's identity:** high (gold and serif leave). **Estimated effort:** high (about 5 to 7 weeks).

---

## Concept C: Minimal Global Companion  
*"One thing at a time, readable in a hurry, in the sun, by anyone."*

![Concept C](concepts/concept-C-overview.png)

**Idea.** Radical simplicity. Big plain words, four giant buttons on Home ("What do you need?"), a huge microphone, a huge amount on Money, full-width red emergency buttons. A **light** warm-white theme by default with a proper dark theme following the phone setting. Very large touch targets (at least 56 dp), generous space, almost no decoration. Built so a first-time traveller, a tired traveller, or someone who does not read English well can use it.

| Element | Direction |
|---|---|
| Colour | Warm white `#FAFAF7` (light) and true dark (follows the phone), one strong blue `#1F5EFF`, red only for emergencies |
| Type | One sans family, large: body 18 sp, titles 32 to 34 sp bold; no serif |
| Shape and depth | 22 dp corners, 2 dp outlines, no gradients, no shadows except the main microphone |
| Motion | Minimal: instant response, one gentle pulse on the microphone; respects "remove animations" |
| Home | Greeting, "What do you need?", four big buttons, one "Next" card |
| Emotion | Clear, friendly, universal, trustworthy in a stressful moment |

**Pros**
- Best accessibility, best in sunlight (light theme), best for older users and for people with low vision or in a hurry.
- Fewest elements per screen, so the least risk of mistakes during stress (emergency, getting lost).
- Cheapest long-term: few components, easy to keep consistent.
- Introduces a light theme, which the app lacks and many travellers expect.

**Cons**
- Least "premium" and least distinctive; the gold and serif identity is gone.
- Four big buttons on Home push the shortcut list and the status information down; power users get less at a glance.
- A light theme doubles the visual testing (every screen, both themes), and light mode drains more battery on OLED phones.
- Big targets mean more scrolling on pages that are already long (Menu, Settings).

**Risk to the app's identity:** high. **Estimated effort:** medium to high (light theme adds testing; about 4 to 6 weeks).

---

## Side-by-side

| | A Concierge | B Intelligence | C Minimal |
|---|---|---|---|
| Looks like today's app | Most | Least | Least |
| Feel | Luxury, calm | Capable, informed | Clear, friendly |
| Information at a glance | Medium | **High** | Low |
| Readability in a hurry | Medium | High | **Highest** |
| Sunlight readability | Poor (dark only) | Medium (dark; light possible) | **Best** (light default) |
| Accessibility (large text, low vision) | Medium | High | **Highest** |
| Brand character | **Strongest** | Weakest | Weak |
| Implementation effort | Medium | High | Medium to high |
| Risk of clutter | Low | **High** | Lowest |
| Fits "simple, WhatsApp-like" owner preference | Fair | Poor | **Best** |

## My recommendation (the owner decides)
**A hybrid: Concept C's structure and accessibility rules, wearing Concept A's colours and heading type.** That means: a calm one-question Home with a few big buttons and a "next" card (C), large text, large targets and a real light theme (C), and the midnight and brass look with serif headings kept as the dark theme and the brand (A). Concept B's best ideas can be borrowed in small amounts: one "Ready 86%" chip and a spending bar on the Money and Trip pages, not a dashboard on Home.

Reason: the owner's stated preference is a simple, WhatsApp-like app, the audits found crowding and weak accessibility (55 out of 100) as the main design problems, and the gold-and-serif identity is the one distinctive asset. A hybrid fixes the problems without throwing the identity away.

You can pick A, B, C, the hybrid, or ask for changes (for example "A with a light theme", "C but keep the gold"). Nothing is built until you choose. See `04-DESIGN-SYSTEM.md` and `05-SCREEN-BY-SCREEN-PLAN.md` for what each choice would turn into.
