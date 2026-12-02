# Size and speed (Android)

Goal: a helpful app must not take much room or slow the phone. The APK is handed out directly (not through Play), and its native
libraries are stored uncompressed, so **installed size is about the APK size**. All numbers below were measured on this PC (APK
contents with a zip listing, run-time on the x86_64 Android 16 emulator, where only the *relative* change means anything).
No feature was removed.

## Result (arm64 release APK, the file to hand out)

| | Before | After |
|---|---|---|
| APK file, 64-bit (arm64-v8a) | 104.8 MB | **69.4 MB** (-34 %) |
| APK file, universal (arm64 + 32-bit) as it was handed out | about 163 MB (the 104.8 plus 58.0 of 32-bit libraries) | not the default; about 69 MB + 41 MB of 32-bit libraries (estimate, not built) |
| Native libraries (arm64) | 81.4 MB | 56.5 MB |
| Dex (code) raw / in APK | 42.1 MB / 12.4 MB | 12.5 MB / 5.1 MB |
| Destination photos | 8.1 MB (89 JPEG) | 5.3 MB (89 WebP) |
| Resources (res + arsc) raw | 2.2 MB | 1.8 MB |
| Memory (PSS) on the Home screen (emulator) | 70.0 MB | 53.8 MB |
| Cold start to first frame, median of 9 (emulator) | 1189 ms | 1264 ms (no real change, see below) |
| Optional "Clearer listening" (Whisper) | 24.9 MB engine inside every APK | 0 MB until the user switches it on, then 25 MB downloaded (a 9 MB transfer) |

"Before" is commit `575bcd6` built with `assembleRelease -Parm64only` (and `-Pwithx86` for the run-time numbers).

## What was changed, and what each change gave

1. **64-bit file is now the default build** (`assembleRelease`). 32-bit libraries were 58 MB of the old universal file. Phones sold in
   about the last 8 years are 64-bit; a phone that is 32-bit only cannot install the 64-bit file ("App not installed"). For those, build
   `-Puniversal` (64 + 32 bit, about 30 MB bigger) and name it `TravelBuddy-universal.apk`; it updates and is updated by the 64-bit file
   (same key). On a 32-bit phone Clearer listening (Whisper) is not offered: the app says so and keeps the normal listening.
2. **Code shrinking.** R8 and resource shrinking were already on, but the rules kept the whole Anthropic SDK and Jackson (about 19,000
   unused model classes). The SDK ships its own correct rules (`META-INF/proguard/anthropic-java-core.pro`), so the blanket keep was
   removed: dex 42.1 MB to 12.5 MB raw (12.4 to 5.1 MB in the APK). Kept on purpose: MapLibre (native code calls back into Java by name),
   ML Kit, sherpa-onnx, Vosk and JNA, SQLCipher (their own rules plus ours), and the app's own class names (readable crash reports).
3. **Photos to WebP.** 89 files, max 800 px wide, quality 75: 8.09 MB to 5.28 MB (-35 %), looks the same (checked by eye). The shared JPEGs
   in `app/src/main/assets/destinations/img` stay because the iOS project reads that folder; Android packages the WebP copies from
   `app/src/androidAssets` and leaves the JPEGs out (`ignoreAssetsPattern`). Loading was already lazy and downsampled (three bucket sizes,
   off the main thread, small memory cache), so nothing to change there. Credits are unaffected (same photos, same authors).
4. **Whisper engine no longer inside the APK** (24.9 MB). See the next section.
5. **Resource languages**: `resourceConfigurations += "en"` (the app's own text is English only): about 0.45 MB.
6. **Baseline Profile**: library profiles were already merged; `src/main/baseline-prof.txt` (hand written) now adds the app's startup classes,
   with the `profileinstaller` dependency made explicit.
7. **Background work**: the daily rate refresh now also waits for "battery not low". Everything else was already light (see Background audit).

## Clearer listening (Whisper): the engine is downloaded on demand

Done, and tested on an Android 16 emulator.

* The APK holds only the sherpa-onnx Kotlin classes (260 KB, committed as `app/libs/sherpa-onnx-classes-2.0.3.jar`) and a **696-byte empty
  placeholder library** per ABI (`app/src/main/jniLibs`, made by `python app/tools/make_stub_so.py`, no compiler needed). The sherpa
  classes call `System.loadLibrary("sherpa-onnx-jni")` the first time they are touched, which only searches the APK's own library
  folder; the placeholder makes that call succeed, and Android then finds the real JNI functions in the real library, which the app
  loaded earlier by path.
* `speech/WhisperNative.kt`: only when the user switches Clearer listening on, it fetches the one library for this phone from the pinned
  official release (sherpa-onnx v2.0.3, `.aar` on GitHub) with an HTTP range request for just that file inside the archive (arm64: 9.3 MB
  transferred, 24.9 MB unpacked), continues an interrupted download, checks free space first (`logic/FreeSpace`), unpacks it, verifies the
  pinned SHA-256 and size, makes it **read-only**, and keeps it in the app's private folder (`files/whisper-engine/<abi>/`). It is then
  loaded with `System.load`. The model download (`WhisperModels`) fetches the engine first, then the model, with one combined progress bar.
* Android rules: since Android 10 an app may not *execute* files from its data folder, but loading a shared library from there with
  `System.load` is allowed, and Android 14 only demands that dynamically loaded code files are read-only, which they are. It worked on the
  Android 16 emulator (download, checksum, read-only, load, a JNI call). Not tried on real phones or on Android 10 to 13.
* Safe when absent: `WhisperModels.isInstalled` / `WhisperPrefs.activeModel` are false unless both model and engine are present, so every
  caller falls back to the normal listening; `WhisperEngines.get` loads the engine first and throws a plain-words `SpeechException`
  (already handled by the callers) if it cannot. A 32-bit phone gets "needs a 64-bit phone".
* Delete: `WhisperModels.delete` removes the model, and when no model is left also the engine (about 25 MB back).
* Real numbers for the UI text are constants next to the hashes: `WhisperNative.installedMb()` (25), `downloadMb()` (9), and
  `WhisperModels.Entry.mb` for the models (153 and 358 MB as binary MB, see the entries).
* Risks to know: the engine depends on GitHub keeping the v2.0.3 release file (the SHA-256 is pinned, so a changed file is refused, but a
  removed one cannot be downloaded: then Clearer listening says "download failed" and the normal listening carries on). The hand-built
  placeholder is verified on x86_64; the arm64 one differs only in the ELF machine number but has not run on an arm64 device.

## How R8 was tested

* Unit tests: `.\gradlew.bat testDebugUnitTest` (all pass, including the new `WhisperNativeTest`).
* The existing instrumented suite on the emulator with a **real shrunk, renamed and optimised** build (not debuggable), which exercises the
  libraries through R8: `.\gradlew.bat connectedDebugAndroidTest -PminifyDebug -PminifyNotDebuggable -Pwithx86 -PtestIdSuffix=.slim`
  with the classes AiDeviceTest (Anthropic SDK against a fake server), EncryptedDbTest (Room + SQLCipher), MapOfflineTest (MapLibre),
  OfflineSpeechTest (Vosk + JNA), WidgetDeviceTest, LangPackTest (ML Kit translate), SlimBuildTest (WebP photos, engine download and
  load). Result: all passed except the engine test, which found the placeholder library was not accepted by Android's linker; fixed
  (section headers added) and re-run: passed.
* The shrunk **release** APK (x86_64 build, `-Pwithx86`) was installed, unlocked through the real device lock prompt, and the Home,
  Translate, Explore (map shown), Trip and Money screens were opened with no crash. Camera/OCR, the PIN lock, backup and notifications were
  covered only by the instrumented tests above, not by hand on the release build.
* The release signing flow was not changed.

## Looked at, not changed

* ML Kit Text Recognition bundled (libmlkit_google_ocr_pipeline 11.1 MB + 1.3 MB assets): the unbundled Play-services variant would save about
  12 MB but needs Google Play services and a model download on first use, so camera translate would stop working offline. Not switched.
  (Chinese, Japanese, Korean and Devanagari already download on demand.)
* ML Kit Translate (libtranslate_jni 16.4 MB): no smaller or unbundled variant exists.
* Vosk (libvosk 10.0 MB) and the models: no slimmer official build; it is the offline fallback on every phone, so kept.
* MapLibre (libmaplibre 13.1 MB): `org.maplibre.gl:android-sdk` is already the OpenGL ES build, the lighter one (the Vulkan one is separate).
* SQLCipher 4.5.6: 4.9.0 is 0.6 MB smaller in the compressed AAR, but moving the encrypted database to a new SQLCipher is not worth the risk for that.
* Cormorant Garamond variable font (1.2 MB): shared with iOS (`ios/project.yml`), and subsetting needs a tool that is not installed; not changed.
* material-icons-extended: R8 removes the unused icons (it does not show in the dex any more); nothing to do.
* No unused dependency or permission was found: each library has a caller, and every permission has a feature behind it.
* Tried and kept out: nothing was reverted. WebP at quality 65 would save another 0.6 MB; not worth the visible loss.

## Startup and memory

* Cold start (`adb shell am start -W`, median of 9 after one warm-up, emulator): 1189 ms before, 1264 ms after: the same within noise (range
  1054 to 1329 ms after, 1116 to 1491 ms before). A fresh install on the emulator runs before the Baseline Profile is compiled, so this test
  cannot show its benefit; it will help on phones after the first background dexopt. Treat the speed gain from the profile as unproven.
* Memory on the Home screen: 70.0 MB to 53.8 MB PSS (less code in memory, smaller Java heap).
* Application.onCreate only installs the crash reporter (cheap). In `MainActivity`, the first `LaunchedEffect(Unit)` (purge transcripts,
  `gateway.tidy()`, `Travels.autoLog`, `Snapshots.take`, scheduling, `EventReminders.rescheduleAll`) runs on the main dispatcher. **Suggested
  change for whoever owns MainActivity** (not edited here): wrap its body in `withContext(Dispatchers.IO) { ... }` (the Room calls already
  suspend, but `Snapshots.take` copies files) so the first frames never wait for it.

## Background audit (battery)

* WorkManager: `doc_expiry` once a day (reads the encrypted DB, posts a notice only if something expires; cheap), `daily_sync` once a day on
  a network (now also battery-not-low; one small rate table), plan reminders and the check-in as one-time delayed jobs created only when the user
  creates them. No exact alarms, no wake locks, no always-on service.
* The only foreground service is the Conversation mode (microphone), started by the user and stopped with a visible notification.
* Widgets: "Take me back" never refreshes by itself; the currency widget refreshes hourly from saved rates (no network), the minimum Android allows.
* Boot receiver only re-creates the reminders after a restart.

## Building the final APK

```
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleRelease               # 64-bit file: app\build\outputs\apk\release\app-release.apk   (the one to hand out)
.\gradlew.bat assembleRelease -Puniversal   # only for a 32-bit-only phone: bigger
```
`keystore.properties` must be present for the permanent key (docs/SIGNING.md). For testing on the PC emulator add `-Pwithx86` (never hand that file out).
`-PtestIdSuffix=.slim` installs a build next to another copy of the app (never hand that file out either).

## Not tested

Real phones of any kind (the emulator is x86_64; the arm64 placeholder library and the arm64 engine download were never run on arm64),
Android 10 to 13, the 32-bit universal build, and speed on slow phones.

## Second round (final polish pass)

arm64 release APK, unsigned/debug-signed build for measuring: 71,405,232 bytes (71.4 MB, 68.1 MiB) before this round's change, 71,302,857 bytes after.
The first-round table says 69.4 MB: the app grew about 2 MB since (CameraX + ML Kit language-id native library 1.0 MB, new screens in dex, about 0.7 MB).

| Part (MiB, in the APK) | Size |
|---|---|
| Native libraries (translate 15.6, maplibre 12.5, ML Kit OCR 10.5, vosk 9.6, sqlcipher 5.5, language-id 1.0, other 0.2) | 54.9 |
| Assets (WebP photos, OCR models) | 6.3 |
| Dex | 5.8 |
| Resources (res + arsc) | 0.7 |
| META-INF and other | 0.2 |

Done: dropped META-INF/native-image/** (Anthropic SDK GraalVM config, -0.1 MB); baseline profile now also covers the shell bars, Home and its cards, Trip dashboard, My trips, Money, money stores and the PIN code.
Checked and kept: every dependency in build.gradle.kts is imported by the code; the app's own resources are only 1.2 MB (the font and the widgets); ML Kit Chinese/Japanese/Korean/Devanagari are Play-services downloads (no APK cost). Not removed: the bundled Latin OCR pipeline (10.5 MB). Switching it to the Play-services version would save about 11 MB but the first scan would then need internet, which is a behaviour change: owner's decision.
