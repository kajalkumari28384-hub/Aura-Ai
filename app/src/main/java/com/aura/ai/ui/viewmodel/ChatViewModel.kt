package com.aura.ai.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.agent.CancelBus
import com.aura.ai.agent.LocalPlanner
import com.aura.ai.ai.ActiveProvider
import com.aura.ai.ai.AiRepository
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import com.aura.ai.data.repo.ChatRepository
import com.aura.ai.data.db.entity.ChatMessageEntity
import com.aura.ai.di.ServiceLocator
import com.aura.ai.save.SavedDocument
import com.aura.ai.voice.VoiceManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * AI chat with real streaming, cancellation, local offline fallback and
 * automatic saving of completed answers.
 */
class ChatViewModel(
    private val chatRepo: ChatRepository,
    private val ai: AiRepository,
    private val prefs: UserPrefs,
    private val voice: VoiceManager,
) : ViewModel() {

    /** Session-only transcript used when "store chat history" is off. */
    private val sessionMessages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

    val messages: StateFlow<List<ChatMessageEntity>> =
        combine(chatRepo.observeAll(), prefs.settings, sessionMessages) { stored, settings, session ->
            if (settings.storeChatHistory) stored else session
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProvider: StateFlow<ActiveProvider> = ai.active
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveProvider(
            com.aura.ai.ai.ProviderId.OPENAI, "", "", hasKey = false,
        ))

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status

    private val _lastSaved = MutableStateFlow<SavedDocument?>(null)
    val lastSaved: StateFlow<SavedDocument?> = _lastSaved

    private var streamJob: Job? = null
    private val localPlanner = LocalPlanner()

    private val cancelListener = CancelBus.Listener { stopStreaming() }

    init {
        CancelBus.addListener(cancelListener)
        viewModelScope.launch { runCatching { ai.refresh() } }
    }

    override fun onCleared() {
        CancelBus.removeListener(cancelListener)
        streamJob?.cancel()
        super.onCleared()
    }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || _busy.value) return
        viewModelScope.launch {
            rememberInSession("user", text, provider = null)
            chatRepo.add("user", text)
            val configured = ai.isConfigured()

            if (!configured) {
                // Offline path: route real commands to the agent, else be honest.
                val settings = prefs.current()
                val local = if (settings.offlineCommands) localPlanner.plan(text) else null
                if (local != null && local.actions.none { it.type == "read_screen" }) {
                    _status.value = "Offline command → agent"
                    ServiceLocator.agentEngine.submit(text, source = "chat")
                    val offlineReply =
                        "Offline command samajh gaya — Task Monitor me live dekh sakte hain. " +
                            "(AI provider set nahi hai, isliye smart planning ke liye API key add karein.)"
                    rememberInSession("assistant", offlineReply, provider = "offline")
                    chatRepo.addAssistantAndMaybeSave(offlineReply, provider = "offline")
                } else {
                    val help = LocalPlanner.offlineHelp()
                    rememberInSession("assistant", help, provider = "offline")
                    chatRepo.addAssistantAndMaybeSave(help, provider = "offline")
                }
                return@launch
            }

            // Online path: real streaming from the configured provider.
            _busy.value = true
            _streamingText.value = ""
            _status.value = "connecting to ${ai.active.value.id.display}…"
            _lastSaved.value = null

            val history = chatRepo.latest()
            val memoryBlock = runCatching {
                if (prefs.current().memoryEnabled) ServiceLocator.memoryRepository.promptBlock() else ""
            }.getOrDefault("")
            val contextMessages = buildList {
                add(
                    com.aura.ai.ai.ChatMessage(
                        "system",
                        buildString {
                            appendLine("You are AURA, a helpful assistant inside the user's Android phone.")
                            appendLine("Reply in the same language the user uses (English/Hindi/Hinglish).")
                            appendLine("Be concise, warm and practical.")
                            if (memoryBlock.isNotBlank()) {
                                appendLine()
                                appendLine(memoryBlock)
                            }
                        },
                    ),
                )
                history.takeLast(14).forEach {
                    add(com.aura.ai.ai.ChatMessage(if (it.role == "user") "user" else "assistant", it.content))
                }
                add(com.aura.ai.ai.ChatMessage("user", text))
            }

            val sb = StringBuilder()
            var streamError: String? = null
            streamJob = viewModelScope.launch {
                try {
                    ai.clientFor().stream(contextMessages, ai.currentModel()).collect { chunk ->
                        when (chunk) {
                            is com.aura.ai.ai.StreamChunk.Delta -> {
                                sb.append(chunk.text)
                                _streamingText.value = sb.toString()
                            }

                            is com.aura.ai.ai.StreamChunk.Error -> {
                                streamError = chunk.message
                                AppLogger.w(TAG, "stream error: ${chunk.message}")
                            }

                            is com.aura.ai.ai.StreamChunk.Done -> {
                                _status.value = "done in ${chunk.latencyMs}ms"
                            }
                        }
                    }
                } catch (t: Throwable) {
                    if (streamJob?.isActive != true) {
                        _status.value = "cancelled"
                    } else {
                        streamError = t.message
                    }
                } finally {
                    val full = sb.toString()
                    when {
                        streamError != null -> {
                            chatRepo.add(
                                "assistant",
                                "⚠️ Provider error: ${streamError}\n(Settings → AI Providers me key/model check karein)",
                                provider = ai.active.value.id.name,
                            )
                        }

                        full.isNotBlank() -> {
                            rememberInSession("assistant", full, provider = ai.active.value.id.name)
                            val saved = chatRepo.addAssistantAndMaybeSave(full, provider = ai.active.value.id.name)
                            _lastSaved.value = saved
                            if (saved != null) {
                                voice.speak("Jawab save ho gaya: ${saved.name}", force = false)
                            }
                        }
                    }
                    _streamingText.value = null
                    _busy.value = false
                }
            }
        }
    }

    private fun rememberInSession(role: String, content: String, provider: String?) {
        sessionMessages.update { it + ChatMessageEntity(role = role, content = content, provider = provider) }
    }

    fun stopStreaming() {
        if (streamJob?.isActive == true) {
            AppLogger.i(TAG, "stop streaming (user)")
            streamJob?.cancel()
            _status.value = "stopped by user"
            _busy.value = false
            _streamingText.value = null
        }
    }

    suspend fun clearHistory() {
        chatRepo.clear()
        _lastSaved.value = null
    }

    fun clearHistorySafe() {
        viewModelScope.launch {
            sessionMessages.value = emptyList()
            clearHistory()
        }
    }

    companion object {
        private const val TAG = "ChatVM"

        fun factory() = viewModelFactory {
            initializer {
                ChatViewModel(
                    chatRepo = ServiceLocator.chatRepository,
                    ai = ServiceLocator.aiRepository,
                    prefs = ServiceLocator.prefs,
                    voice = ServiceLocator.voiceManager,
                )
            }
        }
    }
}
