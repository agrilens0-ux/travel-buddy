import java.net.URL
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.travelmate.app"          // the code's package name (never shown to users); the public app id is applicationId below
    compileSdk = 36          // Google Play requires new uploads to target API 35 or higher (checked 2026-12-27); platform 36 is the one installed here

    // The permanent release key. Its details are read from keystore.properties in the project folder (never committed, see docs/SIGNING.md)
    // or from the environment variables TB_STORE_FILE, TB_STORE_PASSWORD, TB_KEY_ALIAS, TB_KEY_PASSWORD (for automatic builds).
    val keyProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    fun keyValue(prop: String, env: String): String? = keyProps.getProperty(prop) ?: System.getenv(env)
    val hasReleaseKey = keyValue("storeFile", "TB_STORE_FILE") != null
    signingConfigs {
        if (hasReleaseKey) create("release") {
            storeFile = file(keyValue("storeFile", "TB_STORE_FILE")!!)
            storePassword = keyValue("storePassword", "TB_STORE_PASSWORD")
            keyAlias = keyValue("keyAlias", "TB_KEY_ALIAS")
            keyPassword = keyValue("keyPassword", "TB_KEY_PASSWORD")
        }
    }

    defaultConfig {
        applicationId = "com.travelbuddy.app"          // the public app id: it can never change once the app is published or installed by real users
        minSdk = 26
        targetSdk = 36          // Play requires 36 for new apps and updates since 2026-08-31 (audit CMP-001). Android 15+ enforces edge-to-edge; 16 adds predictive back by default and ignores orientation locks on large screens
        versionCode = (project.findProperty("tmVersionCode") as String?)?.toInt() ?: 35      // raise with every build you hand out, so a newer APK always installs over an older one
        versionName = "0.23.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Default: the 64-bit APK (arm64-v8a), the smallest file, for every phone made in about the last 8 years. For the rare 32-bit-only
        // phone build with -Puniversal (64-bit and 32-bit in one, much bigger) or -Parm32only. See docs/SIZE-AND-SPEED.md.
        val abis = when {
            project.hasProperty("universal") -> listOf("arm64-v8a", "armeabi-v7a")
            project.hasProperty("arm32only") -> listOf("armeabi-v7a")
            project.hasProperty("withx86") -> listOf("arm64-v8a", "x86_64")        // only for testing on a PC emulator
            else -> listOf("arm64-v8a")
        }
        ndk { abiFilters += abis }
        // "Clearer listening" downloads a native engine library (a .so) from GitHub while the app runs. Google Play forbids downloading executable code,
        // so a build made for Play (an app bundle, or -PplayBuild) switches the feature off. APKs handed out directly keep it (audit CMP-003).
        val playBuild = project.hasProperty("playBuild") || gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
        buildConfigField("boolean", "CLEARER_LISTENING", (!playBuild).toString())
        resourceConfigurations += "en"        // the app's own text is English only; this drops the translations bundled inside libraries (~1 MB)
    }

    buildTypes {
        // Only for testing next to another copy of the app on the same emulator: -PtestIdSuffix=.slim gives the build the id com.travelbuddy.app.slim.
        // Never used for a build that is handed out.
        (project.findProperty("testIdSuffix") as String?)?.let { suffix -> defaultConfig.applicationIdSuffix = suffix }
        debug {
            // ./gradlew ... -PminifyDebug applies release-style shrinking to the debug build, to test libraries under it.
            if (project.hasProperty("minifyDebug")) {
                isMinifyEnabled = true
                // AGP skips renaming and optimising for a debuggable build; -PminifyNotDebuggable makes it a real (obfuscated, optimised) test build.
                if (project.hasProperty("minifyNotDebuggable")) isDebuggable = false
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-test.pro")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the permanent release key when it is available (keystore.properties). Without it the file is signed with the
            // local debug key: fine for trying it on your own phone, but such a file can never be updated by a properly signed one.
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            // A Play Store bundle must never be debug-signed: stop the build instead of warning.
            if (!hasReleaseKey) gradle.taskGraph.whenReady {
                if (allTasks.any { it.name == "bundleRelease" })          // exactly the bundle task: AGP has internal tasks such as bundleReleaseClassesToRuntimeJar that also contain the text
                    throw GradleException("bundleRelease needs the release key (keystore.properties or TB_STORE_FILE). Refusing to sign a Play bundle with the debug key.")
            }
            if (!hasReleaseKey) logger.warn("WARNING: no release key found (keystore.properties). This APK is signed with the debug key and must NOT be given to clients.")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // native-image config of the Anthropic SDK is for GraalVM desktop builds, never read on Android (3.9 MB unpacked, about 0.1 MB in the APK)
    packaging { resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/native-image/**") }

    // Destination photos: the shared folder app/src/main/assets/destinations/img holds the JPEGs (the iOS app reads them from there).
    // Android packages the smaller WebP copies of src/androidAssets instead and leaves the JPEGs out of the APK.
    sourceSets.getByName("main").assets.srcDir("src/androidAssets")
    androidResources { ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:!*.jpg" }
}

// High accuracy listening (optional Whisper): the sherpa-onnx Android library (Apache-2.0, k2-fsa/sherpa-onnx). It is not committed
// (40 MB); it is fetched once from the official GitHub release and its SHA-256 is checked. The speech MODEL is not part of the app.
// Only its Kotlin classes (classes.jar, 260 KB) go into the app. The native libraries inside the AAR (25 MB for arm64) are NOT packaged:
// the app downloads the one it needs when the user switches the feature on (speech/WhisperNative.kt, with the SHA-256 pinned there),
// and src/main/jniLibs holds a 408-byte empty placeholder so the classes' System.loadLibrary call succeeds (app/tools/make_stub_so.py).
val sherpaAar = file("libs/sherpa-onnx-static-link-onnxruntime-2.0.3.aar")
val sherpaClasses = file("libs/sherpa-onnx-classes-2.0.3.jar")
if (!sherpaClasses.exists() && !sherpaAar.exists()) {
    sherpaAar.parentFile.mkdirs()
    val tmp = File(sherpaAar.parentFile, sherpaAar.name + ".part")
    URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-static-link-onnxruntime-2.0.3.aar").openStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
    val sum = MessageDigest.getInstance("SHA-256").digest(tmp.readBytes()).joinToString("") { "%02x".format(it) }
    check(sum == "7744a3a8f08f017d59c2d8ed8d9b700345561f5abe9f4e06dc6eaef3a0b977b4") { "sherpa-onnx library has the wrong checksum: $sum" }
    check(tmp.renameTo(sherpaAar))
}
if (!sherpaClasses.exists()) {
    ZipFile(sherpaAar).use { z -> z.getInputStream(z.getEntry("classes.jar")).use { i -> sherpaClasses.outputStream().use { o -> i.copyTo(o) } } }
}

dependencies {
    implementation(files(sherpaClasses))
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.fragment:fragment-ktx:1.8.3")
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")      // installs the Baseline Profile (src/main/baseline-prof.txt) so the app starts faster

    // encrypted local database (no cloud)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("net.zetetic:sqlcipher-android:4.19.1@aar")
    implementation("androidx.sqlite:sqlite:2.4.0")

    // on-device translation: only the small language file is downloaded, text never leaves the phone
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // camera translate: reads text from photos on the phone. Latin script is built in; Chinese, Japanese,
    // Korean and Devanagari download on demand through Google Play services so the app stays small.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-chinese:16.0.1")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-japanese:16.0.1")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-korean:16.0.1")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-devanagari:16.0.1")

    // live camera translate: CameraX (preview + frame analysis + still capture) and ML Kit language identification (small bundled model, on the phone)
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("androidx.exifinterface:exifinterface:1.3.7")      // already inside the app through CameraX; named here because the gallery loader reads the photo's rotation

    // offline speech recognition that works on any phone (no dependency on Google's offline pack)
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    implementation("com.alphacephei:vosk-android:0.3.75")

    // maps: open source, no account or API key; saved areas work with no internet
    implementation("org.maplibre.gl:android-sdk:11.13.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // official Anthropic SDK (Pocket Guide and Day Planner, only when you paste your own key in Settings)
    implementation("com.anthropic:anthropic-java:3.13.0")

    // daily check for documents about to expire (works even when the app is closed)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // fingerprint / face / PIN lock
    implementation("androidx.biometric:biometric:1.1.0")

    // travelling together: make the group invitation as a QR code, and read one with the phone camera (no camera permission needed)
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // sync with friends' phones nearby over Bluetooth and Wi-Fi, with no internet (Google Nearby Connections)
    implementation("com.google.android.gms:play-services-nearby:19.3.0")


    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")      // the real JSON library for JVM tests (Android's is only a stub there)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
}
