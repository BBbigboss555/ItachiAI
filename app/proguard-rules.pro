# ProGuard rules for ITACHI AI (Phase 1 + Phase 2)

# Porcupine native JNI bindings
-keep class ai.picovoice.porcupine.** { *; }

# Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Retrofit / Gson (Phase 3 preparation)
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class retrofit2.** { *; }
-dontwarn retrofit2.**
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**

# Keep app data models for serialization
-keep class com.itachi.assistant.data.database.** { *; }
