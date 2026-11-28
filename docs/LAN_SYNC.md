# TravelMate Sync on Wi-Fi, version 1

Phones of one group that are on the same Wi-Fi (or on one phone's hotspot) swap the group's encrypted update file directly: no internet, no server.
Android and iPhone speak exactly this. The shared rules have golden examples in `docs/ios/lan-vectors.json`.

## Finding each other (Bonjour / mDNS)
- Service type `_travelmate._tcp`. The instance name is random and means nothing.
- TXT record keys: `v` = `1`; `t` = comma-separated group tags (each is the first 4 bytes of SHA-256 of the group ID, as 8 lowercase hex digits; at most 20); `u` = the phone owner's unique ID.
- No group name, key or person's name is announced. A phone ignores anything with another `v`, a bad `u`, or bad tags.
- Of any two phones, the one with the smaller `u` (string order) connects. Do not sync with the same friend again within 60 seconds. Stop by itself after 5 minutes.

## Talking (one TCP connection)
A frame is: the 4 ASCII letters `TML1`, the payload length as 4 bytes big-endian (1 to 8 MiB), then the payload. The payload is the encrypted update file of `docs/GROUP_FORMAT.md` section 3 (it starts with `TMG1` and the group ID).
1. The connecting phone sends one frame with its file for a group they share.
2. The other phone reads one frame (15 s limit). It looks at the group ID in the clear. If it has no key for that group, or the file does not open with that key, it closes the connection and says nothing (a stranger learns nothing). Otherwise it merges the file and answers with one frame holding its own file for that group, made after merging.
3. The connecting phone merges the answer. Both close. If two groups are shared, this is repeated on a new connection per group.
- A wrong first 4 letters, a zero length or a length over 8 MiB is refused immediately.
- Everything that matters is protected by the group's key (AES-256-GCM): a connection from outside the group can neither read nor change anything, and merging the same file twice changes nothing.

## What this cannot do
- It needs the phones on one network that lets them see each other. Many hotel and airport Wi-Fi networks block that ("client isolation"); a phone's own hotspot always works.
- It is not Bluetooth and does not work with no network at all.
