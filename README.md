# HaiWall (Android)

Developed by **Haldarai** · Application ID: `com.HaiWall` · Website: [https://haiwall.vercel.app](https://haiwall.vercel.app)

HaiWall wraps the HaiWall web app in a Material 3 Jetpack Compose WebView shell. Instead of saving files to device storage, tapping a wallpaper's download button triggers `window.HaiWallAndroid.applyWallpaper(url)`, opens a native Material 3 bottom sheet, fetches the image strictly in memory with Coil, center-crops it to the device screen aspect ratio, and applies it directly via `WallpaperManager` (Home screen, Lock screen, or Both).

## Key Details
- **Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `SET_WALLPAPER` (no storage permissions).
- **Security:** HTTPS-only (`network_security_config.xml`), cleartext traffic and mixed content disabled, strict HTTPS validation on the JS bridge.
- **No hardcoded Firebase config:** The app only loads the hosted web app.
- **Replacing the icon:** If you want to swap in your own `icon.png`, replace the drawable referenced by `app/src/main/res/drawable/ic_launcher_foreground.xml` and `ic_splash_icon.xml`, plus the fallback raster PNGs in `app/src/main/res/mipmap-*/`.

## Open in Android Studio
1. Install the latest stable **Android Studio** with **JDK 11+**.
2. Choose **File → Open…** and select this project root folder (`HaiWall`).
3. Wait for Gradle Sync to download dependencies and resolve the SDK.

## Build a Debug APK
From the project root:

```bash
./gradlew :app:assembleDebug
```

Output path:
```
app/build/outputs/apk/debug/app-debug.apk
```

Or click **Run** in Android Studio to install directly onto a connected device or emulator.

## Build & Sign a Release AAB (Google Play)
Release builds have **R8 minification**, **resource shrinking**, and `@JavascriptInterface` ProGuard rules enabled (`app/proguard-rules.pro`).

1. Generate an upload keystore (one-time):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Export the signing environment variables:
   ```bash
   export KEYSTORE_PATH=/path/to/my-upload-key.jks
   export STORE_PASSWORD=your_keystore_password
   export KEY_PASSWORD=your_key_password
   ```
3. Build the signed Android App Bundle:
   ```bash
   ./gradlew :app:bundleRelease
   ```

Output path:
```
app/build/outputs/bundle/release/app-release.aab
```

You can also use **Build → Generate Signed App Bundle / APK…** in Android Studio.
