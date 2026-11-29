# App signing key (plain English)

Every Android app is signed with a secret key. **Android only installs an update over an existing app if both files were signed with the same key.** If the key is lost or changed, everyone has to uninstall the app (which erases their data) and install again. So this key matters more than the code.

## Facts
- **App id:** `com.travelbuddy.app` (what Android and the Play Store use to recognise the app; it can never change after real users have it).
- **Key file:** `travelbuddy-release.jks` (RSA 4096, valid until 2056).
- **Key details file:** `keystore.properties` (the file location and the password).
- **Where they are now:** `C:\Users\HP\.tm_tools\android-keys\` on the developer PC, and a copy of `keystore.properties` in the project folder (Git ignores it, so it is never uploaded).
- **Certificate fingerprint (SHA-256, safe to share):**
  `B3:84:77:6A:14:94:B6:0A:4E:BC:C9:17:99:32:F4:F9:54:36:32:B7:DF:24:C9:00:D4:76:5A:0B:8A:C7:D8:EC`

## What you must do now (5 minutes)
1. Copy **both** files in `C:\Users\HP\.tm_tools\android-keys\` (`travelbuddy-release.jks` and `keystore.properties`) to **two different safe places**: for example a password manager's secure file storage and a USB stick kept somewhere else. Not email, not WhatsApp, not a public cloud folder.
2. Never put them on GitHub. The project already ignores them.
3. Write down who knows where the copies are.

## If the key is lost
You cannot recover it. You would have to publish the app under a new id and ask everyone to reinstall. Two safe copies prevent this.

## Hand-over to a company or new owner
Give them both files and this page through a safe channel. If you use Google Play, turn on **Play App Signing**: Google then keeps the real signing key and you only keep an "upload key", which can be replaced if lost.

## How releases are built
`.\gradlew.bat assembleRelease` builds the **64-bit file (arm64-v8a), the one to hand out** (about 75 MB, see docs/SIZE-AND-SPEED.md). Only for a phone that is 32-bit only, build `.\gradlew.bat assembleRelease -Puniversal` (64-bit and 32-bit in one, about 30 MB bigger; name it `TravelBuddy-universal.apk`). Both are signed the same way and update each other. If `keystore.properties` is present the file is signed with the permanent key. If it is missing, Gradle prints a warning and signs with a temporary debug key: **never give such a file to clients**. Automatic builds can use the environment variables `TB_STORE_FILE`, `TB_STORE_PASSWORD`, `TB_KEY_ALIAS` and `TB_KEY_PASSWORD` instead.

To check a file: `apksigner verify --print-certs TravelBuddy-64bit.apk` (in the Android SDK build-tools). The SHA-256 above must match.
