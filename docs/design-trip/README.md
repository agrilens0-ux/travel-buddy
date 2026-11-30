# Trip tab redesign (owner brief, 2026-12-01)

Mockups: `mockup-trip-dashboard.png` (dashboard) and `mockup-trip-itinerary.png` (dashboard + day-by-day itinerary). Their sample data (Vietnam Business Trip, counts, dates, 75%, 6 of 8...) is ILLUSTRATIVE and inconsistent: never copy it into the app logic; every number shown must be computed from real data.

## Principle
One trip, one connected system, no duplicate data entry. Connect plan, documents, reminders, packing, readiness, hotel location and expenses to ONE active trip (a common trip id). Reuse the existing database, translation engine, maps and notification services; no mandatory paid APIs; essential features work offline; no duplicate data or extra storage; personal documents encrypted + biometric lock, NEVER uploaded to third-party AI services; expenses stay in the existing Money section (link a trip to an expense heading/ledger, no second expense system); keep the black-and-gold theme, fonts, navigation; remove no existing feature; provide a working demo (emulator screenshots) before anything ships; iPhone gets the same later.

## 1 Trip dashboard (active trip overview)
Top bar: title, trip switcher chip ('My Trip v'), search, SOS, menu. Active trip hero card: flag + name, cities, dates and day count, travellers, Trip readiness % (real, computed) with 'View checklist'. Gold button 'Take me back to my hotel'. Tiles (computed counts): My plan (N activities), Documents (N saved), Ready to go? (x of y), Packing (x of y), My trips (N), Pickup card. 'Next scheduled activity' card (title, date/time, 'in N days', open). Trip day chips Day 1..N with the day's timeline (time, type icon, title, details, reminder chip). No active trip: a friendly empty state with 'Start a trip' and 'Import a trip'.

## 2 My Plan (smart itinerary)
Activity types: flight, hotel, meeting, sightseeing, restaurant, transport (icons). Start time, end time/duration. Custom reminders (not only 15 minutes). Location: search / saved place / map pin. Departure alert: estimated leave-by from route data when available. Booking: confirmation number and attachments. Time zone: automatic destination handling. Views: day, week, timeline. Repeat: recurring meetings. Status: upcoming, completed, cancelled. Layout: day chips (Thu 10, Fri 11 ...), numbered timeline, '+ Add activity'.

## 3 Documents (secure wallet)
Categories with extra fields: Passport (expiry, destination-specific validity check using VERIFIED rules only: no universal six-month rule), Visa (validity dates, permitted stay, entry type), Flight ticket (PNR, airline, terminal, departure), Hotel booking (check-in, checkout, address, confirmation), Insurance (policy number, coverage dates, emergency contact), ID card, Loyalty card (membership number, expiry), Other (PDF, image, booking attachments). Biometric lock, masked document numbers (tap to reveal), automatic expiry reminders, multiple traveller profiles, document search, encrypted backup, offline access. Never upload passport/visa documents to any third-party AI.

## 4 Ready to go (verification)
Checklist groups with a % and 'x of y checks': Documents (passport validity checked, visa/entry requirements checked, travel insurance, flight and hotel bookings), Offline preparation (language pack, offline speech, offline maps, offline itinerary), Money and connectivity (exchange rates saved, forex card or cash, roaming or eSIM), Safety and security (emergency contacts, medical information, encrypted backup, notifications enabled). AUTOMATIC checks where technically possible (is the offline map really downloaded? language pack installed? emergency contacts saved? notifications permission granted? backup done?), manual ticks only for what cannot be detected.

## 5 Packing and To-do
Auto-suggested list from destination, duration, weather (use existing weather data when cached) and purpose; groups (Clothing, Business essentials, Electronics, Health and personal care ...); luggage weight tracking, reusable templates, cabin vs checked, custom quantities, task reminders. 'Before you leave' section: web check-in, currency exchange, hotel confirmation, airport transport, charging devices, downloading offline resources.

## 6 My Trips (complete trip management)
Create a trip manually; keep import (text, code, file); upcoming trips with departure countdown; the active trip connects every tool; past trips (history); duplicate; share selected details; export PDF, calendar (.ics) and the existing trip-file format; multiple travellers (family/business groups); archive. Explore > Planner: 'Save as my trip' creates/updates a trip from a generated itinerary with no re-entry.

## 7 Pickup name card
Keep full-screen card; add custom names, company logo, font sizes, multiple languages, portrait and landscape, high brightness, offline; white background stays available.

## 8 Take me back to my hotel
Prominent button; show hotel name, address in English and the local language, directions, estimated distance, hotel phone, offline location pin, full-screen address card for taxi drivers; clearly distinguish offline MAP availability from offline TURN-BY-TURN navigation.

## Priorities
Critical: active trip dashboard, connect everything with the trip id, smart itinerary and reminders, secure document wallet. High: automatic readiness, packing suggestions, Explore Planner integration, hotel navigation, multiple trip management, PDF and calendar export. Medium: pickup card customisation, booking extraction, live flight status.
