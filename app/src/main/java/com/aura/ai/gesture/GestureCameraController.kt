package com.aura.ai.gesture

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.aura.ai.core.util.AppLogger
import java.util.concurrent.Executors

/**
 * Binds CameraX front camera → [GestureEngine] pipeline.
 * Frames are analysed on a background executor; the preview stays live.
 */
class GestureCameraController(
    private val context: Context,
    private val previewView: PreviewView,
    private val lifecycleOwner: LifecycleOwner,
    private val engineProvider: () -> GestureEngine,
    private val mirror: Boolean = true,
    private val onEvents: (List<GestureEvent>) -> Unit,
) {

    private val analyzerExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var started = false

    @android.annotation.SuppressLint("MissingPermission")
    fun start() {
        if (started) return
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider

                val preview = androidx.camera.core.Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(320, 240),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                                ),
                            )
                            .build(),
                    )
                    .build()
                analysis.setAnalyzer(analyzerExecutor) { proxy -> analyze(proxy) }

                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    analysis,
                )
                started = true
                AppLogger.i(TAG, "gesture camera bound (front)")
            } catch (t: Throwable) {
                AppLogger.e(TAG, "camera bind failed", t)
                onEvents(listOf(GestureEvent.Info("Camera failed: ${t.message}")))
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        try {
            cameraProvider?.unbindAll()
        } catch (ignored: Throwable) {
        }
        started = false
    }

    fun release() {
        stop()
        analyzerExecutor.shutdown()
        cameraProvider = null
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            val plane = proxy.planes[0]
            val rotation = proxy.imageInfo.rotationDegrees
            val frame = GestureFrame(
                width = proxy.width,
                height = proxy.height,
                yBuffer = plane.buffer,
                rowStride = plane.rowStride,
                pixelStride = plane.pixelStride,
                timestampMs = proxy.imageInfo.timestamp / 1_000_000L,
                rotationDegrees = rotation,
                mirror = mirror,
                nv21Provider = { yuv420ToNv21(proxy) },
            )
            val engine = engineProvider()
            val events = engine.process(frame)
            if (events.isNotEmpty()) onEvents(events)
        } catch (t: Throwable) {
            AppLogger.w(TAG, "analyze error: ${t.message}")
        } finally {
            proxy.close()
        }
    }

    /** Standard YUV_420_888 → NV21 conversion for the MediaPipe path. */
    private fun yuv420ToNv21(proxy: ImageProxy): ByteArray? {
        return try {
            val w = proxy.width
            val h = proxy.height
            if (w <= 0 || h <= 0) return null
            val yPlane = proxy.planes[0]
            val uPlane = proxy.planes[1]
            val vPlane = proxy.planes[2]
            val out = ByteArray(w * h * 3 / 2)

            var pos = 0
            val yBuf = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val yPixelStride = yPlane.pixelStride
            for (row in 0 until h) {
                val base = row * yRowStride
                for (col in 0 until w) {
                    out[pos++] = yBuf.get(base + col * yPixelStride)
                }
            }

            val uBuf = uPlane.buffer
            val vBuf = vPlane.buffer
            val uRowStride = uPlane.rowStride
            val vRowStride = vPlane.rowStride
            val uPixelStride = uPlane.pixelStride
            val vPixelStride = vPlane.pixelStride
            val chromaHeight = h / 2
            val chromaWidth = w / 2
            for (row in 0 until chromaHeight) {
                for (col in 0 until chromaWidth) {
                    val uIndex = row * uRowStride + col * uPixelStride
                    val vIndex = row * vRowStride + col * vPixelStride
                    out[pos++] = vBuf.get(vIndex)
                    out[pos++] = uBuf.get(uIndex)
                }
            }
            out
        } catch (t: Throwable) {
            AppLogger.w(TAG, "yuv conversion failed: ${t.message}")
            null
        }
    }

    companion object {
        private const val TAG = "GestureCamera"
    }
}
