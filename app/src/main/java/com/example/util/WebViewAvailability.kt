package com.example.util

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.WebView
import androidx.compose.runtime.Immutable

@Immutable
sealed interface WebViewStatus {
    data object Available : WebViewStatus
    data class Missing(val recommendedPackage: String = DEFAULT_WEBVIEW_PACKAGE) : WebViewStatus
    data class Outdated(
        val versionName: String,
        val packageName: String = DEFAULT_WEBVIEW_PACKAGE,
    ) : WebViewStatus

    companion object {
        const val DEFAULT_WEBVIEW_PACKAGE = "com.google.android.webview"
    }
}

object WebViewAvailability {
    /** Minimum Chromium major version needed for modern ES2020/Firestore web features. */
    const val MIN_CHROMIUM_MAJOR_VERSION = 80

    private val FALLBACK_PACKAGES = listOf(
        "com.google.android.webview",
        "com.android.chrome",
        "com.android.webview",
    )

    fun check(context: Context): WebViewStatus {
        val packageInfo = resolveWebViewPackageInfo(context)
            ?: return WebViewStatus.Missing()

        val versionName = packageInfo.versionName.orEmpty()
        val majorVersion = parseMajorVersion(versionName)
        val pkgName = packageInfo.packageName.ifBlank { WebViewStatus.DEFAULT_WEBVIEW_PACKAGE }

        if (majorVersion != null && majorVersion < MIN_CHROMIUM_MAJOR_VERSION) {
            return WebViewStatus.Outdated(
                versionName = versionName.ifBlank { majorVersion.toString() },
                packageName = pkgName,
            )
        }
        return WebViewStatus.Available
    }

    internal fun parseMajorVersion(versionName: String?): Int? {
        if (versionName.isNullOrBlank()) return null
        val leading = versionName.trim().substringBefore('.').takeWhile { it.isDigit() }
        return leading.toIntOrNull()
    }

    private fun resolveWebViewPackageInfo(context: Context): PackageInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val current = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
            if (current != null) return current
        }

        val pm = context.packageManager
        for (pkg in FALLBACK_PACKAGES) {
            val info = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
            }.getOrNull()
            if (info != null && info.applicationInfo?.enabled != false) {
                return info
            }
        }
        return null
    }
}
