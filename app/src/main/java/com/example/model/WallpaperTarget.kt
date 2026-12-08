package com.example.model

import android.app.WallpaperManager
import androidx.annotation.StringRes
import com.example.R

enum class WallpaperTarget(
    @StringRes val labelRes: Int,
    @StringRes val appliedSubtitleRes: Int,
    val wallpaperFlag: Int,
) {
    HOME(
        labelRes = R.string.target_home,
        appliedSubtitleRes = R.string.wallpaper_applied_subtitle_home,
        wallpaperFlag = WallpaperManager.FLAG_SYSTEM,
    ),
    LOCK(
        labelRes = R.string.target_lock,
        appliedSubtitleRes = R.string.wallpaper_applied_subtitle_lock,
        wallpaperFlag = WallpaperManager.FLAG_LOCK,
    ),
    BOTH(
        labelRes = R.string.target_both,
        appliedSubtitleRes = R.string.wallpaper_applied_subtitle_both,
        wallpaperFlag = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
    ),
}

enum class WallpaperErrorReason(@StringRes val messageRes: Int) {
    NO_INTERNET(R.string.wallpaper_error_no_internet),
    DOWNLOAD_FAILED(R.string.wallpaper_error_download),
    NOT_ALLOWED(R.string.wallpaper_error_not_allowed),
    NOT_SUPPORTED(R.string.wallpaper_error_not_allowed),
    OUT_OF_MEMORY(R.string.wallpaper_error_oom),
    INVALID_URL(R.string.wallpaper_error_generic),
    UNKNOWN(R.string.wallpaper_error_generic),
}

sealed interface WallpaperApplyResult {
    data class Success(val target: WallpaperTarget) : WallpaperApplyResult
    data class Error(val reason: WallpaperErrorReason) : WallpaperApplyResult
}

/**
 * Sealed UI state modeling the wallpaper bottom sheet apply flow:
 * Idle -> Loading -> Success(target) | Failed(reason).
 */
@androidx.compose.runtime.Immutable
sealed interface WallpaperApplyUiState {
    data object Idle : WallpaperApplyUiState
    data object Loading : WallpaperApplyUiState
    data class Success(val target: WallpaperTarget) : WallpaperApplyUiState
    data class Failed(val reason: WallpaperErrorReason) : WallpaperApplyUiState
}
