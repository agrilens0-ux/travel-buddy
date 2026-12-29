# 12. Final verification (in progress)

Status at 2026-12-29: the audit is NOT finished. This file records what has been re-verified after fixes; it will be completed when the remaining fix batches and the real-device round are done.

## Verified after fixes
| Item | How verified | Result |
|---|---|---|
| REL-001/REL-002 group counter | 3 new unit tests (`GroupSeqTest`), full suite | PASS (1,278 run, 0 failures). A two-phone rejoin and restore test needs two devices: NOT TESTED. |
| OFF-001 SOS without GPS | 1 new unit test for the message; on-screen check NOT DONE | PARTIAL |
| UX-032 delete confirmations | Compiles, suite passes; dialogs not seen on screen | PARTIAL |
| REL-013 trail ON state | Compiles, suite passes; earlier emulator run showed the service start and stop | PARTIAL |
| Snapshot restore order | Code change only; no test yet | PARTIAL |

## Still to do
Remaining fix batches (backup off the main thread, unlabelled switches, PIN screen scroll, notes encryption, policy wording, wipe coverage of map data, CI), then a full regression run, a release build check, a real-device round and a re-audit of each fixed item.
