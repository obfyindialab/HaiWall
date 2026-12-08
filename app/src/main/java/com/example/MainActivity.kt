package com.example

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.StrictMode
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.HaiWallScreen
import com.example.ui.MainViewModel
import com.example.ui.theme.HaiWallTheme
import com.example.util.WebViewAvailability
import com.example.util.WebViewStatus
import com.example.webview.HaiWallWebViewController

class MainActivity : ComponentActivity() {

    private lateinit var initialWebViewStatus: WebViewStatus

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory(
            context = applicationContext,
            initialWebViewStatus = initialWebViewStatus,
        )
    }

    private var webViewController: HaiWallWebViewController? = null

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        if (BuildConfig.DEBUG) {
            enableDebugStrictMode()
        }

        // Check WebView provider availability before creating a WebView instance
        initialWebViewStatus = WebViewAvailability.check(applicationContext)

        // Hold splash screen until first page finishes loading (capped at 3 s in MainViewModel)
        splashScreen.setKeepOnScreenCondition {
            viewModel.uiState.value.keepSplashVisible
        }

        applyResponsiveOrientationPolicy(resources.configuration)
        applyEdgeToEdgeForTheme(isNightModeActive(resources.configuration))

        if (initialWebViewStatus is WebViewStatus.Available) {
            val webViewBundle = savedInstanceState?.getBundle(KEY_WEBVIEW_STATE)
            webViewController = HaiWallWebViewController(
                context = this,
                savedState = webViewBundle,
                initialOffline = !viewModel.uiState.value.isOnline,
                onPageStarted = viewModel::onPageStarted,
                onProgressChanged = viewModel::onPageProgressChanged,
                onPageFinished = viewModel::onPageFinished,
                onMainFrameError = viewModel::onMainFrameError,
                onWallpaperRequested = viewModel::onWallpaperRequested,
                onInvalidWallpaperUrl = viewModel::onInvalidWallpaperUrl,
                onExternalBrowserMissing = viewModel::onExternalBrowserMissing,
                onFullscreenChanged = { isFullscreen ->
                    viewModel.onFullscreenChanged(isFullscreen)
                    setImmersiveMode(isFullscreen)
                },
                onWebViewInitFailed = viewModel::onWebViewInitFailed,
            )
        }

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val windowSizeClass = calculateWindowSizeClass(this)

            LaunchedEffect(darkTheme) {
                applyEdgeToEdgeForTheme(darkTheme)
            }

            HaiWallTheme(darkTheme = darkTheme) {
                HaiWallScreen(
                    viewModel = viewModel,
                    webViewController = webViewController,
                    windowWidthSizeClass = windowSizeClass.widthSizeClass,
                    onUpdateWebViewClick = ::openWebViewInPlayStore,
                    onExitApp = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.registerNetworkMonitor()
        webViewController?.onResume()
    }

    override fun onPause() {
        webViewController?.onPause()
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyResponsiveOrientationPolicy(newConfig)
        applyEdgeToEdgeForTheme(isNightModeActive(newConfig))
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        applyResponsiveOrientationPolicy(newConfig)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webViewController?.let { controller ->
            val webViewBundle = Bundle()
            controller.saveState(webViewBundle)
            outState.putBundle(KEY_WEBVIEW_STATE, webViewBundle)
        }
    }

    override fun onDestroy() {
        viewModel.unregisterNetworkMonitor()
        webViewController?.destroy()
        webViewController = null
        super.onDestroy()
    }

    /**
     * Locks portrait ONLY on compact phones (smallestScreenWidthDp < 600) outside multi-window.
     * Foldables, tablets, and split-screen windows allow all orientations freely.
     */
    private fun applyResponsiveOrientationPolicy(config: Configuration) {
        val isCompactPhone = config.smallestScreenWidthDp in 1 until COMPACT_MAX_SW_DP
        val desired = if (isCompactPhone && !isInMultiWindowMode) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (requestedOrientation != desired) {
            runCatching { requestedOrientation = desired }
        }
    }

    private fun isNightModeActive(config: Configuration): Boolean {
        return (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun applyEdgeToEdgeForTheme(darkTheme: Boolean) {
        val style = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    private fun setImmersiveMode(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun openWebViewInPlayStore(packageName: String) {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        try {
            startActivity(marketIntent)
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(webIntent)
            } catch (_: ActivityNotFoundException) {
                viewModel.onPlayStoreOpenFailed()
            }
        }
    }

    private fun enableDebugStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build(),
        )
        val vmBuilder = StrictMode.VmPolicy.Builder()
            .detectActivityLeaks()
            .detectLeakedClosableObjects()
            .detectLeakedSqlLiteObjects()
            .penaltyLog()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            vmBuilder.detectNonSdkApiUsage()
        }
        StrictMode.setVmPolicy(vmBuilder.build())
    }

    companion object {
        private const val KEY_WEBVIEW_STATE = "haiwall_webview_state"
        private const val COMPACT_MAX_SW_DP = 600
    }
}
