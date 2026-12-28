# Keep Kotlinx Serialization models and companions
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.twetf.dividend.data.**$$serializer { *; }
-keepclassmembers class com.twetf.dividend.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.twetf.dividend.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep BillingClient
-keep class com.android.billingclient.api.** { *; }
