package com.aura.ai.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.ai.ActiveProvider
import com.aura.ai.ai.AiRepository
import com.aura.ai.ai.ConnectionTest
import com.aura.ai.ai.ProviderId
import com.aura.ai.ai.ProviderRegistry
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Provider selection, secure key entry and real connection testing. */
class ProvidersViewModel(
    private val ai: AiRepository,
) : ViewModel() {

    val active: StateFlow<ActiveProvider> = ai.active

    private val _keyInput = MutableStateFlow("")
    val keyInput: StateFlow<String> = _keyInput

    private val _customUrl = MutableStateFlow("")
    val customUrl: StateFlow<String> = _customUrl

    private val _test = MutableStateFlow<ConnectionTest?>(null)
    val test: StateFlow<ConnectionTest?> = _test

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status

    init {
        viewModelScope.launch { runCatching { ai.refresh() } }
        _customUrl.value = ai.currentBaseUrl()
    }

    fun modelsFor(id: ProviderId): List<String> = ProviderRegistry.defaultsFor(id).models

    fun defaultsFor(id: ProviderId) = ProviderRegistry.defaultsFor(id)

    fun hasKey(id: ProviderId): Boolean = ai.hasKey(id)

    fun maskedKey(id: ProviderId): String? = ai.maskedKey(id)

    fun setKeyInput(v: String) {
        _keyInput.value = v
    }

    fun setCustomUrl(v: String) {
        _customUrl.value = v
    }

    fun saveKey(id: ProviderId) {
        val key = _keyInput.value.trim()
        if (key.isEmpty()) {
            _status.value = "Key empty hai"
            return
        }
        ai.saveKey(id, key)
        _keyInput.value = ""
        _status.value = "Key saved (encrypted with Android Keystore) ✓"
        viewModelScope.launch { ai.refresh() }
    }

    fun removeKey(id: ProviderId) {
        ai.deleteKey(id)
        _status.value = "Key deleted"
        viewModelScope.launch { ai.refresh() }
    }

    fun selectProvider(id: ProviderId) {
        viewModelScope.launch {
            ai.selectProvider(id)
            _customUrl.value = ai.currentBaseUrl()
            _test.value = null
            _status.value = "Provider: ${id.display}"
        }
    }

    fun selectModel(model: String) {
        viewModelScope.launch {
            ai.selectModel(model)
            _test.value = null
        }
    }

    fun saveCustomUrl() {
        viewModelScope.launch {
            ai.setCustomBaseUrl(_customUrl.value)
            _status.value = "Base URL saved"
        }
    }

    fun test() {
        if (_testing.value) return
        if (!ai.isConfigured()) {
            _test.value = ConnectionTest(false, "Pehle API key save karein")
            return
        }
        _testing.value = true
        _test.value = null
        _status.value = "Testing ${ai.active.value.id.display}…"
        viewModelScope.launch {
            try {
                val result = ai.clientFor().testConnection(ai.currentModel())
                _test.value = result
                _status.value = if (result.ok) "Connection OK" else "Failed"
                AppLogger.i(TAG, "connection test: ${result.ok} — ${result.message}")
            } catch (t: Throwable) {
                _test.value = ConnectionTest(false, "Exception: ${t.message}")
                _status.value = "Test failed"
            } finally {
                _testing.value = false
            }
        }
    }

    companion object {
        private const val TAG = "ProvidersVM"

        fun factory() = viewModelFactory {
            initializer { ProvidersViewModel(ServiceLocator.aiRepository) }
        }
    }
}
