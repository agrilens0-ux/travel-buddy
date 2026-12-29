# 04. Innovation opportunities

Product plan only. Nothing here is built. Each idea is checked against the Travel Buddy rules: privacy-first, offline-first, no accounts, no ads, no server, no automatic SMS, no background location tracking, English-only for now, shared Android and iPhone contracts kept, Gradle 8.7 and JDK 17.

Evidence: competitors in `01-GLOBAL-COMPETITOR-ANALYSIS.md`, traveller problems in `02-TRAVELER-PROBLEM-RESEARCH.md`, what already exists in `03-EXISTING-FEATURE-GAP-ANALYSIS.md`, technical limits and licences in `07-TECHNICAL-FEASIBILITY.md`. Scores and the method are in `05-FEATURE-SCORING-MATRIX.md`.

**55 opportunities** are listed below (and 22 rejected ideas in `08-REJECTED-IDEAS.md`). Effort sizes: XS days, S 1 to 2 weeks, M 3 to 5 weeks, L 6 to 10 weeks, XL more. Tags: Q quick improvement, F part of a flagship, X depends on the owner (hosting, a Mac, or a language decision).

| ID | Feature | Category | Traveller problem | Offline | Permissions | Effort | Class | Score |
|---|---|---|---|---|---|---|---|---|
| F09 | Recovery kit: lost passport, phone, cards, no accommodation, separated from group, low money (steps and phrases, offline) | Emergency preparedness, Personal safety | A loss abroad is panic plus no internet to look up what to do. | Full | none | M | P0 | 8.66 |
| F06 | Arrival detection without location: the phone's time zone or network country changes, so offer the arrival guide | Arrival in a foreign country, Context-aware assistance, Automation and suggestions | The helpful card should appear by itself at the right moment. | Full | none (no location, no background tracking) | M | P1 | 8.65 |
| F19 | Last 10% card: when the battery is low show hotel, ticket, contacts and the way back on one dim screen | Personal safety, Context-aware assistance, Automation and suggestions | Dead phone means no ticket, no hotel address, no map. | Full | none | S | P1 | 8.62 |
| F05 | Arrival-day guide: one page with airport to hotel notes, currency, emergency numbers, phrases, SIM tips, hotel address in the local language | Arrival in a foreign country, Offline communication, Scam awareness | The first hours abroad are the most stressful and the least prepared. | Full | none | M | P1 | 8.6 |
| F18 | One simple Emergency mode: call the local number, show the medical card, say the key phrases, send my position text, all on one calm screen, reachable from the lock screen | Personal safety, Emergency preparedness, Medical and allergy communication | In an emergency nobody can navigate five screens. | Full | none beyond existing | M | P0 | 8.53 |
| F01 | Entry check (passport validity, blank pages, entry-form reminder) | Pre-trip preparation, Immigration and documentation | People are refused boarding or entry for an expiring passport or a missing entry form. | Full | none | S (1 to 2 weeks) | P0 | 8.47 |
| F40 | Show the existing context suggestions on Home (already written and tested, never displayed) | Context-aware assistance, Automation and suggestions | Useful hints at the right moment. | Full | none | XS | P1 | 8.45 |
| F57 | Emergency-call script: what to say to an ambulance or police in the local language (location, patient, problem) | Emergency preparedness, Medical and allergy communication, Offline communication | Saying the right things in a crisis. | Full | none | S | P1 | 8.36 |
| F22 | Child safety card: child's name, parent's phone, hotel and allergies in big text and a QR | Family travel, Personal safety | Children getting lost in crowds. | Full | none | XS | P1 | 8.21 |
| F03 | Ready-to-go v2: tell me what is missing (maps, packs, contacts, medical card, passport copy, insurance number) | Pre-trip preparation, Automation and suggestions | People discover gaps at the airport or after landing. | Full | none | S | P1 | 8.18 |
| F02 | Booking import: paste text or share a PDF or screenshot, get plan items | Pre-trip preparation, Flight and transit assistance, Smart itinerary | Typing flights and hotels by hand is why people abandon trip planners. | Full (on-device text reading) | none (uses the share sheet and file picker) | L (4 to 6 weeks) | P1 | 8.07 |
| F07 | Boarding-pass and ticket wallet: scan the barcode, show gate and seat, brightest screen for scanning | Airport assistance, Flight and transit assistance, Smart itinerary | Phone dies or no signal at the gate; screenshots are scattered. | Full | camera (existing) | M | P1 | 8.07 |
| F46 | Finish accessibility: labels, touch targets, large text, TalkBack pass | Accessibility | Audit scored accessibility 55 of 100. | Full | none | M | P0 | 8.06 |
| F12 | Use the hand-written phrases without a downloaded pack, and add Hindi, Thai and Vietnamese tables | Offline communication, Intelligent translation | The phrasebook shows English until a pack is downloaded (audit OFF-008). | Full | none | S | P0 | 8.05 |
| F11 | Immigration and customs phrase cards (purpose of visit, length of stay, hotel address, nothing to declare) | Immigration and documentation, Offline communication | Immigration questions in a foreign language. | Full | none | XS (days) | P1 | 7.99 |
| F25 | Daily spending allowance on Home: you can still spend X today | Currency and finance | Budgets are set and then forgotten. | Full | none | XS | P1 | 7.83 |
| F43 | Scam awareness cards, curated per country with source and date, shown once on arrival | Scam awareness, Arrival in a foreign country | Taxi, ATM and tourist-trap scams. | Full | none | M plus content review | P1 | 7.82 |
| F39 | Smarter in-app assistant: more requests, synonyms and fuzzy matching, in English | On-device AI, Context-aware assistance | Finding features without the menu. | Full | none | S | P1 | 7.8 |
| F08 | Delay, missed flight and lost luggage playbook (steps, rights summary with official links, evidence checklist) | Flight and transit assistance, Emergency preparedness | People do not know what to do or what they are owed. | Full | none | S | P1 | 7.76 |
| F14 | Where am I, in words: name the nearest known place from saved map areas, for taxis, SOS and lost-and-found | Offline navigation, Personal safety, Emergency preparedness | Coordinates mean nothing to a taxi driver or a friend. | Full (needs a saved area) | location (existing) | M | P1 | 7.76 |
| F29 | Meeting point and 'I am separated' prepared message to the group (shared by the user, never automatic) | Group travel, Personal safety | Getting separated in crowds with no signal. | Full | none | S | P1 | 7.74 |
| F36 | Trip diary and recap built from plan, places, notes and spending, shareable as a PDF | Memories and organisation, Smart itinerary | Memories scatter across apps. | Full | none | M | P1 | 7.71 |
| F42 | Ask my trip: questions answered from local data by rules and search (no AI model) | On-device AI, Context-aware assistance | Where is my hotel address, when does the visa expire, what did I spend on food? | Full | none | M | P1 | 7.7 |
| F10 | Menu and allergen check: scan a menu, translate it and highlight the user's allergens, with clear warnings | Intelligent translation, Medical and allergy communication | Allergic travellers cannot read ingredients and menus. | Mostly (needs the language pack) | camera (existing) | L (6 to 10 weeks plus word lists per language) | P1 | 7.68 |
| F24 | Cash wallet by currency: how much cash is left | Currency and finance | Cash abroad is tracked in a notebook. | Full | none | S | P1 | 7.62 |
| F55 | Localisation: move 1,370 strings to resources, then Hindi and Spanish screens | all | English-only blocks most of the world. | Full | none | XL (35 to 50 hours estimated) | P1 | 7.58 |
| F47 | Quick Settings tile and app shortcuts for SOS, Show, Compass | Personal safety, Context-aware assistance | Faster access in stress. | Full | none | S | P2 | 7.56 |
| F04 | Country essentials packs (plugs, driving side, tipping, emergency numbers, SIM tips, tap water), dated and sourced | Pre-trip preparation, Arrival in a foreign country, Cultural etiquette | Basic facts are scattered across websites and often out of date. | Full | none | M (3 to 5 weeks plus content review) | P1 | 7.53 |
| F32 | Calendar file import (.ics) into Plan | Business travel, Smart itinerary | Meetings already live in a calendar. | Full | none (file picker, no calendar permission) | S | P2 | 7.52 |
| F23 | Per-traveller profiles for families: allergies, medicines, passport expiry for each person | Family travel, Immigration and documentation, Medical and allergy communication | One wallet does not fit a family of four. | Full | none | L | P2 | 7.44 |
| F21 | Safety check-in with a prepared message ready at the deadline (never sent automatically) | Personal safety, Solo travel | Solo travellers want someone to notice if they go quiet. | Full | notifications | S | P2 | 7.42 |
| F13 | Doctor-visit phrase pack (symptoms, pain scale, medicines, allergies) | Medical and allergy communication, Emergency preparedness | Describing symptoms to a doctor abroad. | Full | none | S | P2 | 7.41 |
| F15 | Open in another map app (Organic Maps, OsmAnd, Citymapper, Google Maps) with the destination, for transit and offline routing | Public transport, Offline navigation | Public transport routing is not something to build alone. | Partly (depends on the other app) | none | XS | P2 | 7.39 |
| F38 | Speak a note: dictate a note with the offline recogniser | Memories and organisation, Intelligent translation | Typing on the move is slow. | Full (needs the speech model) | microphone (existing) | S | P2 | 7.38 |
| F33 | Time-zone overlap planner for business calls and meetings | Business travel | Finding a good time across zones. | Full | none | S | P2 | 7.36 |
| F49 | Airport pickup card: add a meeting-point line and a phone number | Airport assistance | Finding the driver. | Full | none | XS | P2 | 7.33 |
| F51 | Camera price tags: show the converted price on shop signs | Currency and finance, Intelligent translation | Mental arithmetic in shops. | Partly (needs rates) | camera (existing) | S (if not already in Camera) | P2 | 7.33 |
| F44 | Cultural etiquette card from the same country pack | Cultural etiquette | Avoiding offence. | Full | none | S once packs exist | P2 | 7.27 |
| F26 | Tipping helper that uses the country's custom | Currency and finance, Cultural etiquette | People do not know how much to tip. | Full | none | XS | P2 | 7.2 |
| F20 | Loud alarm and torch signal for personal safety | Personal safety | Attracting attention in danger. | Full | none | XS | P3 | 7.05 |
| F34 | Business card scan into Clients (text reading on the phone) | Business travel | Cards pile up. | Full | camera (existing) | S | P2 | 7.05 |
| F35 | Multi-country business trip view and trade-fair checklist templates | Business travel, Pre-trip preparation | Complex trips are hard to see. | Full | none | S | P3 | 7.01 |
| F28 | Trip budget planner before departure | Currency and finance, Pre-trip preparation | Costs are guessed. | Full | none | S | P2 | 6.98 |
| F50 | Layover and leave-for-the-airport reminder from the saved route and a safety buffer | Airport assistance, Flight and transit assistance | Missing a flight by leaving late. | Full | notifications | S | P2 | 6.97 |
| F16 | Offline road routing from small area files hosted by the owner (BRouter) | Offline navigation | Routes cannot be worked out with no signal; saved routes cover only planned trips. | Full once downloaded | none | XL and needs owner hosting | P2 | 6.86 |
| F37 | Photo notes: attach photos to notes and places, stored encrypted | Memories and organisation | People want pictures tied to places. | Full | none (photo picker) | M | P2 | 6.86 |
| F54 | iPhone catch-up: widgets, Compass, Show-to-a-local, saved routes, curated phrases, background guidance | all | Half the users may be on iPhone. | Full | as Android | XL and needs a Mac | P1 | 6.72 |
| F48 | Ongoing next-plan notification (Android Live Updates, iPhone Live Activity) | Context-aware assistance, Smart itinerary | The next step at a glance. | Full | notifications | M | P3 | 6.69 |
| F56 | Signed update channel for country packs: a static file hosted on a free page, no server | Arrival in a foreign country | Facts change; a pack must be dated and updatable. | Needs internet to update only | internet (user started) | M | P2 | 6.67 |
| F31 | Shared itinerary for the group (merge, not only read-only copy) | Group travel, Smart itinerary | Everyone holds a different version of the plan. | Full | none | L | P2 | 6.6 |
| F58 | First-aid pocket guide (official links and short text where the licence allows) | Emergency preparedness | Basic first aid when no help is near. | Partly | none | M | P3 | 6.58 |
| F27 | Banknote and coin guide with pictures | Currency and finance | Unfamiliar money leads to overpaying. | Full | none | M (images, licences) | P3 | 6.47 |
| F30 | Text messages between nearby group phones over Bluetooth and Wi-Fi (Nearby) | Offline communication, Group travel | Group coordination with no mobile data. | Full (short range) | Bluetooth and nearby devices (existing) | L | P3 | 6.38 |
| F45 | Embassy and consulate links for more nationalities (official pages) | Immigration and documentation, Emergency preparedness | Only India's embassy data exists. | Partly (links need internet) | none | M | P2 | 6.35 |
| F41 | Optional on-phone language model (Gemini Nano or Apple's built-in model where present; own-key fallback) | On-device AI | Summaries and plain-language explanations. | Mostly (device-gated) | none | L | P3 | 6.27 |

## Ideas that are really one feature

- **Arrival mode** = F04 country packs + F05 arrival guide + F06 arrival detection + F43 scam cards + F44 etiquette. One card, shown once, on the right day.
- **When things go wrong** = F09 recovery kit + F18 emergency mode + F19 last-10% card + F57 emergency-call script + F08 missed flight playbook.
- **Trip brain** = F03 readiness + F39 smarter assistant + F40 context suggestions + F42 ask my trip.

## What each category gains (and what stays out)

- **1. Pre-trip preparation**: F01, F03, F02, F55, F04, F35, F28, F54
- **2. Airport assistance**: F07, F55, F49, F50, F54
- **3. Flight and transit assistance**: F02, F07, F08, F55, F50, F54
- **4. Arrival in a foreign country**: F06, F05, F43, F55, F04, F54, F56
- **5. Immigration and documentation**: F01, F11, F55, F23, F54, F45
- **6. Offline communication**: F05, F57, F12, F11, F55, F54, F30
- **7. Intelligent translation**: F12, F10, F55, F38, F51, F54
- **8. Offline navigation**: F14, F55, F15, F16, F54
- **9. Public transport**: F55, F15, F54
- **10. Personal safety**: F09, F19, F18, F22, F14, F29, F55, F47, F21, F20, F54
- **11. Emergency preparedness**: F09, F18, F57, F08, F14, F55, F13, F54, F58, F45
- **12. Medical and allergy communication**: F18, F57, F10, F55, F23, F13, F54
- **13. Scam awareness**: F05, F43, F55, F54
- **14. Cultural etiquette**: F55, F04, F44, F26, F54
- **15. Currency and finance**: F25, F24, F55, F51, F26, F28, F54, F27
- **16. Group travel**: F29, F55, F54, F31, F30
- **17. Business travel**: F55, F32, F33, F34, F35, F54
- **18. Solo travel**: F55, F21, F54
- **19. Family travel**: F22, F55, F23, F54
- **20. Accessibility**: F46, F55, F54
- **21. Smart itinerary**: F02, F07, F36, F55, F32, F54, F48, F31
- **22. Memories and organisation**: F36, F55, F38, F37, F54
- **23. On-device AI**: F39, F42, F55, F54, F41
- **24. Context-aware assistance**: F06, F19, F40, F39, F42, F55, F47, F54, F48
- **25. Automation and suggestions**: F06, F19, F40, F03, F55, F54
