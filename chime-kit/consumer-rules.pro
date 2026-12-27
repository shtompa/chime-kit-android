# Keep Amazon Chime SDK public classes and JNI entry points
-keep class com.amazonaws.services.chime.** { *; }
-keep class software.aws.chimesdk.** { *; }
-keep class org.amazon.chime.webrtc.** { *; }
-keep class com.xeno.lib.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod

# Keep chime-kit public API and Parcelable models
-keep class com.chimekit.** { *; }
