package com.example.webview

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.example.util.UrlValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns and configures the HaiWall [WebView] lifecycle, JS bridge (`window.HaiWallAndroid`),
 * offline cache fallback, HTML5 fullscreen custom view, and automatic recovery from
 * renderer crashes ([WebViewClient.onRenderProcessGone]).
 */
class HaiWallWebViewController(
    private val context: Context,
    savedState: Bundle?,
    initialOffline: Boolean,
    private val onPageStarted: () -> Unit,
    private val onProgressChanged: (Int) -> Unit,
    private val onPageFinished: () -> Unit,
    private val onMainFrameError: () -> Unit,
    private val onWallpaperRequested: (String) -> Unit,
    private val onInvalidWallpaperUrl: () -> Unit,
    private val onExternalBrowserMissing: () -> Unit,
    private val onFullscreenChanged: (Boolean) -> Unit,
    private val onWebViewInitFailed: () -> Unit,
) {
    private val _webView = MutableStateFlow<WebView?>(null)
    val webView: StateFlow<WebView?> = _webView.asStateFlow()

    private val _fullscreenView = MutableStateFlow<View?>(null)
    val fullscreenView: StateFlow<View?> = _fullscreenView.asStateFlow()

    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var mainFrameFailedOnCurrentLoad = false
    private var isOfflineMode = initialOffline
    private var lastLoadedUrl: String = UrlValidator.HAIWALL_HOME_URL
    private var isDestroyed = false

    init {
        val created = safeCreateWebView(savedState = savedState, urlToLoad = null)
        if (created == null) {
            onWebViewInitFailed()
        } else {
            _webView.value = created
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun safeCreateWebView(savedState: Bundle?, urlToLoad: String?): WebView? {
        return try {
            WebView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                overScrollMode = View.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    setGeolocationEnabled(false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        safeBrowsingEnabled = false
                    }
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    mediaPlaybackRequiresUserGesture = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    textZoom = 100
                    builtInZoomControls = false
                    displayZoomControls = false
                    cacheMode = if (isOfflineMode) {
                        WebSettings.LOAD_CACHE_ELSE_NETWORK
                    } else {
                        WebSettings.LOAD_DEFAULT
                    }
                }

                runCatching {
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)
                }

                val bridge = HaiWallJsBridge(
                    onApplyWallpaper = onWallpaperRequested,
                    onInvalidUrl = onInvalidWallpaperUrl,
                )
                addJavascriptInterface(bridge, HaiWallJsBridge.BRIDGE_NAME)

                // Never download files to device storage; route HTTPS image downloads to native sheet.
                setDownloadListener { url, _, _, _, _ ->
                    if (UrlValidator.isValidHttpsUrl(url)) {
                        onWallpaperRequested(url)
                    } else {
                        onInvalidWallpaperUrl()
                    }
                }

                webViewClient = createWebViewClient()
                webChromeClient = createWebChromeClient()

                val restored = savedState?.let { restoreState(it) }
                val target = urlToLoad ?: UrlValidator.HAIWALL_HOME_URL
                if (restored == null || url.isNullOrBlank()) {
                    lastLoadedUrl = target
                    loadUrl(target)
                } else {
                    lastLoadedUrl = url ?: target
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun createWebViewClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            val uri = request.url ?: return true
            if (UrlValidator.isInternalHaiWallUrl(uri)) {
                return false
            }
            openExternalUri(view.context, uri)
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            mainFrameFailedOnCurrentLoad = false
            if (!url.isNullOrBlank() && url != "about:blank") {
                lastLoadedUrl = url
            }
            onPageStarted()
        }

        override fun onPageFinished(view: WebView, url: String?) {
            super.onPageFinished(view, url)
            if (!url.isNullOrBlank() && url != "about:blank") {
                lastLoadedUrl = url
            }
            if (!mainFrameFailedOnCurrentLoad) {
                onPageFinished()
            }
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            super.onReceivedError(view, request, error)
            if (request.isForMainFrame) {
                mainFrameFailedOnCurrentLoad = true
                onMainFrameError()
            }
        }

        override fun onReceivedHttpError(
            view: WebView,
            request: WebResourceRequest,
            errorResponse: WebResourceResponse,
        ) {
            super.onReceivedHttpError(view, request, errorResponse)
            if (request.isForMainFrame && errorResponse.statusCode >= 500) {
                mainFrameFailedOnCurrentLoad = true
                onMainFrameError()
            }
        }

        override fun onRenderProcessGone(
            view: WebView,
            detail: RenderProcessGoneDetail?,
        ): Boolean {
            if (isDestroyed) return true
            recreateAfterRendererCrash(view)
            return true
        }
    }

    private fun createWebChromeClient(): WebChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            onProgressChanged(newProgress)
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null) return
            if (_fullscreenView.value != null) {
                callback?.onCustomViewHidden()
                return
            }
            customViewCallback = callback
            _fullscreenView.value = view
            onFullscreenChanged(true)
        }

        override fun onHideCustomView() {
            exitFullscreenInternal()
        }
    }

    private fun recreateAfterRendererCrash(crashedView: WebView) {
        exitFullscreenInternal()
        teardownSingleWebView(crashedView)

        val recovered = safeCreateWebView(
            savedState = null,
            urlToLoad = lastLoadedUrl.ifBlank { UrlValidator.HAIWALL_HOME_URL },
        )
        _webView.value = recovered
        if (recovered == null) {
            onWebViewInitFailed()
        }
    }

    fun setOfflineCacheMode(offline: Boolean) {
        isOfflineMode = offline
        _webView.value?.settings?.cacheMode = if (offline) {
            WebSettings.LOAD_CACHE_ELSE_NETWORK
        } else {
            WebSettings.LOAD_DEFAULT
        }
    }

    private fun openExternalUri(context: Context, uri: Uri) {
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "mailto") {
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            onExternalBrowserMissing()
        }
    }

    fun exitFullscreen(): Boolean {
        if (_fullscreenView.value == null) return false
        exitFullscreenInternal()
        return true
    }

    private fun exitFullscreenInternal() {
        val existing = _fullscreenView.value ?: return
        (existing.parent as? ViewGroup)?.removeView(existing)
        _fullscreenView.value = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        onFullscreenChanged(false)
    }

    fun canGoBack(): Boolean = _webView.value?.canGoBack() == true

    fun goBack() {
        _webView.value?.goBack()
    }

    fun reloadOrLoadHome() {
        val current = _webView.value ?: return
        val currentUrl = current.url
        if (currentUrl.isNullOrBlank() || currentUrl == "about:blank") {
            current.loadUrl(lastLoadedUrl.ifBlank { UrlValidator.HAIWALL_HOME_URL })
        } else {
            current.reload()
        }
    }

    fun onResume() {
        _webView.value?.let { wv ->
            wv.onResume()
            wv.resumeTimers()
        }
    }

    fun onPause() {
        _webView.value?.let { wv ->
            wv.onPause()
            wv.pauseTimers()
        }
    }

    fun saveState(outState: Bundle) {
        _webView.value?.saveState(outState)
    }

    fun destroy() {
        isDestroyed = true
        exitFullscreenInternal()
        _webView.value?.let { teardownSingleWebView(it) }
        _webView.value = null
    }

    private fun teardownSingleWebView(target: WebView) {
        runCatching {
            target.stopLoading()
            target.onPause()
            target.removeJavascriptInterface(HaiWallJsBridge.BRIDGE_NAME)
            target.webChromeClient = null
            target.webViewClient = WebViewClient()
            (target.parent as? ViewGroup)?.removeView(target)
            target.removeAllViews()
            target.destroy()
        }
    }
}
