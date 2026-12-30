# 09. Tap count and task completion benchmarking

## Honest summary of what this file contains
- **No task was timed with a stopwatch.** Task times are therefore **NOT MEASURED** for Travel Buddy and for every competitor.
- Travel Buddy taps are **COUNTED** from the real navigation code and our screenshots (taps from the Home screen, app open and unlocked, no keyboard typing counted as taps, digits counted one tap each). Where a form was not opened in this review the count is marked ESTIMATE.
- Competitor taps are **ESTIMATE**: our reasoning from their documented screens and general experience; **we did not run those apps**. They show the order of magnitude, not facts. Do not quote them as measured.
- Safety, consent and permission steps are kept even where removing them would lower the count.

## Results (30 mandatory scenarios)
Start state: Home, app unlocked, a trip exists for scenarios 4 to 6 and 16 where stated, language packs and rates already downloaded unless the task is the download.

| # | Task | Travel Buddy taps | TB basis | Best relevant competitor (ESTIMATE, not run) | Difference | Reason for any extra complexity | Proposed improvement | Evidence confidence |
|---|---|---|---|---|---|---|---|---|
| 1 | Create a new trip | about 6 (Start a trip, country, dates, Save) | ESTIMATE (form not stepped through) | Wanderlog: about 5 | about even | Country and date pickers | Default dates to "this weekend + 5 days" | LOW |
| 2 | Add a flight | about 7 (trip card, plan, add, fields, Save) | ESTIMATE | TripIt: 0 to 2 after email forwarding is set up (DOC model); Wanderlog about 5 | TB behind if forwarding counted | No import (by design, privacy) | A "paste the confirmation text" parser (existing DocParser) that fills the form | LOW |
| 3 | Add a hotel | about 7 | ESTIMATE | TripIt 0 to 2; Wanderlog about 5 | same | same | same | LOW |
| 4 | Find the hotel address | 2 (Take me back, hotel card) | COUNTED | Google Maps saved place: about 3 | TB equal or better | none | Show the address on the Home trip card | MEDIUM |
| 5 | Open the itinerary | 3 (trip card, Trip page, My plan) | COUNTED | TripIt: 1 to 2 | TB behind by 1 | Trip hub is an extra level | Make "Today" on Home open My plan directly (the card exists) | MEDIUM |
| 6 | Add a travel reminder | about 7 (plan item with reminder) | ESTIMATE | TripIt Pro alerts (paid, DOC): automatic | different model | Manual choice | Default a reminder on new plan items | LOW |
| 7 | Download an offline map | about 4 (Explore, Offline Map, confirm area, download) | COUNTED | Organic Maps about 3; Google Maps about 5 | even | Area selection | Offer "Save map around my hotel" in one tap on the Ready page | MEDIUM |
| 8 | Download a language pack | 2 (Translate, Download banner) | COUNTED (screenshot 02) | Google Translate about 3 | TB better | none | none | MEDIUM |
| 9 | Translate a typed sentence | 3 + typing (Translate, Type, send) | COUNTED | Google Translate 1 to 2 + typing | TB behind by 1 | Tab strip adds a step | Remember the last mode (Type) per user | MEDIUM |
| 10 | Translate a spoken sentence | 2 (Translate, mic) | COUNTED | Google Translate 2 | even | permission prompt first time | none | MEDIUM |
| 11 | Start a two-way conversation | 3 (Translate, Two-way, Start Conversation) | COUNTED | Google Translate 2 to 3 | even | consent notification for the microphone service (by design) | none | MEDIUM |
| 12 | Translate a menu with the camera | 2 to 3 (shortcut or tab, Capture) | COUNTED | Google Translate 2 | even | camera permission first time | none | MEDIUM |
| 13 | Find a saved phrase | 2 to 3 (Phrases, category or search) | ESTIMATE | iTranslate: NOT VERIFIED | n/a | | Search box on the phrase page | LOW |
| 14 | Find a saved place | 3 (Explore, search box, result) | COUNTED | Google Maps: 2 to 3 | even | | none | MEDIUM |
| 15 | Start navigation to a place | about 5 online; offline only for routes saved ahead | ESTIMATE | Organic Maps about 4 offline (DOC: offline routing) | TB behind and weaker offline | No offline router | Hand off to an offline map app in one tap when offline | LOW |
| 16 | Return to the hotel without internet | 1 to 2 (Home banner, widget or shortcut) | COUNTED | Google Maps offline: about 4 (route must be inside the saved map) | **TB better** | uses GPS and straight-line, honest wording | none | MEDIUM |
| 17 | Record an expense (e.g. 12, Food) | 5 (Money, 1, 2, Food, Save) | COUNTED | TravelSpend about 6; Splitwise about 7 (group, description, amount, Save) | TB equal or better | none | none | MEDIUM |
| 18 | Convert currency | 1 + digits (shortcut, 3 digits) | COUNTED | XE about 2 + digits | even | | none | MEDIUM |
| 19 | Split a group bill | about 12 (names, amounts, calculate) | ESTIMATE | Splitwise / Tricount about 8 | TB behind | Free-text names and amounts | Remember people from last time (code has tm_people) and prefill | LOW |
| 20 | Find outstanding settlements | 4 (Money, Expenses, More, Who pays whom) | COUNTED | Splitwise: balances on the main screen (0 to 1) ESTIMATE | **TB behind by about 3** | Hidden in a More menu | Show a one-line "Who owes" summary under the totals strip | MEDIUM |
| 21 | Generate an expense report | 4 (Money, Expenses, More, Report) | COUNTED | TravelSpend CSV: about 3 (DOC) | slightly behind | More menu | A visible Report button | MEDIUM |
| 22 | Open a saved passport document | 2 to 3 (Documents shortcut, item) | COUNTED | TripIt about 3 | even | | none | MEDIUM |
| 23 | Find emergency numbers | **1** (SOS pill) | COUNTED | Google Maps: no equivalent found | **TB better** | | none | HIGH |
| 24 | Show medical information to a local person | 3 via SOS > Emergency kit > card, or 4 via Menu > Show this to a local > Medical | COUNTED | NOT VERIFIED in any reviewed app | no comparison possible | | Make the medical card a primary button on SOS | MEDIUM |
| 25 | Share current location with a trusted person | 3 (SOS, Send my location, send) | COUNTED | Google Maps location sharing about 4 (online, account) ESTIMATE | TB equal, more private | SMS needs signal; user presses send (by design) | none | LOW |
| 26 | Start a safety check-in | 4 plus a scroll (SOS, scroll, minutes, Start) | COUNTED | NOT VERIFIED | n/a | below the fold on SOS | Header "Safety tools" near the top | MEDIUM |
| 27 | Review available offline resources | 2 (Menu, Offline Center) | COUNTED | none found | n/a | | none | MEDIUM |
| 28 | Find a setting | 2 + scroll (Menu, All settings); **search cannot find it** | COUNTED | Android/iOS apps with in-app settings search: NOT VERIFIED | n/a | settings not indexed in search | Index settings in search | HIGH |
| 29 | Create an encrypted backup | about 5 (Menu, Backup and security, password, Create, save) | ESTIMATE | none comparable | n/a | password entry is a required safety step | none | LOW |
| 30 | Search for a specific feature | 3 for 39 listed pages; **fails for 12 pages** (Compass, Show this to a local, Emergency kit, Passwords, Privacy, Offline Center, All settings, Help, Facts, Travel tools, My travels, AI settings) | COUNTED (code) | Not applicable | **TB has a real gap** | catalogue of 39 pages only | Add synonyms for every Menu page | HIGH |

## What this says
- Travel Buddy is **at least as efficient** as the best relevant competitor in the tasks that matter most in the field: return to the hotel offline (1 to 2 taps), emergency numbers (1 tap), recording an expense (5 taps), pack download (2 taps).
- It is **behind** where it hides a result behind an extra level (settlements and report behind a More menu, itinerary behind the Trip page) or where it lacks a feature (booking import, offline routing).
- The most certain, cheapest fix is **search coverage** (task 30 and 28): high confidence because it is a code fact.

## Procedure for real, timed measurement (to replace the ESTIMATE cells)
1. Pick 5 participants per traveller profile (first-time, frequent, elderly) or at least 3 testers; one reference phone per platform; same Wi-Fi; airplane mode for offline tasks.
2. Install each competitor from the store with its default settings; sign in only if the app forces it and record that as an account requirement.
3. Read the task card aloud; start the timer on the first touch; stop at the visible completion state; record taps (screen recording), screens, decisions, errors, whether a permission or account step appeared. 3 attempts per task and app; report median and spread.
4. Use the same task data (e.g. "12 USD lunch", "peanut allergy card", "hotel: Hotel Sakura, 1-2-3 Shinjuku").
5. Report n, device and date next to every number. Tap counts may not be minimised below consent or safety needs.
