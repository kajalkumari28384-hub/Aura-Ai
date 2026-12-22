package com.aura.ai.ui.viewmodel

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.accessibility.AuraAccessibilityService
import com.aura.ai.core.data.UserSettings
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import com.aura.ai.overlay.OrbService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- onboarding

data class PermissionStatus(
    val id: String,
    val title: String,
    val reason: String,
    val granted: Boolean,
    val needsRuntime: Boolean,
)

class OnboardingViewModel : ViewModel() {

    val settings: StateFlow<UserSettings> = ServiceLocator.prefs.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private val _permissions = MutableStateFlow<List<PermissionStatus>>(emptyList())
    val permissions: StateFlow<List<PermissionStatus>> = _permissions

    private val _a11y = MutableStateFlow(false)
    val a11y: StateFlow<Boolean> = _a11y

    init {
        viewModelScope.launch {
            AuraAccessibilityService.connected.collect { _a11y.value = it }
        }
        refresh()
    }

    fun refresh() {
        val ctx = ServiceLocator.appContext
        fun granted(perm: String) = ContextCompat.checkSelfPermission(ctx, perm) ==
            PackageManager.PERMISSION_GRANTED

        _permissions.value = buildList {
            add(
                PermissionStatus(
                    "mic", "Microphone", "Voice commands + emergency cancel (Ruko/Stop)",
                    granted(Manifest.permission.RECORD_AUDIO), needsRuntime = true,
                ),
            )
            add(
                PermissionStatus(
                    "camera", "Camera", "Hand gesture air-cursor",
                    granted(Manifest.permission.CAMERA), needsRuntime = true,
                ),
            )
            add(
                PermissionStatus(
                    "contacts", "Contacts", "Call/message aapke contact ko confirmation ke saath",
                    granted(Manifest.permission.READ_CONTACTS), needsRuntime = true,
                ),
            )
            add(
                PermissionStatus(
                    "notifications", "Notifications", "Task status + STOP button",
                    if (Build.VERSION.SDK_INT >= 33) granted(Manifest.permission.POST_NOTIFICATIONS)
                    else true,
                    needsRuntime = Build.VERSION.SDK_INT >= 33,
                ),
            )
            add(
                PermissionStatus(
                    "overlay", "Display over other apps", "Floating AI orb + highlight mode",
                    Settings.canDrawOverlays(ctx), needsRuntime = false,
                ),
            )
            add(
                PermissionStatus(
                    "a11y", "Accessibility service", "Screen reading, clicking, scrolling, typing",
                    AuraAccessibilityService.connected.value, needsRuntime = false,
                ),
            )
        }
        _a11y.value = AuraAccessibilityService.connected.value
    }

    fun request(activity: Activity, id: String) {
        when (id) {
            "mic" -> activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            "camera" -> activity.requestPermissions(arrayOf(Manifest.permission.CAMERA), 102)
            "contacts" -> activity.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 103)
            "notifications" ->
                if (Build.VERSION.SDK_INT >= 33) {
                    activity.requestPermissions(
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS), 104,
                    )
                }

            "overlay" -> activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${activity.packageName}"),
                ),
            )

            "a11y" -> activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        // statuses refresh in onRestart via refresh()
    }

    fun finishOnboarding() {
        viewModelScope.launch { ServiceLocator.prefs.setOnboarded(true) }
    }

    companion object {
        fun factory() = viewModelFactory {
            initializer { OnboardingViewModel() }
        }
    }
}

// ---------------------------------------------------------------- dashboard

class DashboardViewModel : ViewModel() {

    val settings: StateFlow<UserSettings> = ServiceLocator.prefs.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private val _a11y = MutableStateFlow(false)
    val a11y: StateFlow<Boolean> = _a11y

    private val _overlay = MutableStateFlow(false)
    val overlay: StateFlow<Boolean> = _overlay

    private val _providerReady = MutableStateFlow(false)
    val providerReady: StateFlow<Boolean> = _providerReady

    private val _orbRunning = MutableStateFlow(false)
    val orbRunning: StateFlow<Boolean> = _orbRunning

    private val _taskStatus = MutableStateFlow("Idle")
    val taskStatus: StateFlow<String> = _taskStatus

    init {
        viewModelScope.launch {
            AuraAccessibilityService.connected.collect { _a11y.value = it }
        }
        viewModelScope.launch {
            ServiceLocator.aiRepository.active.collect { _providerReady.value = it.hasKey }
        }
        viewModelScope.launch {
            OrbService.running.collect { _orbRunning.value = it }
        }
        viewModelScope.launch {
            while (true) {
                _overlay.value = try {
                    Settings.canDrawOverlays(ServiceLocator.appContext)
                } catch (t: Throwable) {
                    false
                }
                _taskStatus.value = when {
                    ServiceLocator.agentEngine.isRunning ->
                        ServiceLocator.agentEngine.current.value?.let {
                            "${it.status} · step ${(it.currentStepIndex ?: -1) + 1}/${it.steps.size}"
                        } ?: "Running…"

                    else -> "Idle"
                }
                delay(800)
            }
        }
    }

    fun quickCommand(command: String) {
        ServiceLocator.agentEngine.submit(command, source = "dashboard")
    }

    fun startOrb() {
        OrbService.start(ServiceLocator.appContext)
    }

    fun stopOrb() {
        OrbService.stop(ServiceLocator.appContext)
    }

    companion object {
        fun factory() = viewModelFactory {
            initializer { DashboardViewModel() }
        }
    }
}

// ---------------------------------------------------------------- voice screen

class VoiceViewModel : ViewModel() {

    private val voice get() = ServiceLocator.voiceManager

    val listening: StateFlow<Boolean> = voice.listening
    val partialText: StateFlow<String> = voice.partialText
    val amplitude: StateFlow<Float> = voice.amplitude
    val status: StateFlow<String> = voice.status
    val lastFinal: StateFlow<String> = voice.lastFinal

    private val _continuous = MutableStateFlow(false)
    val continuous: StateFlow<Boolean> = _continuous

    private val _ttsTest = MutableStateFlow("")
    val ttsTest: StateFlow<String> = _ttsTest

    fun toggleListening() {
        if (voice.listening.value) voice.stopListening() else voice.startListening()
    }

    fun setContinuous(v: Boolean) {
        _continuous.value = v
        voice.continuous = v
        if (!v) voice.stopListening()
    }

    fun speakTest() {
        voice.speak(
            "Namaste! Main AURA hoon. Aap mujhe Hindi, English ya Hinglish me command de sakte hain. " +
                "Emergency me bas boliye — ruko ya stop.",
            force = true,
        )
        _ttsTest.value = "Speaking test line…"
    }

    fun stopSpeaking() {
        voice.stopSpeaking()
        _ttsTest.value = "Stopped"
    }

    fun submitTranscript() {
        val text = voice.lastFinal.value
        if (text.isNotBlank()) {
            ServiceLocator.agentEngine.submit(text, source = "voice")
        }
    }

    companion object {
        fun factory() = viewModelFactory {
            initializer { VoiceViewModel() }
        }
    }
}

// ---------------------------------------------------------------- diagnostics

data class DeviceInfo(
    val model: String,
    val device: String,
    val sdk: Int,
    val abi: String,
    val totalRamMb: Long,
    val lowRam: Boolean,
)

class DiagnosticsViewModel : ViewModel() {

    val logs: StateFlow<List<com.aura.ai.core.util.LogEntry>> = AppLogger.entries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _test = MutableStateFlow<com.aura.ai.ai.ConnectionTest?>(null)
    val test: StateFlow<com.aura.ai.ai.ConnectionTest?> = _test

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing

    val device: DeviceInfo = readDevice()

    val a11yConnected: StateFlow<Boolean> = AuraAccessibilityService.connected

    fun testProvider() {
        if (_testing.value || !ServiceLocator.aiRepository.isConfigured()) {
            if (!ServiceLocator.aiRepository.isConfigured()) {
                _test.value = com.aura.ai.ai.ConnectionTest(false, "API key configured nahi hai")
            }
            return
        }
        _testing.value = true
        viewModelScope.launch {
            try {
                _test.value = ServiceLocator.aiRepository.clientFor()
                    .testConnection(ServiceLocator.aiRepository.currentModel())
            } catch (t: Throwable) {
                _test.value = com.aura.ai.ai.ConnectionTest(false, "Exception: ${t.message}")
            } finally {
                _testing.value = false
            }
        }
    }

    fun copyLogs(): String = AppLogger.dump()

    private fun readDevice(): DeviceInfo {
        val ctx = ServiceLocator.appContext
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        val mem = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        return DeviceInfo(
            model = Build.MODEL ?: "?",
            device = Build.DEVICE ?: "?",
            sdk = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?",
            totalRamMb = mem.totalMem / (1024 * 1024),
            lowRam = mem.totalMem < 3L * 1024 * 1024 * 1024, // approx; isLowRamDevice() is SystemApi
        )
    }

    companion object {
        fun factory() = viewModelFactory {
            initializer { DiagnosticsViewModel() }
        }
    }
}
