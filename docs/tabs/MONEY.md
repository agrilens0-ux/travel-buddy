# Money tab: walkthrough, changes, checklist (Android, 2026-12-08)

Branch `android/tab-money` (from `ios-integration`). Owner's goal: maximum benefit, no confusion, easy to use and understand without explanation, fast interface. Screenshots: `docs/tabs/money/` (540 px wide copies of real emulator screens, 4.3 MB). iPhone changes: `docs/PARITY.md`, section "Money tab pass". No iOS file was touched. One golden vector changed (`docs/ios/ledgers-vectors.json`, CSV column name; see PARITY). Nothing was removed: things were moved, folded, renamed.

How it was tested: one headless private AVD `mn` (port 5730, fresh `-wipe-data`), debug build `-PtestIdSuffix=.mn -Pwithx86`, `--ez tm_skip_lock true`. Online (rates synced), then airplane mode (offline). Phone font scale 1.0 and 1.8. `:app:testDebugUnitTest` is green (new `MoneyFastTest`).

## 1. First-time-user walkthrough (before the changes)

Taps are counted from Home. Money is a bottom tab (1 tap from anywhere). Money has 4 sub-tabs (Expenses, Group, Currency, Insights); Expenses has 5 modes (Add, History, Who pays, Summary, Report).

| # | Job | Taps from Home | What happened | Unclear words / dead ends / slow |
|---|---|---|---|---|
| 1 | Add an expense in under 5 s | Money = 1, then 3 digits, What for, Save = about 7 taps | Works, but "What for" was required, and Save sat BELOW 10 fields (Category, Paid with, Fee, Paid by, Shared by, Which folder, New folder, Business, Also send to group). With the keyboard open Save was hidden. About 25 s the first time | A 300 px header ("Expenses, Add what you spend...") plus a big overview card pushed the keypad down; the form had no "saved" message (it just emptied) |
| 2 | Add in a foreign currency | Same, plus typing 3 letters in a Currency box | The currency started as the PHONE's country (not the trip's). Chips showed only phone and home currency | A newcomer does not know the box takes a 3-letter code |
| 3 | What I spent today / this trip | Money (1); an overview card with "today" in small text, 350 px tall | Worked but the numbers were under a header and not visible beside the form | "Money overview" with budget bars is a lot to read for two numbers |
| 4 | Convert a price quickly, also offline | Money > Currency = 2, pick From, type digits | Worked offline. The answer appeared BELOW the keypad (a scroll away). The keypad jumped down when the answer lines appeared (mis-taps: typing 50 gave 58). With no rates saved, the converter was silently empty; the Update button was far below | Changing the "To" currency also silently changed the app's HOME currency (every total in the app) |
| 5 | Split a dinner with 2-3 friends without the app | Money > Group > "your name" > create group > invite > send file: 8-12 taps, friend needs the app | Dead end for a friend without the app | Biggest gap in the audit (item 6) |
| 6 | See who owes whom | Money > Expenses > Who pays = 3 | Works, only for expenses saved with "shared by" | Not found by a newcomer |
| 7 | Add a receipt photo | In the long form, top ("Scan receipt / From a photo", "Keep a scanned receipt photo") | Works, kept private | Camera row came before the amount |
| 8 | Export or share a summary | Expenses > Report = 3 | PDF / CSV through the share sheet | The CSV had a column named "heading" (jargon in a file sent to an accountant) |
| 9 | Change home currency | Currency page "To" box (silent side effect), or Home "Set home", or Menu > All settings | Worked but unexpected | No plain button |
| 10 | See how old the rates are offline | Currency header | "Rates updated 3 days ago (date)" | Fine, reworded to "Rates from 3 days ago" |

States: no trip (screens 01, 03), active trip in JPY (12, 13), no people (default "Me"), offline (09 to 13: banner and last rates with their date), large font 1.8 (23 to 25: nothing clipped; the sub-tab strip wraps to two rows), decoy (code-verified only, see section 6).

## 2. What changed (before / after)

| Area | Before | After |
|---|---|---|
| Expense form | 12 fields, Save at the bottom, What for required | **Amount (big, keypad), currency chips beside it, What for (optional, "Did you mean" / Recent chips, category named in plain words), Save.** Keyboard Done also saves. Save is in view when the page opens (no header; no card title). Saving with no "What for" is allowed (title "Expense"). A "Saved: ramen, 800.00 JPY in Hanoi trip." line shows |
| Everything else | Always open | Under one button **More details: who paid, folder, receipt, date**: Receipt (scan, from a photo, keep photo), When (Today / Yesterday, new), another currency code, Category, Paid with, Fee, Paid by, Shared by, Folder, New folder, Business, Also send to group. When closed, a one-line summary of any non-default (Paid by Raj, Shared by Me and Raj, Folder, Yesterday, Receipt photo...). A bad fee or empty "shared by" opens the details by itself |
| Currency default | Phone country | Trip currency, else the currency used last (`LedgerStore.lastCurrency`), else phone country, else home (`CurrencyPick.initial`) |
| Totals | Big overview card on every mode, header above | A compact strip **Today / This trip** (or folder name or All folders) with "Budget N% used" and unconverted amounts, on Add, History, Who pays and Report; tap it for the full overview. The full card (budget button, categories, rate date) is on Summary. The 300 px page header was removed (the sub-tab strip already says Expenses); "Speak it" moved next to the amount |
| Folder chips | Above the modes | Under the strip, only on pages that filter by folder (not on Add; Add has its own Folder under More details) |
| Split with a friend | Group tab only, needs an app, 8-12 taps | The sub-tab is now called **Split** (route still `Group`). It opens on **Split a bill with friends**: What for, currency, names with what each paid ("Me 120, Friend 2, Friend 3"), result "Total 120.00 USD, 40.00 USD each / Friend 2 pays Me 40.00 USD", gold **Send this as a message** (share sheet, plain text). Nothing saved, no setup, 3 taps plus typing. Groups, QR, sync stay below under **Share with friends who have the app**. Who pays page has a link "Friends without the app? Split a bill". Home tile renamed Group costs to Split a bill |
| Converter | Answer below the pad; pad jumped; silent empty state | Answer directly under the number, in a fixed-height area (pad no longer moves); **Recent pairs** chips (last 3, automatic); no rates: red plain sentence plus Update button right there; old rates: "Update rates (needs internet)" inline; "Rates from 3 days ago" |
| Home currency | Silently changed by the To box | The To box only changes the conversion. A button **Make EUR my home currency** appears when To differs, and says what it did |
| Delete an expense | Instant, no way back | Asks "Delete 'lunch'? 800.00 JPY. This cannot be undone." |
| History labels | `lunch  [business]  [cash]  {Folder}` | `lunch · business · cash · Folder` |
| Rate age wording | "Rates updated today / 1 day ago / N days ago" | "Rates from today / yesterday / N days ago" (shared by Overview, Currency, Tip) |
| CSV report column | `heading` | `folder` (vector changed) |

## 3. Bugs

1. Converter "To" box changed the global home currency without saying so: FIXED (explicit button).
2. Keypad moved while typing in the converter (answer lines appeared above it); typing 50 produced 58: FIXED (fixed-height answer area, verified on the emulator).
3. No rates saved: converter was blank, Update button far below: FIXED.
4. New expense started in the phone's country currency even on a trip abroad: FIXED (unit test `currencyStartsInTheTripCurrency`).
5. Saving gave no feedback; delete had no confirmation: FIXED.
6. CSV column named "heading": FIXED (`folder`).
7. Voice "Speak it" from History would fill an invisible form: now it switches to Add first.
8. NOT fixed: no edit of a saved expense (delete and re-add); no note column (needs a database change); Split does not support unequal shares (everyone pays an equal part); the Group page "Start a group" form still asks for a Small/Large size.

## 4. Final checklist per screen

| Screen | Result | Notes |
|---|---|---|
| Expenses > Add | Fixed | screens 03 to 05b, 12 to 14, 19, 20 |
| More details | Fixed | folded; summary line |
| History | Fixed, Improve | labels, delete confirm. Improve: no edit |
| Who pays | Pass | link to Split added |
| Summary | Pass | full overview card lives here |
| Report (PDF, CSV) | Fixed | CSV column name. Photos are not included (stated on the page) |
| Split (new first card) | Fixed | screens 07, 08, 25 |
| Groups (Start, Join, detail, sync) | Pass | unchanged, now under "Share with friends who have the app" |
| Currency | Fixed | screens 09 to 11, 24 |
| Rates card, Saved pairs, Quick prices, Tip, Card vs ATM | Pass | unchanged |
| Insights | Improve | overlaps Summary and Report (audit item); not touched |
| Budget dialog, rename and delete folder | Pass | |
| Receipt photo (scan, keep, view) | Pass | code path unchanged, camera not run on the emulator |
| Decoy | Pass (code) | Split tab and groups are not in the decoy; recent pairs and last currency use the decoy's own stores |

## 5. Proposals for the owner (NOT done)

1. NOT approved, not done: **Fewer Money pages.** Before: Expenses (5 modes), Split, Currency, Insights = 4 + 5 pages. After: Expenses (Add, History, Totals), Split, Currency, with Summary + Report + Insights merged into one "Totals" page (period, folder, charts, PDF/CSV). Gain: no overlap; cost: a rewrite of Insights and Report.
2. **DONE 2026-12-08 (branch android/proposals-2).** **Edit a saved expense**: tap a History row, the Add form opens prefilled (amount, currency, what for, category, paid with, paid by, shared by, folder, business) with the title "Changing a saved expense"; Save changes, Delete (same confirm), Cancel. The date, the id, the receipt photo and group links stay. The home-currency value saved with the expense is kept unless the amount or currency changed (then worked out again at today's rates, `ExpenseEdit.updated`). No schema change (existing `updateAll`). The fee, "When" and "send to group" parts are hidden while editing. Works in the decoy (same screen, its own database).
3. NOT approved, not done: **Unequal split** in Split (each person's own share) plus "Save my share as an expense".
4. NOT approved (needs an owner decision), not done: **Groups simplified**: drop the Small/Large size question, create the group from the Split result ("keep this group").
5. NOT approved, not done: **Note field** on expenses (needs a Room migration and the decoy seed SQL).
6. **DONE 2026-12-08.** **Rates auto-update on opening Currency**: when the Currency page opens, online, and the saved rates are missing or older than one day (`RateAge.shouldAutoUpdate`), one quiet `RateStore.refresh()` runs (it keeps its own once-a-day limit); no spinner, the keypad is never blocked, failures stay silent, the Update rates button still works.

## 6. Not verified

- The decoy (duress PIN) Money tab was not run on the emulator (code review only).
- Camera receipt scan and camera price reader (no camera on the AVD).
- Share sheet delivery of the Split message and PDF/CSV (the sheet opens; no target app on the AVD).
- Wi-Fi/QR group sync, Insights charts (not touched).
