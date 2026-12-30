# 06. Premium visual design comparison

## What this file can and cannot claim
- **Cannot:** declare that Travel Buddy looks better or worse than TripIt, Google Maps or any other app. Our research tools read text, not pictures: no competitor screenshot was viewed, and no competitor app was run. A true side-by-side needs a person (or a vision-capable pass) looking at the store screenshots listed below. Any ranking "Travel Buddy is more attractive than X" would be invented, so none is made.
- **Can:** (1) judge Travel Buddy's screens against documented design principles from first-party sources (research file F), (2) show specific annotated visual problems on Travel Buddy's own screenshots (`screens/annotated-*.png`), (3) record Travel Buddy's design status before and after the redesign (docs/design), and (4) list the exact competitor store pages to compare later.

## Store pages to use for the side-by-side (not copied, links only)
TripIt https://apps.apple.com/us/app/tripit-travel-planner/id311035142 · Wanderlog https://apps.apple.com/us/app/wanderlog-travel-planner/id1476732439 · Polarsteps https://apps.apple.com/us/app/polarsteps/id947925763 · Tripsy https://apps.apple.com/us/app/tripsy-travel-planner/id1429967544 · Tripadvisor https://apps.apple.com/gb/app/id284876795 · Airbnb https://apps.apple.com/us/app/airbnb/id401626263 · Booking.com https://apps.apple.com/us/app/booking-com-hotels-travel/id367003839 · Skyscanner https://apps.apple.com/app/skyscanner/id415458524 · Flighty (Apple Editors' Choice, see research E). Maps and translation listings are in research B and C. Each listing page shows the official screenshots; we link, we do not copy.

## Travel Buddy against documented principles (first-party sources in research F)
| Principle (source) | Evidence in Travel Buddy | Verdict |
|---|---|---|
| Put the one fact needed now in the collapsed state, everything else one tap deeper (Apple HIG, Wallet) | Home trip card and the "Next" idea; Home still stacked many cards before the redesign; now trip card and shortcuts fit the first screen (`docs/design/screens/after-slice3`) | Improved, not finished |
| Few top-level tabs mapped to traveller stages (Airbnb 2025 release; Material 3 guidance of 3 to 5 destinations; HIG tab bars) | 4 tabs (Home, Translate, Explore, Money) | Meets guidance |
| Every empty state tells what to do (Material and HIG guidance in F; Duolingo, Headspace articles) | Empty states now have an icon and one sentence in 5 pages; others are one plain line | Partial |
| Real text, never essential info in images (HIG Wallet; WCAG) | All text is real text; cards use text | Meets |
| Contrast and large text (WCAG 2.2 AA; HIG typography) | Text contrast tested 10 to 18:1; 200% text works; outlines raised to 4.7:1 | Meets for what was tested; TalkBack untested |
| Consistent component pattern per data type (Apple Weather analysis, REVIEW, inference) | `AppCard`, `ScreenHeader`, segmented tabs; 66 raw cards and a few private palettes remain | Mostly consistent |
| Rich visuals optional on low-end devices (Apple Weather analysis, inference) | Gradients and photos only on hero cards and Places; low-end untested | Unverified |
| Calm, consistent colour; one accent | Obsidian and brass dark theme, brass and warm white light theme | Distinctive and consistent |
| Motion with purpose, respect reduced motion (HIG, Linear/Duolingo posts) | 8 animation uses, no reduced-motion check | Gap |

## Visual traits of Travel Buddy (from our screenshots)
Strengths: a clear brand (compass mark, brass accent, serif headings), strong text contrast, a hero card that answers "what is next", the translate orb, the Money keypad, consistent page headers. Weaknesses found: repeated full-width notices (fixed), tall greeting and suggestion cards on Home (fixed), emergency actions not looking like an emergency (fixed for the call button, not for the Emergency kit button), serif headings thin at small sizes, many text-only gold buttons (`Open`, `Hide`, `More:`) that do not read as buttons, plain list pages (Settings, Help, Offline Center), blank offline map area, dark photo page inside the light theme.

## Direct answers (honest)
- More attractive than competitors? **NOT VERIFIED** (no visual side-by-side).
- More cluttered or less organised? **Home was** more cluttered than the first-party guidance recommends before round 1; after round 1 the first screen fits trip card and shortcuts. Secondary pages remained list-heavy.
- More consistent? Probably consistent within the app (shared components), but untested against others.
- More modern? It uses current Material 3 patterns (navigation bar, rail in landscape, adaptive width cap), so structurally modern; visually subjective.

## Recommended next step
Capture 10 matched screens per competitor group from the store pages above (people, not scripts), place each beside the Travel Buddy screen, and score with the 10-point criteria of `11`. Until then, treat design superiority claims as unsupported.
