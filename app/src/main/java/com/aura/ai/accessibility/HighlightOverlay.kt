package com.aura.ai.accessibility

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.aura.ai.core.util.AppLogger

/**
 * Draw-only overlay that highlights elements on the screen.
 * The window is FLAG_NOT_TOUCHABLE, so normal touch is never blocked.
 */
object HighlightOverlay {

    private var windowManager: WindowManager? = null
    private var view: HighlightView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun canDraw(context: Context): Boolean =
        try {
            Settings.canDrawOverlays(context)
        } catch (t: Throwable) {
            false
        }

    fun show(
        context: Context,
        targets: List<Pair<Rect, String>>,
        label: String,
        mode: String,
    ) {
        if (targets.isEmpty()) return
        val appContext = context.applicationContext
        try {
            val wm = windowManager
                ?: appContext.getSystemService(WindowManager::class.java).also { windowManager = it }
            val existing = view
            if (existing == null) {
                val v = HighlightView(appContext)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = 0
                    y = 0
                }
                wm.addView(v, params)
                view = v
                layoutParams = params
                AppLogger.i(TAG, "highlight overlay attached")
            }
            view?.setTargets(targets, label, mode)
        } catch (t: Throwable) {
            AppLogger.e(TAG, "failed to show highlight overlay", t)
        }
    }

    fun hide() {
        try {
            val v = view ?: return
            val wm = windowManager ?: return
            wm.removeViewImmediate(v)
        } catch (t: Throwable) {
            AppLogger.w(TAG, "hide failed: ${t.message}")
        } finally {
            view = null
            layoutParams = null
        }
    }

    fun destroy() = hide()

    private const val TAG = "HighlightOverlay"
}

/** Custom view that draws glowing rectangles + labels over the live screen. */
internal class HighlightView(context: Context) : View(context) {

    private var targets: List<Pair<Rect, String>> = emptyList()
    private var label: String = ""
    private var mode: String = "guide"
    private var pulsePhase = 0f
    private var animating = false

    private val density = resources.displayMetrics.density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A22D3EE")
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22D3EE")
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC0C1222")
        style = Paint.Style.FILL
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EAF7FF")
        textSize = 13f * density
        isFakeBoldText = true
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!animating) return
            pulsePhase = (pulsePhase + 0.045f) % 1f
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun setTargets(newTargets: List<Pair<Rect, String>>, newLabel: String, newMode: String) {
        targets = newTargets
        label = newLabel
        mode = newMode
        if (mode == "guide" && !animating) {
            animating = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        } else if (mode != "guide") {
            animating = false
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (targets.isEmpty()) return

        val alphaFactor = if (mode == "guide") {
            0.55f + 0.45f * kotlin.math.abs(kotlin.math.sin(pulsePhase * Math.PI * 2).toFloat())
        } else {
            1f
        }

        for ((rect, targetLabel) in targets) {
            if (rect.width() <= 0 || rect.height() <= 0) continue
            val inset = RectF(rect).apply { inset(-6f * density, -6f * density) }
            val radius = 12f * density

            fillPaint.alpha = (42 * alphaFactor).toInt().coerceIn(0, 255)
            strokePaint.alpha = (255 * alphaFactor).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(inset, radius, radius, fillPaint)
            canvas.drawRoundRect(inset, radius, radius, strokePaint)

            if (targetLabel.isNotBlank()) {
                val text = targetLabel.take(28)
                val textWidth = labelTextPaint.measureText(text)
                val textY = (rect.top - 10f * density).coerceAtLeast(textHeight())
                canvas.drawRoundRect(
                    RectF(rect.left.toFloat(), textY - textHeight(), rect.left + textWidth + 16f * density, textY + 6f * density),
                    6f * density, 6f * density, labelBgPaint,
                )
                canvas.drawText(text, rect.left + 8f * density, textY - 4f * density, labelTextPaint)
            }
        }

        if (label.isNotBlank()) {
            val barText = "AURA · $label"
            val w = labelTextPaint.measureText(barText) + 24f * density
            canvas.drawRoundRect(
                RectF(12f * density, 16f * density, 12f * density + w, 16f * density + textHeight() + 8f * density),
                8f * density, 8f * density, labelBgPaint,
            )
            canvas.drawText(barText, 24f * density, 16f * density + textHeight(), labelTextPaint)
        }
    }

    private fun textHeight(): Float = labelTextPaint.textSize + 8f * density

    override fun onDetachedFromWindow() {
        animating = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        super.onDetachedFromWindow()
    }
}
