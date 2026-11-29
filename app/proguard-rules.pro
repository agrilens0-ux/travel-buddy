# High accuracy listening (sherpa-onnx): native code calls back into these classes by name
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Encrypted database
-keep class net.zetetic.database.** { *; }
-keep class androidx.sqlite.** { *; }

# Offline speech: the library talks to native code through JNA, which finds classes and methods by name
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn com.sun.jna.**
-dontwarn java.awt.**

# Anthropic SDK reads and writes JSON by reflection (Jackson). The SDK ships its own consumer rules (META-INF/proguard/anthropic-java-core.pro)
# that keep exactly what Jackson needs and let the ~19,000 unused model classes go. Do NOT add "-keep class com.anthropic.**" back here:
# it costs about 18 MB of dex (measured, docs/SIZE-AND-SPEED.md).
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-dontwarn com.anthropic.**
-dontwarn com.fasterxml.jackson.**
-dontwarn java.lang.management.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn kotlin.reflect.jvm.internal.**

-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn java.lang.reflect.AnnotatedType

# Network library
-dontwarn okhttp3.internal.platform.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Maps and offline translation
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Background work
-keep class * extends androidx.work.ListenableWorker { *; }

# Readable crash reports from the phone: keep line numbers and the app's own class and method names (a few hundred KB at most).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepnames class com.travelmate.app.**
-keepclassmembernames class com.travelmate.app.** { *; }
