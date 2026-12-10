# CineVault Release R8 / ProGuard Rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Retrofit & OkHttp
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# Moshi generated adapters and DTOs
-keep class com.example.data.remote.** { *; }
-keep class com.example.model.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class com.example.data.local.** { *; }

# Keep Compose & Activity entry points
-keep public class com.example.MainActivity { *; }
