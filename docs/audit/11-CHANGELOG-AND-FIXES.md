# 11. Changelog and fixes made during the audit

All changes are committed on branch `launch-prep-and-simplify`. None are pushed yet. After every batch the full unit-test suite was run; results are as recorded.

| Commit | What changed | Files | Tests after |
|---|---|---|---|
| `64fd1a8` | Group expenses: a re-join or restore can no longer reuse an old item id. Counter seeded from time (seconds since 1 Jan 2026, within the 9 digits the shared file format allows), lifted after import and restore, always above the highest own id; the group row is updated with targeted statements instead of writing back a stale copy. Restoring the oldest safety copy no longer deletes it before reading it. (REL-001, REL-002, TST-002 part) | `logic/GroupLogic.kt`, `data/GroupEntities.kt`, `group/GroupRepo.kt`, `backup/Backup.kt`, `backup/Snapshots.kt`, `androidTest/GroupDeviceTest.kt`, new `GroupSeqTest.kt` | 1,277 run, 0 failures |
| `5bba2a1` | SOS: texting a contact is possible with no GPS position (OFF-001). Saved passwords and emergency contacts ask before they are deleted (UX-032). "Keep my trail" shows ON only while the service is really alive (REL-013). | `ui/SosScreen.kt`, `logic/Modes.kt`, `ui/Screens.kt`, `ui/SafetyScreen.kt`, `track/LiveShareService.kt`, new `SosNoPositionTest.kt` | 1,278 run, 0 failures |
| `480f272` | Notes, saved conversations, imported trip files and saved day plans are now stored encrypted (AES-256-GCM, key in the Android Keystore, `data/TextVault.kt`); older plain files are read and sealed automatically. Erase all data also removes saved map areas (`mbgl-offline.db`) and `area_places`, and forgets the new key. (SEC-001, SEC-004, PRV-009, PRV-010) | `data/TextVault.kt`, `NotesStore.kt`, `ConversationStore.kt`, `TripFileStore.kt`, `logic/PlannerStore.kt`, `ui/TripPlannerScreen.kt`, `data/AppDb.kt`, `data/WipeList.kt`, `docs/KNOWN-LIMITS.md`, new `TextVaultTest.kt` | 1,283 run, 0 failures |
| `6f3b1ce` (branch `play-readiness-sdk36`) | Target SDK 36 (CMP-001). Clearer listening (runtime download of a native library) is switched off in builds for Google Play (CMP-003). First app bundle builds (RLS-002 part). | `app/build.gradle.kts`, `speech/WhisperNative.kt`, `speech/WhisperModels.kt`, `ui/WhisperSettings.kt` | 1,283 run, 0 failures |
| `09ef2fb` (same branch) | SQLCipher 4.5.6 to 4.19.1, CameraX 1.3.4 to 1.4.2: all native libraries 16 KB aligned (CMP-002). Emulator upgrade test over an old database passed. | `app/build.gradle.kts` | 1,283 run, 0 failures |
| `6938b8b`, `32bb902`, then the PIN-screen and CI commits | Backup, restore and safety copies off the main thread (REL-023). `SwitchRow` for 13 settings switches (UX-039 part). PIN lock and recovery screens scroll, keyboard-safe, number keypad with Done (UX-012, UX-035). New Android CI workflow (TST-001). | `ui/SafetyScreen.kt`, `ui/HomeSetup.kt` and 8 settings screens, `MainActivity.kt`, `.github/workflows/android.yml` | 1,283 run, 0 failures |
| earlier, same session | Restore-backup error shown inside the dialog; "app closed unexpectedly" no longer shown for an idle app cleared from memory; Money keypad shorter. | see git log | 1,262 |

## Changes that touch shared iPhone logic
None. The group file format is unchanged (ids are still `<userId>/<n>` with at most 9 digits). The iPhone app has the same counter weakness and still starts at 1 on join; the Swift side needs the same fix (PAR notes in `08-ANDROID-IOS-PARITY.md`).

## Decisions taken by the owner on 2026-12-30
- Target SDK 36 and toolchain: upgrade on a separate branch. SQLCipher upgrade (16 KB): yes, with a test that opens a database made by the current version. Whisper native download: hidden in the Play build. (To do.)
- Encrypt notes and similar files: done (`480f272`).
- Wipe and map data: the wipe removes saved areas and their places. (The owner chose to keep map pictures; MapLibre stores area names, boxes and tiles in one database, so that variant is not possible without keeping the list of areas. The private option was implemented and the owner told.)
- Privacy policy: draft written in `docs/PRIVACY-POLICY-DRAFT.md` for the owner to approve; the in-app page is unchanged until then.
