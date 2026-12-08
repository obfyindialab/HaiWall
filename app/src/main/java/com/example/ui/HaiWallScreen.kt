package com.example.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.OfflineErrorScreen
import com.example.ui.components.WallpaperBottomSheet
import com.example.ui.components.WebViewUnavailableScreen
import com.example.util.WebViewStatus
import com.example.webview.HaiWallWebViewController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private const val DOUBLE_BACK_EXIT_WINDOW_MS = 2_000L

@Composable
fun HaiWallScreen(
    viewModel: MainViewModel,
    webViewController: HaiWallWebViewController?,
    windowWidthSizeClass: WindowWidthSizeClass,
    onUpdateWebViewClick: (String) -> Unit,
    onExitApp: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val emptyWebViewFlow = remember { MutableStateFlow<android.webkit.WebView?>(null) }
    val emptyFullscreenFlow = remember { MutableStateFlow<android.view.View?>(null) }
    val activeWebView by (webViewController?.webView ?: emptyWebViewFlow).collectAsStateWithLifecycle()
    val fullscreenView by (webViewController?.fullscreenView ?: emptyFullscreenFlow).collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    // Collect one-shot UI events (Snackbars, cache mode toggles, auto-reload triggers)
    LaunchedEffect(viewModel, webViewController) {
        viewModel.events.collect { event ->
            when (event) {
                is MainUiEvent.ReloadWebView -> {
                    webViewController?.reloadOrLoadHome()
                }

                is MainUiEvent.UpdateWebViewCacheMode -> {
                    webViewController?.setOfflineCacheMode(event.isOffline)
                }

                is MainUiEvent.ShowSnackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = context.getString(event.messageRes),
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    // Back button priority: exit fullscreen -> webView.goBack() -> double-back-to-exit
    BackHandler(enabled = true) {
        when {
            webViewController?.exitFullscreen() == true -> Unit
            uiState.webViewStatus is WebViewStatus.Available &&
                !uiState.showOfflineScreen &&
                webViewController?.canGoBack() == true -> {
                webViewController.goBack()
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime <= DOUBLE_BACK_EXIT_WINDOW_MS) {
                    onExitApp()
                } else {
                    lastBackPressTime = now
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = context.getString(R.string.back_press_again_to_exit),
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) { data ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                    color = MaterialTheme.colorScheme.inverseSurface,
                ) {
                    Snackbar(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        action = {
                            data.visuals.actionLabel?.let { actionLabel ->
                                TextButton(onClick = { data.performAction() }) {
                                    Text(
                                        text = actionLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        },
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
    ) { _ ->
        // Missing or outdated WebView provider screen
        if (uiState.webViewStatus !is WebViewStatus.Available) {
            WebViewUnavailableScreen(
                status = uiState.webViewStatus,
                onUpdateClick = onUpdateWebViewClick,
            )
            return@Scaffold
        }

        // Handle display cutouts, status bar, gesture pill, and 3-button nav bar via safeDrawing
        val webContainerModifier = if (uiState.isFullscreen) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = webContainerModifier) {
                activeWebView?.let { wv ->
                    // Keyed on the WebView instance so onRenderProcessGone recreation remounts cleanly.
                    key(wv) {
                        AndroidView(
                            factory = {
                                (wv.parent as? ViewGroup)?.removeView(wv)
                                wv
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("haiwall_webview"),
                        )
                    }
                }

                val animatedProgress by animateFloatAsState(
                    targetValue = uiState.pageProgress / 100f,
                    animationSpec = if (uiState.isLowEnd) snap() else tween(durationMillis = 160),
                    label = "webview_progress",
                )
                val progressDescription = stringResource(R.string.loading_progress_content_description)

                AnimatedVisibility(
                    visible = uiState.isPageLoading && !uiState.showOfflineScreen && !uiState.isFullscreen,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(220)),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f),
                        strokeCap = StrokeCap.Butt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .semantics { contentDescription = progressDescription }
                            .testTag("webview_progress_indicator"),
                    )
                }
            }

            // Offline / main-frame error overlay
            AnimatedVisibility(
                visible = uiState.showOfflineScreen && fullscreenView == null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
            ) {
                OfflineErrorScreen(
                    isOffline = !uiState.isOnline,
                    onRetry = viewModel::onRetryRequested,
                )
            }

            // HTML5 fullscreen custom view overlay ("Preview" button)
            fullscreenView?.let { customView ->
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = { container ->
                        if (customView.parent !== container) {
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            container.removeAllViews()
                            container.addView(
                                customView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .testTag("html5_fullscreen_overlay"),
                )
            }
        }

        // Responsive Material 3 Wallpaper ModalBottomSheet
        uiState.pendingWallpaperUrl?.let { wallpaperUrl ->
            WallpaperBottomSheet(
                imageUrl = wallpaperUrl,
                imageLoader = viewModel.previewImageLoader,
                selectedTarget = uiState.selectedTarget,
                applyState = uiState.applyState,
                windowWidthSizeClass = windowWidthSizeClass,
                isLowEnd = uiState.isLowEnd,
                isSlowOrMetered = uiState.isSlowOrMetered,
                onTargetSelected = viewModel::onTargetSelected,
                onApplyClick = viewModel::applySelectedWallpaper,
                onRetryClick = viewModel::retryApplyWallpaper,
                onDismiss = viewModel::dismissWallpaperSheet,
            )
        }
    }
}
