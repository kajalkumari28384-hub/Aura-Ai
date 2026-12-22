package com.aura.ai.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.data.UserSettings
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** All app settings plus data wipes (each one really clears its store). */
class SettingsViewModel(
    private val prefs: UserPrefs,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = prefs.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private val _status = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    fun setLanguage(v: String) = launch("Language: $v") { prefs.setLanguage(v) }
    fun setVoiceResponses(v: Boolean) = launch("Voice responses: $v") { prefs.setVoiceResponses(v) }
    fun setAutoSave(v: Boolean) = launch("Auto-save: $v") { prefs.setAutoSave(v) }
    fun setAutoSaveFormat(v: String) = launch("Format: $v") { prefs.setAutoSaveFormat(v) }
    fun setBatterySaver(v: Boolean) = launch("Battery saver: $v") { prefs.setBatterySaver(v) }
    fun setOfflineCommands(v: Boolean) = launch("Offline commands: $v") { prefs.setOfflineCommands(v) }
    fun setMemoryEnabled(v: Boolean) = launch("Memory: $v") { prefs.setMemoryEnabled(v) }
    fun setStoreChat(v: Boolean) = launch("Chat history: $v") { prefs.setStoreChatHistory(v) }
    fun setMaxRetries(v: Int) = launch("Retries: $v") { prefs.setMaxRetries(v) }

    fun resetOrbPosition() = launch("Orb position reset") { prefs.setOrbPosition(-1, -1) }

    fun clearChat() = launch("Chat history cleared") { ServiceLocator.chatRepository.clear() }

    fun clearMemory() = launch("Memories wiped") { ServiceLocator.memoryRepository.clear() }

    fun clearPrompts() = launch("Prompt history cleared") { ServiceLocator.promptRepository.clear() }

    fun clearLogs() = launch("Logs cleared") { AppLogger.clear() }

    fun wipeEverything() = launch("All local data wiped") {
        ServiceLocator.chatRepository.clear()
        ServiceLocator.memoryRepository.clear()
        ServiceLocator.promptRepository.clear()
        AppLogger.clear()
    }

    private fun launch(statusMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                _status.value = statusMessage
            } catch (t: Throwable) {
                _status.value = "Failed: ${t.message}"
                AppLogger.e(TAG, statusMessage, t)
            }
        }
    }

    fun consumeStatus() {
        _status.value = null
    }

    companion object {
        private const val TAG = "SettingsVM"

        fun factory() = viewModelFactory {
            initializer { SettingsViewModel(ServiceLocator.prefs) }
        }
    }
}
