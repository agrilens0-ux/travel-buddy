# 07. Responsive layout audit

Emulator only. The app has **no window-size or orientation handling** (0 references to `WindowSizeClass`, `LocalConfiguration` or `screenWidthDp` in `ui/`). Orientation is not locked in the manifest, so rotation is allowed.

| Condition | Screens | Result |
|---|---|---|
| Standard 1080 x 2400 (about 411 dp wide) | all 54 | Reference; see inventory |
| Font 150% | Home, Expenses, SOS, Menu, Currency | Works, no clipping |
| Font 200% | same 5 | Works; Offline notice takes about a quarter of the screen; Home shows little more than the greeting and offline cards before the fold |
| Small phone 720 x 1280 at 320 dpi (360 dp wide) | Expenses, Currency | Works. Home and SOS captures came out blank (still loading): **not verified** |
| Landscape | SOS | Usable only by scrolling: top bar, banner, header and bottom bar fill most of the height. Home and Expenses captures blank: **not verified** |
| Tablet, foldable, split screen, desktop mode | none | **Not tested** (no code for it) |
| Notch, gesture bar, keyboard | Insets handled once at the root (earlier audit); not re-tested | Code only |
| Right-to-left | none | **Not tested** |

Screenshots: `screens/responsive/` (contact sheets `sheet-font15.png`, `sheet-font20.png`, `sheet-small.png`, `sheet-landscape.png`; blank frames are kept as evidence of what is not verified).

## Findings
- R1 (high): in landscape the permanent chrome leaves too little room. Proposal: bottom bar becomes a side rail in landscape, Offline notice becomes a chip.
- R2 (medium): content is one column of any width; on a tablet it would stretch edge to edge. Proposal: cap the column at about 600 dp and centre it.
- R3 (medium): at large text the fixed header card plus banner leave little content. Proposal: compact header at large font scale.
- R4 (unknown): small-screen Home and SOS must be re-captured.
