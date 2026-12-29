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

## Verified on branch `play-readiness-sdk36` (2026-12-30)
| Item | How verified | Result |
|---|---|---|
| Target SDK 36 builds and runs | Debug and release builds, 1,283 unit tests, emulator is Android 16 (API 36.1) so it runs with target-36 behaviour | PASS on emulator. Android 16 behaviour on real phones and large screens: NOT TESTED |
| 16 KB alignment | Reading the ELF program headers of every `.so` in the built APKs (arm64 debug: 11 of 11; release with both ABIs: 22 of 22) | PASS. Running on a real 16 KB-page device: NOT TESTED. Zip alignment (`zipalign -P 16`): NOT RUN (build tools not installed here) |
| SQLCipher 4.5.6 to 4.19.1 upgrade | Installed the 4.5.6 build, saved 3 expenses (total 172.00 USD), installed the 4.19.1 build over it, reopened: same name, 3 expenses, same total, no crash | PASS on emulator |
| Release (R8) smoke test with the new libraries | Release APK installed, first-run, saved an expense and a note and read the note back, no crash | PASS on emulator |
| Whisper off in Play builds | `BuildConfig.CLEARER_LISTENING` is false in the generated class after `bundleDebug`; first app bundle built (63.5 MB debug) | PASS (build). Seeing the settings page without the block on screen: NOT DONE |

## Still to do
Remaining fix batches (backup off the main thread, unlabelled switches, PIN screen scroll, notes encryption, policy wording, wipe coverage of map data, CI), then a full regression run, a release build check, a real-device round and a re-audit of each fixed item.
