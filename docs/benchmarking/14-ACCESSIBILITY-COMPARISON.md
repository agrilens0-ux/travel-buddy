# 14. Accessibility and universal usability comparison

**Do not read this as a compliance claim.** Travel Buddy has never been run with TalkBack or Switch Access, and no competitor was tested. Competitor accessibility is **NOT VERIFIED** for every app (no hands-on test; store accessibility labels were not read by the research agents). Standards used for judging: WCAG 2.2 AA and Material and HIG guidance (research F; the WCAG 2.2 pages for 1.4.3, 1.4.11, 2.5.8 and 3.3.8 were read; the Material 3 colour and 48 dp pages did not render, so those are NOT VERIFIED from the primary source).

## Travel Buddy measured or checked
| Check | Result | Label |
|---|---|---|
| Text contrast (ivory, brass, grey on dark; ink on warm white) | 10 to 18:1; light and dark pairs guarded by unit tests (4.5:1 minimum) | MEASURED (computed) |
| Control outlines | about 4.7:1 (was 2.1:1) | MEASURED |
| White text on emergency red | 5.0:1 | MEASURED |
| Large text 150% and 200% | Home, Expenses, SOS, Menu, Currency work; one split-word bug found and fixed | TESTED (emulator) |
| Touch targets | 48 dp helper widely used; keypad keys 52 dp; SOS buttons 64 dp; small text buttons unmeasured | code, partly measured |
| Screen reader | 74 decorative icons, 4 explicit descriptions, 81 semantics uses, 17 unlabelled raw switches; never run | code only |
| Reduced motion | not honoured | code |
| One-handed reach | bottom tabs and keypad in the thumb zone; top-bar Search, SOS, Menu are in the far zone | judgement |
| Right-to-left, colour-blind view | not tested | NOT TESTED |
| Landscape, small phone | tested on emulator | TESTED |

## By traveller profile (expert judgement, no user test)
| Profile | Strengths | Risks |
|---|---|---|
| First-time international traveller | Plain words, SOS always visible, Show this to a local, Take me back | First-run dialog; unfamiliar terms |
| Frequent traveller | Keypad speed, shortcuts, widgets, offline breadth | Missing booking import and flight tracking |
| International business traveller | Business mode, Pickup card, expense report | Report formats unverified; no calendar import |
| Elderly traveller | Senior mode (larger text, simplest shortcuts), big targets on SOS | Menu depth; small text buttons |
| Solo traveller | Check-in, trail, medical card | Safety tools below fold on SOS |
| Family traveller | Lost-child card, group split | No per-traveller profiles |
| Limited technical knowledge | Few buttons per page | Downloads (packs and maps) need explanation |
| Visual impairment | High contrast, text scales | TalkBack untested; icons need labels |
| Limited mobility | Large targets on key flows | Gesture-free, but top-bar controls far from thumb |
| Traveller under stress | One tap to SOS, big red buttons | SOS page long; kit is secondary |
| Traveller without internet | Whole-app offline design | Routing and some refreshes need signal |
| One-handed use | Bottom bar and keypad | Top bar reach |

## Competitor accessibility
NOT VERIFIED for all reviewed apps. The only first-party data collected is design guidance, not app audits. Where a platform's own apps (Apple Maps, Apple Weather, Wallet) are built on native controls, a baseline of system accessibility is likely, but that is an inference.

## Required for a defensible comparison
1. TalkBack pass on Travel Buddy (Home, SOS, Translate, Money, Settings): record unlabeled controls, focus order, reading order, announcements.
2. Same pass on two competitors per domain.
3. Colour-blind simulation, 200% text, reduced motion setting, switch access.
4. At least 3 users with a visual or motor impairment for the 10 core tasks.
