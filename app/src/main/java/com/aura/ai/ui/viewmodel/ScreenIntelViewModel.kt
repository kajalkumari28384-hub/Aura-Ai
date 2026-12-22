package com.aura.ai.ui.viewmodel

import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.accessibility.AuraAccessibilityService
import com.aura.ai.accessibility.NodeActionResult
import com.aura.ai.accessibility.NodeScanner
import com.aura.ai.accessibility.ScreenObservation
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import com.aura.ai.screen.CaptureState
import com.aura.ai.screen.ScreenCaptureService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Screen intelligence: capture, node inspection, highlight modes, OCR. */
class ScreenIntelViewModel : ViewModel() {

    val accessibilityConnected: StateFlow<Boolean> = AuraAccessibilityService.connected

    private val _observation = MutableStateFlow<ScreenObservation?>(null)
    val observation: StateFlow<ScreenObservation?> = _observation

    private val _actionStatus = MutableStateFlow<String?>(null)
    val actionStatus: StateFlow<String?> = _actionStatus

    private val _mode = MutableStateFlow("guide")
    val mode: StateFlow<String> = _mode

    private val _overlayGranted = MutableStateFlow(false)
    val overlayGranted: StateFlow<Boolean> = _overlayGranted

    val captureState: StateFlow<CaptureState> = ScreenCaptureService.state

    init {
        refreshOverlay()
    }

    fun refreshOverlay() {
        _overlayGranted.value = try {
            Settings.canDrawOverlays(ServiceLocator.appContext)
        } catch (t: Throwable) {
            false
        }
    }

    fun setMode(m: String) {
        _mode.value = m
    }

    fun captureNow() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Main) {
                AuraAccessibilityService.instance?.capture()
            }
            if (result == null) {
                _actionStatus.value = "Capture empty — accessibility service on hai?"
            } else {
                _observation.value = result
                _actionStatus.value =
                    "Captured ${result.nodes.size} elements · ${result.visibleText.length} chars of text" +
                        if (result.truncated) " (truncated)" else ""
                AppLogger.i(TAG, "manual capture: ${result.nodes.size} nodes")
            }
        }
    }

    fun highlightQuery(query: String) {
        viewModelScope.launch {
            refreshOverlay()
            val service = AuraAccessibilityService.instance
            if (service == null) {
                _actionStatus.value = "Accessibility service off hai"
                return@launch
            }
            val result = withContext(Dispatchers.Main) {
                if (query.isBlank()) {
                    service.highlight(null, _mode.value)
                } else {
                    service.highlight(
                        com.aura.ai.agent.Selector(textContains = query.trim()),
                        _mode.value,
                    )
                }
            }
            _actionStatus.value = describe(result)
        }
    }

    fun clearHighlight() {
        AuraAccessibilityService.instance?.clearHighlight()
        _actionStatus.value = "Highlight cleared"
    }

    fun highlightAllVisible() {
        highlightQuery("")
    }

    fun performScroll(direction: String) {
        viewModelScope.launch {
            val service = AuraAccessibilityService.instance ?: run {
                _actionStatus.value = "Accessibility service off hai"
                return@launch
            }
            val result = withContext(Dispatchers.Main) { service.performScroll(direction, 1) }
            _actionStatus.value = describe(result)
            captureNow()
        }
    }

    fun goBack() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Main) {
                AuraAccessibilityService.instance?.performGlobal("back") ?: false
            }
            _actionStatus.value = if (ok) "Back pressed" else "Back failed"
        }
    }

    /** Called by the screen with the MediaProjection permission result. */
    fun startOcrCapture(resultCode: Int, data: Intent) {
        ScreenCaptureService.requestCapture(ServiceLocator.appContext, resultCode, data)
        _actionStatus.value = "Screen capture started…"
    }

    fun highlightOcrText(text: String) {
        viewModelScope.launch {
            val needle = text.trim().take(40)
            if (needle.isEmpty()) return@launch
            val service = AuraAccessibilityService.instance ?: run {
                _actionStatus.value = "Accessibility off — OCR match highlight unavailable"
                return@launch
            }
            val result = withContext(Dispatchers.Main) { service.highlightTextMatches(needle) }
            _actionStatus.value = describe(result)
        }
    }

    fun resetCaptureState() = ScreenCaptureService.reset()

    private fun describe(result: NodeActionResult): String = when (result) {
        is NodeActionResult.Success -> result.detail
        is NodeActionResult.NotFound -> result.reason
        is NodeActionResult.Failure -> result.reason
    }

    companion object {
        private const val TAG = "ScreenIntelVM"

        fun factory() = viewModelFactory {
            initializer { ScreenIntelViewModel() }
        }
    }
}
