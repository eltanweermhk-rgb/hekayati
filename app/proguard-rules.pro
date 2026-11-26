# Methods called from JavaScript must keep their names.
-keepclassmembers class com.hekayati.app.NativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
