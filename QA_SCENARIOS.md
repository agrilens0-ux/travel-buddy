# TravelMate: 100 real-life situations (v0.8.2, 2026-11-27)

How each one was checked: **T** = automatic test (unit or on the emulated phone), **E** = tried by hand on the emulator, **A** = analysed only (needs a real phone or cannot be reproduced here).
Result: **OK** = behaved correctly. **FIXED** = it was a real bug, now fixed and covered by a test. **LIMIT** = works as designed but has a limit you should know.

Tests: `ScenariosTest` (S01-S75), `StressScenariosTest` (S76-S89), `ScenarioDeviceTest` (D90-D94), and emulator checks (E95-E101). All pass at the end of this round.

## Money and typing amounts
| # | Situation | How | Result |
|---|---|---|---|
| S01 | Someone types a 20-digit amount | T | FIXED: it crashed the app (NumberFormatException); now refused |
| S02 | An amount that overflows when turned into cents | T | FIXED: it became a wrong huge number; now refused |
| S03 | Three decimals typed ("1.234", "0.001") | T | OK refused |
| S04 | Normal ways to type an amount (12,50 / 12.5 / blanks / negative / "1e3") | T | OK |
| S05 | Friend typed "raj" once and "Raj" another time | T | FIXED: counted as two people, wrong "who pays whom"; now one person |
| S06 | Split three ways, odd cent | T | OK always adds up to zero |
| S07 | Payer who did not share the cost | T | OK repaid in full |
| S08 | Two currencies in one trip | T | OK settled separately |
| S09 | "Mark paid" clears a debt | T | OK |
| S10 | Expense nobody shares | T | OK ignored |
| S11 | European decimal comma "12,50" in the currency converter | T | FIXED: it read as 1250 (100 times too big) |
| S12 | Bad or missing exchange rates | T | OK no nonsense |
| S13 | Big (VND) and small money formatting | T | OK |
| S14 | Menu "Combo 2 120,000" (a quantity next to a price) | T | FIXED: read as 2,120,000 |
| S15 | Times, percentages and phone numbers on a menu | T | OK not prices |
| S76 | 8 friends, 200 expenses: do the payments settle everyone to zero, with few payments? | T | OK |
| S77 | Convert there and back 200 times with odd rates | T | OK |
| S78 | A bad scan or huge paste of numbers (200,000 characters, eight kinds) | T | FIXED: a regression of my own made the spoken-expense reader take 6 minutes; caught before release |

## Spoken expenses
| # | Situation | How | Result |
|---|---|---|---|
| S16 | "room 302 cost 500 dollars" | T | FIXED: took 302 as the price |
| S17 | "lunch 500 dong split with Raj" | T | OK |
| S18 | "taxi 2 people 300 baht" | T | FIXED: took 2 as the price |
| S19 | "1.5k yen ramen" | T | OK |
| S20 | No number at all | T | OK nothing created |
| S21 | An absurd amount ("99999999999999999999 dong") | T | FIXED: accepted; now refused |
| - | Numbers spoken as words ("five dollars") | A | LIMIT: not understood, digits only |

## Time and dates
| # | Situation | How | Result |
|---|---|---|---|
| S22 | Just after midnight, 12 and 24 hour clocks | T | OK |
| S23 | A time zone 15 minutes off (Nepal vs India) | T | FIXED: showed "0.3 h"; now "15 min" |
| S24 | Across the date line | T | OK |
| S25 | World clock list limits and bad entries | T | OK |
| S26 | Working-hours edges (8:59, 9:00, 17:59, 18:00) | T | OK |
| S27 | Dates typed many ways, 29 Feb, 31 April | T | OK |
| S28 | Passport under 6 months, expired, other documents | T | OK |
| S29 | Reminder for an event in 10 minutes, past, far away | T | OK |
| S30 | Stays: same country, gaps over 30 days, bad country code | T | OK |
| S31 | Schengen 90/180 window slides, UK not counted | T | OK |
| S32 | Overlapping stays count each day once | T | OK |
| S74 | Check-in with odd numbers | T | OK |
| S75 | Strange time zones, clock change night | T | OK |
| E101 | Phone set to Tokyo with a 24-hour clock | E | OK: HERE "Tokyo", 07:02, "Good morning" |

## Directions and walking
| # | Situation | How | Result |
|---|---|---|---|
| S33 | A 60,000-point route (a long drive) | T | FIXED: it was all saved; now simplified to at most 1,500 points |
| S34 | Strange turn types from the routing service | T | OK |
| S35 | 999 m shown as "1000 m" | T | FIXED: now "1.0 km" |
| S36 | 59.6 minutes shown as "1 h 0 min" | T | FIXED: now "1 h" |
| S37 | Street names in Vietnamese with quotes and & | T | OK |
| S38 | Damaged saved route | T | OK ignored |
| S39 | GPS drifting 24 m, 50 m, 75 m from the line | T | OK (off the route only past 60 m) |
| S40 | Route with only an arrival step | T | OK |
| S41 | The routing service answers nonsense | T | OK plain message |
| S56 | Distances across the world and the date line | T | OK |
| S57 | Impossible coordinates | T | OK |
| S58 | Compass bearings and turns around north | T | OK |
| S59 | Breadcrumbs ignore bad or tiny GPS steps | T | OK |
| S60 | Retrace with no trail, or standing on it | T | OK |
| S61 | GPX with &, <, > and bad points | T | OK |
| S62 | Which safe place to walk back to | T | OK |
| S79 | Following a route: 100 position updates | T | OK quick |
| S80 | A route with 5,000 steps | T | OK quick |
| S81 | A 3,000-point walk exported to GPX | T | OK |
| S84 | Distance just under 1 km, NaN, huge | T | FIXED: "1000 m" |
| S85 | Coordinates that round to 60 seconds | T | FIXED: printed 59' 60.0" |
| D92 | A 60,000-point route saved and loaded on the phone | T | OK under a second, small |
| - | A round-trip route (start = finish) | A | LIMIT: at the start the app cannot tell "just started" from "arrived" |
| - | New route while offline | A | LIMIT: needs internet; only the saved route works offline |

## Plan, meetings, calendar, reports
| # | Situation | How | Result |
|---|---|---|---|
| S42 | Leave time for a short walk and a long ride | T | OK |
| S43 | 400 meeting notes added | T | OK trimmed at a line, never over the limit |
| S44 | Which meeting gets the note | T | OK |
| S45 | A title with a lone line-break character in the calendar file | T | FIXED: it could split a line |
| S46 | 50 events, 300-character titles | T | OK |
| S47 | Expense report with nothing in it | T | OK |
| S48 | Expense report with 5,000 expenses | T | OK quick |
| S49 | Currency in lower case | T | OK |
| S50 | Odd titles for category guessing | T | OK |
| D90 | 2,000 expenses saved and listed | T | OK about 8 s in total |
| D91 | 20,000-character title with emoji, Arabic, Hebrew, SQL text | T | OK stored intact |
| D93 | 300 reminders scheduled at once | T | OK under a second |
| D94 | The decoy (duress) mode never shows real expenses | T | OK |

## Facts
| # | Situation | How | Result |
|---|---|---|---|
| S51 | Country code typed any way | T | OK |
| S52 | Plug adapter advice (US to UK, UK to Ireland) | T | OK |
| S53 | Every country has complete, consistent data | T | OK |
| S54 | Holiday list with junk and duplicates | T | OK |
| S55 | Arrival detection and flags | T | OK |
| S86 | Unknown country gets the emergency number 112 | T | OK |
| - | Tipping for 25 of 38 countries, and all plugs/voltage | A | LIMIT: not checked against official sources (see FEATURES.md) |

## Listening, reading, searching
| # | Situation | How | Result |
|---|---|---|---|
| S63 | Continuous listening: fillers, echoes, Chinese | T | OK |
| S64 | Receipts in Vietnamese, euro, with tax | T | OK |
| S65 | Every speech error code has a helpful sentence | T | OK |
| S66 | Searching chat for "xin chao" to find "Xin chào" | T | FIXED: accents blocked the match |
| S67 | Weather reply that is broken or ragged | T | OK |
| S68 | Packing advice for hot, wet, snowy weather | T | OK |
| S69 | Weather freshness | T | OK |
| S70 | Low storage | T | OK |
| S71 | Document trash countdown | T | OK |
| S72 | Rate history gaps and limits | T | OK |
| S73 | Packing lists for every kind of trip | T | OK |
| S82 | A 10,000-entry holiday list | T | OK quick |
| S83 | Searching a 100,000-character message | T | OK quick |
| S87 | Damaged saved settings | T | OK |
| S88 | Document reminders: once per stage, never nagging | T | OK |
| S89 | No stays recorded | T | OK |

## On screen (emulator)
| # | Situation | How | Result |
|---|---|---|---|
| E95 | Phone text size at 160% | E | FIXED: "Business" was cut and "Translate" broke into "Transl / ate"; labels now stop growing at 120% |
| E96 | Dark mode | E | OK |
| E97 | 120 rapid taps on the tabs | E | OK no crash |
| E98 | Rotate sideways and back | E | OK |
| E99 | No internet | E | OK: "Offline" banner on Maps, Directions say a new route cannot be asked |
| E100 | Location permission refused | E | OK: Take me back explains and offers the settings |

## Need a real phone (analysed, not tested here)
Microphone and continuous listening with the screen off; camera scanning; the text actually sending; GPS while walking or driving; notifications on phones that save battery hard (some delay them); the home-screen widgets; fingerprint or PIN lock timing; speed on a slow phone; a flaky mobile connection during language downloads.

---

# Round 2 and 3 (v0.8.2): 37 more situations, 7 more real bugs found and fixed

Tests: `Round2ScenariosTest` (S100-S126), `BackupNudgeDeviceTest` (backup reminder and settings backup), plus emulator checks (E102-E108).

## What people really type to the assistant
| # | Situation | How | Result |
|---|---|---|---|
| S100 | "someone stole my wallet", "my bag was snatched", "my wallet is gone" | T | FIXED: only "stolen/robbed/theft" were understood |
| S101 | "I need a doctor", "bad headache", "I twisted my ankle", "I am bleeding" | T | FIXED: not understood as a medical problem (a hospital search still finds hospitals) |
| S102 | "someone is following me", "I feel unsafe", "I'm scared" | T | FIXED: not understood as danger |
| S103 | "I'm lost", "I got lost" | T | FIXED: now offers the way back to the hotel |
| S104 | "business class lounge" read as a bus, "great place" as eating, "weather in Spain" as pain | T | FIXED: short words now match whole words only |
| S105 | 22 everyday questions still go to the right place | T | OK |
| S106 | Every kind of answer has text and real buttons | T | OK |
| S107 | Empty, emoji, Arabic, 100,000 characters | T | OK quick |
| S108 | Currency questions typed or said in words ("twenty dollars in rupees") | T | FIXED for words |

## Client contacts, map areas, allowance, printed sheet, shortcut tiles
| # | Situation | How | Result |
|---|---|---|---|
| S109 | Spreadsheet export: "+84 90 123 4567" | T | FIXED: it came out as '+84 90 123 4567 with an added apostrophe |
| S110 | A note with a lone line break in the contacts file | T | FIXED: could split the file |
| S111-S112 | Tags tidying, finding a client | T | OK |
| S113 | A saved-area box near the poles or the date line | T | FIXED: came out upside down at 89.9 N |
| S114 | Big areas get less detail; the whole world is refused | T | OK |
| S115-S119 | Daily allowance: limits, local midnight, settlements, missing rates, damaged settings | T | OK |
| S120 | The printed sheet never shows passport numbers or notes | T | OK |
| S121-S122 | Empty sheet, wrapping 50,000 words | T | OK |
| S123 | Every dashboard shortcut tile opens a real page | T | OK |
| S124 | Every travel mode has tips and a label | T | OK |
| S125 | A damaged saved route (no line) | T | FIXED: could reach the map |
| S126 | Plan times typed "2:30pm", "9am", "11:45 pm", "9.30" | T | FIXED: only "14:30" worked (also verified on screen: "11:30pm" saved as 11:30 PM) |

## The new features, on the phone
| # | Situation | How | Result |
|---|---|---|---|
| D-backup | Backup then restore on a "new phone": home, trip kind, allowance, clocks, currency pairs, check-in choices come back; old backups still restore; nothing about where you were | T | FIXED: before, the backup did not carry these settings |
| D-nudge | Backup reminder: not in week one, then once a week, never with nothing to save, silent after a fresh backup, generic text on the lock screen | T | OK |
| E102 | Follow me with the battery at 10% | E | OK: the screen may turn off, voice continues |
| E103 | Follow me with the battery at 4% | E | OK: stops, route stays saved |
| E104 | Follow me standing still | E | FIXED: it did NOT stop after 11 minutes (my wiring wiped the start position); after the fix it stops (checked with a shortened 60-second test setting) |
| E105 | Expense report card, sharing the PDF | E | OK: card, totals and the share sheet work |
| E106 | Report with nothing marked "business" | E | FIXED: it showed an empty report with no reason; now says why and how many other expenses exist |
| E107 | Tapping the words next to a tick box | E | FIXED in 12 places: only the tiny box responded; the whole line now does |
| E108 | Memory use | E | OK as far as measured: 16 MB Java, 15 MB native, +30 MB with the map. The 2 GB emulator killed apps when Google's own apps filled it |

## Still not verified (needs a real phone)
Microphone, camera, texts actually sending, GPS in motion, notifications on battery-saving phones, widgets, lock timing. Also not finished on screen: the route fetch after tapping "Directions to <place>" on a plan item (the button is there and uses the same request as the map's place Directions button, which worked).
