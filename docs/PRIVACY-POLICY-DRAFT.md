# Travel Buddy: Privacy Policy (DRAFT for the owner to review; not yet published)

DRAFT written 2026-12-30 from the audit in `docs/audit/03b-PRIVACY.md`, which lists every place the app contacts and where in the code. It replaces the claims in `docs/PRIVACY-POLICY.md` that the audit found to be wrong. Items in [brackets] are for the owner. This is not legal advice: have a lawyer review it before it is published, and then copy the same words into the in-app privacy page (`app/src/main/assets/help/privacy.md`).

Effective: [DATE]. Owner: [OWNER NAME]. Contact: [CONTACT EMAIL].

## The short version
- No accounts, no advertising, no analytics of our own, and no server run by us. We never receive your data.
- Your trips, expenses, documents, passwords, notes and chats are kept only on your phone. The database, documents, receipts, notes, conversations, imported trips and saved day plans are encrypted. A few smaller items (for example your settings, saved routes and the last price-comparison results) are kept in the app's private folder without extra encryption; other apps cannot read that folder, but someone with full control of the phone could.
- The app works without internet. Some features contact other companies' services when you use them. This page lists every one.

## What leaves your phone, and why
Because the app has no server, these requests go straight from your phone to the service named. Each service sees your phone's internet address (IP) and the request itself, and has its own privacy policy.

**Sent when you press a button (or open the screen for it)**
| What you do | Where it goes | What is sent |
|---|---|---|
| Ask for directions, or "Save routes between my places" | routing.openstreetmap.de (volunteer OpenStreetMap routing service) | Your start point and the destination as exact coordinates. "Save routes" sends your hotel, your saved places and your current position, one request per second. |
| Update nearby places, save a map area, "Get ready" | Overpass servers run by independent operators (overpass.openstreetmap.fr, overpass.private.coffee, overpass-api.de, overpass.kumi.systems). If one fails, the next one gets the same request. | The centre of the area, to about 1 metre, and a radius. |
| Read facts about a sight | wikipedia.org | Your position rounded to about 100 metres, or an article title. |
| Look up public holidays | date.nager.at | Year and country code. |
| Forecast | api.open-meteo.com | Your position rounded to about 1 km. This also happens when the Weather card is open, the forecast is old and you have already allowed location. |
| Download a language pack | Google (ML Kit, through Google Play services) | Which language. Google Play services may add its own device identifiers. |
| Download a speech model | alphacephei.com (Vosk models); huggingface.co and github.com (optional "Clearer listening") | Nothing except your internet address. |
| Use dictation or speech to text | Your phone's own speech service (usually Google) | The audio you speak. This is handled by that service, not by the app. |
| Open the map while online | tiles.openfreemap.org (OpenFreeMap) | Map tile requests, which show which area you are looking at. |
| Search prices (flights and hotels) | About 20 travel sites (for example Google Flights, Booking, Kayak, Momondo, Cleartrip, Skyscanner, MakeMyTrip) | Your route, dates, number of travellers and currency. After you accept the one-time consent, a search can start by itself when you open the screen. |
| Use the optional AI helper (only if you enter your own key) | The company whose key you entered (Anthropic, OpenAI, Google Gemini, or a server address you typed) | The text you ask. In the "Auto" translation mode your translations are also sent. With the Guide camera, the photo is sent. With Gemini listening, your recording is sent. Personal details are not removed from photos or audio. |

**Sent automatically, with no button**
- Exchange rates: once a day in the background, and when the Currency page opens with old rates. Nothing but your internet address is sent. (open.er-api.com)
- Google Play services may download the camera-translation text models by itself once the phone is online, and the translation component of Google (ML Kit) may send usage and performance information to Google. The app does not control this. [OWNER: confirm with a network capture before publishing; see audit item PRV-007.]
- Map tiles while you look at a map online (see above).

**Never sent by the app**: your contacts, your documents, your expenses, your notes, your passwords, your backups.

**Sharing you start yourself**: SOS and "Tell someone where I am" open your messaging app with a ready text and a map link; you press send. Group updates are encrypted files you send with any app, or exchange directly with a nearby phone over Bluetooth and Wi-Fi (Google Nearby, which uses Google Play services). Reports and backups you export go where you send them.

## Location
Your position is used on the phone for the compass, Take me back, the map and your trail. It leaves the phone only in the requests listed above (directions, nearby places, weather, Wikipedia) and in a message you send yourself. "Keep my trail" and background directions run only after you tap them, show a notification the whole time, and stop by themselves; they save the trail on your phone only. The app does not ask for background-location permission.

## Permissions
Location (maps, compass, trail, SOS text, directions), microphone (speech translation), camera (camera translation, document and receipt photos), notifications (reminders, trail and directions notice), Bluetooth and nearby Wi-Fi (group sync), vibration (turn alerts), start at boot (re-create reminders). Each is asked for only when you use the feature, and the app still works if you say no.

## Keeping data and deleting it
Everything is in the app's private storage. "Erase all data" in Menu, Backup and security removes the database, documents, receipts, notes, conversations, imported trips, saved plans, saved map areas and nearby-place lists, safety copies, the AI key and settings, and the PIN; downloaded language and speech packs stay (they hold no personal data). Uninstalling the app also removes it. Backup files you saved elsewhere are not touched.

## Children, changes, contact
The app is not directed at children under 13. We will say here when this page changes. Questions: [CONTACT EMAIL].

## Owner checklist before publishing
1. Fill in the owner name, contact email and date.
2. Have a lawyer review, including the price-comparison section (audit item LIC-003) and the travel-site list.
3. Decide about the services with usage limits (audit items LIC-001 routing server, LIC-002 weather) before a commercial launch.
4. Put the same text in the app (Menu, Help, Privacy policy) and in the Play Data safety form and the Apple privacy label.
