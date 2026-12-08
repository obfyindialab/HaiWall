package com.example.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import com.example.R
import com.example.data.WallpaperRepository
import com.example.model.WallpaperApplyResult
import com.example.model.WallpaperApplyUiState
import com.example.model.WallpaperErrorReason
import com.example.model.WallpaperTarget
import com.example.network.NetworkMonitor
import com.example.util.DeviceCapability
import com.example.util.WebViewStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class MainUiState(
    val pageProgress: Int = 0,
    val isPageLoading: Boolean = true,
    val keepSplashVisible: Boolean = true,
    val isOnline: Boolean = true,
    val isSlowOrMetered: Boolean = false,
    val isLowEnd: Boolean = false,
    val webViewStatus: WebViewStatus = WebViewStatus.Available,
    val hasMainFrameError: Boolean = false,
    val pendingWallpaperUrl: String? = null,
    val selectedTarget: WallpaperTarget = WallpaperTarget.BOTH,
    val applyState: WallpaperApplyUiState = WallpaperApplyUiState.Idle,
    val isFullscreen: Boolean = false,
) {
    val showOfflineScreen: Boolean
        get() = webViewStatus is WebViewStatus.Available && (hasMainFrameError || !isOnline)
}

sealed interface MainUiEvent {
    data class ShowSnackbar(@StringRes val messageRes: Int) : MainUiEvent
    data object ReloadWebView : MainUiEvent
    data class UpdateWebViewCacheMode(val isOffline: Boolean) : MainUiEvent
}

class MainViewModel(
    private val wallpaperRepository: WallpaperRepository,
    private val networkMonitor: NetworkMonitor,
    isLowEnd: Boolean,
    initialWebViewStatus: WebViewStatus,
) : ViewModel() {

    private val initialNetwork = networkMonitor.currentNetworkState()

    private val _uiState = MutableStateFlow(
        MainUiState(
            isOnline = initialNetwork.isOnline,
            isSlowOrMetered = initialNetwork.isSlowOrMetered,
            isLowEnd = isLowEnd,
            webViewStatus = initialWebViewStatus,
            keepSplashVisible = initialWebViewStatus is WebViewStatus.Available,
        ),
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MainUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MainUiEvent> = _events.asSharedFlow()

    val previewImageLoader: ImageLoader
        get() = wallpaperRepository.previewImageLoader()

    private var wasOfflineOrErrored = !initialNetwork.isOnline
    private var applyJob: Job? = null

    init {
        networkMonitor.register()

        // Guarantee splash screen dismisses after at most 3 seconds
        viewModelScope.launch {
            delay(SPLASH_MAX_DURATION_MS)
            dismissSplash()
        }

        // Observe connectivity & slow/metered state for cache switching and auto-reload
        viewModelScope.launch {
            networkMonitor.state.collect { netState ->
                val online = netState.isOnline
                val shouldAutoReload = online && (wasOfflineOrErrored || _uiState.value.hasMainFrameError)
                _uiState.update { state ->
                    state.copy(
                        isOnline = online,
                        isSlowOrMetered = netState.isSlowOrMetered,
                        hasMainFrameError = if (shouldAutoReload) false else state.hasMainFrameError,
                    )
                }
                _events.tryEmit(MainUiEvent.UpdateWebViewCacheMode(isOffline = !online))
                if (!online) {
                    wasOfflineOrErrored = true
                    dismissSplash()
                } else if (shouldAutoReload) {
                    wasOfflineOrErrored = false
                    _events.tryEmit(MainUiEvent.ReloadWebView)
                }
            }
        }
    }

    fun onWebViewInitFailed() {
        _uiState.update {
            it.copy(
                webViewStatus = WebViewStatus.Missing(),
                isPageLoading = false,
                keepSplashVisible = false,
            )
        }
    }

    fun onPageStarted() {
        _uiState.update {
            it.copy(
                isPageLoading = true,
                hasMainFrameError = false,
            )
        }
    }

    fun onPageProgressChanged(progress: Int) {
        val clamped = progress.coerceIn(0, 100)
        _uiState.update {
            it.copy(
                pageProgress = clamped,
                isPageLoading = clamped < 100,
            )
        }
    }

    fun onPageFinished() {
        _uiState.update {
            it.copy(
                pageProgress = 100,
                isPageLoading = false,
                keepSplashVisible = false,
            )
        }
    }

    fun onMainFrameError() {
        wasOfflineOrErrored = true
        _uiState.update {
            it.copy(
                isPageLoading = false,
                hasMainFrameError = true,
                keepSplashVisible = false,
            )
        }
    }

    fun onRetryRequested() {
        val netState = networkMonitor.currentNetworkState()
        val currentlyOnline = netState.isOnline
        _uiState.update {
            it.copy(
                isOnline = currentlyOnline,
                isSlowOrMetered = netState.isSlowOrMetered,
                hasMainFrameError = !currentlyOnline,
                isPageLoading = currentlyOnline,
                pageProgress = if (currentlyOnline) 10 else 0,
            )
        }
        _events.tryEmit(MainUiEvent.UpdateWebViewCacheMode(isOffline = !currentlyOnline))
        if (currentlyOnline) {
            wasOfflineOrErrored = false
            _events.tryEmit(MainUiEvent.ReloadWebView)
        }
    }

    fun onFullscreenChanged(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen) }
    }

    fun onWallpaperRequested(url: String) {
        applyJob?.cancel()
        applyJob = null
        _uiState.update {
            it.copy(
                pendingWallpaperUrl = url,
                selectedTarget = WallpaperTarget.BOTH,
                applyState = WallpaperApplyUiState.Idle,
            )
        }
    }

    fun onInvalidWallpaperUrl() {
        _events.tryEmit(
            MainUiEvent.ShowSnackbar(messageRes = R.string.wallpaper_error_invalid_url),
        )
    }

    fun onExternalBrowserMissing() {
        _events.tryEmit(
            MainUiEvent.ShowSnackbar(messageRes = R.string.external_browser_error),
        )
    }

    fun onPlayStoreOpenFailed() {
        _events.tryEmit(
            MainUiEvent.ShowSnackbar(messageRes = R.string.webview_play_store_error),
        )
    }

    fun onTargetSelected(target: WallpaperTarget) {
        if (_uiState.value.applyState is WallpaperApplyUiState.Loading) return
        _uiState.update { it.copy(selectedTarget = target) }
    }

    /**
     * Dismisses the bottom sheet and cancels any in-flight network or bitmap work.
     */
    fun dismissWallpaperSheet() {
        applyJob?.cancel()
        applyJob = null
        _uiState.update {
            it.copy(
                pendingWallpaperUrl = null,
                applyState = WallpaperApplyUiState.Idle,
            )
        }
    }

    fun applySelectedWallpaper() {
        val state = _uiState.value
        val url = state.pendingWallpaperUrl ?: return
        if (state.applyState is WallpaperApplyUiState.Loading) return
        applyWallpaperInternal(url = url, target = state.selectedTarget)
    }

    fun retryApplyWallpaper() {
        val state = _uiState.value
        val url = state.pendingWallpaperUrl ?: return
        if (state.applyState is WallpaperApplyUiState.Loading) return
        applyWallpaperInternal(url = url, target = state.selectedTarget)
    }

    private fun applyWallpaperInternal(url: String, target: WallpaperTarget) {
        applyJob?.cancel()
        applyJob = viewModelScope.launch {
            _uiState.update { it.copy(applyState = WallpaperApplyUiState.Loading) }
            try {
                when (val result = wallpaperRepository.applyWallpaper(url, target)) {
                    is WallpaperApplyResult.Success -> {
                        _uiState.update {
                            it.copy(applyState = WallpaperApplyUiState.Success(result.target))
                        }
                    }

                    is WallpaperApplyResult.Error -> {
                        val resolvedReason = if (
                            result.reason == WallpaperErrorReason.DOWNLOAD_FAILED &&
                            !networkMonitor.isCurrentlyOnline()
                        ) {
                            WallpaperErrorReason.NO_INTERNET
                        } else {
                            result.reason
                        }
                        _uiState.update {
                            it.copy(applyState = WallpaperApplyUiState.Failed(resolvedReason))
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                applyJob = null
            }
        }
    }

    fun registerNetworkMonitor() {
        networkMonitor.register()
    }

    fun unregisterNetworkMonitor() {
        networkMonitor.unregister()
    }

    override fun onCleared() {
        applyJob?.cancel()
        networkMonitor.unregister()
        super.onCleared()
    }

    private fun dismissSplash() {
        _uiState.update { state ->
            if (state.keepSplashVisible) state.copy(keepSplashVisible = false) else state
        }
    }

    companion object {
        private const val SPLASH_MAX_DURATION_MS = 3_000L

        fun factory(
            context: Context,
            initialWebViewStatus: WebViewStatus,
        ): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val isLowEnd = DeviceCapability.isLowEndDevice(appContext)
                    val monitor = NetworkMonitor(appContext)
                    val repository = WallpaperRepository(
                        context = appContext,
                        isLowEnd = isLowEnd,
                        isOnlineProvider = monitor::isCurrentlyOnline,
                    )
                    return MainViewModel(
                        wallpaperRepository = repository,
                        networkMonitor = monitor,
                        isLowEnd = isLowEnd,
                        initialWebViewStatus = initialWebViewStatus,
                    ) as T
                }
            }
        }
    }
}
