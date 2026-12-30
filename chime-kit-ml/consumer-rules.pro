# Keep chime-kit-ml public API surface
-keep public class com.chimekit.ml.** { public *; }

# Keep Amazon Chime SDK ML background filter processors and JNI entry points
-keep class com.amazonaws.services.chime.sdk.meetings.audiovideo.video.backgroundfilter.** { *; }
-keep class software.aws.chimesdk.** { *; }

# Keep TensorFlow Lite runtime classes used by Chime background segmentation
-keep class org.tensorflow.lite.** { *; }
-keepclassmembers class * {
    native <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-dontwarn org.tensorflow.lite.**
