# 02. Issue tracker (critical and high findings)

Status values: FIXED (code changed, tests pass, committed), OPEN (confirmed, not yet fixed), OWNER DECISION (needs the owner, a lawyer, or an architecture decision), NOT VERIFIED (reported by an audit agent, not yet confirmed by me).
Every finding of every severity, with evidence, is in the detail reports listed at the end. Findings below marked "verified by me" were re-read in the code by the lead engineer after the agent reported them.

## P0: critical (release blockers for Google Play)
| ID | Finding | Status |
|---|---|---|
| CMP-001 | Target SDK 35 is below the current Play requirement (36, since 2026-08-31). Verified against Google's own page on 2026-12-29. Raising it needs newer AGP/Kotlin than the pinned 8.5.2/Gradle 8.7. | FIXED on branch `play-readiness-sdk36` (`6f3b1ce`): `targetSdk = 36`. It did not need the big AGP/Kotlin upgrade (targetSdk is only a number; the old toolchain still builds). Builds, 1,283 tests pass. Android 16 behaviour changes still to be checked screen by screen on a device. The toolchain upgrade (RLS-001) is separate and optional. |
| CMP-002 | `libsqlcipher.so` and a CameraX library are 4 KB aligned; Play stops accepting such updates on 2027-02-01. Upgrading SQLCipher touches the encrypted database. | FIXED on branch `play-readiness-sdk36` (`09ef2fb`): SQLCipher 4.5.6 to 4.19.1 and CameraX 1.3.4 to 1.4.2. ELF check of the built APK: 11 of 11 native libraries 16 KB aligned (before: 2 of 10 not). Upgrade test on the emulator: installed the 4.5.6 build, saved 3 expenses, installed the new build over it, all data intact, no crash. Not tested: real 16 KB-page device, Android 15+ 16 KB emulator image. |
| CMP-003 | The optional "Clearer listening" feature downloads a native `.so` from GitHub at run time, which Play policy forbids. | FIXED on branch `play-readiness-sdk36` (`6f3b1ce`): `BuildConfig.CLEARER_LISTENING` is false in a build made for Google Play (an app bundle task, or `-PplayBuild`); the settings block, engine support check and the preference are switched off. Direct APKs keep it. First app bundle built (`bundleDebug`, 63.5 MB). |

## P1: high
| ID | Finding | Status |
|---|---|---|
| REL-001 | Group item counter restarts at 1 after a rejoin or backup restore; a new expense can silently replace an old one for everybody. Verified by me. | FIXED `64fd1a8` (counter seeded from time, lifted on restore and import, never below own highest id; 3 new tests). iPhone has the same weakness: see PAR notes. |
| REL-002 | `export`/`updateMe` write back a stale group row and could reset the counter. | FIXED `64fd1a8` (targeted updates) |
| REL-013 | "Keep my trail" shows ON after the service died. | FIXED `5bba2a1` (needs the service alive) |
| REL-023 | Manual backup, restore and safety copy run on the main thread with every photo in memory (ANR and out-of-memory risk). | FIXED `6938b8b` (work moved to a background thread, out-of-memory gives a plain message and leaves current data untouched). Not measured on a phone with many scanned documents. |
| OFF-001 | SOS "Tell someone where I am" had no way to text without a GPS fix (dead end indoors or in airplane mode). Verified by me. | FIXED `5bba2a1` (text without position; 1 new test) |
| UX-032 | One-tap delete of a saved password and of an emergency contact, no confirmation. Verified by me (the document "Delete for good" is the second step in the Trash, so it is lower risk than reported). | FIXED `5bba2a1` |
| UX-039 | About 25 settings switches are not merged with their labels; TalkBack reads only "Switch". | PARTLY FIXED `32bb902`: shared `SwitchRow`, 13 main settings rows converted. About 16 switches in less-used screens are still the old pattern. TalkBack not tested. |
| UX-012 | The PIN lock screen does not scroll (small phone, large text, landscape, keyboard). | FIXED in code (scrolls, lifts above the keyboard, number keypad with a Done key; recovery screen too). Compiles and tests pass; NOT seen on screen (needs an app PIN set). |
| SEC-001 | Notes, conversations, trip plans, imported trips, receipts and many settings are plain files; policy and in-app text say "encrypted". Verified by me for notes and conversations. | FIXED `480f272` for notes, conversations, imported trips and saved day plans (AES-GCM; older plain files are sealed on first read; 5 new tests). NOT yet encrypted: receipts photos, settings files, last price results (lower risk, see `03a-SECURITY.md`). The Keystore path itself still needs a real-phone check. |
| PRV-001 | Policy and manifest comment say position "stays on the phone"; in fact coordinates go to the routing service (6 decimals) and to Overpass servers (5 decimals). | DRAFTED: `docs/PRIVACY-POLICY-DRAFT.md` (owner to approve; then copy into the in-app page). |
| PRV-002 | Policy omits many destinations the app contacts (about 20 price sites, ML Kit/Google model downloads, GitHub, Hugging Face, OpenFreeMap, holiday API, AI photos/voice). | DRAFTED: same file. |
| TST-001 | No Android CI: the 1,274 unit tests only run when someone runs Gradle by hand. | ADDED `.github/workflows/android.yml` (tests, debug and release build on every push). VERIFIED 2026-12-29: first run exposed a latent bug in the release signing guard (internal Android tasks matched "bundleRelease"), fixed in `8a73d2c`; the next run passed (tests, debug build, release build). |
| TST-002 | `Snapshots` (weekly safety copy) had no test; restoring the oldest copy deleted it first. | PARTLY FIXED `64fd1a8` (bug fixed); a test is still to be written. |
| CMP-004 | No `onTimeout` handler for dataSync foreground services (6-hour limit at target 35+). | OPEN |
| CMP-005, CMP-006, CMP-012, CMP-021, RLS-003 | Play foreground-service declarations and demo videos; privacy policy placeholders; 12-tester closed test for new personal accounts; Apple export compliance; Play App Signing continuity. | OWNER ACTION |
| CMP-020 | iOS items needing a Mac. | BLOCKED (no Mac) |
| LIC-001 | routing.openstreetmap.de is a demo server (reasonable non-commercial use, 1 request per second). | OWNER DECISION |
| LIC-002 | Open-Meteo free tier is non-commercial; no visible credit next to the forecast. | OWNER DECISION |
| LIC-003 | Live price comparison reads third-party sites; CREDITS.md says it shows none of their prices. | OWNER DECISION (lawyer) |
| RLS-001 | Toolchain (AGP 8.5.2, Kotlin 2.0.20, Gradle 8.7) is older than the SDK it must target. | OWNER DECISION (links to CMP-001) |
| RLS-002 | No Android App Bundle has ever been built; Play needs one. | OPEN |
| RLS-004 | Room `exportSchema=false`, no migration tests for 13 hand-written migrations. | OPEN |

## Counts (agent-reported, 254 findings)
| Severity | Count |
|---|---|
| P0 | 3 |
| P1 | 26 |
| P2 | 86 |
| P3 | 139 |

## Detail reports
Security `03a`, privacy `03b`, offline `04`, reliability and money `02a`, UI/UX `05`, code quality `02b`, performance `06`, tests `07`, parity `08`, real-device plan `09`, release readiness `10`.
