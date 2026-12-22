package com.aura.ai.gesture

import android.content.Context
import com.aura.ai.core.util.AppLogger
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult

/**
 * MediaPipe hand/gesture tracking — active only when the
 * `gesture_recognizer.task` model asset was bundled at build time.
 * [isBundled] reports the honest state to the UI.
 */
class MediaPipeGestureEngine(
    private val context: Context,
    private val mirror: Boolean = true,
) : GestureEngine {

    override val name: String = "mediapipe"

    private var recognizer: GestureRecognizer? = null
    private var lastTimestampMs = 0L
    private var initFailed = false
    private var cursorX = 0.5f
    private var cursorY = 0.5f
    private var hasCursor = false
    private var lastPinching = false

    fun isBundled(): Boolean = try {
        context.assets.list(MODEL_DIR)?.contains(MODEL_FILE) == true
    } catch (t: Throwable) {
        false
    }

    private fun ensureInit(): Boolean {
        if (recognizer != null) return true
        if (initFailed) return false
        if (!isBundled()) {
            initFailed = true
            return false
        }
        return try {
            val options = GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder().setModelAssetPath("$MODEL_DIR/$MODEL_FILE").build(),
                )
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(1)
                .build()
            recognizer = GestureRecognizer.createFromOptions(context, options)
            AppLogger.i(TAG, "MediaPipe gesture recognizer ready")
            true
        } catch (t: Throwable) {
            AppLogger.e(TAG, "MediaPipe init failed", t)
            initFailed = true
            false
        }
    }

    override fun process(frame: GestureFrame): List<GestureEvent> {
        if (!ensureInit()) return emptyList()
        val rec = recognizer ?: return emptyList()
        val bitmap = frame.toBitmap() ?: return emptyList()

        val timestamp = if (frame.timestampMs <= lastTimestampMs) {
            lastTimestampMs + 1
        } else {
            frame.timestampMs
        }
        lastTimestampMs = timestamp

        return try {
            val upright = rotateBitmap(bitmap, frame.rotationDegrees)
            val mpImage = BitmapImageBuilder(upright).build()
            val result: GestureRecognizerResult = rec.recognizeForVideo(mpImage, timestamp)
            if (upright !== bitmap) bitmap.recycle()
            handleResult(result, frame)
        } catch (t: Throwable) {
            AppLogger.w(TAG, "recognize failed: ${t.message}")
            emptyList()
        }
    }

    private fun rotateBitmap(source: android.graphics.Bitmap, rotation: Int): android.graphics.Bitmap {
        if (rotation == 0 || rotation % 360 == 0) return source
        val matrix = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
        return try {
            android.graphics.Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } catch (t: Throwable) {
            source
        }
    }

    private fun handleResult(
        result: GestureRecognizerResult,
        frame: GestureFrame,
    ): List<GestureEvent> {
        val events = mutableListOf<GestureEvent>()
        val landmarks = result.landmarks().firstOrNull()
        if (landmarks == null || landmarks.size < 21) {
            if (hasCursor) {
                hasCursor = false
                events.add(GestureEvent.HandPresence(false))
            }
            return events
        }

        // Index fingertip (landmark 8) drives the air cursor.
        val tip = landmarks[8]
        var x = tip.x().coerceIn(0f, 1f)
        val y = tip.y().coerceIn(0f, 1f)
        if (mirror) x = 1f - x
        if (!hasCursor) {
            hasCursor = true
            events.add(GestureEvent.HandPresence(true))
        }
        cursorX = x
        cursorY = y
        events.add(GestureEvent.Cursor(cursorX, cursorY))

        // Pinch (thumb tip 4 ↔ index tip 8) → select.
        val thumb = landmarks[4]
        val dx = thumb.x() - tip.x()
        val dy = thumb.y() - tip.y()
        val distance = kotlin.math.sqrt(dx * dx + dy * dy)
        val pinching = distance < 0.055f
        if (pinching && !lastPinching) {
            events.add(GestureEvent.Select(cursorX, cursorY))
        }
        lastPinching = pinching

        // Recognised gestures surfaced as info (fist = pause hint, etc.).
        result.gestures().firstOrNull()?.firstOrNull()?.let { gesture ->
            val category = gesture.categoryName()
            if (category != null && category != "None" && category != lastGesture) {
                lastGesture = category
                events.add(GestureEvent.Info("gesture: $category"))
            }
        }

        // Swipe detection from cursor velocity
        val dxScreen = cursorX - prevX
        val dyScreen = cursorY - prevY
        val elapsed = frame.timestampMs - prevTs
        if (prevTs > 0 && elapsed in 60..450) {
            when {
                dxScreen > 0.22f && kotlin.math.abs(dxScreen) > kotlin.math.abs(dyScreen) -> {
                    events.add(GestureEvent.Swipe("right"))
                    resetVelocity()
                }

                dxScreen < -0.22f && kotlin.math.abs(dxScreen) > kotlin.math.abs(dyScreen) -> {
                    events.add(GestureEvent.Swipe("left"))
                    resetVelocity()
                }

                dyScreen > 0.22f -> {
                    events.add(GestureEvent.Swipe("down"))
                    resetVelocity()
                }

                dyScreen < -0.22f -> {
                    events.add(GestureEvent.Swipe("up"))
                    resetVelocity()
                }
            }
        }
        prevX = cursorX
        prevY = cursorY
        prevTs = frame.timestampMs

        return events
    }

    private var prevX = 0.5f
    private var prevY = 0.5f
    private var prevTs = 0L
    private var lastGesture: String? = null

    private fun resetVelocity() {
        prevX = cursorX
        prevY = cursorY
        prevTs = 0L
    }

    override fun reset() {
        hasCursor = false
        lastPinching = false
        lastGesture = null
        resetVelocity()
    }

    override fun shutdown() {
        try {
            recognizer?.close()
        } catch (ignored: Throwable) {
        }
        recognizer = null
    }

    companion object {
        private const val TAG = "MediaPipeGesture"
        private const val MODEL_DIR = "models"
        private const val MODEL_FILE = "gesture_recognizer.task"
    }
}
