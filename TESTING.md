# HaiWall Manual Test Matrix

Run unit tests first before starting device verification:

```bash
./gradlew :app:testDebugUnitTest
```

Verify the **release** build (with R8 minification, resource shrinking, and Baseline Profile compiled) when testing low-end startup and memory:

```bash
./gradlew :app:assembleRelease
```

## Core Checklist (verify on each target)
- Splash screen displays yellow `#FEF08A` + sticker badge and dismisses when the first page finishes loading (max 3 s).
- `https://haiwall.vercel.app` loads smoothly with no overscroll glow and `textZoom = 100`.
- Internal links stay in the WebView; external links open in the system browser.
- Tapping **Download** does **not** save any file to Downloads/Gallery; opens the native Material 3 bottom sheet via `window.HaiWallAndroid.applyWallpaper(url)`.
- **Apply** flow transitions `Idle → Loading → Success` (auto-dismiss in 2 s + **Done** button) and `Idle → Loading → Failed` (**Try again** + **Close**, no auto-dismiss).
- Dismissing the sheet or tapping **Cancel** while applying cancels in-flight network/bitmap work cleanly.
- HTML5 fullscreen (**Preview** button) enters immersive mode and exits cleanly on Back.
- Back button order: exit fullscreen → `webView.goBack()` → double-back-to-exit Snackbar.
- No StrictMode violations (disk/network on main thread, leaked closeables/activities) in Logcat on debug builds.

## Device & Condition Test Matrix

| # | Target / Condition | Focus Areas | Expected Result | Status |
|---|---|---|---|---|
| 1 | **Android 7.0 (API 24)** | Legacy WebView package check, `WallpaperManager.setBitmap` with `FLAG_SYSTEM`/`FLAG_LOCK`, display metrics fallback, legacy mipmap icons | App launches cleanly without `NoSuchMethodError`; wallpapers apply to Home, Lock, and Both | [ ] |
| 2 | **Android 9 (API 28)** | Display cutout (`shortEdges`), HTTPS-only `network_security_config`, StrictMode non-SDK API checks | Content avoids notch; HTTP links blocked; zero crashes | [ ] |
| 3 | **Android 12 (API 31)** | `androidx.core:core-splashscreen` animated icon inside circular mask, `maximumWindowMetrics` | Splash badge centered with no clipping; holds until load or 3 s | [ ] |
| 4 | **Android 14 (API 34)** | Predictive/system gestures, monochrome themed icon, edge-to-edge system bar icon contrast | Themed icon tints properly; status & nav bar icons readable in light/dark | [ ] |
| 5 | **Latest Android (API 36)** | Edge-to-edge enforcement, large screen resizability, R8 release AAB | Full compatibility; no clipped insets or regressions | [ ] |
| 6 | **2 GB RAM / Low-end device** | `isLowEnd = true` (`isLowRamDevice` or `<128 MB` heap), no confetti/heavy animations, 1600 px bitmap cap, `RGB_565`, no OOM | Smooth sheet fade transitions; wallpaper applies without OOM or ANR | [ ] |
| 7 | **Small 5" phone (Compact)** | Portrait lock, full-width bottom sheet, 48 dp+ touch targets, scrollable sheet | No clipped buttons or overlapping labels; 9:16 preview balanced | [ ] |
| 8 | **Large flagship phone (1440×3200)** | 2160 px long-edge cap, `ARGB_8888`, crisp center-crop, gesture & 3-button nav | Sharp wallpaper without distortion; bottom bar inset handled | [ ] |
| 9 | **Foldable (folded ↔ unfolded)** | Compact ↔ Medium/Expanded transition, `configChanges`, posture change, unlocked orientation when unfolded | WebView does **not** reload; bottom sheet centers at max `560 dp` with 9:16 preview | [ ] |
| 10 | **10" Tablet (Expanded)** | All orientations allowed, split-screen / multi-window resize | Sheet centered at max `560 dp`; state preserved across rotation and resize | [ ] |
| 11 | **Slow / Metered network (2G/3G)** | `isSlowOrMetered = true`, smaller preview decode (`360×640`), 15 s connect / 30 s read timeout, 2x exponential backoff retry | Preview loads promptly; transient IO failures retry cleanly | [ ] |
| 12 | **Airplane mode / Offline** | `LOAD_CACHE_ELSE_NETWORK`, Offline empty screen, auto-reload on reconnect, apply shows "No internet connection" | Clean empty state; auto-reloads when connectivity returns; callback unregistered in `onDestroy` | [ ] |
| 13 | **Dark mode** | Dynamic light/dark system toggle (`uiMode` configChange), system bar icon colors, sheet/offline/WebView screens | Instant theme update without reloading WebView; crisp contrast | [ ] |
| 14 | **Font scale 200% + largest display size** | Target options switch to vertical selectable cards (`fontScale >= 1.4`), flexible button heights, scrollable screens | Zero clipped or truncated text across bottom sheet, offline, and WebView update screens | [ ] |
| 15 | **Accessibility: Remove animations + TalkBack** | `ANIMATOR_DURATION_SCALE = 0`, `liveRegion` announcements on Success/Failed, `contentDescription` on all icons | Static checkmark/X without motion; TalkBack announces result automatically | [ ] |
| 16 | **Missing / Outdated WebView** | Disable Android System WebView (or test `< v80`) | Friendly `WebViewUnavailableScreen` with **Update WebView** button opening Play Store | [ ] |
| 17 | **Renderer crash (`onRenderProcessGone`)** | Simulate via `chrome://crash` or `adb shell am kill` on sandboxed renderer | App does **not** crash; WebView recreates and reloads last URL seamlessly | [ ] |
| 18 | **OEM wallpaper restrictions** | Samsung, Xiaomi (MIUI/HyperOS), Oppo (ColorOS), Vivo (Funtouch), Huawei (EMUI) with wallpaper change locked | Maps `SecurityException`/`IllegalStateException` to `"Wallpaper change is not allowed on this device"` | [ ] |
