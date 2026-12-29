# 09. Product roadmap (proposal for the owner to review; nothing is approved or built)

## Principles
1. **Reliability before novelty.** The audit (`docs/audit/`) found no critical code defect left that is not already fixed or waiting on the owner, but nothing has run on a real phone. Real-phone testing and the Google Play blockers come before any big new feature.
2. **Improve what exists before adding screens.** Every item below says where it lives. The four-tab layout stays. Most additions are a Home card, a row in "Ready to go?", a Show-to-a-local category, an assistant request, or a Menu page.
3. **Content is a cost.** Country facts, scams and phrases go stale or can be wrong. Every content line carries a source and a "last reviewed" date and links to the official page. The app never presents unverified safety or entry information as authoritative.
4. **Nothing breaks the promises:** no accounts, no ads, no server, no automatic SMS, no background location tracking, nothing sent without a button press.
5. **Shared contracts:** Android and iPhone test vectors change together. Each shared-logic item below lists the iPhone work.

## Phase 0: before any new feature (already in progress)
| Item | Status | Needs |
|---|---|---|
| Real-phone test round (`docs/TESTER-GUIDE.md`, `docs/audit/09-REAL-DEVICE-TEST-PLAN.md`) | Not started | 3 to 5 testers, 1 cheap phone |
| Approve and publish the privacy text (`docs/PRIVACY-POLICY-DRAFT.md`) | Draft ready | Owner and a lawyer |
| Play steps: signing key, foreground-service declarations and demo videos, store listing, 12-tester closed test if the account is new | Owner actions (`docs/audit/10-RELEASE-READINESS.md`) | Owner |
| Remaining audit items: about 16 switches, less-used screens, tracker P2 items | Open | Engineering |

## Release 1: next test release (about 2 to 3 weeks of work, no new risk)
Quick wins that improve what exists. All offline, no new permissions.
- F40 show the context suggestions that already exist on Home.
- F12 curated phrases used without a pack, plus Hindi, Thai and Vietnamese tables (flagged unreviewed).
- F11 immigration and customs phrase cards. F22 child safety card. F25 daily allowance on Home. F49 pickup card line. F26 tipping helper.
- F57 emergency-call script. F19 last-10% battery card.
- F15 open the destination in another map app (the honest answer for public transport).
- F47 app shortcuts and Quick Settings tile. F38 speak a note. F39 assistant improvements.
- F46 finish the accessibility pass.
- **Exit criteria:** all unit tests and CI pass; each new item has tests; real-phone tester feedback collected.

**Release 1 progress (2026-12-30, owner approved starting here):**
- Done and tested: F40 Home attention line; F12 hand-written phrases without a download plus Hindi, Thai, Vietnamese (unreviewed); F11 immigration cards; F57 emergency-call script cards; F22 lost-child card; F38 Speak a note; F26 tipping custom note on the tip tool; F47 long-press app shortcuts (SOS, Show a local, Compass, Way back).
- Not done yet: F25 daily allowance on Home (partly exists), F19 low-battery page (the Home line covers the first step), F39 assistant improvements (touches shared iPhone vectors, needs care), F49 pickup card line, F15 (already hands off to other map apps), Quick Settings tile, F46 accessibility finish (about 16 switches).

## Release 2: first public release (about 6 to 10 weeks after the Phase 0 items)
The "make the first hour and the first emergency easy" release.
- F01 entry check (with official links, no visa decisions).
- F03 readiness v2.
- F18 Emergency mode, F09 recovery kit, F08 missed-flight and luggage playbook (all with sources and dates).
- F04 country packs for 15 to 20 countries, plus F05 arrival guide and F43 and F44 cards. The arrival trigger (F06) can wait for Release 3 if the time-zone and network-country spike is not conclusive; the guide is still reachable from Trip.
- Compliance: Play Data safety form and policy text from `docs/PRIVACY-POLICY-DRAFT.md`; Apple privacy label; routing-server and weather-service terms decided (audit LIC-001, LIC-002).
- **Exit criteria:** real-phone test round passed on at least five phone models; crash-free in the tester group; owner sign-off on all content lines.

## Release 3: first major feature update (about 3 to 4 months in)
- F06 arrival detection without location (after the spike).
- F02 booking import with F07 boarding-pass wallet and F32 calendar-file import.
- F36 trip diary and recap. F42 ask my trip. F23 per-traveller profiles (family).
- F54 iPhone catch-up (widgets, Compass, Show-to-a-local, saved routes, curated phrases), if a Mac is available.
- F55 localisation groundwork: move strings to resources, add Hindi (about 35 to 50 hours estimated, file 07). This needs the owner's decision to end "English only".
- F56 signed pack update channel (static file; no server).

## Release 4: long-term flagships (6 months and beyond)
- F10 menu and allergen check, only with native-speaker word lists and careful wording (safety risk, flagged in file 06).
- F16 offline road routing from small area files, only if the owner can host them (otherwise keep handing off to other map apps).
- F41 optional on-phone language model on phones that have one built in, with the existing own-key option as fallback.
- F30 group text messages over Nearby, F31 shared itinerary merge, if testers ask for them.

## Dependencies and decisions needed from the owner
| Decision | Why it matters |
|---|---|
| Who reviews country content and phrases (native speakers or experts) | The value and the safety of F04, F05, F09, F10, F12, F43 depend on it |
| Hosting a static file for pack updates and routing extracts (free static hosting is enough) | F56, F16 |
| A Mac (or cloud Mac) for iPhone work | F54 and every feature's iPhone half |
| Ending "English only" | F55 and the reach of everything else |
| Monetisation | The free weather service forbids ads and subscriptions (file 07); free forever is consistent with the brand |

## Feature-overload check (applied to every item)
Each item answers: can it improve an existing screen? Shown only when relevant? Advanced controls under More? Shares existing infrastructure? Understood at once? Justifies its storage, battery and maintenance? Items that failed this check are in `08-REJECTED-IDEAS.md`, or are postponed above.

## Risks of this plan
- Content errors are the main risk. Mitigation: sources, dates, links, reviewer, "check the official page" wording.
- Real-phone behaviour is unknown: the arrival trigger, text reading accuracy and battery use must each be measured before they are trusted.
- A small team: the roadmap has fewer items than the idea list on purpose.

## Approval request
This is research and planning only. Nothing has been implemented, changed or pushed for this phase. Please tell me which release scope to start with, any items to add or drop, and your answers to the owner decisions above.
