# D. Travel finance and expense apps

Researcher: read-only web research, read on 2026-12-30. No app was tested hands-on. Label key: DOC (official site/store/help), REVIEW (user or independent review), OSS (repository), UNVERIFIED.
Important method note: Google Play pages could not be read (404 or truncated by the fetch tool), so **no Google Play rating/install numbers were obtained for any app**. Store snapshots below are from the Apple App Store. App Store pages show "Dec NN" without a year; because the read date is 2026-12-30 these are presumed to be December 2026 but the year is `not shown`.

## Cross-app comparison (quick view)

| App | Account | Offline entry | Multi-currency | Budget | Group split | Export | Free limits / price |
|---|---|---|---|---|---|---|---|
| TravelSpend | NOT VERIFIED (reviews mention email accounts) | Yes (DOC) | Yes, auto-convert to home currency (DOC) | Yes (DOC) | Yes (DOC) | CSV (DOC, App Store) | Free + Premium $4.99 / $24.99 / lifetime $59.99 (price periods not shown) |
| Splitwise | Yes (cloud accounts; login described) | Offline entry (DOC) | Currency conversion is Pro (DOC/REVIEW) | No | Yes (core) | CSV (DOC); JSON backup Pro | Free with daily entry cap + ads; Pro ~$4.99/mo, $39.99/yr |
| Tricount | Not required to try (DOC) | Yes (DOC) | Yes (DOC) | Not found | Yes (core) | Removed in new app (DOC help center) | Free, "no ads, no limits" (vendor claim) |
| Settle Up | Not required for group members via web link (DOC) | Yes (DOC) | Yes, real-time rates (DOC) | Not found | Yes (core) | CSV free; Excel Premium (DOC) | Free with ads; Premium $3.99/mo, $19.99/yr, group passes |
| XE Currency | NOT VERIFIED for converter | Last-fetched rates work offline (DOC blog, REVIEW) | Converter only | No | No | No | Free (App Store) |
| Wise | Yes (bank-style account, KYC) | NOT VERIFIED | 40 currencies held, 160+ countries card (DOC) | No | No | Not travel-relevant | Free app, per-transaction fees |

## Apps

### TravelSpend
- Category / what it is: Travel budget and expense tracker with multi-currency entry, budgets, charts and group splitting.
- Status: Available on iOS and Android per developer site; App Store version 2.14.1, "Dec 22" (year not shown); developer Ori App Studio GmbH; requires iOS 16.4+, 225.3 MB. [DOC https://apps.apple.com/us/app/id1434284824 , date not shown, read 2026-12-30] [DOC https://www.travelspend.app/ , footer (c) 2026, read 2026-12-30]. Android Play listing not verified (could not be fetched).
- Business model: Freemium. In-app purchases listed: Premium $24.99 (5 listings), Premium $4.99 (3 listings), Lifetime Premium Access $59.99 (2 listings); billing periods not shown; USD, US storefront. [DOC App Store link above, read 2026-12-30]. Developer site says free to download and use, extras unlocked by Premium, no prices on that page [DOC https://www.travelspend.app/]. Which features are gated: NOT VERIFIED.
- Account required? NOT VERIFIED from official pages. Reviews mention "email-based accounts" that could not log back in after a phone upgrade, so accounts exist at least for sync/sharing. [REVIEW App Store, 1 review]
- Ads / tracking: App Store privacy label (developer-provided): linked to you: purchases, financial info, precise and coarse location, name and email, photos/videos, user ID, usage data, diagnostics; not linked: device ID (used for advertising and analytics), audio data. [DOC App Store link above]
- Offline: Expense entry works offline ("online or offline"). Sync and sharing need connectivity. [DOC https://www.travelspend.app/ ; DOC App Store]
- Key features relevant to a traveller:
  - Quick expense entry; multi-currency entry converted to home currency automatically
  - Trip budget with "what's left" and total spent vs budget on trip overview
  - Charts by day, category, country
  - Group splitting with who-owes-whom; real-time sync/sharing
  - CSV export; photos; multi-day entries
  - Automatic import of Apple Pay payments (iOS); Siri expense entry on iOS 18 per search snippet [DOC site; search result snippet]
- Strengths: Broad traveller-specific feature set (budget, per-country charts, home-currency conversion) in one app [DOC]. High rating (see snapshot).
- Weaknesses / recurring complaints (4 App Store reviews read on the listing, dates 2022 to 2025; small sample): crashes after update on iOS 26.1 with slow support; email-account login failure and lost trip history after device change; subscription cost; request for a quick-add option; location-based currency failed on a cruise ship. One reviewer praised the lifetime purchase. [REVIEW https://apps.apple.com/us/app/id1434284824]
- Design traits: NOT VERIFIED (screenshots not viewed). Screenshots at the App Store page above.
- Store snapshot: 4.8 / 5, 2.1K ratings, App Store US, read 2026-12-30. Installs: NOT VERIFIED.
- Confidence: MEDIUM. Official App Store and site read; Google Play and the free vs Premium split not verified.

### Splitwise
- Category / what it is: Group and friend shared-expense tracker with debt simplification.
- Status: Available. App Store version 26.12.2 released "Dec 20" (year not shown); developer Splitwise, Inc.; iOS 16+; 70.8 MB. [DOC https://apps.apple.com/us/app/splitwise/id458023433 , read 2026-12-30]
- Business model: Freemium with Splitwise Pro. App Store lists IAP price points $2.99, $3.99, $4.99 (monthly range) and $29.99, $39.99 (yearly range); not mapped to plans on the page [DOC App Store]. A blog dated 2026-08-06 says typical US offer is ~$4.99/month or ~$39.99/year, no price published on Splitwise's site, depends on country and sign-up date [REVIEW https://getfinny.app/blog/splitwise-pricing-2026 , 2026-08-06]. Another source says $49.99/year as of Feb 2026 [REVIEW search snippet, activepieces.com; UNVERIFIED].
- Free vs paid limits:
  - Free: daily cap on new expenses. Exact number is unpublished; sources say roughly 3 to 5 per day across all groups [REVIEW getfinny above; moneycrashers.com says 4 per day via search snippet, page itself returned 403]. After hitting it, entries are blocked until next day or upgrade. Reviewers also mention a 10-second wait and interstitial ads [REVIEW search results, App Store and Trustpilot snippets].
  - Free keeps: unlimited groups/friends, equal/percentage/shares/exact splits, debt simplification, settle records, comments [REVIEW getfinny].
  - Pro unlocks (App Store description): cloud receipt storage, receipt OCR and itemizing, JSON backups, currency conversion, spending-by-category charts, full expense search [DOC App Store]. Getfinny additionally lists no daily cap, ad-free, US card import, custom default splits [REVIEW].
- Account required? Yes in practice: cloud backup so members "log in" to view balances, contact info and user ID collected [DOC App Store]. Explicit "account required" statement: NOT VERIFIED.
- Ads / tracking: App Store label (developer-provided): no "used to track you"; linked to you: coarse location, contact info, user content, identifiers, usage data, diagnostics; purposes analytics and app functionality [DOC App Store]. Ads shown to free users [REVIEW getfinny].
- Offline: Description says "offline entry" [DOC App Store]. Details (sync conflicts) NOT VERIFIED.
- Key features relevant to a traveller:
  - Multiple payers, unequal splits by percent, shares, exact amounts, recurring bills
  - Simplified repayment plan; cash settle records; Venmo/PayPal (US), Paytm (India) integrations
  - CSV export (listed in description); categories; comments
  - Currency conversion is Pro, which matters for travel
  - Expense entry fields: NOT VERIFIED (no hands-on)
- Strengths: Mature, very widely known group-splitting model with flexible split types [DOC].
- Weaknesses / recurring complaints: Daily cap and ad/wait paywall dominate. Read about 10 snippets from Trustpilot (several locales), App Store reviews and aggregator posts via search; themes: cap "useless" free version, limit introduced without notice, features once free now Pro, account deletion and renewal handling (few reviews). A competitor blog claims 1.8/5 on Trustpilot with 65% one-star (March 2026); that source sells an alternative, UNVERIFIED. [REVIEW https://au.trustpilot.com/review/splitwise.com and others, snippets only]
- Design traits: NOT VERIFIED.
- Store snapshot: 4.0 / 5, ~31K ratings, App Store US, #109 in Finance, read 2026-12-30. Play Store: NOT VERIFIED.
- Confidence: MEDIUM-HIGH for pricing range and features; the exact daily cap is LOW (not officially published).

### Tricount
- Category / what it is: Group expense splitter, now owned by bunq.
- Status: Available. App Store "tricount: Split & Settle Bills", Tricount SA, version 14.8.0 "Dec 18" (year not shown), 339.7 MB, iOS 16+. [DOC https://apps.apple.com/us/app/tricount/id349866256 , read 2026-12-30]. Acquired by bunq in May 2022, terms undisclosed; bunq said the deal brought 5.4 million users [REVIEW/news https://techcrunch.com/2022/05/03/bunq-to-acquire-group-expenses-app-tricount , 2022-05-03; search snippet]. Android availability: tricount.com says iOS and Android [DOC https://www.tricount.com/].
- Business model: Free. App Store says no subscription, hidden fees, or limit on tricounts or expenses; site says "no ads or limits on expense tracking". Old paid Premium was discontinued with the new app; former Premium members were offered 6 months bunq Pro worth EUR 59.94 [DOC https://help.tricount.com/articles/what-happened-with-tricount-premium , fetched page showed 2026-12-29; compensation detail from search snippet]. Optional linked bunq Card has separate fees (bunq Core EUR 3.99/month) [DOC tricount.com].
- Account required? "Try tricount without signing up" [DOC https://www.tricount.com/]. Whether an account is needed long term: NOT VERIFIED. Tricount can be joined by link per a third-party listing [UNVERIFIED].
- Ads / tracking: App Store label (developer-provided): used to track you: identifiers; linked to you: contact info, identifiers, crash data, for analytics, advertising/marketing, personalization, app functionality; not linked: user content, performance data. [DOC App Store]. Note that this conflicts with "no ads" only in that the label lists advertising/marketing purposes; no ads are shown per vendor.
- Offline: Site comparison table says offline "Available" [DOC tricount.com]; App Store mentions expense photos "with tracking that works offline" [DOC].
- Key features relevant to a traveller:
  - Uneven splits with built-in calculator; multiple currencies with conversion
  - Payment requests; import recent bunq payments; import Splitwise groups
  - Personal and group totals/insights per site
  - Export: CSV and PDF export were discontinued in the new app; Statistics and custom splits "planned for a future update" [DOC help center]. App Store reviewer (08/21/2025) calls lack of export or summary a dealbreaker; developer reply said support can export on request (via search snippet) [REVIEW]
- Strengths: Genuinely free with no entry cap, per vendor; easy join; strong App Store rating [DOC].
- Weaknesses (3 App Store reviews read on the listing, 2021 to 2025): lost a week of trip data after an update (developer said data was not uploaded to servers); no export or summary view; no search. [REVIEW App Store link above]
- Design traits: NOT VERIFIED.
- Store snapshot: 4.9 / 5, ~8K ratings, App Store US, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: MEDIUM. Official pages read; Premium end date and Android store data not obtained.

### Settle Up
- Category / what it is: Group expense splitter (Step Up Labs), strong on travel and multi-currency.
- Status: Available. App Store version 4.1.1 "Dec 14" (year not shown), Step Up Labs, Inc., iOS 17.4+, 108.2 MB, also macOS and visionOS [DOC https://apps.apple.com/app/id737534985 , read 2026-12-30]. Note: a separate app "Settle Up - Expense Split" by rshankar.com exists; not this one [search result].
- Business model: Free with ads and in-app purchases (USD, US storefront): Monthly Premium $3.99; Yearly Premium $19.99; Group Premium 1 week $5.99, 2 weeks $9.99, 1 month $14.99, 2 months $29.99, 1 year $39.99; Lifetime Group Premium $149.99 [DOC App Store]. Premium: ad-free, receipt photos, recurring/future expenses, custom categories, Excel export, statistics [DOC].
- Account required? Group members can use a browser group link without installing the app [DOC App Store]. Whether the app needs an account: privacy label collects email and name, so sign-in is likely; NOT VERIFIED.
- Ads / tracking: label (developer-provided): used to track you: identifiers; linked: email, name, user ID for third-party advertising, developer marketing, analytics, app functionality; not linked: device ID, usage data, diagnostics. "Contains advertising". [DOC App Store]
- Offline: "Offline use with sync when back online" [DOC App Store].
- Key features relevant to a traveller:
  - Even or weighted shares; multiple payers per item
  - Fewest-transfer settlement calculation
  - Multi-currency with real-time exchange rates
  - Invite by link or QR; reminders; CSV export free, Excel in Premium
- Strengths: Reviewers praise weighted contributions and multi-currency on trips, quick entry and free export [REVIEW 2 of 4 shown reviews, App Store].
- Weaknesses (4 App Store reviews read): interface looks dated; requests for fixed amounts, adjustments, paying groups. Small sample. [REVIEW App Store link]
- Design traits: NOT VERIFIED.
- Store snapshot: 4.8 / 5, 1.8K ratings, App Store, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: MEDIUM-HIGH.

### XE Currency
- Category / what it is: Currency converter with rate alerts and an international money-transfer service.
- Status: Available. App Store title "XE Money Transfer & Currency", XE.com Inc., version 8.0.27 "6d ago" (exact date not shown; 8.0.25 dated Dec 17). [DOC https://apps.apple.com/us/app/xe-currency-converter-transfers/id315241195 , read 2026-12-30]. Note the app is now framed around money transfer, not only conversion.
- Business model: Free. No IAP listed on the page. Transfers earn XE revenue via transfer margin: NOT VERIFIED. [DOC App Store]
- Account required? Transfers obviously need an account; for the converter alone: NOT VERIFIED.
- Ads / tracking: label (developer-provided): used to track you: identifiers, usage data; linked: coarse location, contact info, payment info, user content, identifiers, usage; not linked: usage data, diagnostics. [DOC App Store]
- Offline: XE's blog says the rate calculator works when disconnected using the last rates [DOC https://www.xe.com/blog/xe-news/xe-mobile-app-origin-story-foreign-exchange-superhero/ , date not shown]. A 2015 review says it uses last rates offline and needs internet once to load rates [REVIEW https://www.ghacks.net/2015/10/29/convert-currency-without-internet-with-xe-currency-for-android/ , 2015-10-29]. One App Store review says iOS offline data stopped showing [REVIEW search snippet, 1 review; unconfirmed]. Alerts offline: NOT VERIFIED.
- Key features relevant to a traveller:
  - Rate alerts (monitor up to 10 currencies per search snippet); 130+ currencies and 190+ transfer countries (DOC)
  - Multi-currency list conversion
- Strengths: Very large user base; trusted rate source reputation (rating count only) [DOC].
- Weaknesses: Reviews on page report slow transfers and weak support (transfer product, not converter) [REVIEW App Store, count not specified].
- Design traits: NOT VERIFIED.
- Store snapshot: 4.8 / 5, 133K ratings, App Store US, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: MEDIUM. Converter-specific current behaviour not confirmed.

### Wise (travel / multi-currency account and app)
- Category / what it is: Multi-currency account and debit card with a transfer app; relevant to travel for card spending and holding currencies.
- Status: Available. App Store "Wise: Global Money Transfer", Wise Payments Ltd, version 9.148.2 (released "1 day before capture", exact date not shown; 9.148 dated Dec 21), iOS 17+, 623.3 MB. [DOC https://apps.apple.com/us/app/wise-international-money-app/id612261027 , read 2026-12-30]
- Business model: Free app; money is made on per-transaction fees (transfers, conversion, ATM beyond allowance). Specific card/account fees by country: NOT VERIFIED from official pages (Wise page 404). Search results report that from May 2026 Wise changed ATM rules to a single monthly free allowance (EUR 250, GBP 200, USD 200 in some regions; Singapore S$100 then 1.75%), and removed the fixed EUR 0.50 fee; some pages still show the older structure; allowance depends on where your card was issued [REVIEW search snippets, e.g. https://wise.com/help/articles/2935769 and finder.com.au; UNVERIFIED because pages not fetched].
- Account required? Yes (financial account; identity verification is standard for such accounts). Page statement: NOT VERIFIED.
- Ads / tracking: label (developer-provided): used to track you: location, identifiers, other data; linked: purchases, financial info, location, contact info, contacts, user content, search history, identifiers, usage data, diagnostics, other data. [DOC App Store]
- Offline: NOT VERIFIED.
- Key features relevant to a traveller:
  - Multi-Currency Card for spending or cash in 160+ countries; hold and convert 40 currencies; rate alerts
  - Mid-market exchange rate with stated fee; local account details
  - Spending-tracking features inside the app: NOT VERIFIED
- Strengths: Transparent fee model claim; wide currency coverage [DOC App Store].
- Weaknesses: Reviews not read in detail; ATM allowance reported as modest by reviewers (UK review via snippet) [REVIEW].
- Design traits: NOT VERIFIED.
- Store snapshot: 4.6 / 5, 117K ratings, App Store US, read 2026-12-30. Play: NOT VERIFIED.
- Confidence: LOW-MEDIUM. Only the store listing was read; fee specifics unverified.

## Observations for Travel Buddy (facts only, from above)
- Expense entry speed: only one source asks for faster entry (a TravelSpend reviewer wanting "quick-add"); no app's field count was verified.
- Pay-walls cluster around: Splitwise daily cap and currency conversion, Settle Up ads/Excel/receipts/recurring, TravelSpend premium tiers. Tricount is the only one of the group splitters claiming no limits.
- Account dependence is a recurring pain point: TravelSpend account/device-change complaint, Tricount lost-data complaint.
- Export is a gap in Tricount's new app (CSV/PDF removed), present as CSV in TravelSpend, Settle Up, Splitwise.

## Not verified / gaps
- All Google Play data (ratings, installs, data safety) for all six apps: Play pages returned 404 or truncated content.
- Exact Splitwise daily cap (unpublished; 3 to 5 per sources), and Splitwise official pricing page not fetched.
- Moneycrashers Splitwise review returned 403; only its search snippet was read.
- Tricount Premium discontinuation date; current account requirement; Android listing; whether any budget feature exists.
- TravelSpend free vs Premium feature split, account requirement, Android listing.
- Settle Up account requirement; Android data.
- XE offline behaviour on current iOS; whether alerts require connectivity.
- Wise official fee pages (404), offline behaviour, in-app spending analytics.
- No design analysis from screenshots for any app; entry-form field counts not verified.
- App Store dates lack year.

## Emerging or notable alternatives found
- **Spliit**: free, open-source (MIT) Splitwise alternative, PWA, self-hostable via Docker/Vercel, receipt scanning, categories, search; ~3.2k stars. Account requirement not stated (likely none, inference). [OSS https://github.com/spliit-app/spliit , date not shown, read 2026-12-30]
- **Nextcloud Cospend**: AGPL-3.0 shared budget manager for Nextcloud, multi-currency, settlement plan, recurring bills, CSV import/export; Android client Cowspent on F-Droid, MoneyBuster listed unmaintained; requires a Nextcloud server; 333 stars. [OSS https://github.com/julien-nc/cospend-nc , date not shown, read 2026-12-30]
- **Wanderlog (budget/expense splitting inside itinerary)**: free tier reportedly includes budgeting and splitting; offline is a Pro feature at about $39.99/year; details come from third-party pages, not official. [REVIEW https://localsinsider.com/apps/wanderlog-review-free-offer-collaborative-travel-planning-done-right/ , date not shown; aggregator snippets; UNVERIFIED]
- **Trail Wallet**: classic travel budget app; status unclear. A review site carries a Nov 2023 note reportedly announcing its end; aggregators show last update 2019 or 2021; another 2025 article still describes it as current. Treat as likely discontinued, UNVERIFIED. [REVIEW https://toomanyadapters.com/review-trail-wallet-app-ios/ ; https://www.thetraveler.org/is-trail-wallet-the-best-travel-budget-app-a-full-review/ (updated 2025-02-24)]
- Also seen in search (not investigated): Trexpense, NomadWallet, TripTender (described as offline, no account per a search summary, UNVERIFIED).
