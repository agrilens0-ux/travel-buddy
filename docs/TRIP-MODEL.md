# Trip model (the contract for every Trip page)

One trip, one connected system. A `Trip` is a small record. Plan items, documents, packing, expenses, notes and the hotel are NOT copied into it: they stay where they are and are connected to the trip by its id. Everything is plain, non-sensitive data (no passport or ticket numbers, no amounts).

Code (Android): `logic/Trips.kt` (model and pure functions, unit-tested in `TripModelTest`), `logic/TripExport.kt` (text, PDF page list, .ics, trip file), `data/TripStore.kt` (storage and the few multi-step actions), `ui/TripDashboard.kt`, `ui/MyTripsScreens.kt`.

## The Trip

`id` (text, `t` plus 12 hex), `name`, `country` (two letters, lower case, or ""), `cities` (list), `startDay`, `endDay` (both or neither; `hasDates`), `plannedDays` (length when there are no dates), `travellers` (names), `adults`, `children`, `purpose` (`LEISURE` / `BUSINESS` / `FAMILY`), `hotelPinId` (id of a saved place, a `Pin`), `archived`, `createdAt`, `updatedAt`, `source` (`MANUAL` / `IMPORTED` / `PLANNER`), `notes`, `ledger` (its expense heading in Money), `fileId` (the imported trip file it came from), `tz` (destination time zone or ""), `ownedEvents` (Plan items this trip created itself).
Computed: `dayCount`, `hasDates`, `zone`, `travellerCount`.

## Storage (no database change)

Settings file `tm_trips` with three texts: `trips` (JSON list), `active` (trip id), `links` (JSON object `"kind:id" -> tripId`). `TripStore(ctx)` reads and writes it. It is in the encrypted backup (`BackupSettings`, larger size limit for this file only), and erased by `AppDb.wipeReal`. The decoy PIN gets `TripStore(ctx, decoy = true)`: an empty in-memory store, so the decoy never shows or writes a real trip (the decoy's own tab row has no trip dashboard anyway). Room is untouched (no migration, `seedDecoy` unchanged).

`TripStore`: `list()`, `get(id)`, `put(trip)`, `delete(id)` (also drops its links and the active mark), `activeId`, `active(today)` (the trip every tool follows: the chosen one, else the one running now, else the soonest upcoming, never an archived one), `links()`, `link(kind, id, tripId)`, `unlink(kind, id)`, `newId()`.

`TripActions` (use these, not raw `put`, for anything that touches other data): `save(ctx, db, store, trip, newEvents, makeActive)` creates the expense heading when missing, adds the Plan items with reminders and links them, and makes the first trip active; `delete` removes the trip and exactly what it added (its own Plan items, an imported trip's hotel place); `archive`; `adopt` / `adoptImports` (imported trip files become Trips, same file id = same Trip); `applyHotel(db, trip)` (marks the trip's hotel place as "my hotel" for Take me back).

## Linking helpers (pure, in `TripMath`)

| Module | How it is linked | Function |
|---|---|---|
| Plan items (`event` table) | inside the trip's dates (in the trip's zone), or explicitly linked (`LinkKind.EVENT`). An item linked to ANOTHER trip never shows here | `eventsFor(trip, events, links)`, `eventsOnDay(events, date, zone)` |
| Documents | linked (`LinkKind.DOC`) to this trip, or linked to none (a passport belongs to every trip). Trashed ones ignored | `documentsFor(trip, docs, links)` |
| Packing | linked (`LinkKind.PACKING`) to this trip, or linked to none and this is the active trip. Only the `pack` list (not "before you leave") | `packingFor(trip, items, links, activeId)`, `packingProgress(items)` |
| Expenses | the trip owns ONE heading (ledger) in Money: `trip.ledger`, created by `TripActions.save`. "Expenses for this trip" = `Ledgers.filter(expenses, trip.ledger)` (totals: `Ledgers.totals`). No second expense system. Name is unique per trip (`ledgerName`: "Vietnam", "Vietnam 2"). If the traveller renames the heading in Money, the link is lost until the trip's `ledger` is updated | `ledgerName`, `Ledgers.*` |
| Notes | `LinkKind.NOTE` with the note id | `TripLinks.idsOf(NOTE, tripId)` |
| Hotel | `hotelPinId` = a saved place | `TripActions.applyHotel` |
| Saved places | `LinkKind.PLACE` | `TripLinks` |

`TripLinks` is immutable: `tripOf(kind, id)`, `with`, `without`, `withoutTrip`, `idsOf`. Use `TripStore.link/unlink` to persist.

## Counts and time (pure)

`dayList(trip)` (Day 1..N with dates), `currentDay(trip, today)` (1-based or null), `section(trip, today)` (`ACTIVE` / `UPCOMING` / `PAST` / `ARCHIVED`), `statusText` ("Starts in 9 days", "Day 2 of 7"), `rangeText` ("10 - 16 December 2026"), `sorted`, `defaultActive`, `effectiveActive`, `nextActivity(events, now, zone)` (title, time, "In 7 days"), `duplicate`, `fromShared`, `fromPlanner`, `plannerEvents`, `problem` (form check), `namesFromText`.

Every number on the dashboard comes from these over real data; nothing is invented. A count with nothing behind it says so ("Nothing yet", "None saved", "No list yet").

## Readiness (pluggable)

`TripReadiness` holds a list of `ReadinessCheck` (`evaluate(ReadinessContext(trip, today, input)) -> List<ReadyCheck>`). `ReadyCheck(key, title, ok, group, detail)`. The default check wraps the existing `Readiness.evaluate` (eight checks: language pack, offline speech, offline map, rates, passport, contact, backup, notifications). Add yours with `TripReadiness.register(...)` (same `key` counts once); set `TripReadiness.useLegacy = false` when yours cover the old ones. `TripReadiness.run(ctx)` then `summary(list)` gives `done`, `total`, `percent`. The dashboard hero and tile call exactly this; the Ready page should use it too so the number is the same everywhere. `input` is the existing `ReadinessInput` the Ready page gathers (it may be null in tests: then only your own checks count).

## Exports (`TripExport`)

`shareText(trip, events, hotel, fields)` (choose `ShareField`s; never document numbers or expenses), `pdfSections` (feed `TripPdf.write`), `ics(events)` (existing `Ics`), `tripFileJson(trip, events, hotel)` (the existing trip-file format of docs/TRIPS.md, needs dates and at most 60 days; reads back with `TripFile.read`).

## Imports

An imported trip file still goes through `TripImporter` (Plan items with reminders, hotel place, contacts) and is then adopted as a `Trip` (`source = IMPORTED`, `fileId` = the file's id). Importing the same id again updates the same Trip (id, ledger, archive state and links are kept).

## Rules for the pages built on this

1. Never copy trip data: ask the store for `active()` and the links, call the pure helper, show the result.
2. New data that belongs to a trip gets a link (`store.link`) or, when it is date-based, needs none.
3. Delete a trip only with `TripActions.delete`.
4. Keep the decoy out: do not read `TripStore(ctx)` when `decoy` is true; use `TripStore(ctx, decoy = true)`.
5. Share the Trip dashboard's wording: "My plan", "Documents", "Ready to go?", "Packing", "My trips", "Pickup card".

## Shared test files

The golden files in `docs/ios` were not changed.
