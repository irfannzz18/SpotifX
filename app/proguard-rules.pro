# Keep JavaScript bridge methods visible to Android WebView.
-keepclassmembers class com.spotifx.app.WebAppBridge {
    @android.webkit.JavascriptInterface <methods>;
}
