-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class io.nmd29.wvttsbridge.** { *; }
-keep class is.xyz.mpv.MPV { *; }
-keep class is.xyz.mpv.MPV$* { *; }
-keep class is.xyz.mpv.MPVNode* { *; }
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn androidx.annotation.VisibleForTesting
-keep class com.k2fsa.sherpa.onnx.** { *; }


-dontwarn org.jspecify.annotations.**

-keep class is.xyz.mpv.** { *; }
-keep interface kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep interface kotlinx.coroutines.CoroutineExceptionHandler { *; }
