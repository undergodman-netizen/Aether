# Add project specific ProGuard rules here.

# Kotlinx Serialization (Navigation routes and ink stroke persistence)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.navigation.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.model.**$$serializer { *; }
-keepclassmembers class com.example.navigation.** {
    *** Companion;
}
-keepclassmembers class com.example.model.** {
    *** Companion;
}

# Room entities and database
-keep class com.example.data.*Entity { *; }
-keep class com.example.data.VideoWithStudyStats { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
