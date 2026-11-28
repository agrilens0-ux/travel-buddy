# The whole TravelMate on iPhone: plan (2026-11-27)

Chosen by the user: option C, the full app on iPhone.

## The facts
- The Android app cannot run on iPhone. It must be rewritten in Swift/SwiftUI (about 16,700 lines of Kotlin to redo). This is a second project, not a port.
- iOS can only be compiled and tested on a Mac with Xcode. This PC is Windows: I can write Swift here but cannot compile or run it. Every iOS stage is "written, not yet run" until it runs on a Mac or a cloud Mac.
- Publishing needs an Apple Developer account (about US$99/year, check the current price) and Apple review (usually 1 to 3 days per version). TestFlight lets friends test before that.
- Android "Sync nearby" cannot talk to iPhone (Google Nearby vs Apple Multipeer). Update files shared by WhatsApp/AirDrop work across both. iPhone-to-iPhone nearby sync can use MultipeerConnectivity.
- Continuous background microphone listening is restricted on iOS; "Talk" will work while the app is open.

## Already done for iOS (this PC)
- `docs/GROUP_FORMAT.md`: exact file format, merge rules (including a portable tie-break), settle-up rules.
- `docs/ios/test-vectors.json`: golden examples. The Swift code is correct when it reproduces every one.

## Stages
1. Foundations: Xcode project, encrypted database (SQLCipher via GRDB), PIN/Face ID lock, app shell with the tab and More menu.
2. Travelling together: details, groups, invitation + QR, expenses, people, notices, who pays whom, update file share, nearby sync (Multipeer). Checked against the golden vectors.
3. Core tools: Home, expenses and currency, documents and vault, plan and reminders, SOS and check-in, essentials and time.
4. Maps and directions (MapLibre iOS, same routing service).
5. Translate, camera text and speech (Apple Translation, Vision, Speech).
6. AI (your own key), backup/restore (same encrypted format), widgets.
7. Polish, TestFlight, App Store submission.

## Equivalents
SQLCipher/GRDB for Room, UNUserNotificationCenter for WorkManager reminders, CoreLocation, LocalAuthentication, MessageUI for SMS, WidgetKit, VisionKit for QR scan, MapLibre Native iOS.

## What I need from you before any Swift is written
1. A Mac: do you have one, or will you use a cloud Mac / GitHub Actions macOS builds (needs a GitHub repository)?
2. An Apple Developer account (or willingness to buy one)?
3. Minimum iPhone software: I recommend iOS 17 or newer.
4. Order: group features first (recommended, it is the part with a test spec), then the rest?

## Honesty rules
Nothing is called working on iPhone until it ran on an iPhone or simulator. Privacy promise unchanged: details stay on the device.
