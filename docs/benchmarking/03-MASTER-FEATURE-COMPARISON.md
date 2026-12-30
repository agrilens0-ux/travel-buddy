# 03. Master feature comparison

Rows: **141** capabilities. Travel Buddy status is from the code and our screenshots (this repository, 2026-12-30). Competitor status is from `research/A` to `I`: documentation and store listings only, **never hands-on**; where we have no source it says NOT VERIFIED and is **not** counted as a pass or a fail. Steps = COUNTED taps from Home or ESTIMATE as marked. A specialised app is only compared on its own domain (a translator is not penalised for lacking expenses).

Classes: FULLY SUPPORTED, PARTIALLY SUPPORTED, ONLINE ONLY, PAID ONLY, NOT SUPPORTED, NOT VERIFIED, NOT APPLICABLE. Gap classes used in the last column are those of `18-COMPETITIVE-GAP-ANALYSIS.md`.

Columns: Free or paid (TB: all free) | Offline | Account | Internet need | Privacy note | Steps | Ease and discoverability and visual quality (see docs 06 to 08) are scored in the screen cards, not repeated per row.

| # | Area | Capability | Travel Buddy | TB evidence | Best relevant competitor (source type) | TB offline | TB account | TB steps | Advantage or disadvantage |
|---|---|---|---|---|---|---|---|---|---|
| 1 | Plan | Create a trip (name, country, dates) | FULLY SUPPORTED | Home trip card > Start a trip (screenshot 24-TripHub) | TripIt: FULLY SUPPORTED (DOC listing) | Yes | No | about 5 (ESTIMATE) | Parity; TripIt adds email import |
| 2 | Plan | Itinerary as day, week and agenda views | FULLY SUPPORTED | Plan page (screenshot 16-Plan) | Wanderlog / Tripsy: FULLY SUPPORTED (DOC listings) | Yes | No | 2 taps to open | Parity |
| 3 | Plan | Add flight or hotel as a plan item by hand | PARTIALLY SUPPORTED | Plan > Add activity; manual only | TripIt: FULLY SUPPORTED via email forwarding (DOC) | Yes | No | about 6 (ESTIMATE) | DISADVANTAGE: no import |
| 4 | Plan | Import bookings from forwarded email | NOT SUPPORTED | Roadmap F02, not built | TripIt: FULLY SUPPORTED (DOC, account model) | n/a | n/a | n/a | FEATURE GAP (also privacy trade-off) |
| 5 | Plan | Reminders for plan items | FULLY SUPPORTED | Plan reminders, restored after reboot (BootReceiver) | TripIt Pro alerts: PAID ONLY (DOC) | Yes | No | 1 switch per item | ADVANTAGE: free, local |
| 6 | Plan | Calendar file import or export | NOT SUPPORTED | Not built (roadmap F32) | NOT VERIFIED | n/a | n/a | n/a | UNVERIFIED gap |
| 7 | Plan | Live flight status and gate alerts | NOT SUPPORTED | Not built | Flighty: PAID ONLY (DOC; free tier limited) | n/a | n/a | n/a | FEATURE GAP; needs a server, conflicts with no-backend promise |
| 8 | Plan | Flight and hotel price search | PARTIALLY SUPPORTED | Opens travel sites with the search filled in; live comparison reads sites inside the app (online) | Skyscanner / Booking: ONLINE ONLY (DOC) | No | No | about 7 (COUNTED form) | Parity of intent, weaker depth |
| 9 | Plan | Packing list with suggestions | FULLY SUPPORTED | Packing and to-do, Suggest my list (screenshot 22) | PackPoint: PARTIALLY SUPPORTED (premium add-ons $2.99, DOC) | Yes | No | 3 | ADVANTAGE: free |
| 10 | Plan | Pre-trip readiness check (packs, maps, money, documents) | FULLY SUPPORTED | Ready to go? with percentage (screenshot 19) | NOT VERIFIED in any reviewed app | Yes | No | 3 | POSSIBLE DIFFERENTIATOR (unverified elsewhere) |
| 11 | Plan | Share a trip with another person | FULLY SUPPORTED | travelbuddy:// link and JSON file import | TripIt: FULLY SUPPORTED (DOC) | Yes | No | about 4 | Parity |
| 12 | Plan | Real-time collaborative trip editing | NOT SUPPORTED | Not built | Wanderlog: FULLY SUPPORTED (DOC listing mentions collaboration) | n/a | n/a | n/a | FEATURE GAP, by design (no backend) |
| 13 | Plan | Trip diary and recap | NOT SUPPORTED | Roadmap F36 | Polarsteps: FULLY SUPPORTED (DOC) | n/a | n/a | n/a | FEATURE GAP |
| 14 | Plan | Business: meetings and clients | FULLY SUPPORTED | Meetings, Clients pages | NOT VERIFIED | Yes | No | 3 | POSSIBLE DIFFERENTIATOR |
| 15 | Plan | Pickup name card for airport | FULLY SUPPORTED | Pickup card page | NOT VERIFIED | Yes | No | 3 | Unusual; unverified elsewhere |
| 16 | Docs | Store passport, visa, tickets, insurance | FULLY SUPPORTED | Documents (encrypted; protected from screenshots) | TripIt: PARTIALLY SUPPORTED (3 uploads free, 25 Pro, search summary) | Yes | No | 2 | ADVANTAGE: encrypted, no cap found |
| 17 | Docs | Document expiry alerts | FULLY SUPPORTED | tm_expiry alerts | NOT VERIFIED | Yes | No | automatic | Possible advantage |
| 18 | Docs | Lock documents behind PIN or biometrics | FULLY SUPPORTED | App PIN, document lock, decoy PIN | NOT VERIFIED | Yes | No | 0 extra | Possible differentiator |
| 19 | Docs | Share-from-another-app into Documents | FULLY SUPPORTED | Share to Travel Buddy (image/*) | NOT VERIFIED | Yes | No | 3 | Parity |
| 20 | Maps | Offline map areas | FULLY SUPPORTED | MapLibre offline areas, Save map area | Organic Maps / Google Maps: FULLY SUPPORTED free (DOC) | Yes | No | about 4 | PARITY; weaker polish vs Organic Maps (reviews pending) |
| 21 | Maps | Offline search of saved places | FULLY SUPPORTED | Search saved places (screenshot 12) | Organic Maps: FULLY SUPPORTED (DOC listing) | Yes | No | 2 | Parity |
| 22 | Maps | Save a place or a hotel | FULLY SUPPORTED | Save Place, Take me back hotel | Google Maps: FULLY SUPPORTED (DOC) | Yes | No | 3 | Parity |
| 23 | Maps | Turn-by-turn routing without internet | PARTIALLY SUPPORTED | Routes can be saved ahead on Wi-Fi and replayed offline; new routes need a server | Organic Maps: FULLY SUPPORTED (DOC); OsmAnd: FULLY SUPPORTED (DOC) | Partly | No | n/a | DISADVANTAGE vs offline routers; honest gap |
| 24 | Maps | Spoken directions with screen off | FULLY SUPPORTED | GuidanceService (voice and buzz) | Google Maps: FULLY SUPPORTED (online, widely known; not re-verified) | Yes (saved routes) | No | about 5 | Differentiated in offline case |
| 25 | Maps | Return to hotel with GPS only | FULLY SUPPORTED | Take me back (works offline, GPS) | NOT VERIFIED in reviewed apps | Yes | No | 2 (widget 1) | DIFFERENTIATED ADVANTAGE candidate |
| 26 | Maps | Compass with live heading | FULLY SUPPORTED | Compass page and tab icon | Organic Maps: NOT VERIFIED | Yes | No | 3 | Parity |
| 27 | Maps | Nearby food, pharmacy, ATM, toilet | PARTIALLY SUPPORTED | Nearby page; list refresh needs internet, saved list offline | Google Maps: ONLINE ONLY (DOC) | Partly | No | 2 | Parity |
| 28 | Maps | Public transport routing | NOT SUPPORTED | Hands off to other map apps | Citymapper / Google Maps: ONLINE ONLY (DOC, offline transit only Citymapper maps) | No | No | n/a | FEATURE GAP |
| 29 | Maps | Open destination in another map app | FULLY SUPPORTED | Handoff buttons | n/a | n/a | No | 2 | Honest workaround |
| 30 | Maps | Share live position with a trusted person | FULLY SUPPORTED | Keep my trail (user starts it; nothing sent automatically) | Google Maps: ONLINE ONLY (DOC) | Partly | No | about 4 | ADVANTAGE: no account, no server |
| 31 | Translate | Type a sentence, translated | FULLY SUPPORTED | Type tab (needs language pack once) | Google Translate: FULLY SUPPORTED (DOC; free offline packs) | Yes after pack | No | 3 | Parity; quality unverified |
| 32 | Translate | Voice translation | FULLY SUPPORTED | Speak tab (Vosk offline, system or Whisper optional) | Google Translate: FULLY SUPPORTED (DOC) | Yes after pack | No | 2 | Parity |
| 33 | Translate | Two-way conversation mode | FULLY SUPPORTED | Two-way tab; foreground microphone service | Google Translate: FULLY SUPPORTED (DOC); Microsoft: PARTIALLY SUPPORTED (DOC, multi-device retired) | Yes after pack | No | 3 | Parity |
| 34 | Translate | Camera (live text) translation | FULLY SUPPORTED | Camera tab, ML Kit OCR packs | Google Translate / DeepL: FULLY SUPPORTED (DOC) | Yes after pack | No | 2 | Parity; quality unverified |
| 35 | Translate | Phrasebook without any download | FULLY SUPPORTED | 10 hand-written languages; unreviewed by natives | iTranslate: FULLY SUPPORTED (250+ phrases, DOC) | Yes | No | 3 | PARITY; review needed |
| 36 | Translate | Emergency phrases | FULLY SUPPORTED | Emergency button in Translate, Show this to a local | Google Translate: NOT VERIFIED | Yes | No | 2 | Possible advantage |
| 37 | Translate | Saved phrases and history | FULLY SUPPORTED | Saved phrases; conversations saved to Notes (encrypted) | Google Translate: FULLY SUPPORTED (DOC) | Yes | No | 2 | Parity; encrypted |
| 38 | Translate | Offline language packs (size, count) | PARTIALLY SUPPORTED | Pack download per language (about 30 MB each, from screenshot) | Google Translate: FULLY SUPPORTED free (DOC); size NOT VERIFIED | Yes | No | 3 | Parity; count differs, NOT VERIFIED |
| 39 | Translate | Number of languages offline | NOT VERIFIED | Packs depend on ML Kit set | Google Translate: NOT VERIFIED by agents | Yes | No | n/a | UNVERIFIED |
| 40 | Translate | Translate handwriting or draw | NOT SUPPORTED | Not built | Google Translate: NOT VERIFIED | n/a | n/a | n/a | UNVERIFIED |
| 41 | Translate | Show a large full-screen card to a local | FULLY SUPPORTED | Show this to a local (allergy, medical, airport, child, emergency) | NOT VERIFIED in reviewed apps | Yes | No | 2 via Menu, 1 via shortcut | DIFFERENTIATED ADVANTAGE candidate |
| 42 | Translate | AI guide (optional, own key) | PARTIALLY SUPPORTED | Online only, user key, off by default | Wanderlog AI / Tripomatic AI Assistant: PAID ONLY (DOC) | No | Key only | 3 after setup | ADVANTAGE: free, user-owned key; needs setup |
| 43 | Money | Record an expense with keypad | FULLY SUPPORTED | Money tab, keypad, chips (screenshot 25) | TravelSpend: FULLY SUPPORTED (DOC) | Yes | No | about 6 for '12 Food' (COUNTED) | ADVANTAGE candidate; speed to be timed |
| 44 | Money | Speak an expense | FULLY SUPPORTED | Speak it button | NOT VERIFIED | Needs speech | No | about 4 | Possible advantage |
| 45 | Money | Multi-currency with home total | FULLY SUPPORTED | Home currency totals, local price beside | TravelSpend: FULLY SUPPORTED (DOC); Splitwise: PAID ONLY (conversion Pro, DOC) | Yes after rates | No | 0 extra | ADVANTAGE vs Splitwise free tier |
| 46 | Money | Currency converter offline | FULLY SUPPORTED | Cached rates, Currency tab | XE: FULLY SUPPORTED cached rates (DOC blog) | Yes after update | No | 2 | Parity |
| 47 | Money | Budget (trip and daily) | FULLY SUPPORTED | Trip budget, daily allowance partly | TravelSpend: FULLY SUPPORTED (DOC) | Yes | No | 4 | Parity |
| 48 | Money | Group expenses and who owes whom | FULLY SUPPORTED | Split tab, Who pays whom | Splitwise / Tricount: FULLY SUPPORTED (DOC, accounts, cloud) | Yes (Nearby sync) | No | 3 | DIFFERENTIATED: no account; live sync weaker |
| 49 | Money | Sync group expenses between phones | PARTIALLY SUPPORTED | Nearby (Bluetooth, Wi-Fi) encrypted; not over internet | Splitwise: FULLY SUPPORTED cloud (DOC) | Yes | No | about 5 | TRADE-OFF: private, but both must be near |
| 50 | Money | Spending charts by category | FULLY SUPPORTED | Insights (screenshot 26) | TravelSpend: FULLY SUPPORTED (DOC) | Yes | No | 3 | Parity |
| 51 | Money | Export or report | PARTIALLY SUPPORTED | Report mode exists; formats not re-verified here | TravelSpend: CSV (DOC) | Yes | No | 3 | UNVERIFIED depth |
| 52 | Money | Tip calculator with country custom | FULLY SUPPORTED | Travel tools | NOT VERIFIED | Yes | No | 3 | Small advantage |
| 53 | Money | Real card or bank features | NOT APPLICABLE | Not a bank | Wise: FULLY SUPPORTED (DOC) | n/a | n/a | n/a | Not comparable |
| 54 | Safety | SOS page with local emergency numbers | FULLY SUPPORTED | SOS pill on every page (screenshot 34) | QuickHelp / SOS Global: NOT VERIFIED in detail | Yes | No | 1 tap | ADVANTAGE: always visible |
| 55 | Safety | Medical card visible without unlocking | FULLY SUPPORTED | Optional lock-screen emergency card | NOT VERIFIED | Yes | No | opt-in | Possible advantage |
| 56 | Safety | Text my position to trusted contacts | FULLY SUPPORTED | Opens your messages with the position; never automatic | NOT VERIFIED | Yes (SMS needs signal) | No | about 3 | Consent-first |
| 57 | Safety | Safety check-in timer | FULLY SUPPORTED | Check-in with reminder, cancel | NOT VERIFIED | Yes | No | about 6 | Possible advantage |
| 58 | Safety | Background trail (Keep my trail) | FULLY SUPPORTED | Foreground location service, user-started, ends itself | NOT VERIFIED | Yes | No | about 4 | Consent-first |
| 59 | Safety | Lost passport, phone, wallet steps | FULLY SUPPORTED | Emergency kit, If something is lost | NOT VERIFIED | Yes | No | 3 | Possible advantage |
| 60 | Safety | Entry requirements and visas | NOT SUPPORTED | Not built (roadmap F01); link-only idea | Sherpa / IATA Timatic: ONLINE ONLY (DOC, E file) | n/a | n/a | n/a | FEATURE GAP |
| 61 | Safety | Country facts: plugs, driving side, tipping, dialling | FULLY SUPPORTED | Country essentials with sources and dates | NOT VERIFIED | Yes | No | 3 | Possible advantage; content risk |
| 62 | Safety | Local scams and customs guide | PARTIALLY SUPPORTED | Guide has customs; scams not curated (roadmap) | NOT VERIFIED | Yes | No | 3 | Partial |
| 63 | Tools | Unit converter | FULLY SUPPORTED | Travel tools | NOT VERIFIED | Yes | No | 3 | Parity |
| 64 | Tools | Time zones and jet lag | FULLY SUPPORTED | Time and calls, Home clock | NOT VERIFIED | Yes | No | 2 | Parity |
| 65 | Tools | Sunrise and sunset | FULLY SUPPORTED | Travel tools | NOT VERIFIED | Yes | No | 3 | Small |
| 66 | Tools | Torch | FULLY SUPPORTED | Travel tools | n/a | Yes | No | 3 | Small |
| 67 | Tools | Notes (own and saved translations) | FULLY SUPPORTED | Notes (encrypted); speak a note | NOT VERIFIED | Yes | No | 2 | Parity |
| 68 | Tools | Password vault | FULLY SUPPORTED | Passwords (encrypted) | NOT VERIFIED | Yes | No | 3 | Unusual in a travel app |
| 69 | Tools | Global search of features and data | FULLY SUPPORTED | Search icon on every page | NOT VERIFIED | Yes | No | 1 | Possible advantage |
| 70 | Tools | Home-screen widgets | FULLY SUPPORTED | Quick buttons, Next plan (opt-in), Back, Currency | NOT VERIFIED | Yes | No | 0 | Possible advantage |
| 71 | Tools | App shortcuts from the icon | FULLY SUPPORTED | SOS, Show a local, Compass, Way back | NOT VERIFIED | Yes | No | 0 inside app | Possible advantage |
| 72 | Tools | Contextual suggestion on Home | FULLY SUPPORTED | Low battery, plan soon, offline without map | NOT VERIFIED | Yes | No | 0 | Possible differentiator |
| 73 | Privacy | No account required | FULLY SUPPORTED | No sign-up anywhere (code and Welcome screen) | Organic Maps / Google Translate offline: FULLY SUPPORTED no account (DOC listings) | Yes | No | 0 | PARITY with privacy-first apps; ADVANTAGE vs TripIt, Splitwise, Wanderlog |
| 74 | Privacy | No advertisements | FULLY SUPPORTED | None in code | Splitwise free, Settle Up free, MAPS.ME: ads (DOC) | Yes | No | 0 | ADVANTAGE vs ad-supported |
| 75 | Privacy | No analytics or tracking SDK | FULLY SUPPORTED | No analytics dependency found in the dependency audit | Organic Maps: No data collected (DOC label) | Yes | No | 0 | PARITY with Organic Maps |
| 76 | Privacy | Encrypted local database | FULLY SUPPORTED | SQLCipher 4.19.1 AES-256, notes sealed (TextVault) | NOT VERIFIED | Yes | No | 0 | Possible advantage; not verifiable elsewhere |
| 77 | Privacy | PIN, biometric lock, decoy PIN, wipe limit | FULLY SUPPORTED | Lock screen, decoy mode, wipe on failures | NOT VERIFIED | Yes | No | 0 | Possible differentiator |
| 78 | Privacy | Encrypted backup file you control | FULLY SUPPORTED | Backup and security | NOT VERIFIED | Yes | No | 4 | Possible advantage |
| 79 | Privacy | Erase all data | FULLY SUPPORTED | Wipe incl. saved places and map areas | NOT VERIFIED | Yes | No | 3 | Possible advantage |
| 80 | Privacy | Screenshot blocking in released build | FULLY SUPPORTED | FLAG_SECURE (release only) | NOT VERIFIED | Yes | No | 0 | Trade-off for support |
| 81 | Privacy | Optional own-key AI, off by default | FULLY SUPPORTED | AI settings | Others bundle AI in paid tiers (DOC) | No | Key | 3 | ADVANTAGE: consent and cost control |
| 82 | Platform | Android app | FULLY SUPPORTED | Kotlin and Compose, release APK 68.3 MB (MEASURED) | Most: FULLY SUPPORTED (Play NOT VERIFIED) | Yes | No | n/a | Parity |
| 83 | Platform | iPhone app with the same features | PARTIALLY SUPPORTED | Swift app exists but is behind Android (shared test vectors) | Most apps: FULLY SUPPORTED on both | Yes | No | n/a | DISADVANTAGE until iPhone catch-up |
| 84 | Platform | Tablet and landscape layouts | PARTIALLY SUPPORTED | Side rail and 640 dp column added; tablet never run | Google apps: FULLY SUPPORTED (not verified) | Yes | No | n/a | Partial |
| 85 | Platform | Localised interface (non-English UI) | NOT SUPPORTED | English only | Google Translate, Maps: FULLY SUPPORTED many languages (known) | n/a | n/a | n/a | FEATURE GAP |
| 86 | Platform | Light and dark themes | FULLY SUPPORTED | Dark default; Light and Auto added (screenshots) | Most modern apps: FULLY SUPPORTED (not individually verified) | Yes | No | 3 | Parity after the redesign |
| 87 | Platform | Large text and reduced layout stress | PARTIALLY SUPPORTED | Tested at 200%; TalkBack never run | NOT VERIFIED | Yes | No | n/a | UNVERIFIED |
| 88 | Platform | Screen reader (TalkBack, VoiceOver) quality | NOT VERIFIED | Never tested | NOT VERIFIED | Yes | No | n/a | UNVERIFIED |
| 89 | Platform | Works on low-end phones | NOT VERIFIED | Never tested on one | NOT VERIFIED | Yes | No | n/a | UNVERIFIED |
| 90 | Business | Free to use with no paywall | FULLY SUPPORTED | Everything free; optional own-key AI | Many: freemium (DOC) | Yes | No | 0 | ADVANTAGE (sustainability risk for the owner) |
| 91 | Business | Data export and portability | PARTIALLY SUPPORTED | Encrypted backup and trip file; open formats limited | Splitwise CSV; TravelSpend CSV (DOC) | Yes | No | 4 | Partial |
| 92 | Business | Open-source code | NOT SUPPORTED | Private repo | Organic Maps / CoMaps / OsmAnd: FULLY SUPPORTED (OSS) | n/a | n/a | n/a | Trust trade-off |
| 93 | Business | Published privacy policy | PARTIALLY SUPPORTED | Draft in repo, not yet published (owner) | All reviewed: FULLY SUPPORTED (DOC) | n/a | n/a | n/a | LAUNCH BLOCKER (owner action) |
| 94 | Plan | Edit or delete a plan item | FULLY SUPPORTED | Plan page | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 95 | Plan | Mark a plan item done | NOT VERIFIED | Not checked | NOT VERIFIED | n/a | No | n/a | Unverified elsewhere; no competitor claim made |
| 96 | Plan | Trip countdown on Home | FULLY SUPPORTED | Trip hero card | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 97 | Plan | Next-plan home-screen widget | FULLY SUPPORTED | Opt-in widget | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 98 | Plan | Weather in the trip | PARTIALLY SUPPORTED | Cached forecast, online refresh | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 99 | Docs | Scan a document with the camera | PARTIALLY SUPPORTED | Share/pick image; no dedicated scanner | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 100 | Docs | Trash and restore for documents | FULLY SUPPORTED | Trash, second step to delete | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 101 | Maps | Layer switch on map | FULLY SUPPORTED | Layer button | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 102 | Maps | Scale bar and zoom controls | FULLY SUPPORTED | Map controls | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 103 | Maps | Offline map size and storage view | FULLY SUPPORTED | Offline Center | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 104 | Maps | Free up space helper | FULLY SUPPORTED | Free up card | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 105 | Maps | Plain view when no map is saved | FULLY SUPPORTED | Way back plain view | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 106 | Translate | Speak translation aloud | FULLY SUPPORTED | Speaker icon | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 107 | Translate | Copy and share a translation | FULLY SUPPORTED | Round actions | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 108 | Translate | Big text mode for showing a translation | FULLY SUPPORTED | Big action | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 109 | Translate | Auto detect source language (camera) | FULLY SUPPORTED | Camera top bar Auto detect | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 110 | Translate | Hindi, Japanese, Chinese scripts on camera | FULLY SUPPORTED | Manifest ML Kit OCR dependencies | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 111 | Translate | Translation quality control (on phone, better, auto) | FULLY SUPPORTED | All settings | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 112 | Translate | Listening quality control | FULLY SUPPORTED | All settings | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 113 | Money | Expense categories and chips | FULLY SUPPORTED | Chips under keypad | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 114 | Money | Edit or delete an expense | FULLY SUPPORTED | History | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 115 | Money | Folders per trip or event | FULLY SUPPORTED | All folders strip | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 116 | Money | Pay-who-paid details per person | FULLY SUPPORTED | Paid by | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 117 | Money | Receipt photo on expense | NOT VERIFIED | Not checked | NOT VERIFIED | n/a | No | n/a | Unverified elsewhere; no competitor claim made |
| 118 | Money | Recurring expenses | NOT VERIFIED | Not checked | NOT VERIFIED | n/a | No | n/a | Unverified elsewhere; no competitor claim made |
| 119 | Safety | Emergency kit lock-screen notification | FULLY SUPPORTED | Opt-in | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 120 | Safety | Contacts for emergencies with call button | FULLY SUPPORTED | Backup and security | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 121 | Safety | Duress PIN | FULLY SUPPORTED | Privacy and storage | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 122 | Safety | Lost child card | FULLY SUPPORTED | Show this to a local | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 123 | Safety | Allergy cards in 8 languages | FULLY SUPPORTED | Show this to a local | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 124 | Safety | Immigration and customs cards | FULLY SUPPORTED | Show this to a local | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 125 | Tools | Travel tools tip and rounding | FULLY SUPPORTED | Travel tools | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 126 | Tools | Country time and calls | FULLY SUPPORTED | Time and calls | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 127 | Tools | Holiday facts with source and date | FULLY SUPPORTED | Destination facts | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 128 | Tools | Days abroad and Schengen counter | FULLY SUPPORTED | My travels | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 129 | Tools | Offline Center overview | FULLY SUPPORTED | Offline Center | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 130 | Tools | Language packs overview | FULLY SUPPORTED | Language packs | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 131 | Privacy | Wi-Fi only downloads by default | FULLY SUPPORTED | Offline settings | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 132 | Privacy | Permission explanation before asking | FULLY SUPPORTED | Permission notes on pages | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 133 | Privacy | No background location permission | FULLY SUPPORTED | Manifest | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 134 | Privacy | No automatic SMS | FULLY SUPPORTED | Design rule | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 135 | Privacy | Screenshots of app cards on lock screen limited | NOT VERIFIED | Not checked | NOT VERIFIED | n/a | No | n/a | Unverified elsewhere; no competitor claim made |
| 136 | Platform | Notifications for reminders | FULLY SUPPORTED | POST_NOTIFICATIONS flow | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 137 | Platform | Boot restore of reminders | FULLY SUPPORTED | BootReceiver | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 138 | Platform | 16 KB memory page support (Android 15+) | FULLY SUPPORTED | All native libraries aligned (checked) | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 139 | Platform | Target Android 16 (SDK 36) | FULLY SUPPORTED | Manifest and build | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 140 | Business | Crash report kept on phone for the owner | FULLY SUPPORTED | Crash note on Home | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |
| 141 | Business | In-app help and how-to | FULLY SUPPORTED | Help pages | NOT VERIFIED | Yes | No | n/a | Unverified elsewhere; no competitor claim made |

## Count of Travel Buddy statuses
- FULLY SUPPORTED: 107
- PARTIALLY SUPPORTED: 16
- NOT SUPPORTED: 10
- NOT VERIFIED: 7
- NOT APPLICABLE: 1

Caution: "FULLY SUPPORTED" means the feature exists and was seen or counted in this review. It does not mean it matches the quality of the best competitor, and most of it has never run on a real phone.
