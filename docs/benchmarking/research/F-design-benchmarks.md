# F. Design benchmarks (not competitors): why these apps feel intuitive and polished

Prepared 2026-12-30 for Travel Buddy (privacy-first, offline-first Android/iOS travel companion). Read-only desk research with WebSearch/WebFetch; nothing was tested hands-on.

Labels: `DOC` = official site/blog/documentation; `REVIEW` = independent press or analysis; `UNVERIFIED` = could not confirm. Every source is followed by (publication date as shown; read 2026-12-30). Quotes are kept under 15 words. These are general principles only. No proprietary asset (icons, mascots, illustrations, brand colours, copy) should be copied.

Honest caveat: most of these companies publish little about their own design rationale. Where an official source did not exist or could not be read, the principle is labelled `REVIEW` or `UNVERIFIED` and the gap is listed at the end. Principles marked "Inference" are my synthesis from the cited facts, not a claim the company made.

---

## Part 1. Per-app design benchmarks

### Apple Wallet
- Category / what it is: iOS/watchOS store for cards, tickets, boarding passes, keys and IDs.
- Status: current; HIG Wallet page and WWDC25/WWDC26 sessions on passes exist (search results, https://developer.apple.com/design/human-interface-guidelines/wallet.md , change-log dates not extracted; read 2026-12-30). `DOC`
- Navigation pattern: a stack of collapsed passes; tapping one expands it. Pass front shows essentials in a header visible when collapsed; secondary details live on a separate info sheet. `DOC`
- Information hierarchy: "Keep the pass front uncluttered"; essential info (event date, balance) in the header; rarely needed details on the additional-information sheet. `DOC` [https://developer.apple.com/design/human-interface-guidelines/wallet.md , date not shown]
- Typography/colour: brand colours and full-art backgrounds help recognition at a glance, but label colours must have sufficient contrast over both solid colours and images; avoid inner drop shadows on logos. `DOC` [same URL]
- Empty/expired/state handling: expired passes are hidden automatically with a button to revisit them; always ask before deleting a pass; passes update live (e.g. gate changes). `DOC` [same URL]
- Density: a pass on Apple Watch shows less than on iPhone, so do not put essential info in elements that may be absent on some devices. `DOC` [same URL]
- Accessibility: text embedded in images is not accessible; use real text fields and semantic tags; keep images small for fast download. `DOC` [same URL]
- Onboarding/timing: suggest adding a pass the next time the app opens, and do not ask again if declined; ask for identity info only at the moment it is needed. `DOC` [same URL]

Transferable principles:
1. Put the one fact needed "right now" (date, gate, balance) in the collapsed state; push the rest one tap deeper. [HIG Wallet, date not shown]
2. Auto-hide expired items but keep a visible way back (relevant to past trips, old tickets). [HIG Wallet]
3. Group related items and add them in one step (a multi-leg trip is one thing, not five). [HIG Wallet]
4. Ask permission before destructive actions and never re-ask after a "no". [HIG Wallet]
5. Never put essential information only in an image; keep it as real, scalable, screen-readable text. [HIG Wallet]
6. Request sensitive data only at the exact moment it is needed. [HIG Wallet]

Confidence: HIGH for the guidance (primary doc read in full); LOW on "why Wallet feels polished" beyond what the HIG states.

### Apple Weather
- Category / what it is: iOS/macOS weather app, redesigned in iOS 15 (2021) with Dark Sky features after Apple's 2020 acquisition of Dark Sky. `REVIEW` [https://www.macrumors.com/2021/06/07/apple-reveals-redesigned-weather-ios-app/ , 2021-06-07]
- Design sources: no Apple design talk about the Weather app itself was found. Everything below is `REVIEW`, not Apple's stated rationale.
- Layout: card/module layout (air quality, UV index, sunrise/sunset, wind, precipitation, humidity, visibility, pressure), same card style as Settings. `REVIEW` [https://www.macrumors.com/guide/ios-15-weather-app , date not shown]
- Visual: animated backgrounds that change with time of day and conditions; screens change arrangement based on current weather; more graphical data for wind/UV/pressure. `REVIEW` [MacRumors 2021-06-07]
- Reception: AppleInsider said Apple kept the app simple and clear while adding Dark Sky data (search-result summary; article not opened); 9to5Mac called it a "remarkable overhaul" from a design standpoint. `REVIEW` [https://9to5mac.com/2021/09/24/ios-15-weather-app-hands-on/ , 2021-09-24]
- Cost note: the animated background needs newer hardware (iPhone XS/XR or newer) per iDropNews. `REVIEW` [https://www.idropnews.com/news/the-new-weather-app-has-major-improvements-you-probably-dont-know-about/169025 , date not shown]

Transferable principles (Inference from the above facts):
1. Lead with the single answer people open the app for (current conditions), then a vertical stack of self-contained cards for detail.
2. Let the visual state encode meaning (background reflects conditions) so the screen is understood before it is read; keep text contrast safe over changing backgrounds.
3. Give each data type one card with a consistent shape so users learn the pattern once.
4. Make rich visuals optional or degrade gracefully on low-end devices (relevant for Travel Buddy's offline, low-spec audience).

Confidence: LOW to MEDIUM. Only press sources; no official design rationale found. See gaps.

### Airbnb
- Category / what it is: travel marketplace; 2025 app rebuilt with Homes, Experiences and Services. `DOC` [https://news.airbnb.com/product-releases/airbnb-2025-summer-release/ , 2025-05-13]
- Navigation: tabs for Explore, Trips, Messages, Profile (as described on the release page). Trips tab provides "an advanced travel itinerary" showing booked homes, services and experiences in one schedule. `DOC` [same URL, 2025-05-13]
- Design language history: the airbnb.design "Design Language System" series ("The Way We Build", "Building a Visual Language") exists; the page could not be fetched, so its principles are NOT VERIFIED. [https://airbnb.design/the-way-we-build , date not shown, fetch failed]
- Visual style: coverage describes the 2025 redesign as playful, welcoming, with "little touches" and serendipity (company spokesperson via TechRadar search summary). `REVIEW` [https://www.techradar.com/computing/websites-apps/we-created-a-new-airbnb-heres-what-the-apps-big-redesign-means-for-how-you-travel-and-where-you-stay , 2025, exact date not shown]
- Onboarding, empty/error states: NOT VERIFIED.

Transferable principles:
1. Everything about one trip (stay, activities, services) in one chronological itinerary rather than separate lists. [Airbnb release, 2025-05-13]
2. Few top-level tabs mapped to the traveller's mental stages (explore, trips, messages, profile). [same]
3. A shared design system so tablet and phone reuse the same components in different styles (search-result summary of airbnb.design; NOT VERIFIED beyond the snippet).
4. Inference: a friendly, tactile feel can coexist with a plain structure; the polish is in the details, not extra features.

Confidence: MEDIUM for the structure (official release page), LOW for design rationale.

### WhatsApp
- Category / what it is: messaging app, very large user base; design team statement published by Meta. `DOC`
- Primary source: "Keeping WhatsApp fresh, simple and approachable", Idit Yaniv, Head of WhatsApp Design, 9 May 2024. [https://www.meta.com/design-at-meta/blog/whatsapp-user-interface-update/ , 2024-05-09]
- Stated principles: fresh, approachable ("everyone should feel comfortable"), simple (scalable, future-proof); built on product principles simple, reliable, private. `DOC` [same]
- Navigation: Android moved to a bottom navigation bar to bring tabs closer to the thumb, freeing the top of the chat list for filters. iOS attachment menu became an expandable tray. `DOC` [same]
- Colour: a new, consistent green palette after 35+ colour iterations; more neutrals so green is used selectively; darker dark mode with higher contrast to reduce eye strain. `DOC` [same]
- Accessibility/inclusion: team considers varying connectivity and digital literacy and is careful with changes that disrupt muscle memory. `DOC` [same]
- Typography: not discussed in the source.
- Later: reports of a floating bottom bar on Android that shrinks on scroll, and label removal on iOS in beta. `REVIEW` [https://wabetainfo.com/whatsapp-is-rolling-out-a-minimal-design-for-the-tab-bar-on-ios/ , date not shown] (beta, may not be released).

Transferable principles:
1. Put primary navigation in thumb reach (bottom) and use the freed top area for filters. [Meta design blog, 2024-05-09]
2. Use colour sparingly: neutral surfaces with one accent so the accent still means something. [same]
3. Respect muscle memory: evolve rather than reshuffle familiar positions. [same]
4. Design for low connectivity and low digital literacy explicitly. [same]
5. Keep the product's core promise (simple, reliable, private) as the tie-breaker for design decisions. [same]

Confidence: HIGH for the cited principles; first-party source.

### Google Photos
- Category / what it is: photo backup and library app, Material You/Material 3 adopter.
- Official design write-up: NONE found. All below is press analysis. `REVIEW`
- Navigation history: Memories feed folded into Collections and renamed "Moments"; bottom bar cut to Photos, Collections, Search; stated goals per the article: reduce clutter, organise into high-level categories. `REVIEW` [https://9to5google.com/2025/03/23/year-long-google-photos-redesign/ , 2025-03-23]
- Photos tab: controls to hide screenshots/GIFs/memes; layout choices (Comfortable, Day, Month); reduced auto-stacks. `REVIEW` [same]
- Trade-off noted by reviewers: grouping into Collections added an extra tap. `REVIEW` [same]
- 2026: pill-shaped floating bottom bar widely rolled out on Android (reported 2026-07-17); Android Authority noted it does not match Material 3 Expressive guidance for primary navigation. `REVIEW` [https://9to5google.com/2026/07/17/google-photos-floating-bottom-bar-android/ , 2026-07-17 (from search results; page not opened)]

Transferable principles (mix of cited facts and inference):
1. Reduce tab count when a tab's content can live inside another (three tabs instead of four). [9to5Google, 2025-03-23]
2. Let people filter out clutter at the source (hide screenshots/memes) instead of forcing sorting. [same]
3. Date-based grouping with a choice of density (day/month) is a cheap, understood way to scale a long list.
4. Beware depth: each grouping layer costs a tap (reviewer observation, same source).
5. Departing from platform navigation components draws criticism (Android Authority view, 2026).

Confidence: LOW to MEDIUM (secondary sources only).

### Things 3 (Cultured Code)
- Category / what it is: personal task manager for Apple platforms; Apple Design Award winner (2017 per search summary; Mac App of the Year 2026 per SlashGear summary; neither original page opened). `REVIEW`
- Official statements: CEO Werner Jainek cites "unrivaled simplicity"; updates focus on refining existing concepts rather than adding features. `DOC` [https://apps.apple.com/us/story/id1390028519 , page shows no date, copyright 2026]
- Interaction: Today list focuses on what can be acted on now while letting you hide what can wait; swipe left to schedule a task onto a date; triage in "fewest taps possible". `DOC` (App Store editorial) [same URL]
- Typography/colour/motion/onboarding/empty states: NOT VERIFIED from sources read.

Transferable principles:
1. One "Today" focus view: show only what is relevant now; make deferring cheap. [App Store editorial]
2. Say no to feature requests that complicate the core model. [Apple story: CEO quote]
3. Improve existing concepts instead of stacking new ones. [same]
4. Make the common triage action a single gesture, but (see WCAG 2.5.7) always provide a non-gesture alternative.

Confidence: MEDIUM for philosophy, LOW for specific UI claims.

### Notion
- Category / what it is: block-based workspace.
- Primary source: "Updating the design of Notion pages", Paul Velleux, Product Designer, 2026-03-18. `DOC` [https://www.notion.com/blog/updating-the-design-of-notion-pages , 2026-03-18]
- Principles stated: standardised spacing instead of baseline alignment; separate paragraph spacing from line spacing; more room between paragraphs, tighter between list items; hierarchy mainly from spacing contrast; one set of adjacency rules across all blocks; closing line "Good tools get out of your way."
- Mobile: a 2020 release note describes a streamlined new-page flow with templates above the keyboard. `DOC` [https://www.notion.com/nl/releases/2020-05-13 , 2020-05-13 (from search results; not opened)]
- Colour/onboarding/motion: NOT VERIFIED.

Transferable principles:
1. Create hierarchy with spacing contrast before adding borders, colours or sizes. [Notion blog, 2026-03-18]
2. One consistent spacing system across all content types so layouts feel predictable. [same]
3. Compact lists, roomy paragraphs: density should match the reading task. [same]
4. Place the next-step controls where the thumb already is (above the keyboard). [Notion release notes, 2020-05-13, NOT fully verified]

Confidence: MEDIUM-HIGH for spacing principles, LOW for mobile specifics.

### Duolingo
- Category / what it is: gamified language learning.
- Official: Apple "Behind the Design: Duolingo", 2023-06-05, Ryan Sims, VP of design: the company sees itself as "a fun and motivation company"; the learning "path" replaced the skill "tree" with a single route; character animations on correct answers are "a reward in themselves." `DOC` [https://developer.apple.com/news/?id=jhkvppla , 2023-06-05]
- Official: "core tabs" restyle, 2026-02-04 (Leah Lee, Lokesh Fulfagar): tabs built separately had inconsistent headers, weak typographic hierarchy, uneven spacing; fix was tiered header sizes, a minimal set of text styles, whitespace instead of boxed containers; four directions prototyped and tested; reported higher engagement while holding core learning metrics (no figures given). `DOC` [https://blog.duolingo.com/core-tabs-redesign , 2026-02-04]
- Character system: Duolingo's blog says Duo is "the most important visual aspect" of the brand (search summary); [https://blog.duolingo.com/building-character/ , date not shown, page not opened].
- Motion: five principles from an employee LinkedIn post, including "get to the point, respecting the learner's time" (partially visible) `UNVERIFIED`.
- Onboarding: third-party analyses describe progressive disclosure and an early mascot appearance. `REVIEW` [https://userguiding.com/blog/duolingo-onboarding-ux , date not shown, search summary only]. Apple's article does not discuss onboarding.

Transferable principles:
1. One clear path beats a branching map; reduce the "what do I do next" decision (Hick's law). [Apple Behind the Design, 2023-06-05]
2. Tiny, purposeful animation as feedback for success, kept short. [same; motion principle UNVERIFIED]
3. Cut the number of text styles and header sizes; tier them by purpose. [Duolingo blog, 2026-02-04]
4. Use whitespace instead of boxes to group. [same]
5. Prototype several directions and test on real phones before choosing. [same]
6. Note for Travel Buddy: streak/gamification mechanics conflict with a calm, no-nag, privacy-first stance; take the clarity lessons, not the engagement tactics. (Inference)

Confidence: MEDIUM-HIGH for the two official sources; LOW for motion and onboarding.

### Headspace
- Category / what it is: meditation and mental-health app.
- Official: Apple "Behind the Design: Headspace", 2023-06-05, Jeff Birkeland. `DOC` [https://developer.apple.com/news/?id=fkfnhq8u , 2023-06-05]
  - Demystify the subject: make a complex topic "approachable and friendly."
  - Lead with warmth through brand, illustration style and colour.
  - "Simplicity at the surface", depth underneath.
  - Navigation: research led the team to drop category tabs (meditation, focus, movement, sleep) in favour of a Today tab (time-of-day suggestions, no category labels) and an Explore tab for the full library. Collections are named by purpose, so language does the organising.
  - The article does not cover motion, onboarding or accessibility.
- Third-party (`REVIEW`): a case study cites 38% drop-off during onboarding and week-two retention as a key metric [https://raw.studio/blog/how-headspace-designs-for-mindfulness/ , date not shown; unverified claim, search summary only]; Ebb companion motion described as lava-lamp inspired [https://www.figma.com/blog/headspace-ebb-ai-companion/ , date not shown, search summary only].

Transferable principles:
1. Organise by moment or intent ("Today", purpose-named collections) rather than by internal taxonomy. [Apple, 2023-06-05]
2. Two entry points: a curated "now" and a browsable "everything". [same]
3. A calm tone is a feature: warmth in illustration, colour and wording lowers anxiety. [same]
4. Put little on the surface; keep depth reachable. [same]

Confidence: HIGH for the Apple article; LOW for onboarding/motion.

### Revolut
- Category / what it is: fintech super-app.
- Official: "Our Top 5 Design Principles at Revolut", Sonja Polimac, 2020-05-07. Only the first principle could be confirmed: "We speak our users' language", covering cultural alignment beyond translation. The page returned HTTP 403 on fetch; the other four principles are NOT VERIFIED. `DOC` [https://www.revolut.com/blog/post/our-top-5-design-principles-at-revolut/ , 2020-05-07]
- Home screen: Revolut 8.0 let users pin favourite products at the top of the home screen; Revolut 10 describes a simplified layout where balances can be viewed and currencies switched with a tap, with customisable backgrounds, widgets, themes and navigation. `DOC` [https://www.revolut.com/blog/post/simplified-app-infinite-possibilities/ and https://www.revolut.com/blog/post/revolut-10/ , dates not shown; search summaries only]
- Reception: community forum posts criticise repeated home-screen redesigns (opinion, not data). `REVIEW` [https://community.revolut.com/t/stop-updating-ui-with-a-terrible-ux-changes/125058 , date not shown]
- Accessibility: no official Revolut guidance found.

Transferable principles:
1. Speak the user's language and culture, not internal jargon (also Nielsen heuristic 2). [Revolut blog, 2020-05-07]
2. Let users pin what they use most to the top; static default plus personal shortcuts. [Revolut 8.0 post]
3. Show the number that matters (balance) at once, switch context in one tap. [Revolut 10 post]
4. Caution: frequent restructuring annoys people who built muscle memory (forum evidence, anecdotal).

Confidence: LOW-MEDIUM (primary page partly unreadable).

### Uber
- Category / what it is: ride-hailing/delivery; "Base" is its design system.
- Official: "Design system at scale", Uber Engineering, 2024-09-24: Base packages accessibility best practices; gives a consistent user experience across apps; internal research claims about 3x faster development, about 4x fewer visual parity issues, about half the code versus custom components; theme/type changes roll out in weeks. `DOC` [https://www.uber.com/blog/design-system-at-scale/ , 2024-09-24]
- Base principles, motion principles: the base.uber.com page did not render; NOT VERIFIED. A third-party teardown claims "larger font sizes" for legibility `UNVERIFIED` [search summary, superdesign.dev].
- Interaction: state-heavy flows (request, wait, in transit) shown as a map plus a bottom sheet; this is common knowledge but NOT VERIFIED from a source read.

Transferable principles:
1. Build accessibility into shared components so every screen inherits it. [Uber Engineering, 2024-09-24]
2. Monitor consistency, not just build it (they track design-system adoption/observability). [same]
3. Maps plus bottom sheet for location tasks (consistent with Apple HIG sheets guidance in Part 2, not an Uber claim).

Confidence: LOW-MEDIUM.

### Linear
- Category / what it is: issue tracker prized for UI polish.
- Official: "How we redesigned the Linear UI (part II)", 2024-03-28. `DOC` [https://linear.app/now/how-we-redesigned-the-linear-ui , 2024-03-28]
  - Goal: increase hierarchy and density of navigation while reducing visual noise; layered elevation for surfaces.
  - Colour: moved from HSL to LCH (perceptual uniformity); each theme defined by 3 variables (base, accent, contrast) instead of 98; a contrast variable enables high-contrast accessibility themes.
  - Typography: Inter Display for headings, Inter for other text.
  - Alignment of icons, labels and buttons across sidebar and tabs; harmonised button styles; tested across view types.
  - Deeper navigation changes were deliberately excluded as too risky for the scope.
- Official: "Behind the latest design refresh", 2026-03-12. `DOC` [https://linear.app/now/behind-the-latest-design-refresh , 2026-03-12]
  - "Don't compete for attention you haven't earned": navigation recedes, task content leads (sidebar dimmed).
  - "Structure should be felt not seen": fewer, softer separators.
  - Kept information density but reduced icon usage and removed decorative colour.
  - Warmer, less saturated greys; header actions moved to predictable locations; incremental rollout behind feature flags with side-by-side comparison.

Transferable principles:
1. Chrome recedes, content leads. [Linear 2026-03-12]
2. Use fewer separators with softer contrast; rely on spacing. [same]
3. Define themes from a few perceptual parameters (base, accent, contrast) so light, dark and high-contrast stay consistent. [Linear 2024-03-28]
4. Reduce icon count; icons that do not aid recognition add noise. [Linear 2026-03-12]
5. Put recurring actions in the same place on every screen. [same]
6. Roll out visual changes incrementally and compare with the old design. [same]

Confidence: HIGH (two primary posts read).

---

## Part 2. Current official guidance

### Material Design 3 / Android
Note: m3.material.io pages are client-rendered and returned only a page title to the fetch tool, so Material statements below come from developer.android.com pages that could be read. Anything else is marked NOT VERIFIED.
- Navigation bar: three to five destinations across the same hierarchy level; becomes a navigation rail on large screens; a drawer can hold more than five but is less ideal on compact sizes because users must reach for the top bar. `DOC` [https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns , date not shown]
- Adaptive layouts: use the layout for the window size class; do not use the same bottom bar across sizes; use a rail on large screens, medium sizes can use rail or horizontal items. `DOC` [same URL]. Developer guide: https://developer.android.com/develop/adaptive-apps/guides/build-adaptive-navigation (not opened).
- FAB: one highest-priority action at a time; less frequent actions go to an overflow menu. `DOC` [same layout page]
- Colour roles (primary, on-primary, containers, surface): official page https://m3.material.io/styles/color/roles , content NOT VERIFIED (page did not render). Contrast guidance page: https://m3.material.io/foundations/designing/color-contrast , NOT VERIFIED.
- Accessibility (Android): label every interactive element; give TalkBack alternatives for swipe and drag gestures via custom accessibility actions; use cues other than colour; merge related content into one announcement; use unique pane titles. `DOC` [https://developer.android.com/guide/topics/ui/accessibility/principles , date not shown]. The 48dp touch-target figure is NOT VERIFIED from a page I read.
- Navigation bar page: https://m3.material.io/components/navigation-bar/guidelines (NOT VERIFIED, did not render).

### Apple Human Interface Guidelines
- Tab bars: for navigation, not actions; keep visible; avoid overflow "More" tabs; do not disable or hide tabs even when content is unavailable, explain why a section is empty; labels (single words) with icons; badges only for critical information; iPad tab bar can adapt to a sidebar. `DOC` [https://developer.apple.com/design/human-interface-guidelines/tab-bars , change log last entry 2026-06-08]
- Sheets: for scoped tasks related to current context; one sheet at a time; medium detent supports progressive disclosure; include a grabber (also works with VoiceOver); support swipe to dismiss and confirm if unsaved changes; always offer Cancel/Back with Done; consider full screen for complex multistep flows. `DOC` [https://developer.apple.com/design/human-interface-guidelines/sheets , last change 2026-03-24]
- Typography and large text: default 17 pt and minimum 11 pt on iOS; avoid Ultralight/Thin/Light weights; maintain relative hierarchy when text size changes; minimise the number of typefaces; prioritise important content when text grows (people do not expect tab titles to grow). `DOC` [https://developer.apple.com/design/human-interface-guidelines/typography , date not shown]. Dynamic Type support itself is covered on the same page.

### WCAG 2.2 (W3C Recommendation, 12 December 2024)
Main spec: https://www.w3.org/TR/WCAG22/ . Most relevant SCs for a mobile travel app (read from W3C Understanding pages 2026-12-30):
| SC | Level | Summary | URL |
|---|---|---|---|
| 2.5.8 Target Size (Minimum) | AA | Pointer targets at least 24 by 24 CSS px, unless spacing, equivalent, inline, user-agent or essential exception | https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html |
| 1.4.3 Contrast (Minimum) | AA | Text contrast at least 4.5:1 (large text, incidental and logotype exceptions) | https://www.w3.org/TR/WCAG22/#contrast-minimum |
| 1.4.11 Non-text Contrast | AA | UI components and graphics needed to understand content at least 3:1 against adjacent colours | https://www.w3.org/TR/WCAG22/#non-text-contrast |
| 2.4.11 Focus Not Obscured (Minimum) | AA | A focused component is not entirely hidden by author-created content (sticky bars, sheets) | https://www.w3.org/TR/WCAG22/#focus-not-obscured-minimum |
| 2.5.7 Dragging Movements | AA | Anything that relies on dragging must also work with single taps, unless dragging is essential; swiping is not an accepted substitute | https://www.w3.org/WAI/WCAG22/Understanding/dragging-movements.html |
| 3.2.6 Consistent Help | A | If help (contact, self-help, chatbot) appears on multiple pages, keep it in the same relative order | https://www.w3.org/WAI/WCAG22/Understanding/consistent-help.html |
| 3.3.8 Accessible Authentication (Minimum) | AA | No cognitive function test (memorising, transcribing) at login without an alternative, mechanism (paste, password manager), object recognition or personal content | https://www.w3.org/WAI/WCAG22/Understanding/accessible-authentication-minimum.html |

Applicability notes (inference): WCAG targets web content, but its criteria are the common baseline used for native apps. Travel Buddy has no accounts, so 3.3.8 applies only to any lock/PIN feature (offer biometric or paste support). 2.5.7 matters for any drag-to-reorder itinerary or swipe-to-delete row. Also relevant: 1.4.4 Resize Text and 1.4.10 Reflow (not read in this session; NOT VERIFIED).

### Recognised usability heuristics
| Heuristic | Core statement | Source |
|---|---|---|
| Nielsen's 10 usability heuristics | Visibility of system status; match with real world; user control and freedom; consistency and standards; error prevention; recognition rather than recall; flexibility and efficiency; aesthetic and minimalist design; help users recognise, diagnose and recover from errors; help and documentation. Published 1994-04-24, last reviewed 2024-01-30. | https://www.nngroup.com/articles/ten-usability-heuristics/ |
| Hick's law (Hick-Hyman) | Decision time grows with the number and complexity of choices; limit options, break tasks into steps, highlight recommended options. Origin: Hick and Hyman, 1952. | https://lawsofux.com/hicks-law/ |
| Fitts's law | Time to reach a target depends on distance and size; make touch targets large, space them, place near the focus of attention. Origin: Paul Fitts, 1954. | https://lawsofux.com/fittss-law/ |
| Progressive disclosure | Show a few core options first and move advanced features to a secondary display; two levels usually work, three or more often lose users. Jakob Nielsen, 2006-12-03. | https://www.nngroup.com/articles/progressive-disclosure/ |
| Recognition over recall | Heuristic 6 above: make options and information visible so users need not remember them. | https://www.nngroup.com/articles/ten-usability-heuristics/ |

---

## Part 3. Cross-cutting principles for Travel Buddy (synthesis, inference)
1. Few top-level destinations (3 to 5), always visible, labelled, with a rail on wide screens (Material, HIG, WhatsApp, Headspace, Google Photos).
2. A "now" surface that answers the immediate question; browse-everything one step away (Things Today, Headspace Today/Explore, Wallet collapsed pass).
3. Hierarchy by spacing and type scale before borders and colour; fewer text styles (Notion, Duolingo, Linear, HIG typography).
4. Chrome recedes; accent colour used sparingly (Linear, WhatsApp).
5. Essential information as real, scalable text, never only in images or colour (Wallet, Android accessibility).
6. Gestures always have a tap alternative (WCAG 2.5.7, Android custom actions).
7. Evolve, do not reshuffle: protect muscle memory (WhatsApp, Revolut forum evidence).
8. Explain empty states instead of hiding the destination (HIG tab bars).
9. Put accessibility in shared components (Uber Base).
10. Warm tone and plain language lower anxiety (Headspace, Revolut).

---

## Not verified / gaps
- Apple Weather: no Apple-authored design rationale found; all `REVIEW`.
- Google Photos: no official Google design post found; all press (9to5Google, Android Authority).
- Airbnb: airbnb.design DLS pages failed to fetch; 2025 design principles NOT VERIFIED; onboarding and error states NOT VERIFIED.
- Things 3: no official design-talk source read; typography, motion, empty states NOT VERIFIED. Award details come from search-result summaries only.
- Notion: mobile specifics from a 2020 release note (not opened).
- Duolingo: motion principles come from an employee LinkedIn post (UNVERIFIED); onboarding only from third parties.
- Headspace: no official onboarding, motion or accessibility source; the 38% drop-off figure is from a third-party case study seen only in a search summary.
- Revolut: the principles page returned HTTP 403; only principle 1 confirmed; no accessibility guidance found.
- Uber: base.uber.com did not render; Base principles and motion NOT VERIFIED.
- Material 3: m3.material.io pages did not render (navigation bar, colour roles, contrast); statements rely on developer.android.com. 48dp target size and M3 contrast tone-gap figures NOT VERIFIED.
- WCAG: 1.4.3, 1.4.11 and 2.4.11 summaries come from the spec's partial text; 1.4.4/1.4.10 not read.
- Dates for several pages were "date not shown".

## Emerging or notable alternatives found
- CARROT Weather: 2021 Apple Design Award winner (Interaction); a design reference for weather UI. [https://www.macrumors.com/2021/06/10/2021-apple-design-awards/ , 2021-06-10 (search results)]
- Apple Design Awards 2026 winners page exists: https://apple.com/ca/newsroom/2026/06/apple-reveals-winners-of-the-2026-apple-design-awards (not opened).
- Material 3 Expressive: current Google design direction referenced by Google Photos coverage (Android Authority, 2026); not yet verified on m3.material.io.
