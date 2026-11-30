# Country guide: sources (checked 2026-12-01)

The Explore > Guide > Country guide ships inside the app (logic/CountryGuide.kt). A section is shown only when it has data; otherwise it is hidden.

## Reused, already in the app
- At a glance: Essentials (plugs, voltage, driving side, dialling, tipping; see Intel/Essentials checks), currency (CurrencyLogic).
- Time zone: IANA zone of the capital, only for countries with ONE time zone (in, th, jp, vn, sg, kr, my, ph, hk, tw, cn, lk, pk, bd, ae, sa, tr, gb, ie, fr, de, it, nl, ch, gr, eg, ke). Offset is computed on the phone from the system tz database. Countries with several zones (us, ca, au, br, ru, mx, es, pt...) show no time zone line.
- Emergency numbers: EmergencyData (cross-checked 2026-11-25, see Intel.CHECKED_ON).

## Written tips: Wikivoyage, pages read 2026-12-01 (community source, not official)
Each bullet is a paraphrase of what the country's page says in its Respect / Get around / Eat / Stay safe sections (plus scam notes in Buy/Stay safe).
- Japan: https://en.wikivoyage.org/wiki/Japan - customs (shoes, chopsticks, tipping, chefs), transport (trains, IC card, Rail Pass, Shinkansen reservation), food (sashimi/crab Hokkaido, okonomiyaki/takoyaki Osaka), safety (carry passport, drug laws and medicines, earthquake advice), scams (fake monks, backstreet bars in Roppongi/Kabukicho).
- Thailand: https://en.wikivoyage.org/wiki/Thailand - customs (Royal Family, monks, appearance, tipping), transport (domestic flights, buses, trains), food (sharing, dishes, fish sauce for vegetarians), Tourist Police 1155, scams (closed-site, tuk-tuk, gem scam, airport tours/duty-free receipts, rental deposit).
- India: https://en.wikivoyage.org/wiki/India - customs (shoes, right hand, heads and feet, contact between sexes), food (thali, southern meals, dhaba hygiene), safety (petty crime, advisory regions, money belt), scams (temple donations, "friend's shop", taxi fare).
- France: https://en.wikivoyage.org/wiki/France - customs (bonjour, Monsieur/Madame, vous, quiet voices, sensitive topics), transport (tolls, manual cars, town centres), food (regional classics, bouillabaisse price, tourist areas), safety (pickpockets, carry ID, protests).
- Italy: https://en.wikivoyage.org/wiki/Italy - transport only (ticket validation, ZTL fines, snow chains 15 Nov-15 Apr, buy local tickets first).
- Spain: https://en.wikivoyage.org/wiki/Spain - transport only (Renfe advance booking, buses, tolls, taxi language).
Not extracted (page text cut off before them): Respect/Eat/Stay safe of Italy and Spain, Respect and Get around of Japan/Thailand/India beyond the above. Those rows stay hidden. Only parts of long pages were read; anything not listed above is not claimed.
Dropped on purpose: the Thailand "one-year mourning period" note (dated, may be over).

## Links (checked to open, HTTP 200, 2026-12-01)
- UK government travel advice: https://www.gov.uk/foreign-travel-advice/{japan,thailand,india,france,italy,spain}. Entry requirements are on /entry-requirements under each.
- Generic: Intel.officialLinks (UK FCDO, US State Department, WHO).

## Visa and entry
No rules are listed. The row says to check the official embassy or government site, and links to the UK government entry-requirements page for the six countries above.

## Not verified / not included
Everything else (food, scams, customs, transport tips for the other ~31 countries) is not shown. Add a country only after reading its source and recording it here.
