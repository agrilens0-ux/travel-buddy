# TravelMate group file format, version 1

This is the exact format that Android uses, written so an iPhone app or a web page can read and write the same files and join the same groups.
The Android source of truth is `app/src/main/java/com/travelmate/app/logic/GroupLogic.kt` and `GroupPacket.kt`. Golden examples (an encrypted file, an
invitation, nine merge cases and three settle-up cases) are in `docs/ios/test-vectors.json`; an implementation is correct when it reproduces all of them.
Compare packets by what they contain, not by the order of fields in the text.

## 1. Identifiers and keys
- **User ID:** `TM-` and three groups of four characters, separated by `-`, from the alphabet `0123456789ABCDEFGHJKMNPQRSTVWXYZ` (no I, L, O, U). Example `TM-4YXP-ZKWT-TP7K`. 60 random bits, made once on the phone and never changed.
- **Group ID:** `G-` and 12 characters from the same alphabet. Exactly 14 ASCII characters in all.
- **Group key:** 32 random bytes, written as base64url without padding.
- **Item ID** (an expense or a notice): `<userId>/<n>` where n is a counter that only the owner's phone increases (decimal, 1 to 9 digits). The part before `/` is the owner.

## 2. The invitation
`TMG1.` followed by base64url (no padding) of the UTF-8 JSON `{"g": groupId, "n": groupName, "k": keyBase64Url, "l": leaderUserId, "ln": leaderName, "m": maxMembers}`.
Find it inside any text with the pattern `TMG1\.[A-Za-z0-9_-]{20,4000}`. Accept only if: group ID valid, leader ID valid, key decodes to 32 bytes, `m` between 2 and 50, name not blank. Names are cleaned (control characters removed, trimmed, name at most 60, leader name at most 40 characters).
The QR code contains exactly this text.

## 3. The update file (what is sent over WhatsApp, AirDrop, Bluetooth...)
Bytes, in order:
1. the ASCII text `TMG1` (4 bytes)
2. the group ID, ASCII (14 bytes), unencrypted so a phone knows which key to try
3. a random IV (12 bytes)
4. the ciphertext followed by the 16-byte GCM tag

Encryption is AES-256-GCM with the group key, a 128-bit tag, and **additional authenticated data = the ASCII text of bytes 1 and 2** (`"TMG1" + groupId`).
So changing the group ID in the clear makes opening fail. A file smaller than 4+14+12+16 bytes or larger than 8 MiB is refused.

## 4. The packet inside (UTF-8 JSON, version 1)
```
{ "v": 1, "g": groupId, "from": senderUserId, "at": sentAtMillis,
  "members":  [ { "u": userId, "n": name, "f": family, "p": phone|null, "j": joinedAtMillis, "t": updatedAtMillis, "r": removed, "rb": removedByUserId|null } ],
  "expenses": [ { "i": itemId, "o": ownerUserId, "ti": title, "a": amountInMinorUnits, "c": currency, "ca": category,
                  "p": payerUserId, "s": [sharedWithUserIds], "d": dateMillis, "t": updatedAtMillis, "x": deleted } ],
  "notices":  [ { "i": itemId, "k": "NOTICE"|"MEET", "tx": text, "la": lat|null, "lo": lon|null, "au": authorUserId, "at": postedAtMillis, "t": updatedAtMillis, "x": deleted } ] }
```
Amounts are whole minor units (cents). A packet with another `v` is refused ("from a newer version").

## 5. Cleaning what arrives (everything from another phone is untrusted)
- Text: control characters removed, trimmed. Member name at most 40, family at most 30, phone at most 24 (and it must contain a digit), expense title at most 100 (and not empty), category at most 20, notice text at most 300.
- IDs must match the formats in section 1. An item's owner must equal the part of its ID before `/`.
- Amount from 1 to 10^12. Currency exactly three letters (made upper case). Dates between 2000-01-01 and 2100-01-01 (milliseconds). Shared-with has at least one valid ID (duplicates dropped, at most 50).
- A notice has kind NOTICE or MEET; a latitude and longitude are kept only if both are valid.
- Reading limits: at most 100 members, 20,000 expenses and 200 notices per packet; extra entries are skipped.
- `removed` is only kept when `removedBy` is a valid user ID.
- An entry that fails any check is dropped and counted; the rest are used.

## 6. Merging a packet into what a phone knows
The group's `meta` is: group ID, leader user ID, maximum people (12 or 50). Merging is safe to repeat and to apply in any order.
- **Members:** a new person is added unless the group is full (counting people not removed), except that a removal entry for a person is accepted only when `removedBy` is the leader. For a known person: if already removed, nothing changes; a removal not made by the leader is refused; otherwise the entry with the larger `t` wins.
- **Expenses:** a new ID is added (up to 20,000). For a known ID: if the owner differs, refuse; otherwise the entry with the larger `t` wins. Deleting is just an edit with `x` true.
- **Notices:** accepted only if the author is the leader. A new ID is added; for a known ID the larger `t` wins.
- **Ties:** if two entries have equal `t`, build a fixed text for each: its fields in the order below, each written as text, joined by the character U+0001. Booleans are `true`/`false`, a missing value is empty, a latitude/longitude has exactly six decimals (dot, US style). The winner is the entry whose SHA-256 (of the UTF-8 text, written as 64 lower-case hex characters) is larger (equal hashes: the first one stays).
  - Member: `u, n, f, p, j, t, r, rb`
  - Expense: `i, o, ti, a, c, ca, p, s (sorted, joined by ","), d, t, x`
  - Notice: `i, k, tx, la, lo, au, at, t, x`
  The golden example "two edits at the same time" shows the result.
- Incoming entries are processed in ascending order of their ID (so the group-full and 20,000 limits cut the same entries on every phone).
- Only the 200 newest notices (by `t`, then by ID ascending) are kept.

## 7. Who pays whom
For each currency, in alphabetical order, skipping deleted expenses:
1. Each person's balance: take the expenses sorted by item ID. For an expense, take the shared-with people **sorted by user ID**, let `base = amount / n` (whole division) and `extra = amount % n`; the payer is credited the full amount, and each shared person is debited `base`, with the first `extra` people in that sorted order debited one more minor unit.
2. Units: a person with a non-blank family (or room) belongs to the unit `"F:" + family.trim().lowercased()`, with the label of the family as first written (trimmed); everyone else is their own unit, keyed by user ID, labelled with their name. Balances are added up per unit.
3. Debtors (negative) and creditors (positive) are each sorted by amount descending, then by unit key ascending. Match the first debtor with the first creditor for the smaller of the two amounts, repeat until everyone is even.
People are matched only by user ID, never by name.

## 8. Backups
The encrypted backup file (version 7) is described by the code in `backup/Backup.kt`: a password-based key (PBKDF2-SHA256, 210,000 rounds) and AES-GCM, with the same group data stored under `profile`, `groups`, `gmembers`, `gexpenses` and `gnotices`. An iPhone app that wants to restore an Android backup must read this format too.
