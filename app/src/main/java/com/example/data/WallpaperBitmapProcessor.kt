package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.example.model.WallpaperErrorReason
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure, unit-testable bitmap sizing, center-crop scaling, and OEM/network
 * failure-reason mapping utilities for the wallpaper pipeline.
 */
object WallpaperBitmapProcessor {
    const val MAX_LONG_EDGE_STANDARD_PX = 2160
    const val MAX_LONG_EDGE_LOW_END_PX = 1600

    /**
     * Chooses the bitmap config: RGB_565 on low-end devices (50% less RAM, opaque wallpapers),
     * ARGB_8888 on standard/flagship devices for maximum gradient precision.
     */
    fun preferredBitmapConfig(isLowEnd: Boolean): Bitmap.Config {
        return if (isLowEnd) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
    }

    /**
     * Computes target wallpaper dimensions using [WallpaperManager.getDesiredMinimumWidth]/Height
     * when valid, falling back to real display metrics, and capping the long edge to
     * [MAX_LONG_EDGE_STANDARD_PX] (2160 px) or [MAX_LONG_EDGE_LOW_END_PX] (1600 px) on low-end devices.
     *
     * Note: Many OEM launchers report a desiredMinimumWidth of 2x screen width for parallax scrolling.
     * To avoid cropping vertical wallpapers overly wide or allocating unnecessary RAM, wide ratios
     * are clamped to the display aspect ratio unless [desiredWidth] / [desiredHeight] is reasonable.
     */
    fun computeTargetDimensions(
        screenWidth: Int,
        screenHeight: Int,
        desiredMinWidth: Int,
        desiredMinHeight: Int,
        isLowEnd: Boolean,
    ): Pair<Int, Int> {
        val safeScreenW = max(1, screenWidth)
        val safeScreenH = max(1, screenHeight)

        val useDesired = desiredMinWidth > 0 && desiredMinHeight > 0
        val rawW: Int
        val rawH: Int

        if (useDesired) {
            val screenAspect = safeScreenW.toFloat() / safeScreenH.toFloat()
            val desiredAspect = desiredMinWidth.toFloat() / desiredMinHeight.toFloat()
            // Guard against OEM 2x parallax widths distorting portrait/lock wallpaper framing
            val aspectRatioDivergence = max(desiredAspect / screenAspect, screenAspect / desiredAspect)
            if (aspectRatioDivergence <= 1.35f) {
                rawW = desiredMinWidth
                rawH = desiredMinHeight
            } else {
                rawW = safeScreenW
                rawH = safeScreenH
            }
        } else {
            rawW = safeScreenW
            rawH = safeScreenH
        }

        val maxLongEdge = if (isLowEnd) MAX_LONG_EDGE_LOW_END_PX else MAX_LONG_EDGE_STANDARD_PX
        val longestEdge = max(rawW, rawH)
        if (longestEdge <= maxLongEdge) {
            return rawW to rawH
        }

        val scale = maxLongEdge.toFloat() / longestEdge.toFloat()
        val scaledW = max(1, (rawW * scale).roundToInt())
        val scaledH = max(1, (rawH * scale).roundToInt())
        return scaledW to scaledH
    }

    /**
     * Computes the scale factor and (dx, dy) translation required to center-crop
     * a bitmap of [srcWidth] x [srcHeight] into [targetWidth] x [targetHeight].
     */
    data class CropTransform(
        val scale: Float,
        val dx: Float,
        val dy: Float,
    )

    fun computeCenterCropTransform(
        srcWidth: Int,
        srcHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): CropTransform {
        val safeSrcW = max(1, srcWidth).toFloat()
        val safeSrcH = max(1, srcHeight).toFloat()
        val safeDstW = max(1, targetWidth).toFloat()
        val safeDstH = max(1, targetHeight).toFloat()

        val scale = max(safeDstW / safeSrcW, safeDstH / safeSrcH)
        val dx = (safeDstW - safeSrcW * scale) * 0.5f
        val dy = (safeDstH - safeSrcH * scale) * 0.5f
        return CropTransform(scale = scale, dx = dx, dy = dy)
    }

    /**
     * Center-crops and scales [source] to exact [targetWidth] x [targetHeight]
     * using [outputConfig] without mutating or recycling [source].
     * Returns [source] unchanged if dimensions and config already match.
     */
    fun centerCropAndScale(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        outputConfig: Bitmap.Config = Bitmap.Config.ARGB_8888,
    ): Bitmap {
        val dstW = max(1, targetWidth)
        val dstH = max(1, targetHeight)
        if (source.width == dstW && source.height == dstH && source.config == outputConfig) {
            return source
        }

        val transform = computeCenterCropTransform(source.width, source.height, dstW, dstH)
        val output = Bitmap.createBitmap(dstW, dstH, outputConfig)
        val matrix = Matrix().apply {
            setScale(transform.scale, transform.scale)
            postTranslate(transform.dx, transform.dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        Canvas(output).drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Computes a power-of-two BitmapFactory-style inSampleSize for diagnostics or manual decodes.
     */
    fun calculateInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqWidth: Int,
        reqHeight: Int,
    ): Int {
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            val halfHeight = max(1, srcHeight / 2)
            val halfWidth = max(1, srcWidth / 2)
            while ((halfHeight / inSampleSize) >= max(1, reqHeight) &&
                (halfWidth / inSampleSize) >= max(1, reqWidth)
            ) {
                inSampleSize *= 2
            }
        }
        return max(1, min(inSampleSize, 32))
    }

    /**
     * Maps exceptions thrown during download or OEM WallpaperManager calls
     * (Samsung, Xiaomi, Oppo, Vivo, Huawei) to a clear, user-facing [WallpaperErrorReason].
     */
    fun mapFailure(throwable: Throwable?, isOnline: Boolean): WallpaperErrorReason {
        if (throwable == null) {
            return if (!isOnline) WallpaperErrorReason.NO_INTERNET else WallpaperErrorReason.UNKNOWN
        }
        return when (throwable) {
            is OutOfMemoryError -> WallpaperErrorReason.OUT_OF_MEMORY
            is SecurityException -> WallpaperErrorReason.NOT_ALLOWED
            is IllegalStateException -> {
                // Several OEM ROMs (Xiaomi MIUI, Oppo ColorOS, Vivo Funtouch, Huawei EMUI)
                // throw IllegalStateException when lock/home wallpaper changes are restricted.
                WallpaperErrorReason.NOT_ALLOWED
            }
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException,
            -> WallpaperErrorReason.NO_INTERNET
            is SocketTimeoutException,
            is IOException,
            -> if (!isOnline) {
                WallpaperErrorReason.NO_INTERNET
            } else {
                WallpaperErrorReason.DOWNLOAD_FAILED
            }
            else -> {
                val cause = throwable.cause
                if (cause != null && cause !== throwable) {
                    mapFailure(cause, isOnline)
                } else {
                    WallpaperErrorReason.UNKNOWN
                }
            }
        }
    }
}
