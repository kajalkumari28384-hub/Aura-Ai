package com.aura.ai.screen

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aura.ai.AuraApp
import com.aura.ai.R
import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/** Live state of the one-shot capture + OCR pipeline. */
sealed class CaptureState {
    data object Idle : CaptureState()
    data class Capturing(val message: String) : CaptureState()
    data class Done(val result: OcrResult, val at: Long) : CaptureState()
    data class Error(val message: String) : CaptureState()
}

/**
 * One-shot MediaProjection frame grab → on-device ML Kit OCR.
 * Uses the required `mediaProjection` foreground service type (API 34 rule)
 * and stops itself as soon as the single frame has been processed.
 */
class ScreenCaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var handlerThread: android.os.HandlerThread? = null

    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private val frameTaken = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = intent?.let { androidx.core.content.IntentCompat.getParcelableExtra(it, EXTRA_RESULT_DATA, Intent::class.java) }
        if (resultCode == 0 || data == null) {
            AppLogger.e(TAG, "start without valid capture result")
            _state.value = CaptureState.Error("Screen capture permission data missing")
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } catch (t: Throwable) {
            AppLogger.e(TAG, "startForeground failed", t)
            _state.value = CaptureState.Error("Foreground start failed: ${t.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        _state.value = CaptureState.Capturing("Capturing one frame…")
        scope.launch(Dispatchers.Main) { startProjection(resultCode, data) }
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            val mp = manager.getMediaProjection(resultCode, data)
            if (mp == null) {
                fail("MediaProjection is null (permission revoked?)")
                return
            }
            projection = mp

            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    AppLogger.i(TAG, "projection stopped by system")
                    releaseCapture()
                    stopSelf()
                }
            }
            mp.registerCallback(callback, mainHandler)
            projectionCallback = callback

            val metrics = resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels

            handlerThread = android.os.HandlerThread("aura-capture").apply { start() }
            val frameHandler = Handler(handlerThread!!.looper)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r -> onFrame(r) }, frameHandler)

            virtualDisplay = mp.createVirtualDisplay(
                "aura_capture",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                frameHandler,
            )
            AppLogger.i(TAG, "projection started ${width}x$height")
        } catch (t: Throwable) {
            AppLogger.e(TAG, "projection failed", t)
            fail("Capture failed: ${t.message}")
        }
    }

    private fun onFrame(reader: ImageReader) {
        if (!frameTaken.compareAndSet(false, true)) return
        val image: Image = try {
            reader.acquireLatestImage() ?: return
        } catch (t: Throwable) {
            fail("frame acquire failed: ${t.message}")
            return
        }
        val bitmap: Bitmap? = try {
            rgbaToBitmap(image)
        } catch (t: Throwable) {
            AppLogger.e(TAG, "frame convert failed", t)
            null
        } finally {
            image.close()
            releaseCapture()
        }

        if (bitmap == null) {
            fail("Frame conversion failed")
            return
        }
        _state.value = CaptureState.Capturing("Recognizing text on device…")
        scope.launch {
            try {
                val result = OcrManager.recognize(bitmap)
                bitmap.recycle()
                _state.value = CaptureState.Done(result, System.currentTimeMillis())
            } catch (t: Throwable) {
                AppLogger.e(TAG, "OCR failed", t)
                _state.value = CaptureState.Error("OCR failed: ${t.message}")
            } finally {
                stopSelf()
            }
        }
    }

    private fun rgbaToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer: ByteBuffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        val rowPadding = rowStride - pixelStride * width
        val bitmap = Bitmap.createBitmap(
            width + rowPadding / pixelStride,
            height,
            Bitmap.Config.ARGB_8888,
        )
        bitmap.copyPixelsFromBuffer(buffer)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    private fun releaseCapture() {
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (ignored: Throwable) {
        }
        imageReader = null
        try {
            virtualDisplay?.release()
        } catch (ignored: Throwable) {
        }
        virtualDisplay = null
        try {
            projectionCallback?.let { projection?.unregisterCallback(it) }
            projection?.stop()
        } catch (ignored: Throwable) {
        }
        projection = null
        projectionCallback = null
        handlerThread?.quitSafely()
        handlerThread = null
    }

    private fun fail(message: String) {
        AppLogger.e(TAG, message)
        _state.value = CaptureState.Error(message)
        releaseCapture()
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, com.aura.ai.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, AuraApp.CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_stat_aura)
            .setContentTitle(getString(R.string.capture_notification_title))
            .setContentText(getString(R.string.capture_notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        releaseCapture()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ScreenCapture"
        private const val NOTIFICATION_ID = 4711
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        private val _state = MutableStateFlow<CaptureState>(CaptureState.Idle)
        val state: StateFlow<CaptureState> = _state

        fun requestCapture(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun reset() {
            _state.value = CaptureState.Idle
        }
    }
}
