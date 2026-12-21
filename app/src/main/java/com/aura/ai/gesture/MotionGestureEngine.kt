package com.aura.ai.gesture

import com.aura.ai.core.util.AppLogger
import kotlin.math.abs

/**
 * Built-in motion-based hand/air-cursor engine.
 *
 * Works on the luminance plane only (no model download, tiny CPU cost):
 *  1. downsample the frame into a 64×48 luma grid,
 *  2. diff against the previous frame to find moving regions (the "hand"),
 *  3. centroid → smoothed cursor with dwell-tap + swipe detection,
 *  4. two separated motion clusters → pinch (select) detection.
 *
 * This is real frame processing — not a simulated cursor.
 */
class MotionGestureEngine(
    private val sensitivity: () -> Float,
    private val dwellMs: () -> Int,
    private val mirror: Boolean = true,
) : GestureEngine {

    override val name: String = "motion"

    private val gridW = 64
    private val gridH = 48
    private var prevGrid: FloatArray? = null

    private var cursorX = 0.5f
    private var cursorY = 0.5f
    private var hasCursor = false

    private var anchorX = 0.5f
    private var anchorY = 0.5f
    private var anchorTimeMs = 0L

    private var stillSinceMs = -1L
    private var lastSelectAt = 0L

    private var calibratingFrames = 0
    private var calibrationAccum = 0f
    private var noiseFloor = 6f

    private var handPresent = false

    override fun reset() {
        prevGrid = null
        hasCursor = false
        stillSinceMs = -1L
        anchorTimeMs = 0L
        handPresent = false
    }

    /** Captures a stationary baseline so ambient noise does not jitter the cursor. */
    fun calibrate() {
        calibratingFrames = 12
        calibrationAccum = 0f
        AppLogger.i(TAG, "motion calibration started (hold still)")
    }

    override fun process(frame: GestureFrame): List<GestureEvent> {
        val events = mutableListOf<GestureEvent>()
        val grid = downsample(frame)
        val prev = prevGrid
        prevGrid = grid
        if (prev == null) return events

        // threshold: high sensitivity → low threshold
        val sens = sensitivity().coerceIn(0f, 1f)
        val threshold = (38f - 30f * sens + noiseFloor).coerceAtLeast(4f)

        var totalMotion = 0f
        var weightSum = 0f
        var sx = 0f
        var sy = 0f
        var movingCells = 0

        // Two-pass: first find motion mass, then split clusters horizontally.
        val motionIndex = ArrayList<Int>(256)
        val motionWeight = ArrayList<Float>(256)
        for (i in grid.indices) {
            val d = abs(grid[i] - prev[i])
            if (d > threshold) {
                val cx = (i % gridW) / (gridW - 1f)
                val cy = (i / gridW) / (gridH - 1f)
                motionIndex.add(i)
                motionWeight.add(d)
                totalMotion += d
                weightSum += d
                sx += cx * d
                sy += cy * d
                movingCells++
            }
        }

        if (calibratingFrames > 0) {
            calibrationAccum += totalMotion
            calibratingFrames--
            if (calibratingFrames == 0) {
                noiseFloor = (calibrationAccum / 12f).coerceIn(2f, 25f)
                AppLogger.i(TAG, "calibrated noiseFloor=$noiseFloor")
                events.add(GestureEvent.Info("Calibrated (noise=$noiseFloor)"))
            }
        }

        if (movingCells < 4 || weightSum <= 0f) {
            if (handPresent) {
                handPresent = false
                events.add(GestureEvent.HandPresence(false))
            }
            stillSinceMs = -1L
            return events
        }

        if (!handPresent) {
            handPresent = true
            events.add(GestureEvent.HandPresence(true))
        }

        val rawX = sx / weightSum
        val rawY = sy / weightSum
        var (nx, ny) = mapToPortrait(rawX, rawY, frame.rotationDegrees)
        if (mirror) nx = 1f - nx
        nx = nx.coerceIn(0f, 1f)
        ny = ny.coerceIn(0f, 1f)

        // Smooth the cursor (EMA)
        if (!hasCursor) {
            cursorX = nx
            cursorY = ny
            hasCursor = true
            anchorX = nx
            anchorY = ny
            anchorTimeMs = frame.timestampMs
        } else {
            val alpha = 0.45f
            cursorX += (nx - cursorX) * alpha
            cursorY += (ny - cursorY) * alpha
        }
        events.add(GestureEvent.Cursor(cursorX, cursorY))

        // Swipe: fast displacement from the anchor
        val dx = cursorX - anchorX
        val dy = cursorY - anchorY
        val elapsed = frame.timestampMs - anchorTimeMs
        if (elapsed in 80..500) {
            if (abs(dx) > 0.28f && abs(dx) > abs(dy)) {
                events.add(GestureEvent.Swipe(if (dx > 0) "right" else "left"))
                anchorX = cursorX
                anchorY = cursorY
                anchorTimeMs = frame.timestampMs
            } else if (abs(dy) > 0.28f) {
                events.add(GestureEvent.Swipe(if (dy > 0) "down" else "up"))
                anchorX = cursorX
                anchorY = cursorY
                anchorTimeMs = frame.timestampMs
            }
        } else if (elapsed > 500) {
            anchorX = cursorX
            anchorY = cursorY
            anchorTimeMs = frame.timestampMs
        }

        // Two-cluster pinch → select
        val pinch = detectPinch(motionIndex, motionWeight, prev, grid)
        if (pinch != null) {
            events.add(pinch)
            if (pinch is GestureEvent.Select) {
                stillSinceMs = -1L
            }
        }

        // Dwell tap: cursor nearly still for dwellMs → select
        val moved = abs(dx) + abs(dy)
        val now = frame.timestampMs
        if (moved < 0.012f) {
            if (stillSinceMs < 0) stillSinceMs = now
            val dwell = dwellMs().coerceIn(300, 3000)
            if (now - stillSinceMs >= dwell && now - lastSelectAt > 1200) {
                lastSelectAt = now
                events.add(GestureEvent.Select(cursorX, cursorY))
                stillSinceMs = now
            }
        } else {
            stillSinceMs = -1L
        }

        return events
    }

    /**
     * Splits the motion mass into left/right halves; when both halves are
     * substantial and their distance shrinks, emit a pinch-select.
     */
    private var lastPinchDistance = -1f

    private fun detectPinch(
        indexes: List<Int>,
        weights: List<Float>,
        prev: FloatArray,
        grid: FloatArray,
    ): GestureEvent? {
        if (indexes.size < 8) {
            lastPinchDistance = -1f
            return null
        }
        // mean x of motion cells → split around it
        var meanX = 0f
        for (idx in indexes) meanX += (idx % gridW) / (gridW - 1f)
        meanX /= indexes.size

        var lCount = 0
        var rCount = 0
        var lX = 0f
        var rX = 0f
        for (idx in indexes) {
            val x = (idx % gridW) / (gridW - 1f)
            if (x < meanX) {
                lCount++
                lX += x
            } else {
                rCount++
                rX += x
            }
        }
        if (lCount < 3 || rCount < 3) {
            lastPinchDistance = -1f
            return null
        }
        lX /= lCount
        rX /= rCount
        val distance = abs(rX - lX)
        val result: GestureEvent? = if (lastPinchDistance > 0) {
            val delta = distance - lastPinchDistance
            when {
                delta < -0.05f -> {
                    lastPinchDistance = distance
                    GestureEvent.Select(cursorX, cursorY)
                }

                else -> null
            }
        } else {
            null
        }
        lastPinchDistance = distance
        return result
    }

    private fun downsample(frame: GestureFrame): FloatArray {
        val grid = FloatArray(gridW * gridH)
        val stepX = (frame.width / gridW).coerceAtLeast(1)
        val stepY = (frame.height / gridH).coerceAtLeast(1)
        val buffer = frame.yBuffer
        val capacity = buffer.capacity()
        val maxY = frame.height
        val maxX = frame.width

        var gy = 0
        var y = 0
        while (y < maxY && gy < gridH) {
            var gx = 0
            var x = 0
            while (x < maxX && gx < gridW) {
                var acc = 0
                var n = 0
                var cy = y
                while (cy < minOf(y + stepY, maxY)) {
                    var cx = x
                    while (cx < minOf(x + stepX, maxX)) {
                        val offset = cy * frame.rowStride + cx * frame.pixelStride
                        if (offset in 0 until capacity) {
                            acc += buffer.get(offset).toInt() and 0xFF
                            n++
                        }
                        cx += 2
                    }
                    cy += 2
                }
                grid[gy * gridW + gx] = if (n > 0) acc.toFloat() / n else 0f
                x += stepX
                gx++
            }
            y += stepY
            gy++
        }
        return grid
    }

    /** Maps a sensor-space normalised point to upright display space. */
    private fun mapToPortrait(x: Float, y: Float, rotation: Int): Pair<Float, Float> =
        when (rotation) {
            90 -> (1f - y) to x
            180 -> (1f - x) to (1f - y)
            270 -> y to (1f - x)
            else -> x to y
        }

    companion object {
        private const val TAG = "MotionGesture"
    }
}
