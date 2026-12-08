package com.example.util

import android.net.Uri

object UrlValidator {
    const val HAIWALL_HOME_URL = "https://haiwall.vercel.app"
    const val HAIWALL_HOST = "haiwall.vercel.app"
    private const val MAX_URL_LENGTH = 4096

    /**
     * Strictly accepts well-formed HTTPS URLs only.
     * Rejects http, javascript, file, content, data, blank hosts, and control characters.
     */
    fun isValidHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (trimmed.length > MAX_URL_LENGTH) return false
        if (trimmed.any { it.isISOControl() }) return false

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false

        return scheme == "https" && host.isNotBlank() && !host.contains(" ")
    }

    /**
     * Returns true if the given URI belongs to haiwall.vercel.app and should stay inside the WebView.
     */
    fun isInternalHaiWallUrl(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return host == HAIWALL_HOST || host.endsWith(".$HAIWALL_HOST")
    }
}
