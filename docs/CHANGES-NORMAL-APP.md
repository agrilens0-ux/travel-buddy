# Travel Buddy: back to a normal, neutral app

## What the app is now
Travel Buddy is a free, local-first travel app. Every feature is available to everyone. Your data stays on your phone. There are no accounts, no cloud, no membership levels and no partner branding. It keeps the dark gold look and the serif headings, with its own compass-and-globe symbol.

## What was removed
- All branding of the former partner company: logo, wordmark, emblem, tagline, founders' names and phone numbers, contact details, and the website texts and photos that came from its site.
- The marketing pages: the enquiry, journey-planning, Consultation, Services, About, quick requests, the Home promotion card and the More-menu section, and every button that sent a message to the company.
- Membership and tiers: activation codes, deep links for activation, the issuing tool, and all feature gating. Nothing is locked any more.
- The whole cloud side: accounts, inbox, sync, push notifications, the admin dashboard and the worker, and the Firebase libraries. The app no longer bundles any Firebase library.
- The old partner-specific docs (membership, cloud, privacy-cloud, credits) and signing keys wiring. The privacy policy and terms were rewritten as a plain draft for a local-first app (placeholders `[OWNER NAME]` and `[CONTACT EMAIL]`).

## What was kept and renamed
- The old places browser became **Destinations**: search, filters (India, International, Best this month, continent), photo cards, detail view, a wishlist with hearts that you can share as plain text, and **Where to go this month**. The seven moods now read Adventure, Relax, Treat yourself, Romance, Family, Culture, Wildlife. Detail pages offer "See a sample itinerary" and "Add to my trip planner" (the existing Trip planner).
- Itinerary delivery became **My trips**: import a trip file that a travel agent, friend or family member sends (paste, choose a file, or open a shared file or `travelbuddy://trip?code=` link). No signature is needed any more. It is a plain JSON trip file (see `docs/TRIPS.md` and `docs/trip-example.json`); old `XPT1-` files still open. Imported items go to Plan with reminders, the hotel is saved as a place, and there are call and directions buttons.
- The driver card became the **Pickup name card**: a big card to hold up at the airport, with landscape mode, full brightness and keep-screen-on while it is open.
- The trip planner and its curated plans, Notes, ledgers, Nearby, Money, Translate and all other normal features are unchanged. The footer is a small compass symbol with "Made with love from India".

## Content rewritten
All 63 destination descriptions, taglines and long descriptions were rewritten in original words, with a general-guide note on the pages. Thirteen photos that came from the partner's own website were removed (those places show a gradient card with the compass symbol). The 50 remaining photos are from Unsplash. See `docs/CREDITS.md`.

## The partner edition
Everything that was specific to the former partner company is preserved, untouched, on the git branch `xplore-edition`.
