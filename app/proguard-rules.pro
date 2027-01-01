# Keep JNI entry points
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.voxpass.app.core.audio.NativeAudioBridge { *; }

# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.voxpass.app.**$$serializer { *; }
-keepclassmembers class com.voxpass.app.** { *** Companion; }
-keepclasseswithmembers class com.voxpass.app.** { kotlinx.serialization.KSerializer serializer(...); }
