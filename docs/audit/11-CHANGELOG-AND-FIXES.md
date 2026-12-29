# 11. Changelog and fixes made during the audit

All changes are committed on branch `launch-prep-and-simplify`. None are pushed yet. After every batch the full unit-test suite was run; results are as recorded.

| Commit | What changed | Files | Tests after |
|---|---|---|---|
| `64fd1a8` | Group expenses: a re-join or restore can no longer reuse an old item id. Counter seeded from time (seconds since 1 Jan 2026, within the 9 digits the shared file format allows), lifted after import and restore, always above the highest own id; the group row is updated with targeted statements instead of writing back a stale copy. Restoring the oldest safety copy no longer deletes it before reading it. (REL-001, REL-002, TST-002 part) | `logic/GroupLogic.kt`, `data/GroupEntities.kt`, `group/GroupRepo.kt`, `backup/Backup.kt`, `backup/Snapshots.kt`, `androidTest/GroupDeviceTest.kt`, new `GroupSeqTest.kt` | 1,277 run, 0 failures |
| `5bba2a1` | SOS: texting a contact is possible with no GPS position (OFF-001). Saved passwords and emergency contacts ask before they are deleted (UX-032). "Keep my trail" shows ON only while the service is really alive (REL-013). | `ui/SosScreen.kt`, `logic/Modes.kt`, `ui/Screens.kt`, `ui/SafetyScreen.kt`, `track/LiveShareService.kt`, new `SosNoPositionTest.kt` | 1,278 run, 0 failures |
| earlier, same session | Restore-backup error shown inside the dialog; "app closed unexpectedly" no longer shown for an idle app cleared from memory; Money keypad shorter. | see git log | 1,262 |

## Changes that touch shared iPhone logic
None. The group file format is unchanged (ids are still `<userId>/<n>` with at most 9 digits). The iPhone app has the same counter weakness and still starts at 1 on join; the Swift side needs the same fix (PAR notes in `08-ANDROID-IOS-PARITY.md`).

## Not changed on purpose (needs the owner)
Target SDK 36 and toolchain upgrade, SQLCipher upgrade (16 KB), the Whisper native download, encrypting notes and conversations, what Erase All Data does to offline map data, and the wording of the privacy policy.
