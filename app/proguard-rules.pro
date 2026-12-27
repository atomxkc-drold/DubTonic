# Keep Media3, Retrofit and kotlinx.serialization metadata used at runtime.
-keep class androidx.media3.session.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class com.dubtonic.app.**$$serializer { *; }
-keepclassmembers class com.dubtonic.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.dubtonic.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# jaudiotagger ships desktop-only artwork helpers that reference AWT; Android has no
# java.awt, and nothing calls that path here. Silence R8 so release builds can finish.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
