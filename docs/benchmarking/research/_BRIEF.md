# Research brief for competitor fact-gathering (shared by all research agents)

Context: Travel Buddy is a privacy-first, offline-first Android/iOS travel companion (no accounts, no ads, no analytics, no backend). Today is 2026-12-30. We are benchmarking it against competitors. You are a read-only researcher: use WebSearch and WebFetch only. Do not modify anything except the one output file named in your task.

## Rules (strict)
1. **Never invent anything.** Prices, ratings, download counts, features, review complaints, performance numbers: only write what you actually found in a page you fetched or a search result you read. If you could not verify it, write `NOT VERIFIED`.
2. Every fact gets a source: URL plus the publication/last-updated date shown on the page (or `date not shown`) plus the date you read it (2026-12-30). Put sources next to the fact, in brackets.
3. Label how each item was obtained: `DOC` (official site/store listing/documentation), `REVIEW` (public user reviews or independent review), `OSS` (open-source repository), `UNVERIFIED`. You cannot test the apps hands-on; do not claim you did.
4. Check each app is still available and relevant (store listing alive, recent update). If discontinued or acquired/merged, say so with the source and name the current replacement.
5. Ratings and install counts: copy exactly as shown plus the date and store; they are a snapshot, not a truth. Review complaints: report only themes you saw in the reviews you actually read, with an approximate count of how many reviews you read, and never present a small sample as representative of the whole market.
6. Do not copy marketing text verbatim beyond short quotes (under 15 words); do not save competitor images; link to store screenshot pages instead.
7. Be efficient: prefer the official site, the Google Play listing (play.google.com/store/apps/details?id=...), the App Store listing (apps.apple.com), the privacy-policy or data-safety section, release notes/changelog, and one or two independent reviews. Do not spend effort on apps outside your list except to name notable emerging alternatives.

## Record per app (use exactly this structure, one block per app)
```
### <App name>
- Category / what it is (1 line)
- Status: available? platforms; last update seen; developer; (source)
- Business model: free / freemium / paid / subscription; price points seen with currency and date (source) — or NOT VERIFIED
- Account required? (source)
- Ads / tracking: from the store data-safety/privacy label or privacy policy (source)
- Offline: what works offline, what needs internet, offline maps/language packs and whether paid (source)
- Key features relevant to a traveller (bullet list, each short)
- Strengths (design/usability/functionality) — only if supported by a source
- Weaknesses / recurring complaints (state number of reviews read and where) 
- Design traits (layout, navigation pattern, colour/typography feel, notable UI ideas) — from official screenshots/docs; give the page URL
- Store snapshot: rating, rating count, installs/downloads as displayed, date, store (source)
- Confidence: HIGH / MEDIUM / LOW and why
```
End the file with a section `## Not verified / gaps` and `## Emerging or notable alternatives found` (names + one line + source).

Write the output file with proper markdown. Return to the caller a SHORT summary (under 200 words): number of apps covered, which are discontinued/changed, and the biggest gaps. The details live in the file.
