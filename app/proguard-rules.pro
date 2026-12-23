# Keep bundled Mozilla GeckoView JNI / reflection / native bridges
-keep class org.mozilla.gecko.** { *; }
-keep class org.mozilla.geckoview.** { *; }
-dontwarn org.mozilla.gecko.**
-dontwarn org.mozilla.geckoview.**
-dontwarn com.google.android.gms.**

# Keep embedded Tor JNI service & native callbacks (tor-android)
-keep class org.torproject.jni.** { *; }
-keep class net.freehaven.tor.control.** { *; }
-dontwarn net.freehaven.tor.control.**
-dontwarn org.torproject.jni.**

# Keep LocalBroadcastManager used internally by tor-android
-keep class androidx.localbroadcastmanager.** { *; }

# Keep raw resources (Oganesson Shields blocklist & Tor geoip/geoip6 files)
-keepclassmembers class **.R$raw {
    public static <fields>;
}
