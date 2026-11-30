# Visa filters: decision (2026-12-01)

Decision: NO visa filter and NO visa facts are shipped. The Places page shows only "Visa rules: check the official embassy site" (opens a web search for the official embassy visa page of the country; on a place page it names the country).

Why a dataset was not built:

- The only free, citable, licence-compatible source for Indian passport holders is Wikipedia "Visa requirements for Indian citizens" (https://en.wikipedia.org/wiki/Visa_requirements_for_Indian_citizens, CC BY-SA 4.0, revision 1388109727 when read). It is a volunteer-edited secondary source with no per-row "checked" date. The page itself lists many 2025-2026 changes (for example Thailand's visa-free stay dropping from 60 to 30 days from 15 Sep 2026, Schengen and Spain transit changes in 2026), which shows how fast rows go stale.
- The fetch tool returned only a summary of a 229,000-character page and left out rows for countries we need (Switzerland, Spain, Vietnam, Sri Lanka, Thailand, Taiwan, Portugal, Turkey, UAE, Singapore). Rows could not be read and checked one by one, and an unread row must not be shipped as a verified fact.
- Official sources (each foreign ministry, immigration site, IATA Timatic) are per country, often not machine-readable, partly paid (Timatic), and cannot be checked offline in this task for 50+ countries.
- A wrong "Visa-free" can get a traveller refused at boarding. The owner brief says never to present unverified visa facts.

What is shown instead: one line and link, no filter, no per-country claim. The traveller's nationality is not asked (nothing would use it).

If this is revisited: build `assets/destinations/visa-in.json` as `{country code: {category, stay, source url, checked date}}`, one official page per row, show "Visa for Indian passport: X (source, date). Rules change: check the embassy site", and add the Visa group to the Filter sheet. Every row needs a fresh check on the day it is shipped and a re-check on each release.
