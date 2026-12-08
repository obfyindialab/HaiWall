# ProGuard / R8 full-mode rules for HaiWall (by Haldarai)

# Keep all @JavascriptInterface annotations and annotated methods exposed to WebView
-keepattributes JavascriptInterface,AnnotationDefault,RuntimeVisibleAnnotations
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.webview.HaiWallJsBridge {
    public <init>(...);
    @android.webkit.JavascriptInterface public <methods>;
}

# Preserve line numbers for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp / Coil optional platform warnings suppression
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
