package com.example

import android.graphics.Bitmap
import com.example.data.WallpaperBitmapProcessor
import com.example.model.WallpaperErrorReason
import com.example.util.WebViewAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WallpaperBitmapProcessorTest {

    // --- Target dimension sizing ---

    @Test
    fun `computeTargetDimensions caps long edge to 2160px on standard flagship`() {
        val (w, h) = WallpaperBitmapProcessor.computeTargetDimensions(
            screenWidth = 1440,
            screenHeight = 3200,
            desiredMinWidth = 1440,
            desiredMinHeight = 3200,
            isLowEnd = false,
        )
        assertEquals(2160, h)
        assertEquals(972, w)
    }

    @Test
    fun `computeTargetDimensions caps long edge to 1600px on low-end device`() {
        val (w, h) = WallpaperBitmapProcessor.computeTargetDimensions(
            screenWidth = 1080,
            screenHeight = 2400,
            desiredMinWidth = 1080,
            desiredMinHeight = 2400,
            isLowEnd = true,
        )
        assertEquals(1600, h)
        assertEquals(720, w)
    }

    @Test
    fun `computeTargetDimensions ignores 2x OEM parallax desired width`() {
        val (w, h) = WallpaperBitmapProcessor.computeTargetDimensions(
            screenWidth = 1080,
            screenHeight = 1920,
            desiredMinWidth = 2160,
            desiredMinHeight = 1920,
            isLowEnd = false,
        )
        assertEquals(1080, w)
        assertEquals(1920, h)
    }

    @Test
    fun `computeTargetDimensions falls back to screen size when desired values are invalid`() {
        val (w, h) = WallpaperBitmapProcessor.computeTargetDimensions(
            screenWidth = 720,
            screenHeight = 1280,
            desiredMinWidth = -1,
            desiredMinHeight = 0,
            isLowEnd = false,
        )
        assertEquals(720, w)
        assertEquals(1280, h)
    }

    @Test
    fun `computeTargetDimensions preserves landscape tablet orientation and caps at 2160px`() {
        val (w, h) = WallpaperBitmapProcessor.computeTargetDimensions(
            screenWidth = 2560,
            screenHeight = 1600,
            desiredMinWidth = 2560,
            desiredMinHeight = 1600,
            isLowEnd = false,
        )
        assertEquals(2160, w)
        assertEquals(1350, h)
    }

    // --- Center-crop transform & bitmap scaling across aspect ratios ---

    @Test
    fun `centerCropTransform handles portrait 9x16 to tall 9x20`() {
        val t = WallpaperBitmapProcessor.computeCenterCropTransform(
            srcWidth = 900,
            srcHeight = 1600,
            targetWidth = 900,
            targetHeight = 2000,
        )
        assertEquals(1.25f, t.scale, 0.001f)
        assertEquals(-112.5f, t.dx, 0.01f)
        assertEquals(0f, t.dy, 0.01f)
    }

    @Test
    fun `centerCropTransform handles landscape 16x9 to portrait 9x16`() {
        val t = WallpaperBitmapProcessor.computeCenterCropTransform(
            srcWidth = 1600,
            srcHeight = 900,
            targetWidth = 1080,
            targetHeight = 1920,
        )
        val expectedScale = 1920f / 900f
        assertEquals(expectedScale, t.scale, 0.001f)
        assertTrue(t.dx < 0f)
        assertEquals(0f, t.dy, 0.01f)
    }

    @Test
    fun `centerCropTransform handles square 1x1 to unfolded foldable nearly square`() {
        val t = WallpaperBitmapProcessor.computeCenterCropTransform(
            srcWidth = 1000,
            srcHeight = 1000,
            targetWidth = 1812,
            targetHeight = 2176,
        )
        assertEquals(2.176f, t.scale, 0.001f)
        assertEquals((1812f - 2176f) * 0.5f, t.dx, 0.01f)
        assertEquals(0f, t.dy, 0.01f)
    }

    private data class CropCase(
        val srcW: Int,
        val srcH: Int,
        val dstW: Int,
        val dstH: Int,
        val config: Bitmap.Config,
    )

    @Test
    fun `centerCropAndScale produces exact dimensions across aspect ratios`() {
        val cases = listOf(
            CropCase(400, 400, 180, 320, Bitmap.Config.ARGB_8888), // 1:1 -> 9:16
            CropCase(640, 360, 180, 400, Bitmap.Config.ARGB_8888), // 16:9 -> 9:20
            CropCase(210, 90, 320, 240, Bitmap.Config.RGB_565),    // 21:9 -> 4:3 tablet low-end
            CropCase(180, 400, 320, 200, Bitmap.Config.ARGB_8888), // tall phone -> landscape tablet
        )
        for (c in cases) {
            val src = Bitmap.createBitmap(c.srcW, c.srcH, Bitmap.Config.ARGB_8888)
            val out = WallpaperBitmapProcessor.centerCropAndScale(src, c.dstW, c.dstH, c.config)
            assertNotSame(src, out)
            assertEquals(c.dstW, out.width)
            assertEquals(c.dstH, out.height)
            assertEquals(c.config, out.config)
            out.recycle()
            src.recycle()
        }
    }

    @Test
    fun `centerCropAndScale returns source bitmap unchanged when size and config match`() {
        val src = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888)
        val out = WallpaperBitmapProcessor.centerCropAndScale(src, 180, 320, Bitmap.Config.ARGB_8888)
        assertSame(src, out)
        src.recycle()
    }

    @Test
    fun `preferredBitmapConfig selects RGB_565 for low-end and ARGB_8888 otherwise`() {
        assertEquals(Bitmap.Config.RGB_565, WallpaperBitmapProcessor.preferredBitmapConfig(true))
        assertEquals(Bitmap.Config.ARGB_8888, WallpaperBitmapProcessor.preferredBitmapConfig(false))
    }

    @Test
    fun `calculateInSampleSize computes power of two downsampling`() {
        assertEquals(1, WallpaperBitmapProcessor.calculateInSampleSize(1080, 1920, 1080, 1920))
        assertEquals(2, WallpaperBitmapProcessor.calculateInSampleSize(2160, 3840, 1080, 1920))
        assertEquals(4, WallpaperBitmapProcessor.calculateInSampleSize(4320, 7680, 1080, 1920))
        assertEquals(8, WallpaperBitmapProcessor.calculateInSampleSize(8640, 15360, 1080, 1920))
    }

    // --- OEM & network failure-reason mapping ---

    @Test
    fun `mapFailure maps OOM to OUT_OF_MEMORY`() {
        assertEquals(
            WallpaperErrorReason.OUT_OF_MEMORY,
            WallpaperBitmapProcessor.mapFailure(OutOfMemoryError("alloc"), isOnline = true),
        )
    }

    @Test
    fun `mapFailure maps OEM SecurityException and IllegalStateException to NOT_ALLOWED`() {
        assertEquals(
            WallpaperErrorReason.NOT_ALLOWED,
            WallpaperBitmapProcessor.mapFailure(SecurityException("MIUI denied"), isOnline = true),
        )
        assertEquals(
            WallpaperErrorReason.NOT_ALLOWED,
            WallpaperBitmapProcessor.mapFailure(IllegalStateException("ColorOS locked"), isOnline = true),
        )
    }

    @Test
    fun `mapFailure maps DNS and connect errors to NO_INTERNET`() {
        assertEquals(
            WallpaperErrorReason.NO_INTERNET,
            WallpaperBitmapProcessor.mapFailure(UnknownHostException("host"), isOnline = true),
        )
        assertEquals(
            WallpaperErrorReason.NO_INTERNET,
            WallpaperBitmapProcessor.mapFailure(ConnectException("refused"), isOnline = true),
        )
        assertEquals(
            WallpaperErrorReason.NO_INTERNET,
            WallpaperBitmapProcessor.mapFailure(NoRouteToHostException("no route"), isOnline = true),
        )
    }

    @Test
    fun `mapFailure maps IOException based on connectivity state`() {
        assertEquals(
            WallpaperErrorReason.DOWNLOAD_FAILED,
            WallpaperBitmapProcessor.mapFailure(IOException("HTTP 500"), isOnline = true),
        )
        assertEquals(
            WallpaperErrorReason.NO_INTERNET,
            WallpaperBitmapProcessor.mapFailure(SocketTimeoutException("timeout"), isOnline = false),
        )
    }

    @Test
    fun `mapFailure unwraps nested cause and defaults unknown errors`() {
        val wrapped = RuntimeException("wrapper", OutOfMemoryError("nested"))
        assertEquals(
            WallpaperErrorReason.OUT_OF_MEMORY,
            WallpaperBitmapProcessor.mapFailure(wrapped, isOnline = true),
        )
        assertEquals(
            WallpaperErrorReason.UNKNOWN,
            WallpaperBitmapProcessor.mapFailure(IllegalArgumentException("bad"), isOnline = true),
        )
        assertEquals(
            WallpaperErrorReason.NO_INTERNET,
            WallpaperBitmapProcessor.mapFailure(null, isOnline = false),
        )
    }

    // --- WebView version parsing ---

    @Test
    fun `parseMajorVersion extracts Chromium major version safely`() {
        assertEquals(131, WebViewAvailability.parseMajorVersion("131.0.6778.135"))
        assertEquals(79, WebViewAvailability.parseMajorVersion("79.0.3945.116"))
        assertNull(WebViewAvailability.parseMajorVersion(""))
        assertNull(WebViewAvailability.parseMajorVersion(null))
        assertNull(WebViewAvailability.parseMajorVersion("unknown"))
    }
}
