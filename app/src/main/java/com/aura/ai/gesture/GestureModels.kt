package com.aura.ai.gesture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.util.Log
import com.aura.ai.core.util.AppLogger
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** One camera frame handed to a gesture engine. */
class GestureFrame(
    val width: Int,
    val height: Int,
    val yBuffer: ByteBuffer,
    val rowStride: Int,
    val pixelStride: Int,
    val timestampMs: Long,
    val rotationDegrees: Int,
    val mirror: Boolean,
    private val nv21Provider: () -> ByteArray?,
) {
    /** YUV→Bitmap conversion (only performed by engines that need pixels). */
    fun toBitmap(): Bitmap? {
        return try {
            val nv21 = nv21Provider() ?: return null
            val yuv = YuvImage(nv21, ImageFormat.NV21, width, height, null)
            val out = ByteArrayOutputStream()
            yuv.compressToJpeg(Rect(0, 0, width, height), 70, out)
            val bytes = out.toByteArray()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (t: Throwable) {
            AppLogger.w(TAG, "frame→bitmap failed: ${t.message}")
            null
        }
    }

    companion object {
        private const val TAG = "GestureFrame"
    }
}

/** Events produced by gesture engines (normalised 0..1 coordinates). */
sealed class GestureEvent {
    data class Cursor(val x: Float, val y: Float) : GestureEvent()
    data class Select(val x: Float, val y: Float) : GestureEvent()
    data class Swipe(val direction: String) : GestureEvent()
    data class HandPresence(val present: Boolean) : GestureEvent()
    data class Info(val message: String) : GestureEvent()
}

interface GestureEngine {
    val name: String
    fun reset()
    /** Returns zero or more events for this frame. */
    fun process(frame: GestureFrame): List<GestureEvent>
    fun shutdown() {}
}
