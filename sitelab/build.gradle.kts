plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Price-reading lab (a one-day spike, see docs/compare/SPIKE-REPORT.md). A separate tiny app, debug-signed only; it never uses the release key.
android {
    namespace = "com.travelbuddy.sitelab"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.travelbuddy.sitelab"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1-spike"
        resourceConfigurations += "en"
    }
    buildTypes {
        debug { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.core:core:1.13.1")      // FileProvider for the share sheet
}
