# TravelMate audit (Android and iPhone)

Checked by reading the code and searching it. What this does not cover: a real iPhone, real AI keys, an outside security tester.

| Area | Result |
|---|---|
| Logging | No Log/print/NSLog calls in either app, so nothing private reaches the system log. |
| Secrets in the repo | None. The only key-like text is fake keys in tests. No keystore, .env or local.properties files are committed. |
| Network | Everything is HTTPS. The only plain http is localhost for a local AI model, and Apple Maps links. |
| Android backup | allowBackup=false, so Google cloud backup never copies the data. |
| Android permissions | Each one is used by a feature (location, mic, Nearby/Wi-Fi, notifications). Exported components are the launcher and the share/open handlers only. |
| iPhone storage | Files use complete file protection; keys and PIN secrets are in the Keychain. |
| Locks | PIN is PBKDF2 hashed; duress PIN opens an empty decoy folder; wipe after N wrong PINs. |
| Group files | AES-256-GCM, group ID bound in the header; strangers on Wi-Fi sync get no answer. |
| Privacy of requests | Weather sends position rounded to ~1 km; nearby sends coordinates; AI text is scrubbed of document numbers before sending. |
| Public repo | Single clean commit lineage, noreply author. |

Known limits: see docs/PARITY.md (forced differences) and the "not verified on a real device" list in the final report.
