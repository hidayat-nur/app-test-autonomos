package com.appautomation.service.agent

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.util.Log
import android.view.Display
import androidx.annotation.RequiresApi
import androidx.core.graphics.scale
import com.appautomation.domain.agent.ScreenDigest
import com.appautomation.service.AutomationAccessibilityService
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.ScreenActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/** One look at the screen for the agent: live nodes, their digest, and (API 30+) a small JPEG. */
class Observation(val screen: ScreenActions.Screen, val digest: ScreenDigest, val imageJpegBase64: String?)

object Observer {
    private const val TAG = "Observer"
    const val IMAGE_WIDTH = 540
    const val JPEG_QUALITY = 80

    val canScreenshot: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** [inScope]: windows the agent may see; everything else (notifications, other apps) is left out. */
    /** [withImage]: decided from the digest, so the screenshot is only taken when it will be sent. */
    suspend fun capture(screen: ScreenActions, service: AutomationAccessibilityService, withImage: (ScreenDigest) -> Boolean, inScope: (String?) -> Boolean): Observation {
        val s = screen.snapshot()
        val digest = ScreenDigest.of(s.nodes, inScope)
        // Typed values must not leave the device in pixels either: black out every filled field (review fase 2 #1/#2).
        val filled = s.nodes.filter { it.isVisible && it.isEditField && !it.isShowingHint && !it.text.isNullOrEmpty() }.map { it.bounds }
        val image = if (canScreenshot && withImage(digest)) screenshotJpegBase64(service, filled) else null
        return Observation(s, digest, image)
    }

    /** Null on any failure (FLAG_SECURE window, OEM restriction, timeout): the agent then runs text-only. */
    @RequiresApi(Build.VERSION_CODES.R)
    suspend fun screenshotJpegBase64(service: AutomationAccessibilityService, maskBounds: List<com.appautomation.domain.daily.Bounds>): String? {
        val bitmap = withTimeoutOrNull(DailyRunTimings.AGENT_SCREENSHOT) {
            suspendCancellableCoroutine<Bitmap?> { cont ->
                try {
                    service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                            val buffer = result.hardwareBuffer
                            val bmp = try {
                                Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.let { hw ->
                                    hw.copy(Bitmap.Config.ARGB_8888, true).also { hw.recycle() }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "wrapHardwareBuffer failed", e); null
                            } finally {
                                buffer.close()
                            }
                            if (cont.isActive) cont.resume(bmp)
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "takeScreenshot failed: $errorCode")
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                } catch (e: Exception) {
                    Log.w(TAG, "takeScreenshot threw", e)
                    if (cont.isActive) cont.resume(null)
                }
            }
        } ?: return null
        return withContext(Dispatchers.Default) {
            try {
                if (maskBounds.isNotEmpty()) {
                    val canvas = android.graphics.Canvas(bitmap)
                    val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
                    maskBounds.forEach { b -> canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), paint) }
                }
                val scale = IMAGE_WIDTH.toFloat() / bitmap.width
                val scaled = bitmap.scale(IMAGE_WIDTH, (bitmap.height * scale).toInt().coerceAtLeast(1))
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                if (scaled !== bitmap) scaled.recycle()
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            } catch (e: Exception) {
                Log.w(TAG, "encode failed", e); null
            } finally {
                bitmap.recycle()
            }
        }
    }
}
