# GeckoView keeps native method names and reflection entry points.
-keepattributes *Annotation*
-keepclassmembernames class * {
    java.lang.Class class$(java.lang.String);
    java.lang.Class class$(java.lang.String, boolean);
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# AIDL parcelables cross the browser <-> extension processes and the
# microG fido service boundary; names must survive R8.
-keepnames class com.google.android.gms.fido.** implements android.os.Parcelable
-keepnames class com.google.android.gms.common.internal.safeparcel.**

-dontwarn org.mozilla.geckoview.**
