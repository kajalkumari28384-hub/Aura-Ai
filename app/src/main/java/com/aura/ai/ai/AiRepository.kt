package com.aura.ai.ai

import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.security.CredentialStore
import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Live provider selection shared by Chat, Prompt Studio and the agent planner. */
data class ActiveProvider(
    val id: ProviderId,
    val model: String,
    val baseUrl: String,
    val hasKey: Boolean,
)

/**
 * Facade over all provider clients: resolves the active provider + model,
 * holds live [ActiveProvider] state and exposes test/stream/complete.
 */
class AiRepository(
    private val prefs: UserPrefs,
    private val credentials: CredentialStore,
) {

    private val _active = MutableStateFlow(
        ActiveProvider(ProviderId.OPENAI, "", "", hasKey = false),
    )
    val active: StateFlow<ActiveProvider> = _active

    /** Custom base URL per provider (persisted in settings via UserPrefs is not enough — keep here). */
    private val customBaseUrls = MutableStateFlow<Map<String, String>>(emptyMap())

    suspend fun refresh() {
        val settings = prefs.current()
        val id = ProviderRegistry.fromName(settings.selectedProvider)
        val defaults = ProviderRegistry.defaultsFor(id)
        val baseUrl = customBaseUrls.value[id.name] ?: defaults.baseUrl
        val model = settings.selectedModel.ifBlank { defaults.defaultModel }
        _active.update {
            ActiveProvider(id, model, baseUrl, hasKey = credentials.hasKey(id))
        }
        AppLogger.d(TAG, "active provider=${id.display} model=$model hasKey=${credentials.hasKey(id)}")
    }

    suspend fun selectProvider(id: ProviderId, model: String? = null) {
        prefs.setSelectedProvider(id.name)
        val defaults = ProviderRegistry.defaultsFor(id)
        val chosen = model ?: prefs.current().selectedModel
        prefs.setSelectedModel(if (chosen.isBlank() || (id != ProviderId.CUSTOM && chosen !in defaults.models)) defaults.defaultModel else chosen)
        refresh()
    }

    suspend fun selectModel(model: String) {
        prefs.setSelectedModel(model)
        refresh()
    }

    suspend fun setCustomBaseUrl(url: String) {
        customBaseUrls.update { it + (ProviderId.CUSTOM.name to url.trim()) }
        refresh()
    }

    fun saveKey(provider: ProviderId, key: String) {
        credentials.saveKey(provider, key)
        _active.update { if (it.id == provider) it.copy(hasKey = key.isNotBlank()) else it }
    }

    fun deleteKey(provider: ProviderId) {
        credentials.deleteKey(provider)
        _active.update { if (it.id == provider) it.copy(hasKey = false) else it }
    }

    fun hasKey(provider: ProviderId): Boolean = credentials.hasKey(provider)

    fun maskedKey(provider: ProviderId): String? = credentials.maskedKey(provider)

    /** Builds the client for [id] (or the active provider when null). */
    fun clientFor(id: ProviderId? = null): AiClient {
        val providerId = id ?: _active.value.id
        val defaults = ProviderRegistry.defaultsFor(providerId)
        return when (providerId) {
            ProviderId.GEMINI -> GeminiClient(
                baseUrlProvider = { customBaseUrls.value[providerId.name] ?: defaults.baseUrl },
                apiKeyProvider = { credentials.getKey(ProviderId.GEMINI) },
            )

            else -> OpenAiCompatibleClient(
                providerId = providerId,
                baseUrlProvider = { customBaseUrls.value[providerId.name] ?: defaults.baseUrl },
                apiKeyProvider = { credentials.getKey(providerId) },
                authStyle = defaults.authStyle,
            )
        }
    }

    /** Current model for the active provider (falls back to its default). */
    fun currentModel(): String {
        val a = _active.value
        return a.model.ifBlank { ProviderRegistry.defaultsFor(a.id).defaultModel }
    }

    fun currentBaseUrl(): String {
        val a = _active.value
        return a.baseUrl.ifBlank { ProviderRegistry.defaultsFor(a.id).baseUrl }
    }

    fun isConfigured(): Boolean = _active.value.hasKey

    companion object {
        private const val TAG = "AiRepository"
    }
}
