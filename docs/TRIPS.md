# My trips: how anyone can write a trip file

A travel agent, a friend or a family member can prepare a whole trip once and send it to you as ONE file or ONE piece of text. You import it in the app (More, My trips) and the trip appears everywhere: Plan items with reminders, the hotel as a saved place, the contacts with call buttons, a countdown, directions, and the Pickup name card. It all works offline. Nothing is sent anywhere, and no sign-up or signature is needed.

## Writing the file

Copy `docs/trip-example.json` and change it. It is plain text (JSON). Keep the quote marks and commas as in the example.

Top of the file:
- `v`: always `1`.
- `id`: a unique name for this trip, like `TRIP-2027-0212-SUI`. If you send a corrected version later, KEEP THE SAME id. The app then replaces the old trip instead of adding a second one.
- `title`, `client` (who it was prepared for), `travellers` (list of names).
- `startDay`, `endDay`: written `2027-02-12` (year-month-day).
- `tz`: the time zone where the trip happens, like `Europe/Zurich`. If you leave it out it is `Asia/Kolkata`. All times in the file are local time in this zone, and reminders use it.
- `notes`: anything for the whole trip.

`hotel` (optional): `name`, `address`, `phone`, `lat`, `lon`, `notes`. If `lat` and `lon` are filled, the hotel is saved in My places and becomes "my hotel" for Take me back.

`contacts`: a list of `role`, `name`, `phone`. Number them from 0: the first contact is 0, the next is 1.

`days`: each day has a `date`, a `title` and `items`. Each item has:
- `time`: `HH:mm` (24 hour). Leave it out for "any time" (the Plan gets 09:00).
- `kind`: one of `FLIGHT`, `STAY`, `TRANSFER`, `DINING`, `ACTIVITY`, `NOTE`.
- `title` (needed), `place`, `lat`, `lon` (these give a Directions button), `notes`, `confirmation` (the traveller can tap it to copy), `contactIndex` (the contact to call for this item, for example the driver for a transfer).

Limits: up to 60 days, up to 60 items a day, about 200 KB. A trip that ended more than 30 days ago is refused. If something is wrong the app says so in plain English and adds nothing.

## Sending it

Send the JSON file itself (named for example `my-trip.json`), or paste its text into a message. Older packed files that start with `XPT1-` (extension `.xptrip`) still open, and the app ignores any signature part.

## Importing

1. Open the app, go to More, then My trips.
2. Paste the text, or tap Choose file. Opening a shared trip file with Travel Buddy, or a `travelbuddy://trip?code=...` link, imports it directly.
3. The days, hotel, contacts and reminders appear in the app. Delete a trip any time: only the Plan items and the hotel place it added are removed.
