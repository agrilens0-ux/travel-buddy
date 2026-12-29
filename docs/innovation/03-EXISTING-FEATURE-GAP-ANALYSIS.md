# 03. Existing feature inventory and gap analysis against 25 innovation categories

Read-only analysis of branch `launch-prep-and-simplify` (Travel Buddy 0.23.0). Method: read `docs/NAVIGATION.md`, `KNOWN-LIMITS.md`, `LAUNCH-CHECKLIST.md`, `IOS-CATCHUP-SIMPLIFY.md`, `docs/audit/01, 04, 05, 08`, then inspected `app/src/main/java/com/travelmate/app/` and grepped to confirm absences. Nothing was run. iPhone status comes from `docs/audit/08-ANDROID-IOS-PARITY.md` (Swift read, never built; every iOS cell is NOT TESTED). Completeness is my judgement from code, not from device testing. "Grep: 0" means the term was searched in `app/src/main/java` and `assets` and found nowhere.

Legend: COMPLETE = a user can do the whole job with what exists; PARTIAL = some of the job exists; MISSING = nothing real exists (adjacent text or a link-out does not count).

---

## 1. Inventory of existing user-facing features (with implementing file)

Paths are under `app/src/main/java/com/travelmate/app/`.

### Shell and navigation
- Four tabs Home, Translate, Explore, Money; Trip is a page; Menu; top bar Search, SOS, Menu: `MainActivity.kt`, `ui/MoreMenu.kt` (`NavData`, `TripHubData`, `MoreMenuData`), `ui/ShellBars.kt`.
- Global Offline banner, lock screen, PIN, decoy PIN, wipe: `MainActivity.kt`, `security/*`, `ui/SafetyScreen.kt`.
- Universal search (local data only): `ui/SearchScreen.kt`, `logic/Tools.kt` (`UniversalSearch`), `logic/PageSearch.kt`.
- Rule-based assistant "Ask Travel Buddy" (27 intents, offline, no AI): `logic/Assistant.kt`, `ui/AssistantScreen.kt`.

### Home
- Trip hero with readiness %, Do-it-now shortcut tiles (about 38 in catalogue, 8 shown, by trip kind and phase), Today (saved weather + next plans), Next up with leave-by, Money today, Offline readiness chips, Around you now, Ready to go, Safety card, Trip style, This month, Tips and battery saver, Phrase of the day, Way-back banner, Hotel-back card, Edit home: `ui/HomeScreen.kt`, `ui/HomeCardsUi.kt`, `ui/HomeParts.kt`, `ui/HomeSetup.kt`, `ui/PhraseOfTheDay.kt`, `ui/HotelBackCard.kt`, `ui/WayBackUi.kt`, `logic/HomeCards.kt`, `logic/Shortcuts.kt`, `logic/HomePlan.kt`, `logic/LeaveBy.kt`, `logic/TravelContext.kt` (`Capabilities.evaluate`).
- First run (name, then country, "Get me ready"): `ui/WelcomeScreen.kt`, `logic/FirstPair.kt`.

### Translate
- Speak (push to talk; Vosk offline, optional Whisper "HQ", Google fallback), Two-way (Talk), Type (Chat), Camera (live OCR overlay, price conversion, 5 scripts), Phrasebook (80 phrases, 8 curated languages), History, Emergency row: `ui/TalkHub.kt`, `ui/TalkPage.kt`, `ui/TalkScreen.kt`, `ui/ChatPage.kt`, `ui/CameraScreen.kt`, `ui/CameraLayers.kt`, `ui/PhrasebookScreen.kt`, `speech/*`, `lang/*` (ML Kit translate, language-id), `logic/TranslateEngine.kt`, `logic/CuratedPhrases.kt`, `logic/CuratedMore.kt`, `logic/CameraOverlay.kt`, `logic/Prices.kt`, `ocr/*`, `talk/*`, `ui/ConversationEnd.kt`, `logic/ConvSummary.kt`.
- Show this to a local (full-screen cards: allergy, medical, address, emergency, money; 8 languages): `ui/ShowLocalScreen.kt`, `logic/ShowCards.kt`.
- Optional "Better" AI translation (user's own key, 8 s fallback to phone): `ai/*`.

### Explore
- Maps (MapLibre, saved offline areas, layers, GPX/KML, place pins, directions online, saved routes offline, voice guidance foreground service, scale bar): `ui/MapScreen.kt`, `ui/RouteCard.kt`, `maps/MapOffline.kt`, `logic/Routing.kt`, `logic/RouteLibrary.kt`, `track/GuidanceService.kt`, `logic/GuidanceVoice.kt`, `logic/Gpx.kt`.
- Nearby (17 OSM categories incl. ATM, pharmacy, hospital, police, transport, hotels; wheelchair/open-now tags; Wikipedia notes; saved offline): `ui/NearbyScreen.kt`, `nearby/Nearby.kt`, `nearby/AreaPlaces.kt`, `nearby/Wiki.kt`, `nearby/PlaceNotes.kt`.
- Places (bundled destinations with photos, filters, wishlist, "this month"): `ui/DestinationsScreen.kt`, `logic/Destinations.kt`, `data/WishlistStore.kt`, assets `destinations/`.
- Guide: offline Country guide (9 section kinds, written tips for only 5 countries) plus optional Ask AI: `ui/GuideScreen.kt`, `ui/CountryGuideView.kt`, `logic/CountryGuide.kt`.
- Planner (curated day-by-day plan with cost estimate, PDF, optional AI): `ui/TripPlannerScreen.kt`, `ui/PlannerPickers.kt`, `logic/PlanBuilder.kt`, `logic/TripPlanner.kt`, `data/PlannerStore.kt`.

### Money
- Expenses (add keypad, history, who pays, summary, report; per-trip headings, receipts, budgets, per-diem allowance, cash/card wallets, fees): `ui/Screens.kt`, `ui/MoneyParts.kt`, `ui/SplitBillCard.kt`, `logic/MoneyPlus.kt`, `logic/Allowance.kt`, `logic/ExpenseReport.kt`, `logic/Ledgers.kt`, `money/*`.
- Split / Group (groups, members, shared expenses, settle-up, sync over Google Nearby, Wi-Fi LAN, or file/WhatsApp): `ui/GroupScreens.kt`, `group/*`, `logic/Splitter.kt`, `logic/GroupLogic.kt`.
- Currency (offline rates, trend, pairs, tip calc, card vs ATM vs exchange desk, quick prices): `ui/CurrencyScreen.kt`, `money/RateStore.kt`, `logic/CurrencyLogic.kt`, `logic/RateTrend.kt`, `logic/Tools.kt` (`PaymentCompare`).
- Insights (by day, category, person, budget): `ui/InsightsScreen.kt`, `logic/Insights.kt`.

### Trip page
- Take me back to hotel (GPS + compass, trail, taxi card with local-language address): `ui/TakeMeBackScreen.kt`, `ui/WayBackUi.kt`, `logic/HotelBack.kt`, `logic/WayBack.kt`.
- My plan (flight, hotel, meeting, sightseeing, restaurant, transport; repeats; reminders; .ics export; time zones): `ui/PlanScreen.kt`, `ui/PlanForm.kt`, `logic/PlanLogic.kt`, `docs/EventReminders.kt`, `logic/Ics.kt`.
- Documents vault (encrypted photos and fields, passport/visa/ticket/hotel/insurance, OCR parse of dates and references, expiry alerts, trash): `ui/DocumentsScreen.kt`, `data/DocStore.kt`, `logic/DocFields.kt`, `logic/Tools.kt` (`DocParser`), `docs/ExpiryNotifier.kt`.
- Ready to go? (checklist in 4 groups, auto-checked plus manual ticks) and Get ready (one-tap download of language, maps, speech): `ui/ReadyToGoScreen.kt`, `logic/ReadyGo.kt`, `ui/GetReadyUi.kt`, `getready/GetReadyRunner.kt`, `logic/GetReady.kt`, `data/ReadyGather.kt`.
- Packing and to-do (suggested list from destination, length, weather; weights; templates; task reminders): `ui/PackingTodoScreen.kt`, `logic/PackPlan.kt`, `logic/Packing.kt`, `docs/TaskReminders.kt`.
- My trips (multiple trips, share/import trip file, trip model): `ui/MyTripsScreens.kt`, `data/TripStore.kt`, `logic/TripFile.kt`, `logic/TripExport.kt`.
- Pickup name card (airport sign): `ui/PickupCardScreen.kt`, `logic/PickupCard.kt`.
- Flights and hotels compare (live reading of travel sites plus link-out): `ui/CompareScreen.kt`, `ui/CompareLiveUi.kt`, `compare/*`.
- Business only: Meetings (notes, follow-up reminders), Clients (business-card scan, vCard/CSV): `ui/BusinessScreens.kt`, `logic/MeetingNotes.kt`.

### Menu
- My details, Notes, My travels (days abroad, Schengen 90/180), Emergency kit, Emergency numbers (SOS), Backup and security, Passwords vault, Privacy and storage, Show this to a local, Compass, Converter/tip/sun times/torch, Offline Center, Language packs, Country essentials, Time and calls (clocks, best call hours, jet lag), Destination facts (Intel), All settings, AI settings, Help: `ui/NotesScreen.kt`, `ui/BatchA.kt`, `ui/EmergencyKitScreen.kt`, `ui/SosScreen.kt`, `ui/SafetyScreen.kt`, `ui/CompassScreen.kt`, `ui/TravelToolsScreen.kt`, `ui/OfflineCenter.kt`, `ui/TranslateScreen.kt`, `ui/TripTools.kt`, `ui/IntelScreen.kt`, `ui/SettingsHub.kt`, `ui/HelpScreen.kt`, `ui/StorageScreen.kt`, `logic/RealLife.kt` (`Essentials`), `logic/Intel.kt`, `logic/Travels.kt`, `logic/SunTimes.kt`, `logic/WorldClock.kt`.

### Safety
- SOS numbers for about 60 countries (112 fallback), medical card (name, blood group, allergies, conditions, medications, insurance, embassy), trusted contacts, "tell someone where I am" text, safety check-in with missed-check notification, Keep my trail (foreground service, 1 to 8 h), lost passport/phone/wallet steps, lock-screen emergency card, embassy details for India only: `logic/EmergencyData.kt`, `logic/EmergencyKit.kt`, `ui/EmergencyKitScreen.kt`, `ui/EmergencyInfoActivity.kt`, `docs/CheckIn.kt`, `logic/CheckIn.kt`, `track/LiveShareService.kt`, `logic/LiveShare.kt`, `docs/KitNotifier.kt`, `data/KitStore.kt`.

### Background and system
- WorkManager: daily rate sync (`docs/Sync.kt`), document expiry (`docs/ExpiryNotifier.kt`), plan reminders (`docs/EventReminders.kt`), task reminders, check-in, backup nudge (`docs/BackupNudger.kt`), free-up storage nudge (`docs/FreeUpNotifier.kt`), Get ready worker, boot receiver (`docs/BootReceiver.kt`).
- Widgets: Take me back, Quick buttons, Currency, Next plan: `widget/Widgets.kt`, `widget/NextPlanWidget.kt`.
- Backup (encrypted file, weekly safety copies), erase all, storage and free-up: `backup/*`, `security/EraseAll.kt`, `logic/FreeUp.kt`.

---

## 2. Category table

Offline column describes what works with no signal. iOS column from audit 08 (Swift code exists is not "works"). Features marked "Android only" have no iOS counterpart found.

| # | Category | Exists (feature, screen, file) | Completeness | Offline | iOS | Gaps |
|---|---|---|---|---|---|---|
| 1 | Pre-trip preparation | Ready to go? (`ReadyGo.kt`), Get ready one-tap downloads (`GetReadyRunner.kt`), Packing and to-do with weather-aware list and weights (`PackPlan.kt`), Documents vault with expiry alerts, Planner, Compare link-outs, My trips, Home trip hero with readiness % | PARTIAL (strong) | Checklist, packing, docs, planner: yes. Get ready, weather, compare: need internet once | Present for Ready, Get ready, Packing, Docs, Planner, Compare | No visa or entry rule engine (`verifiedPassportMonths` is deliberately empty, `Visa` row says "check embassy"); no vaccination or health-entry data (grep vaccin: 0); no SIM/eSIM/roaming guidance beyond a manual tick; no travel-insurance helper; no import of bookings from email/PDF (only photo OCR via `DocParser`); no pre-departure countdown notifications beyond plan reminders; Get ready has no "rates" step (OFF-022) |
| 2 | Airport assistance | Pickup name card (`PickupCardScreen.kt`), airports.json for Compare, "Where is the airport?" phrase, Nearby TRANSPORT > Airports filter, Get ready can save an airport map, Hotel-back card | PARTIAL (thin) | Pickup card, phrases yes; airport map only if saved | Pickup card present | No terminal or gate info (grep "terminal": only a document field); no check-in or baggage-drop timeline; no "leave for airport" time using plan flight (`LeaveBy` is straight-line, plan-place based, not flight-aware); no customs/immigration form helper; no airport Wi-Fi/lounge/SIM-booth/ATM guide; no lost-baggage flow in SOS (only lost passport, phone, wallet) |
| 3 | Flight and transit assistance | Plan type Flight with reminders; `DocParser` reads flight no., date, PNR from a photo or text; Compare flights (online, live read); Time and calls with jet lag | PARTIAL | Plan, docs, jet lag yes; Compare no | Plan/Docs/Compare present | No flight-status or delay tracking (no flight API, grep "flightNo": only in parsing); no gate-change alerts; no layover/connection planner (`layover` is only a parse word in Compare); no boarding-pass view that works at a gate (boarding pass is a stored photo); no time-zone-aware "your flight is at X local" notification beyond the plan's trip-zone times |
| 4 | Arrival in a foreign country | Home "Set up for country" arrival card, first-run Get me ready, Phrase of the day, Essentials (plugs, voltage, driving side, tipping, dial code for 37 countries), Take me back with saved hotel, taxi card in local language, Nearby ATM/exchange/SIM-less items, Country guide At a glance | PARTIAL | Essentials, guide, taxi card, hotel-back: yes. Rates need one sync | Essentials/Intel present; Show-local, curated phrases absent | No arrival checklist that appears at landing (no location or time-zone change trigger: grep geofence/ActivityRecognition: 0); no SIM/eSIM/airport-transfer advice; no "how to get from airport to hotel" (no transit data); no local-scam warning pushed at arrival; no exchange-rate "good rate" guidance beyond `PaymentCompare`; country data thin outside ~37 Essentials countries |
| 5 | Immigration and travel documentation | Documents vault with typed fields (passport, visa, ticket, hotel, insurance, terminal fields), OCR parse, expiry alerts (`ExpiryLogic`), Ready check "passport valid for this trip", Schengen 90/180 counter (`Travels.kt`), Show-local cards, curated immigration-adjacent phrases | PARTIAL | Yes, all local and encrypted | Docs, Travels present | No immigration or customs phrases/cards ("purpose of visit", "how long staying", "I have nothing to declare" - not found among ShowCards categories ALLERGY, MEDICAL, ADDRESS, EMERGENCY, MONEY); no arrival-card/e-visa/ETA guidance; no country entry requirement data (explicitly withheld); no QR/boarding pass wallet; no document sharing with expiry-limited access; Schengen counter only (no other visa-day rules) |
| 6 | Offline communication | Offline translate (ML Kit packs), Vosk/Whisper offline speech, curated phrases, Show-local, group sync over Google Nearby (Bluetooth/Wi-Fi) and Wi-Fi LAN (`LanSync.kt`, `NearbySync.kt`), text-message hand-off for SOS and check-in, Keep my trail text | PARTIAL | Translation, speech, phrasebook, group money sync: yes | LAN sync only; no Nearby; no Vosk (Apple Speech) | No offline person-to-person messaging or chat (groups sync money only: `GroupEntities` has member, expense, notice rows, no messages); no SMS fallback for trip updates; no "send my plan/location to group" over Nearby; no two-phone live translated conversation (Talk is one phone); app cannot send SMS itself by design |
| 7 | Intelligent translation | Speak, Two-way, Type, Camera with live overlay and price conversion, Phrasebook, own phrases, auto language-id, optional AI "Better" mode, curated phrase tables for 8 languages, slow voice, big text, conversation summary, Whisper HQ | PARTIAL (strongest area, but "intelligent" = mostly plain MT) | Yes for downloaded packs; Camera non-Latin needs Play services modules; curated phrases only used by Show-local (OFF-008) | Present (Apple speech); curated phrases and Show-local absent | No menu understanding (dish explanation, allergen detection on menus; camera translates text only); no context-aware phrase suggestions (Phrase of the day is `epochDay % 80`); no politeness/formality control; no dialect or script options (romanization present? not verified); curated tables missing Hindi, Vietnamese, Thai and not native-reviewed (OFF-009); phrasebook ignores curated tables without a pack (OFF-008); no multi-party or offline interpreter mode for 3+ people; app UI is English only |
| 8 | Offline navigation | MapLibre saved areas (street 2 km + wide 40 km via Get ready), saved places and hotel, Nearby saved list, Take me back (GPS arrow + trail), Way back banner, Compass, saved routes between own places (RouteLibrary, within 400 m/80 m), GPX/KML import-export, background voice guidance (online routes) | PARTIAL | Maps in saved area, Take me back, compass, saved routes: yes. New routes, search of unsaved places, layers other than Standard: no | Maps, Take me back, Directions present; no saved routes, no background guidance, no compass | No offline road routing (OFFLINE-ROUTING-SPIKE only); Way back is straight line, no roads; no offline place or address search (no geocoder: Maps search finds saved places only); map blank outside saved areas (OFF-003, OFF-004); Maps-page downloads cannot resume (OFF-005); routes use stale position (OFF-007); no turn-by-turn offline |
| 9 | Public transport assistance | Nearby TRANSPORT with All/Airports/Railway/Bus stops/Taxis chips (OSM), phrases "Where is the train station?", "Is this the right bus?", country-guide transport lines for 5 countries, Assistant "bus/train/metro" -> Nearby | PARTIAL (thin) | Saved Nearby list yes | Nearby present | No timetables, routes, lines, fares, tickets or transit cards (grep metro/subway only in phrases and assistant); no ticket-machine help or fare cards; no "which stop" offline; written transport tips for only Japan, Thailand, India, France, Italy, Spain; no taxi fare estimate (a taxi card exists, not fare/scam meter help) |
| 10 | Personal safety | SOS numbers, trusted contacts, safety check-in (missed -> text ready), Keep my trail (time-limited), "Tell someone where I am", lost passport/phone/wallet steps, Decoy PIN, lock-screen emergency card, scam notes (5 countries), Intel "Safe and unsafe areas" category (listed, mostly empty), Tourist police for Thailand, late-night "Take me back" suggestion | PARTIAL | Yes mostly; location text needs a GPS fix (OFF-001: no timeout, no fix = no send buttons) | SOS, kit, check-in present; no Keep my trail, no widgets | No fake-call, siren, or loud alarm; no shake/volume-button SOS trigger; no automatic escalation (app cannot SMS silently by design); no safe-area/risk data per city (Intel category empty); no travel-advisory feed (link only); no battery-low safety auto-share; OFF-001 SOS blocks when no GPS |
| 11 | Emergency preparedness | Emergency numbers (~60 countries), Emergency kit (lock-screen card, phrases, lost items, embassy for India only), medical card, SOS widget/Quick widget, offline phrases for help/doctor/ambulance/police, Assistant routes theft/medical/emergency intents, backup and safety copies, battery tips | PARTIAL (good) | Yes (phrases English until pack, OFF-008) | Present | Embassy details only for India (other countries link out); no natural-disaster guidance (earthquake/tsunami/typhoon lines exist only in Japan tips); no first-aid content; no nearest embassy/consulate by location; no emergency numbers in `EmergencyData` for many countries (falls back to 112); no "call emergency in local language" scripted dispatcher dialogue; no power-bank/battery emergency mode beyond a tip (`LowPowerLogic` exists, UI exposure not confirmed) |
| 12 | Medical and allergy communication | Medical card (blood group, allergies, conditions, medications, insurance), Show this to a local: allergy cards (peanuts, nuts, gluten and more) + medical cards in 8 languages, curated "I am vegetarian", "allergic to peanuts" phrases, lock-screen card, Nearby Pharmacy/Hospital | PARTIAL (good) | Yes, for 8 languages | Medical card, kit present; Show-local absent | Only 8 languages (no Hindi, Thai, Vietnamese, Arabic, Turkish, Indonesian, Greek); wording not native-reviewed (A9/OFF-009); no free-text allergen to card builder (fixed list); no medication-name/generic-name translation or prescription/carry-in-law guidance (Japan note only); no "describe symptoms" body-part picker; no vaccination record; no pharmacist phrase set; no dietary religious profiles (halal/kosher) beyond vegetarian cards |
| 13 | Scam awareness | Country guide "Common scams" section (Thailand, Japan and 3 more from Wikivoyage), Assistant THEFT intent, Intel "Common scams" category (listed, thin), `PaymentCompare` card/ATM/exchange | PARTIAL (thin) | Yes, bundled | Guide present | Scam text exists for only 5 of ~37 essentials countries and zero for most destinations (CountryGuide.tips map); not proactive (no warning when arriving, at an airport, taking a taxi, or in tourist areas); no scam quiz or red-flag checker; no taxi/ATM/exchange fair-price reference; no "this price looks high" check on Camera prices; no fake-currency or tourist-price alerts |
| 14 | Cultural etiquette | Country guide "Local customs and etiquette" (5 countries), Essentials tipping line for 37 countries (13 verified), Intel etiquette/business categories (mostly empty), phrases (Basics, polite) | PARTIAL (thin) | Yes | Guide present | Written etiquette for 5 countries only; no dress-code, religious-site, gesture, bargaining, greeting or photography rules in structured form; no "do and don't" cards in Show-local; no situational tips (restaurant, temple, home visit) pushed by context; no business etiquette content despite Business mode (Intel BUSINESS has no data); no festival/holiday sensitivities beyond a public holiday fetch (online) |
| 15 | Currency and financial management | Currency (offline rates, trend, saved pairs, quick prices, tip calculator), Camera price conversion, Expenses with receipts, budgets and alerts, per-diem allowance, cash vs card wallets, fees, Insights charts, reports, group settle-up, `PaymentCompare`, Currency widget, `NumberWords` voice amounts | COMPLETE for tracking; PARTIAL for planning | Yes (rates need a sync; stale warning at 3 and 7 days) | Present (Money, Currency, Insights, Allowance); no widget | No banknote/coin recogniser or denomination guide (grep banknote: 0); no ATM fee/limit data; no cash-needed forecast; amounts limited to 2 decimals (JPY, KWD inexact); no multi-currency wallet balances with top-up; no receipt OCR auto-fill beyond `ReceiptParser`; no tax-refund (VAT) helper; no card-foreign-fee profile from bank (manual fee field only) |
| 16 | Group travel coordination | Groups, members, shared expenses, notices, settle-up, sync via Google Nearby / Wi-Fi LAN / file (WhatsApp), invitation via clipboard, trip file sharing, LAN cross-platform with iPhone | PARTIAL (money-centred) | Yes, local sync | LAN only | No shared itinerary or shared plan sync (trips share by file import, not live); no live location sharing or meet-up point; no group chat/poll/vote; no "lost member" alert; no roles or kid mode; one shared key (anyone can forge edits, KNOWN-LIMITS); max 4 phones on Wi-Fi sync; no group packing list |
| 17 | Business travel | Trip style Business; Meetings (notes, follow-ups), Clients (business-card scan, vCard/CSV), business shortcuts, per-diem allowance, expense report/CSV/PDF, time-zone clocks and best call hours, Assistant BUSINESS/MEETING/CLIENT intents, `Business` conversation tips | PARTIAL | Yes | Meetings/Clients present | No calendar integration (only .ics export; grep CalendarContract: not used for reading); no invoice/receipt-to-report workflow with approvals; no mileage log; no business-etiquette content (Intel BUSINESS empty); no meeting-time proposal across zones (only best call hours table); no loyalty/frequent-flyer wallet; business-only screens hidden unless the trip style is set |
| 18 | Solo travel | Trip style Solo shortcuts (Back, SOS, speak, camera, docs, ATM, expense, maps), check-in, Keep my trail, trusted contacts, lock-screen card, decoy PIN | PARTIAL | Yes | Mostly present; no Keep my trail | No solo-specific guidance (safe areas, solo-friendly stays, night safety by city); no auto check-in schedule (check-in is manual and one-off); no "share my journey" live link (privacy design: no server); no fake call or loud alarm; no meet-people or companion features (not wanted: no server) |
| 19 | Family travel | Trip style Family shortcuts (back, taxi, camera, pharmacy, sos, expense, docs, maps), Nearby pharmacy/hospital, pickup card | PARTIAL (thin) | Yes | Present | No per-traveller profiles (adults/children are numbers on the trip only; one medical card for the user); no child ID card or "I am lost" card for kids; no kid-friendly place filter (Nearby has none); no child allergy/diet cards per member; no family itinerary pacing; no toilet/baby-change data (OSM has none in the query by design); no per-person documents beyond tags |
| 20 | Travel accessibility | Senior mode (larger text, simpler shortcuts), 48 dp touch targets, FLAG_SECURE, Nearby shows wheelchair yes/limited, big-text phrase cards ("Big"), spoken output (TTS), voice input, Assistant by speech, font-scale caps | PARTIAL | Yes | Partially (iOS accessibility not audited) | No wheelchair or step-free routing/filter (tag is shown but not filterable; maps give no accessibility routing); accessibility score 55/100 in audit: unlabelled switches, small targets, no TalkBack testing; no hearing-impaired aid (live captions for speech exist in Speak but no vibrate/flash alerts, no sign-language aids); no screen-reader-first flows; no high-contrast or dyslexia mode; no mobility-needs profile on trip; UI English only (no UI localisation) |
| 21 | Smart itinerary management | Plan with types, repeats, reminders, trip-zone times, leave-by (`LeaveBy`), Today and Next-up cards, AI/curated Planner (day-by-day with estimates, add to plan), .ics and PDF export, trip file share, Plan builder | PARTIAL | Yes (AI plan needs internet) | Present | No automatic itinerary building from bookings (no email/PDF import); no conflict detection (overlapping plans, tight connections); no travel-time between stops using routes (LeaveBy is straight-line x1.3); no weather-based rescheduling; no opening-hours awareness from Nearby data; no "free time" suggestions; planner stops have no coordinates, so no map route; no live disruption replan |
| 22 | Travel memories and personal organization | Notes (conversations, camera translations, own notes), Passwords vault, Documents vault, Wishlist (saved destination hearts), My travels (days per country), Place notes, saved places, My trips archive, Backup | PARTIAL | Yes | Notes, trips present | No photo journal, trip diary, or memory timeline (no gallery, mood or day log); no shareable trip recap or stats (countries visited map, km walked: trail exists but no summary); no souvenir or spending-story view beyond Insights; notes are plain files (SEC-001); Notes and trails not in the backup (KNOWN-LIMITS: conversations, receipt photos, phrases, hearts not carried); no tagging/search of memories beyond Search page |
| 23 | On-device AI | ML Kit translate, text recognition, language-id; Vosk offline speech; optional Whisper (Sherpa native, 160-375 MB); rule-based Assistant (no ML); all AI chat features are cloud via user's own key (Claude, OpenAI, Gemini, Groq) | PARTIAL | Translate/OCR/speech yes; Assistant yes (rules); generative AI no | Apple speech/Vision; no AI parity vectors beyond `ai-vectors.json` | No on-device LLM or small model (grep Gemini Nano/AICore/GenAI/tflite/llama: only cloud Gemini provider); no semantic search; no on-device summarisation of documents (`ConvSummary` is rule-based); Assistant is keyword matching (27 intents, English only); no on-device image understanding (menu/food/landmark); GuidePhoto uses cloud; no personalisation model |
| 24 | Context-aware assistance | `TravelContext` + `Capabilities.evaluate` (translation, maps, take-me-back, nearby, currency, AI, reminders, emergency-text status; Home "what works now" card and Assistant answers), `TripPhase` shortcuts by before/on/after trip, Home Next up with leave-by, weather in Today, offline status chip, Way-back banner (offline and far from hotel), phrase of the day, Free-up after trip, shortcuts "most used first" | PARTIAL | Yes (computed locally; weather cached) | Home, Way back present | `Capabilities.suggestions()` (battery, plan soon, late-night, download pack, save hotel, meeting soon) is implemented and tested but NOT called anywhere in `ui` (grep: only `evaluate` used) = half-built; no location triggers (geofence, arrival, airport, near-hotel); no time-of-day or activity triggers; no weather-aware prompts (rain -> umbrella); no proactive notifications beyond plan/doc/check-in; Way back never works in background (KNOWN-LIMITS); no motion/sensor context |
| 25 | Travel automation and smart suggestions | Get ready one-tap download, Free up storage after trip, Home shortcuts by phase, "most used first", Home cards "Ready N%", quick-add expense suggestions (`MoneyPlus`), packing list suggestions, planner generation, daily rate sync, weekly safety copies, backup nudges, Assistant actions that jump to screens | PARTIAL | Yes mostly | Partly | No automation rules (if-then) engine; no auto-create trip/plan from a booking; no auto-expense from receipts or notifications; no auto language-pack and map prefetch on trip creation except first-run Get me ready (Get ready is a button); no smart reminders (e.g. leave for airport, check in online, convert leftover cash); no auto "end of trip" summary; no widget for upcoming tasks; suggestions are static lists, not learned |

---

## 3. Reusable building blocks

Items that new features should build on instead of adding new stores or screens.

**Data and stores**
- `data/AppDb.kt` (SQLCipher Room; plans, documents, expenses, contacts, medical card, packing, groups, places). Encrypted, in backup, erased by `wipeReal`.
- Settings-text patterns without DB migration: `PackMeta` keyed text (`PackPlan.kt`), `TripReadyStore` per-trip ticks, `PlanExtraStore`, `KitStore`, `PlaceNotes`, `WishlistStore`, `NotesStore`, `TextVault` (encrypted text files).
- `TripStore` / `Trip` model (country, dates, hotel, travellers, mode, ledger heading): `docs/TRIP-MODEL.md`.
- Backup list: `BackupSettings`, `WipeList`; any new store must be added to both (KNOWN-LIMITS lists already-missing stores).

**Workers and services**
- WorkManager pattern for one-shot and periodic jobs with the lock-screen-safe channel: `EventReminders`, `TaskReminders`, `ExpiryNotifier`, `CheckIn`, `BackupNudger`, `FreeUpNotifier`, `Sync`, `getready/GetReadyRunner`. `PrivateNotif.kt` hides details on the lock screen; reuse it for any new notification.
- Foreground services: `track/GuidanceService`, `track/LiveShareService`, `compare/KeepAliveService`.
- Location helpers: `ui/Where.kt` (`lastKnown`, `fresh`, `gpsEnabled`, `rememberFix`), `logic/Geo.kt`, `logic/CountryAt.kt` (offline country from position, about 190 cities), `logic/MapMath.kt`.

**Country and content data**
- `logic/CountryGuide.kt` (9 section kinds, per-section source line, sections hidden when no data; add scams, customs, transport per country here).
- `logic/Intel.kt` (16 categories incl. Scams, Etiquette, Business, Health, Safety; most categories have no records yet; each record carries source and verification date).
- `logic/EmergencyData.kt` (numbers for about 60 countries), `logic/EmergencyKit.kt` (`IndiaMissions` pattern for embassy data), `logic/RealLife.kt` `Essentials` (plugs, volts, side, tipping, dial code for 37 countries; `tippingChecked`).
- `logic/Destinations.kt` plus `assets/destinations/` (bundled places with tags, moods, seasons), `assets/compare/airports.json` and `cities.json`.
- Curated phrases: `CuratedPhrases.kt`, `CuratedMore.kt` (80 sentences x 8 languages), `ShowCards.kt` (allergy/medical/address/emergency/money cards x 8 languages), `PhrasebookData` in `logic/Helpers.kt` (categories Basics, Food, Getting around, Hotel and more).
- `logic/Modes.kt` (`TravelMode` Business/Holiday/Family/Solo/Senior), `SosLogic`, `CardParser`, `Reliability`.

**Intelligence and context**
- `logic/Assistant.kt`: `Intent` enum + `classify` + `Reply(text, actions)` + `Target` routing. Add an intent and a `Target` to give any new feature voice/typed entry and a Home/Search jump. `AssistantContext` already carries country, hotel distance, next plan, language readiness, map count, rates age, emergency number, embassy note, battery.
- `logic/TravelContext.kt`: `Capabilities.evaluate` (used on Home) and `Capabilities.suggestions` (ready, unused). `ui/ContextHost.kt` `rememberTravelContext` gathers the facts.
- `logic/ReadyGo.kt`: add a check by adding a key, `ReadyFacts` field, group entry and `fixFor`. `data/ReadyGather.kt` gathers facts.
- `logic/HomeCards.kt` + `logic/Shortcuts.kt`: new Home surface = a new `Card` entry (default hidden) or a new shortcut key in the catalogue (cap 8 tiles, user-editable). This avoids adding to the crowded Home.
- `UniversalSearch` / `PageSearch`: add `SearchItem`s to make new content findable.
- `logic/Allowance.kt`, `MoneyPlus.kt` budgets and alerts, `RateTrend.kt`, `PaymentCompare`: for finance extensions.
- `logic/LeaveBy.kt`, `HomePlan.kt`, `PlanLogic.kt` (`PlanType` with FLIGHT/HOTEL/TRANSPORT, repeats, time zones, `Ics`): base for itinerary intelligence.
- `logic/DocParser` (flight no., PNR, dates from OCR text) + `DocFields.kt` typed fields: base for booking import.
- `logic/TranslateEngine.kt` (phone-first with 8 s AI fallback), `ai/AiGateway.kt` with four providers: base for any optional cloud AI feature and consent/scrubber (`ai/Scrubber.kt`).
- `ocr/Ocr.kt`, `ocr/LiveScan.kt`, `logic/CameraOverlay.kt`: camera text pipeline (price detection already attached).
- `logic/Gpx.kt`, `RouteLibrary.kt`, `OfflineCoverage.kt`, `MapOffline.kt`: map data and saved routes.
- `widget/`: four widgets already open pages with `com.travelmate.app.OPEN` plus `tm_group`/`tm_sub`; reuse that for new quick actions.
- Navigation: `NavData.resolve` routes any `open(group, page)`; new page needs a `MoreMenuData` row or trip page entry and `NavLayoutTest` update.
- Test harness: `docs/ios/*.json` vectors for any logic that must match on iPhone.

---

## 4. Half-built or hidden features

| Item | Evidence | State |
|---|---|---|
| `Capabilities.suggestions()` | `logic/TravelContext.kt`; grep finds only `Capabilities.evaluate` used (`ui/HomeScreen.kt:654`) | Written, tested, never shown. Natural base for context-aware tips (battery, plan soon, late night, download pack). |
| Curated phrases without a pack | `CuratedPhrases.kt` doc says they work without a pack; only Show this to a local honours it (OFF-008) | Half-wired. |
| `verifiedPassportMonths` empty | `logic/ReadyGo.kt` | Rules intentionally empty; no passport-validity rules by country. |
| Intel categories | `Intel.all` lists 16 categories; `bundled()` produces records only for Emergency, Power, Transport (driving), Money, Connect, Language, plus fetched Holidays | Health, Entry, Safety, Scams, Etiquette, Business, Food, Weather, Advisory show as "no data yet". |
| Country guide written tips | `CountryGuide.tips` has Japan, Thailand, India, France, plus Italy/Spain (transport) | 5 to 6 countries only. |
| Embassy details | `IndiaMissions` in `EmergencyKit.kt` | India passports only; other nationalities link out. |
| `TripHubScreen`, `ScheduleScreen`, `Perk()` | UX-008 | Dead code. |
| Way back | Opens only while app open and offline | Background watch left out on purpose. |
| Keep my trail | Android only | No iPhone. |
| Get ready has no rates step | OFF-022 | Rates only fetched by daily sync or Currency page. |
| Saved routes | Only hotel to saved place and back (30 max) | Not a general offline router. |
| Business tools | Meetings and Clients only listed in Business trip style | Hidden for other styles. |
| Wi-Fi / Nearby sync | Android Nearby is not on iPhone | By design. |
| Widgets | Android only (PAR-001) | iPhone absent. |
| Compass, Show-local, curated phrases, saved routes, background guidance | Android only (PAR-002 to PAR-008) | iPhone absent; no shared vectors. |
| Many Intel/Essentials facts | "Not verified" labels | Stay hidden or labelled until sourced. |

---

## 5. Crowded screens (do not add to these)

| Screen | Why it is crowded | Evidence |
|---|---|---|
| Home | 12 card types, shortcut grid with edit mode, setup, phrase of day, banners; 804 lines; the audit scored hierarchy and simplicity; 7 cards are already hidden by default | `ui/HomeScreen.kt`, `logic/HomeCards.kt` |
| Translate > Speak | About 10 controls (orb, pair, result, 5 round buttons, Options, 2 chips, history) | UX-003, `ui/TalkHub.kt` |
| Menu | 8 main rows + a "More" toggle that reveals 15 more rows in 5 sections | `MoreMenuScreen` |
| Trip page | 7 rows + 2 business rows; plus the Take me back button | `TripHubData` |
| Emergency kit and SOS | Emergency kit 11 cards (`EmergencyKitScreen.kt`), SOS 6 cards; check-in, lost items and trail already folded behind "More" | Safety/SOS audit and `IOS-CATCHUP-SIMPLIFY` rows 19, 20 |
| Backup and security | 7+ cards (backup, safety copies, PIN, decoy PIN, wrong-PIN erase, erase all, help card, contacts) | `ui/SafetyScreen.kt` |
| Maps | 8 blocks on one scrolling page (search, 340 dp map, route card, 3 tiles, offline panel, places, saved maps) | `docs/NAVIGATION.md`, `ui/MapScreen.kt` (820 lines, biggest file) |
| Nearby | 17 category tiles + 5 distance chips + filters + status + wiki | `ui/NearbyScreen.kt` |
| Expenses | 5 modes in one page (Add, History, Who pays, Summary, Report) | `ui/Screens.kt` (799 lines) |
| Settings | 10 AppCards | `ui/SettingsHub.kt` |
| Group | 735 lines; many sync methods behind folds | `ui/GroupScreens.kt` |
| Time and calls, Destination facts | Dense card pages | `ui/TripTools.kt`, `ui/IntelScreen.kt` |

Places that have room: Home card list (new card default hidden), Shortcut catalogue (cap 8, user edits), Menu "Travel tools" section (already behind a toggle), Trip page (but already 7 rows), Assistant intents, Search items, Ready-to-go checklist rows, Country guide sections (hidden when empty), Intel categories (already listed), Show-local categories, widgets, notifications.

---

## 6. Overall gaps (summary)

1. No transit or airport content at all (categories 2, 3, 9): no timetables, flight status, gate or transfer help.
2. Country knowledge is thin: scams, etiquette, transport, embassy, visa/entry exist for 5 of 37 countries or none (13, 14, 5, 11).
3. Offline navigation stops at saved areas and own saved routes; no offline road routing or address search (8).
4. Context awareness exists as data but not as behaviour: `Capabilities.suggestions` unused; no location, arrival, geofence or time-of-day triggers (24, 25).
5. No on-device generative AI; assistant is English keyword rules; AI is cloud with user key (23).
6. Group travel is money only: no shared itinerary, location, polls or messages (16).
7. Immigration/customs communication missing (no immigration phrases or cards, no entry rules) (5).
8. Medical communication limited to 8 languages and fixed allergen list; wording unreviewed (12).
9. Accessibility is basic (senior mode, big text); no accessible routing; audit score 55 (20).
10. No memories/journal layer (22), no booking import or itinerary conflict checks (21, 25), no iPhone parity for 10+ Android features (PAR-001 to 008).
