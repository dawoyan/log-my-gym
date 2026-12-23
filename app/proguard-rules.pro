# App code is small; keep it whole (lambdas, views built in code, receivers by name).
-keep class com.dawoyan.trainme.** { *; }
# On-device Gemma (LiteRT-LM) is called from native code.
-keep class com.google.ai.edge.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
-dontwarn com.google.ai.edge.**
-dontwarn org.jetbrains.annotations.**
# Loaded by name at start-up (ML Kit component registrars, WorkManager's Room database).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class androidx.work.** { *; }
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.startup.** { *; }
-dontobfuscate

-keep class com.google.android.gms.nearby.** { *; }
