package com.example.webview

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import com.example.util.UrlValidator

/**
 * JavaScript bridge exposed to the HaiWall web app as `window.HaiWallAndroid`.
 *
 * Contract:
 *   window.HaiWallAndroid.applyWallpaper(url: string)
 */
class HaiWallJsBridge(
    private val onApplyWallpaper: (String) -> Unit,
    private val onInvalidUrl: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun applyWallpaper(url: String?) {
        val candidate = url?.trim().orEmpty()
        if (!UrlValidator.isValidHttpsUrl(candidate)) {
            mainHandler.post { onInvalidUrl() }
            return
        }
        mainHandler.post { onApplyWallpaper(candidate) }
    }

    companion object {
        const val BRIDGE_NAME = "HaiWallAndroid"
    }
}
