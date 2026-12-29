# 08. Rejected ideas and things that must never be built

Each idea was weighed and rejected because it conflicts with the Travel Buddy rules (privacy-first, offline-first, no accounts, no ads, no server, no automatic SMS, no background location tracking) or has little practical value. Some competitors do these things; that is not a reason to copy them (see `01-GLOBAL-COMPETITOR-ANALYSIS.md`).

| ID | Idea | Why it is rejected |
|---|---|---|
| R01 | Social feed, followers or travel stories | Needs accounts and a server; against the no-accounts promise; Polarsteps already does it. |
| R02 | Ratings and reviews of places | Needs a server, moderation and accounts; Tripadvisor and Google own it. |
| R03 | Advertising or affiliate booking links shown as recommendations | Breaks the no-ads and neutral-advice promise and the trust advantage. |
| R04 | Accounts and cloud sync of trips | Needs a backend and holds personal data; contradicts the core philosophy. |
| R05 | Live flight status and gate changes | Needs a paid data feed and a server to hold the key; cannot work offline. |
| R06 | Sending SMS automatically in an emergency | Play restricts SMS permissions; a silent send also fails when the SIM or credit is missing and cannot be confirmed. The app prepares the text and the user presses send. |
| R07 | Background geofencing or Activity Recognition to detect arrival or danger | Needs background-location review and permissions the product avoids on purpose; battery cost. Time-zone and network-country change gives the arrival signal without location (F06). |
| R08 | Reading the passport chip over NFC | LGPL library, an Apple entitlement, very sensitive data; reading the printed MRZ gives the same fields. |
| R09 | Crime heat maps or a 'safety score' for areas | No reliable free data; false reassurance is dangerous; would need a server. |
| R10 | eSIM marketplace | Commission-driven, needs a backend and partners; breaks neutrality. A text checklist for buying one is enough (F05). |
| R11 | Gamification: streaks, badges, points | A calm tool for stressful moments should not nag; adds clutter. |
| R12 | A general chat assistant as a main feature | Decorative unless it solves a defined task; costs money or battery. Use targeted features (F39, F42). |
| R13 | Crowd-sourced scam and hazard reports | Needs a server, moderation and accounts; unverified reports would look authoritative. |
| R14 | Own offline public-transport timetables and routing | Needs the owner to host data, a licence check for every transit feed and a rebuild schedule; no iPhone parity. Hand off to Organic Maps or OsmAnd instead (F15). |
| R15 | Booking flights or hotels inside the app | Needs partner contracts, payments and support; the existing hand-off to sites is enough. |
| R16 | Live location sharing with friends through a server | Needs a backend and continuous tracking; the app prepares a message and the user shares it (F29). |
| R17 | Reading notifications or email to create expenses and plans automatically | Needs sensitive access (notification listener or mailbox) and breaks the privacy promise. Paste or share a booking instead (F02). |
| R18 | Step-free or wheelchair routing | No reliable free dataset or router; wrong advice has real consequences. |
| R19 | Flight price prediction | Needs live fares and a server; the live price comparison is already a legal risk (audit LIC-003). |
| R20 | Whole-website translation | Needs internet and a heavy model; the existing text and camera translation cover the real need. |
| R21 | Trip-planning chatbot that invents itineraries from the open internet | Competitors (Mindtrip, Layla) do it with accounts and servers; unverified suggestions would conflict with the privacy and accuracy stance. |
| R22 | Wi-Fi password sharing community | Needs a server and moderation; security risk. |

## Also deliberately postponed (not rejected)

- F16 offline road routing (BRouter): good idea, blocked until the owner can host small area files.
- F41 on-device language model: only as an optional layer on phones that already have a built-in model; never a requirement.
- F54 iPhone catch-up and F55 localisation: needed, but they depend on a Mac and on the owner's language decision.

