# Brief 2: real user-review sampling and gap filling

Read `_BRIEF.md` in this folder first; all its rules apply (never invent, cite every fact with URL, publication date and read date 2026-12-30, label DOC / REVIEW / OSS / UNVERIFIED, read-only web research, write only your one output file).

## Why this second wave
The first research wave could not read Google Play pages and read almost no user reviews. Your job is to fill that gap with real, countable samples.

## Method for reviews (use exactly)
1. Apple publishes customer reviews as JSON. For each app, find its numeric App Store id (from the apps.apple.com URL, `.../id123456789`), then fetch
   `https://itunes.apple.com/us/rss/customerreviews/page=1/id=<ID>/sortby=mostrecent/json`
   and pages 2 to 3 if available (each page is up to 50 reviews). Try also `sortby=mostHelpful`. If the JSON feed fails, try `https://itunes.apple.com/rss/customerreviews/id=<ID>/sortby=mostrecent/xml`. Read the review title, text, star rating and date from the feed itself.
2. If you can also reach Trustpilot, Reddit (use old.reddit.com search pages), or an independent review site, read a few; label each source.
3. For each app record: how many reviews you actually read (exact number), their date range, the star distribution of that sample, and the recurring complaint and praise themes with a count per theme (for example "ads: 6 of 87 reviews"). Include 2 to 4 short verbatim quotes (each under 20 words) with date and star rating as evidence.
4. Use these theme labels so results can be combined: ADS, SUBSCRIPTION/PRICE, ACCOUNT REQUIRED, NAVIGATION/CONFUSING, CLUTTERED/UGLY/OUTDATED, HIDDEN FEATURES, TOO MANY STEPS, OFFLINE FAILS, BATTERY, SLOW/CRASHES, INACCURATE, TRANSLATION QUALITY, DATA LOSS/SYNC, PERMISSIONS, PRIVACY, PRAISE: DESIGN, PRAISE: SIMPLE, PRAISE: OFFLINE, PRAISE: FREE, OTHER.
5. State plainly that the sample is not representative of the whole market; US storefront only.

## Output
A markdown file with: one block per app (the facts above), then a combined table of theme counts across apps, then `## Limits` (what could not be read, failed fetches).
Return under 150 words: apps covered, total reviews read, failures.
