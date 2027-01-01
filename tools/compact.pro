-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
# Preserve Java names and avoid aggressive optimization during the first shrink stage.
-keep,allowshrinking class io.nmd29.wvttsbridge.** { *; }
# Explicit JNI entry points: names and native-callable members are not shrinkable.
-keep class io.nmd29.wvttsbridge.PiperPhones { *; }
-keep class io.nmd29.wvttsbridge.SherpaLoader { *; }
-keep class io.nmd29.wvttsbridge.runtime.TranslationRuntime { *; }
-keep class io.nmd29.wvttsbridge.runtime.VietTinyText { *; }
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn androidx.annotation.VisibleForTesting
# Keep the complete ABI of active Sherpa/config/result classes. Only the retired
# online recognition and audio tagging API families may be removed by reachability.
# The pinned JNI has exported Java_* entry points, not JNI_OnLoad registration.
-keep class !com.k2fsa.sherpa.onnx.Online*,!com.k2fsa.sherpa.onnx.AudioTagging*,com.k2fsa.sherpa.onnx.** { *; }
-keep,allowshrinking class com.k2fsa.sherpa.onnx.Online* { *; }
-keep,allowshrinking class com.k2fsa.sherpa.onnx.AudioTagging* { *; }


-dontwarn org.jspecify.annotations.**

-keep class is.xyz.mpv.** { *; }
-keep interface kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep interface kotlinx.coroutines.CoroutineExceptionHandler { *; }

-keep class io.nmd29.wvttsbridge.subtitle_asr.TinyAsrRuntime { *; }
-keep class io.nmd29.wvttsbridge.runtime.DongLaoRuntime { *; }
