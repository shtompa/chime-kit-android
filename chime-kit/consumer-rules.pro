# Keep Amazon Chime SDK public classes and JNI entry points
-keep class com.amazonaws.services.chime.** { *; }
-keep class software.aws.chimesdk.** { *; }
-keep class org.amazon.chime.webrtc.** { *; }
-keep class com.xeno.lib.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod

# Keep chime-kit public API surface, Parcelable models, custom views, and service entry point
-keep public class com.chimekit.ChimeCallClient { public *; }
-keep public class com.chimekit.callback.** { public *; }
-keep public class com.chimekit.logging.** { public *; }
-keep public class com.chimekit.model.** { *; }
-keep public class com.chimekit.permission.** { public *; }
-keep public class com.chimekit.state.** { public *; }
-keep public class com.chimekit.video.** { public *; }
-keep public class com.chimekit.view.ChimeVideoView { public *; }
-keep public class com.chimekit.service.ChimeCallService { public *; }
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}
