# 04. Global competitor scorecard (provisional)

## Honest limitation (read first)
The brief's weighted framework needs hands-on or measured evidence for every category and every competitor. **That evidence does not exist yet**: no competitor was installed, no competitor startup, battery or accessibility measurement exists, and no user test was run. Scoring all competitors 0 to 10 in all ten categories would be invention. So this file gives:
1. A **self-assessment of Travel Buddy** with confidence levels (clearly labelled self-assessment).
2. An **evidence table for the competitor attributes that are documented** (offline, account, ads, price, platforms), without a fake overall score.
3. A plan to turn this into a true ranking.

## 1. Travel Buddy weighted self-assessment
Scores 0 to 10 per category. Basis: our own measurements, code, screenshots and the evidence files. Weighted total is **not comparable to any competitor**.

| Category | Weight | Score | Weighted | Evidence coverage | Confidence | Why |
|---|---|---|---|---|---|---|
| Premium visual design and consistency | 15% | 7.0 | 1.05 | screenshots of 54 screens, both themes | LOW to MEDIUM (self-scored, no outside rater) | Own screen scorecard averages 71 of 100 after round 1; distinctive identity; list pages plain |
| Simplicity and ease of use | 15% | 6.5 | 0.975 | structure counts, no user test | LOW | 4 tabs, 5-tap expense; 14 pages behind a link, hidden settlements |
| Feature accessibility and navigation efficiency | 10% | 6.5 | 0.65 | 30 tasks COUNTED | MEDIUM | Core 1 to 2 taps; search misses 12 pages |
| Functionality and completeness | 15% | 7.5 | 1.125 | code and screenshots of 141 capabilities | MEDIUM | Broad; gaps: booking import, public transport, offline routing of new routes, flight tracking, localisation |
| Offline capability | 10% | 8.5 | 0.85 | design, partial emulator tests | MEDIUM (never real-phone) | Whole app offline by design; routing gap |
| Privacy and security | 10% | 9.0 | 0.90 | code, dependency audit | MEDIUM (no independent audit, no traffic capture) | No account, ads, trackers; encrypted; consent steps |
| Performance and reliability | 10% | 6.0 | 0.60 | emulator only | LOW (mostly unmeasured; unknown is not failure) | 1,296 tests pass; startup acceptable on emulator; battery, jank, low-end unknown |
| Innovation and differentiation | 5% | 8.0 | 0.40 | feature search across reviewed apps | MEDIUM-LOW | Take me back offline, Show this to a local, readiness, contextual line, whole-app offline |
| Universal accessibility | 5% | 5.5 | 0.275 | 200% text, contrast, targets; no TalkBack | LOW | Unknown screen-reader quality |
| Cost and cross-platform availability | 5% | 6.5 | 0.325 | store facts | MEDIUM | Free, no account; iPhone behind Android; no web or tablet testing |
| **Total** | 100% | | **7.15 / 10 (71.5 / 100)** | | **LOW to MEDIUM overall** | Self-assessment, not a ranking |

## 2. Competitor attributes that are documented (no overall score)
| App | Price | Account | Ads / trackers | Offline strengths (documented) | Platforms (found) | Evidence quality |
|---|---|---|---|---|---|---|
| Google Translate | Free | not required for translation (NOT VERIFIED officially) | 0 trackers (third-party scan) | Free offline packs; camera and conversation offline unclear | iOS and Android | MEDIUM |
| Google Maps | Free | optional | 1 tracker | Offline nav only inside a saved map; no walking or transit offline | both | MEDIUM |
| Organic Maps / CoMaps | Free | No | No ads; 0 trackers | Full offline routing | both | MEDIUM |
| OsmAnd | One region free; paid for more | NOT VERIFIED | NOT VERIFIED | Full offline routing; large files | both | MEDIUM |
| TripIt | Free + about $49/yr | Yes | 6 trackers | Itinerary viewable offline | both | MEDIUM |
| Wanderlog | Free + Pro | NOT VERIFIED | 12 trackers | Contradictory | both | LOW |
| Splitwise | Free (4 entries a day) + Pro about $40/yr | Yes | ads; 2 trackers | Offline entry | both | MEDIUM |
| TravelSpend | Free + Premium | NOT VERIFIED | NOT VERIFIED | Offline entry | both | LOW |
| Flighty | $59.99/yr (store); site conflicts | likely yes | NOT VERIFIED | not documented | Apple only | MEDIUM |

## 3. Provisional ranking
A ranking of overall quality **cannot be given**. What can be said from evidence, by sub-domain:
- **Privacy and cost (documented attributes):** Organic Maps and Google Translate offline are the nearest peers; Travel Buddy matches them on accounts, ads and trackers and exceeds them in scope (money, documents, safety in one app).
- **Offline routing:** Organic Maps and OsmAnd lead; Travel Buddy trails.
- **Planning depth and import:** TripIt and Wanderlog lead; Travel Buddy trails.
- **Group expenses with remote sync:** Splitwise and Tricount lead; Travel Buddy is private but local-only.
- **Emergency and local-help cards:** no reviewed app documents an equivalent of Travel Buddy's emergency and Show this to a local features (sample-limited, so not a uniqueness claim).

## 4. How to produce a defensible ranking
Run the real-phone and competitor test plan (docs 09 and 15): time 30 tasks in 6 apps (3 testers each), measure startup, memory and battery on one phone, score visuals with 3 blind raters from matched screenshots, then fill each category with measured values and recompute. Until then no competitor should be named inferior or superior overall.
