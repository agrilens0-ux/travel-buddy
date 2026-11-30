# Places filter tags: where each tag comes from

Pure rules live in `logic/Destinations.kt` (see the comment above `TAGS_ASSET`) and are tested in `DestinationsTest`. Golden examples for the iPhone: `docs/ios/destinations-vectors.json` keys `filterTags` and `filterCombos`.

| Filter | Source |
|---|---|
| Travel type: Family, Couple | moods `family`, `romance` in destinations.json. Solo and Business are not offered: no data supports them. |
| Budget: Budget, Mid-range, Luxury | words at the start of `guide.budget` (the verified plain-words band). Places without a guide have no band and do not match. |
| Duration: Weekend, 3-5 days, 7-10 days | the first "N days" or "N to M days" in `guide.bestDays`; a bucket matches when the range overlaps it (1-3, 3-5, 7-10). |
| Experience: Culture | mood `culture`. |
| Experience: Nature | mood `wild`, or tag `nature`. |
| Experience: Adventure, Beaches, Shopping | `assets/destinations/destination-tags.json`: a short list written by reading each place's own tagline, description and highlights. Added only where the text names the thing as a main draw (beaches/reef, souqs/bazaars/night markets/shopping streets, trekking and mountain sports). Keyword scans were tried first and rejected: they matched "lagoon" for Venice and the Blue Lagoon, "swim" for the Alps, "market" for Christmas markets. |
| Season | `months` (best months). |
| Destination | `isIndia`, continent table, country code. |
| Visa | not offered, see visa.md. |

Limits: moods were written loosely (about half the places have "romance"), so Couple is broad. 50 of 102 places have no trip guide yet, so Budget and Duration only cover the 52 with a guide.
