# Used only when a debug build is shrunk on purpose (-PminifyDebug) so tests can exercise the same
# shrinking and renaming that the release build applies to libraries. The app's own code is kept so the tests can reach it,
# and so is the Kotlin library, because the tests (but not the app) use parts of it.
-keep class com.travelmate.app.** { *; }
-dontwarn com.travelmate.app.**
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-dontwarn kotlin.**
-dontwarn kotlinx.**
