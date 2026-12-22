package com.aura.ai.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.ai.AiRepository
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import com.aura.ai.data.db.entity.PromptEntity
import com.aura.ai.data.repo.PromptRepository
import com.aura.ai.di.ServiceLocator
import com.aura.ai.prompt.LocalPromptEnhancer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Prompt Studio: casual idea → professional prompt (local template engine or
 * the configured AI), translation, templates, history, favourites.
 */
class PromptStudioViewModel(
    private val repo: PromptRepository,
    private val ai: AiRepository,
    private val prefs: UserPrefs,
) : ViewModel() {

    private val query = MutableStateFlow("")

    val history: StateFlow<List<PromptEntity>> = combine(repo.observeAll(), query) { all, q ->
        if (q.isBlank()) all else all.filter {
            it.title.contains(q, true) || it.input.contains(q, true) || it.output.contains(q, true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<PromptEntity>> = repo.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input

    private val _output = MutableStateFlow("")
    val output: StateFlow<String> = _output

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status

    private val _mode = MutableStateFlow(Mode.IMPROVE)
    val mode: StateFlow<Mode> = _mode

    enum class Mode { IMPROVE, TRANSLATE }

    val templates: List<LocalPromptEnhancer.Template> = LocalPromptEnhancer.templates

    fun setInput(v: String) {
        _input.value = v
    }

    fun setMode(m: Mode) {
        _mode.value = m
    }

    fun setOutputForRestore(v: String) {
        _output.value = v
    }

    fun setSearch(v: String) {
        query.value = v
    }

    fun useTemplate(template: LocalPromptEnhancer.Template) {
        _input.value = template.body
        _output.value = ""
        _status.value = "Template loaded: ${template.title} — {{placeholders}} bharein"
    }

    fun run(language: String = "English") {
        val idea = _input.value.trim()
        if (idea.isEmpty() || _busy.value) return
        _busy.value = true
        _output.value = ""
        viewModelScope.launch {
            try {
                if (ai.isConfigured()) {
                    _status.value = "AI se improve ho raha hai…"
                    val instruction = when (_mode.value) {
                        Mode.IMPROVE -> LocalPromptEnhancer.aiImproveInstruction(idea)
                        Mode.TRANSLATE -> LocalPromptEnhancer.aiTranslateInstruction(idea, language)
                    }
                    val sb = StringBuilder()
                    ai.clientFor()
                        .stream(
                            listOf(com.aura.ai.ai.ChatMessage("user", instruction)),
                            ai.currentModel(),
                        )
                        .collect { chunk ->
                            when (chunk) {
                                is com.aura.ai.ai.StreamChunk.Delta -> {
                                    sb.append(chunk.text)
                                    _output.value = sb.toString()
                                }

                                is com.aura.ai.ai.StreamChunk.Error -> {
                                    _status.value = "Error: ${chunk.message}"
                                }

                                else -> Unit
                            }
                        }
                    if (sb.isNotBlank()) _status.value = "Ready ✓ (AI)"
                } else {
                    _status.value = "Local template engine (no API key)"
                    _output.value = when (_mode.value) {
                        Mode.IMPROVE -> LocalPromptEnhancer.enhance(idea)
                        Mode.TRANSLATE -> {
                            _status.value = "Translation ke liye API key chahiye (AI Providers)"
                            ""
                        }
                    }
                }
            } catch (t: Throwable) {
                AppLogger.e(TAG, "prompt run failed", t)
                _status.value = "Failed: ${t.message}"
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveAsTemplate() {
        val idea = _input.value.trim()
        val out = _output.value.trim()
        if (idea.isEmpty()) return
        viewModelScope.launch {
            val id = repo.save(
                title = idea.take(60),
                input = idea,
                output = out,
                category = _mode.value.name.lowercase(),
            )
            _status.value = "Saved to history (#$id)"
        }
    }

    fun toggleFavorite(prompt: PromptEntity) {
        viewModelScope.launch { repo.toggleFavorite(prompt) }
    }

    fun delete(prompt: PromptEntity) {
        viewModelScope.launch { repo.delete(prompt) }
    }

    fun clearHistory() {
        viewModelScope.launch { repo.clear() }
    }

    companion object {
        private const val TAG = "PromptVM"

        fun factory() = viewModelFactory {
            initializer {
                PromptStudioViewModel(
                    repo = ServiceLocator.promptRepository,
                    ai = ServiceLocator.aiRepository,
                    prefs = ServiceLocator.prefs,
                )
            }
        }
    }
}
