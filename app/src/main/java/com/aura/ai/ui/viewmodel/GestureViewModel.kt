package com.aura.ai.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.accessibility.AuraAccessibilityService
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import com.aura.ai.gesture.GestureEngine
import com.aura.ai.gesture.GestureEvent
import com.aura.ai.gesture.MediaPipeGestureEngine
import com.aura.ai.gesture.MotionGestureEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Gesture engine state, calibration, cursor + real tap/swipe dispatch. */
class GestureViewModel(private val prefs: UserPrefs) : ViewModel() {

    private val appContext: Context get() = ServiceLocator.appContext

    private val _cursorX = MutableStateFlow(0.5f)
    val cursorX: StateFlow<Float> = _cursorX

    private val _cursorY = MutableStateFlow(0.5f)
    val cursorY: StateFlow<Float> = _cursorY

    private val _handPresent = MutableStateFlow(false)
    val handPresent: StateFlow<Boolean> = _handPresent

    private val _status = MutableStateFlow("Camera start karein")
    val status: StateFlow<String> = _status

    private val _engineInfo = MutableStateFlow("—")
    val engineInfo: StateFlow<String> = _engineInfo

    private val _sensitivity = MutableStateFlow(0.5f)
    val sensitivity: StateFlow<Float> = _sensitivity

    private val _dwellMs = MutableStateFlow(800)
    val dwellMs: StateFlow<Int> = _dwellMs

    private val _engineChoice = MutableStateFlow("auto")
    val engineChoice: StateFlow<String> = _engineChoice

    private val _cameraGranted = MutableStateFlow(false)
    val cameraGranted: StateFlow<Boolean> = _cameraGranted

    private val _a11yConnected = MutableStateFlow(false)
    val a11yConnected: StateFlow<Boolean> = _a11yConnected

    private val _tapCount = MutableStateFlow(0)
    val tapCount: StateFlow<Int> = _tapCount

    // Engines are created lazily and reused across camera frames.
    private var motionEngine: MotionGestureEngine? = null
    private var mediaPipeEngine: MediaPipeGestureEngine? = null
    private var activeEngine: GestureEngine? = null

    init {
        viewModelScope.launch {
            prefs.settings.collect { s ->
                _sensitivity.value = s.gestureSensitivity
                _dwellMs.value = s.gestureDwellMs
                if (s.gestureEngine != _engineChoice.value) {
                    _engineChoice.value = s.gestureEngine
                    enginesDirty = true
                }
            }
        }
        viewModelScope.launch {
            AuraAccessibilityService.connected.collect { _a11yConnected.value = it }
        }
        refreshPermissions()
    }

    @Volatile
    private var enginesDirty = true

    fun refreshPermissions() {
        _cameraGranted.value = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        _a11yConnected.value = AuraAccessibilityService.connected.value
    }

    fun setSensitivity(v: Float) {
        _sensitivity.value = v
        viewModelScope.launch { prefs.setGestureSensitivity(v) }
    }

    fun setDwell(v: Int) {
        _dwellMs.value = v
        viewModelScope.launch { prefs.setGestureDwellMs(v) }
    }

    fun setEngineChoice(choice: String) {
        _engineChoice.value = choice
        enginesDirty = true
        viewModelScope.launch { prefs.setGestureEngine(choice) }
        _status.value = "Engine: $choice"
    }

    /** Called by the camera controller for every analysed frame's events. */
    fun onEvents(events: List<GestureEvent>) {
        for (event in events) {
            when (event) {
                is GestureEvent.Cursor -> {
                    _cursorX.value = event.x
                    _cursorY.value = event.y
                }

                is GestureEvent.HandPresence -> {
                    _handPresent.value = event.present
                    _status.value = if (event.present) "Hand detected" else "Hand lost"
                }

                is GestureEvent.Select -> {
                    _cursorX.value = event.x
                    _cursorY.value = event.y
                    dispatchTap(event.x, event.y)
                }

                is GestureEvent.Swipe -> dispatchSwipe(event.direction)
                is GestureEvent.Info -> _engineInfo.value = event.message
            }
        }
    }

    private fun dispatchTap(nx: Float, ny: Float) {
        val service = AuraAccessibilityService.instance
        if (service == null) {
            _status.value = "Tap skip — Accessibility service off"
            return
        }
        val metrics = appContext.resources.displayMetrics
        val x = (nx * metrics.widthPixels).toInt().coerceIn(0, metrics.widthPixels - 1)
        val y = (ny * metrics.heightPixels).toInt().coerceIn(0, metrics.heightPixels - 1)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Main) { service.tap(x, y) }
            _tapCount.value += 1
            _status.value = if (ok) "Tap dispatched at $x,$y" else "Tap dispatch failed"
            AppLogger.i(TAG, "gesture tap ($x,$y) ok=$ok")
        }
    }

    private fun dispatchSwipe(direction: String) {
        val service = AuraAccessibilityService.instance
        if (service == null) return
        val metrics = appContext.resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        viewModelScope.launch {
            withContext(Dispatchers.Main) {
                when (direction) {
                    "down" -> service.swipe(cx, metrics.heightPixels * 0.75f, cx, metrics.heightPixels * 0.25f)
                    "up" -> service.swipe(cx, metrics.heightPixels * 0.25f, cx, metrics.heightPixels * 0.75f)
                    "right" -> service.swipe(metrics.widthPixels * 0.8f, metrics.heightPixels * 0.5f, metrics.widthPixels * 0.2f, metrics.heightPixels * 0.5f)
                    else -> service.swipe(metrics.widthPixels * 0.2f, metrics.heightPixels * 0.5f, metrics.widthPixels * 0.8f, metrics.heightPixels * 0.5f)
                }
            }
            _status.value = "Swipe $direction dispatched"
        }
    }

    /** Provides (and lazily creates) the engine the camera should use. */
    fun engineFor(): GestureEngine {
        if (!enginesDirty && activeEngine != null) {
            return activeEngine!!
        }
        enginesDirty = false
        val choice = _engineChoice.value

        // Tear down previous engines
        activeEngine?.shutdown()
        motionEngine = null
        mediaPipeEngine = null

        val motion = MotionGestureEngine(
            sensitivity = { _sensitivity.value },
            dwellMs = { _dwellMs.value },
            mirror = true,
        )
        motionEngine = motion

        var chosen: GestureEngine = motion
        var info = "motion engine (built-in)"

        val wantMediaPipe = choice == "mediapipe" || choice == "auto"
        if (wantMediaPipe) {
            val mp = MediaPipeGestureEngine(appContext, mirror = true)
            mediaPipeEngine = mp
            if (mp.isBundled()) {
                chosen = mp
                info = "MediaPipe hand tracking (model bundled)"
            } else if (choice == "mediapipe") {
                info = "MediaPipe model NOT bundled at build → falling back to motion engine"
                mp.shutdown()
                mediaPipeEngine = null
            } else {
                info = "motion engine (MediaPipe model not bundled)"
                mp.shutdown()
                mediaPipeEngine = null
            }
        } else {
            info = "motion engine (built-in)"
        }

        activeEngine = chosen
        _engineInfo.value = info
        _status.value = "Engine ready: ${chosen.name}"
        AppLogger.i(TAG, "engine selected: ${chosen.name} ($info)")
        return chosen
    }

    fun calibrate() {
        motionEngine?.calibrate()
        _status.value = "Calibration: 1 second ke liye haath stationary rakhein"
    }

    fun resetCursor() {
        activeEngine?.reset()
        _cursorX.value = 0.5f
        _cursorY.value = 0.5f
        _status.value = "Cursor reset"
    }

    fun overlayGranted(): Boolean = try {
        Settings.canDrawOverlays(appContext)
    } catch (t: Throwable) {
        false
    }

    override fun onCleared() {
        activeEngine?.shutdown()
        super.onCleared()
    }

    companion object {
        private const val TAG = "GestureVM"

        fun factory() = viewModelFactory {
            initializer { GestureViewModel(ServiceLocator.prefs) }
        }
    }
}
