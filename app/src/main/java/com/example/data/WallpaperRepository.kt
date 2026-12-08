package com.example.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.example.model.WallpaperApplyResult
import com.example.model.WallpaperErrorReason
import com.example.model.WallpaperTarget
import com.example.util.UrlValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches wallpapers strictly in memory using a lazily initialized OkHttp + Coil [ImageLoader]
 * (zero disk writes, zero storage permissions) and applies them via [WallpaperManager].
 *
 * Includes:
 * - Connect timeout 15 s, read timeout 30 s
 * - Up to 2 retries with exponential backoff on transient [IOException]
 * - OEM-safe exception mapping (Samsung, Xiaomi, Oppo, Vivo, Huawei)
 * - Low-end device memory optimization (smaller cap + RGB_565 config)
 */
class WallpaperRepository(
    context: Context,
    private val isLowEnd: Boolean,
    private val isOnlineProvider: () -> Boolean,
) {
    private val appContext = context.applicationContext

    private val okHttpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val imageLoader: ImageLoader by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ImageLoader.Builder(appContext)
            .okHttpClient { okHttpClient }
            .allowHardware(false)
            .bitmapConfig(WallpaperBitmapProcessor.preferredBitmapConfig(isLowEnd))
            .diskCachePolicy(CachePolicy.DISABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    fun previewImageLoader(): ImageLoader = imageLoader

    suspend fun applyWallpaper(
        url: String,
        target: WallpaperTarget,
    ): WallpaperApplyResult = withContext(Dispatchers.IO) {
        val sanitizedUrl = url.trim()
        if (!UrlValidator.isValidHttpsUrl(sanitizedUrl)) {
            return@withContext WallpaperApplyResult.Error(WallpaperErrorReason.INVALID_URL)
        }

        val wallpaperManager = try {
            WallpaperManager.getInstance(appContext)
        } catch (t: Throwable) {
            return@withContext WallpaperApplyResult.Error(
                WallpaperBitmapProcessor.mapFailure(t, isOnlineProvider()),
            )
        }

        // Guard OEM quirks where isWallpaperSupported / isSetWallpaperAllowed throw unexpectedly
        val isSupported = runCatching { wallpaperManager.isWallpaperSupported }.getOrDefault(false)
        if (!isSupported) {
            return@withContext WallpaperApplyResult.Error(WallpaperErrorReason.NOT_SUPPORTED)
        }
        val isAllowed = runCatching { wallpaperManager.isSetWallpaperAllowed }.getOrDefault(false)
        if (!isAllowed) {
            return@withContext WallpaperApplyResult.Error(WallpaperErrorReason.NOT_ALLOWED)
        }

        val (targetWidth, targetHeight) = resolveTargetDimensions(wallpaperManager)
        val bitmapConfig = WallpaperBitmapProcessor.preferredBitmapConfig(isLowEnd)
        var intermediateBitmap: Bitmap? = null
        var croppedBitmap: Bitmap? = null

        try {
            val request = ImageRequest.Builder(appContext)
                .data(sanitizedUrl)
                .allowHardware(false)
                .bitmapConfig(bitmapConfig)
                .diskCachePolicy(CachePolicy.DISABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .size(targetWidth, targetHeight)
                .scale(Scale.FILL)
                .build()

            val successResult = executeWithRetry(request)
                ?: return@withContext WallpaperApplyResult.Error(
                    if (!isOnlineProvider()) {
                        WallpaperErrorReason.NO_INTERNET
                    } else {
                        WallpaperErrorReason.DOWNLOAD_FAILED
                    },
                )

            coroutineContext.ensureActive()

            val drawable = successResult.drawable
            val sourceBitmap = drawable.toBitmap(config = bitmapConfig)
            if (drawable !is android.graphics.drawable.BitmapDrawable || drawable.bitmap !== sourceBitmap) {
                intermediateBitmap = sourceBitmap
            }

            val preparedBitmap = WallpaperBitmapProcessor.centerCropAndScale(
                source = sourceBitmap,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                outputConfig = bitmapConfig,
            )
            if (preparedBitmap !== sourceBitmap) {
                croppedBitmap = preparedBitmap
            }

            coroutineContext.ensureActive()

            wallpaperManager.setBitmap(
                preparedBitmap,
                null,
                true,
                target.wallpaperFlag,
            )

            WallpaperApplyResult.Success(target)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WallpaperApplyResult.Error(
                WallpaperBitmapProcessor.mapFailure(t, isOnlineProvider()),
            )
        } finally {
            croppedBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            intermediateBitmap?.let { bmp ->
                if (bmp !== croppedBitmap && !bmp.isRecycled) bmp.recycle()
            }
        }
    }

    /**
     * Executes the Coil [ImageRequest] with up to [MAX_RETRIES] retries and exponential backoff
     * when transient [IOException]s occur.
     */
    private suspend fun executeWithRetry(request: ImageRequest): SuccessResult? {
        var lastThrowable: Throwable? = null
        for (attempt in 0..MAX_RETRIES) {
            val result = imageLoader.execute(request)
            when (result) {
                is SuccessResult -> return result
                is ErrorResult -> {
                    val err = result.throwable
                    lastThrowable = err
                    if (err is OutOfMemoryError) throw err
                    val shouldRetry = err is IOException && attempt < MAX_RETRIES && isOnlineProvider()
                    if (!shouldRetry) throw err
                    val backoffMs = INITIAL_BACKOFF_MS shl attempt
                    delay(backoffMs)
                }
            }
        }
        lastThrowable?.let { throw it }
        return null
    }

    private fun resolveTargetDimensions(wallpaperManager: WallpaperManager): Pair<Int, Int> {
        val (screenW, screenH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = appContext.getSystemService(WindowManager::class.java)
            val bounds = wm?.maximumWindowMetrics?.bounds
            val metrics = appContext.resources.displayMetrics
            (bounds?.width() ?: metrics.widthPixels) to (bounds?.height() ?: metrics.heightPixels)
        } else {
            val metrics = appContext.resources.displayMetrics
            metrics.widthPixels to metrics.heightPixels
        }

        val desiredW = runCatching { wallpaperManager.desiredMinimumWidth }.getOrDefault(0)
        val desiredH = runCatching { wallpaperManager.desiredMinimumHeight }.getOrDefault(0)

        return WallpaperBitmapProcessor.computeTargetDimensions(
            screenWidth = screenW,
            screenHeight = screenH,
            desiredMinWidth = desiredW,
            desiredMinHeight = desiredH,
            isLowEnd = isLowEnd,
        )
    }

    companion object {
        private const val CONNECT_TIMEOUT_SECONDS = 15L
        private const val READ_TIMEOUT_SECONDS = 30L
        private const val WRITE_TIMEOUT_SECONDS = 15L
        private const val MAX_RETRIES = 2
        private const val INITIAL_BACKOFF_MS = 500L
    }
}
