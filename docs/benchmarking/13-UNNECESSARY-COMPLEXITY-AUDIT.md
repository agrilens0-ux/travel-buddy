# 13. Unnecessary complexity audit

Every item says KEEP, IMPROVE, SIMPLIFY, REORGANIZE, COMBINE, SHOW CONTEXTUALLY or PROPOSE REMOVAL. **No removal of a feature, safety control, accessibility control or privacy disclosure is proposed. Any change of navigation needs the owner's approval first.** Basis: code and screenshots (no user test).

| # | Element | Where | Problem | Class | Notes |
|---|---|---|---|---|---|
| 1 | Hidden "More:" Menu link with 14 pages | Menu | A text hint is the only door | REORGANIZE | Show the five sections already in code (`MoreMenuData.sections`) |
| 2 | Pages not in search (12) | Search | Recall required | IMPROVE | Add synonyms; no UI change |
| 3 | Hero header on every pushed page | all pushed pages | Repeats the title, takes 80 to 100 dp | SIMPLIFY | Compact variant already at large text; extend to small screens and landscape |
| 4 | Two stacked tab rows in Explore | Explore | Second row easy to miss | REORGANIZE | Make Discover a single segmented control or move Guide and Planner into Discover cards |
| 5 | Insights inside Money's More menu | Money | Hidden chart page | REORGANIZE | Visible Insights button or fourth tab when data exists |
| 6 | Who pays whom and Report inside More | Money | 4 taps | REORGANIZE | Two visible buttons plus a one-line balance summary |
| 7 | Language dialog on first Translate visit | Translate | Blocks page; no reason given | IMPROVE | Inline card with one sentence |
| 8 | Duplicate names for related things | App-wide | Offline Center / Language packs / Offline; Take me back / Way back | COMBINE | One glossary; same words in menu, page header, widget, shortcut |
| 9 | Flights and hotels form errors before input | Compare | Red text first | SIMPLIFY | Validate on Search tap |
| 10 | Take me back text wall | Trip | Several paragraphs and 4 buttons | SIMPLIFY | One primary button, detail under "How it works" |
| 11 | Check-in and trail under a long SOS page | SOS | Safety tools below fold | REORGANIZE | Group under a visible "Safety tools" header |
| 12 | 17 raw switches | Settings pages | Not a labelled row | IMPROVE | Convert (accessibility) |
| 13 | 13 hard-coded Home cards, 7 hidden by default | Home | Complexity is hidden, but Edit home exists | KEEP | Good progressive disclosure |
| 14 | Mixed button styles (399 text, 144 outlined, 133 filled) | App-wide | Text actions not recognisable as buttons | IMPROVE | One button set |
| 15 | Business items (Meetings, Clients) | Trip | Gated | SHOW CONTEXTUALLY | Keep |
| 16 | Footer "Made with love from India" on many pages | several | Repeated brand footer | SIMPLIFY | Keep on Menu and About only (owner's brand call) |
| 17 | AI settings as a separate page from All settings | Menu | Two settings pages | COMBINE | Link already exists; list it under All settings only |
| 18 | Delete for good (second step in Trash) | Documents | Extra step | KEEP | Safety |
| 19 | Password vault and torch and Schengen counter near main items | Menu, Tools | Low-use items | SHOW CONTEXTUALLY | Keep but group under "Tools" |
| 20 | Draft legal text visible in Help | Help | Placeholder wording | IMPROVE | Owner publishes final text |

Underused space: landscape and tablet (addressed in round 1 for phones in landscape; tablets untested).
Incorrect component placement: Emergency kit as an outlined secondary button; page filters inside photo cards.
