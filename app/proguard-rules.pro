# Keep Kotlinx Serialization models & Navigation 3 route keys
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.dpdns.kaledhagag1.cinema.**$$serializer { *; }
-keepclassmembers class org.dpdns.kaledhagag1.cinema.** {
    *** Companion;
}
-keepclasseswithmembers class org.dpdns.kaledhagag1.cinema.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Media3 / OkHttp optional reflection warnings quiet
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
