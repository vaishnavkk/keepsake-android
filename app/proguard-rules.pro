# Keepsake Release R8 / ProGuard Rules

# Keep @Keep annotated classes and members
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Room Database (entities, DAOs, and generated _Impl classes)
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class com.keepsake.gallery.data.local.** { *; }

# WorkManager Workers (instantiated via reflection by WorkerFactory)
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep public class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.keepsake.gallery.ai.VibeIndexingWorker { *; }
-keep class com.keepsake.gallery.ai.VibeVerificationWorker { *; }
-keep class com.keepsake.gallery.ai.VibeRefinementWorker { *; }
-keep class com.keepsake.gallery.reminders.MemoryReminderWorker { *; }

# ML Kit (Face Detection, Image Labeling, Text Recognition) + Google Play Services tasks
-keep class com.google.mlkit.** { *; }
-keepclassmembers class com.google.mlkit.** { *; }
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.android.gms.tasks.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Coil Image Loading
-keep class coil.** { *; }
-dontwarn coil.**

# Coroutines & Kotlin metadata safety
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
-dontwarn org.codehaus.mojo.**
-dontwarn javax.annotation.**
