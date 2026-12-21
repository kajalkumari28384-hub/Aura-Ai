package com.aura.ai.ai

/** Supported AI providers. No API key is ever hardcoded — keys come from [com.aura.ai.core.security.CredentialStore]. */
enum class ProviderId(val display: String, val keyHint: String) {
    OPENAI("OpenAI", "sk-…"),
    GEMINI("Google Gemini", "AIza…"),
    GROQ("Groq", "gsk_…"),
    OPENROUTER("OpenRouter", "sk-or-…"),
    CUSTOM("Custom (OpenAI-compatible)", "your key"),
}

/** Static configuration (endpoint + default model) for one provider. */
data class ProviderDefaults(
    val id: ProviderId,
    val baseUrl: String,
    val defaultModel: String,
    val models: List<String>,
    val authStyle: AuthStyle,
    val docs: String,
)

enum class AuthStyle { BEARER, GEMINI_QUERY }

object ProviderRegistry {

    val all: List<ProviderDefaults> = listOf(
        ProviderDefaults(
            id = ProviderId.OPENAI,
            baseUrl = "https://api.openai.com/v1/chat/completions",
            defaultModel = "gpt-4o-mini",
            models = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1"),
            authStyle = AuthStyle.BEARER,
            docs = "platform.openai.com/api-keys",
        ),
        ProviderDefaults(
            id = ProviderId.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/models",
            defaultModel = "gemini-2.0-flash",
            models = listOf("gemini-2.0-flash", "gemini-2.5-flash", "gemini-2.5-pro"),
            authStyle = AuthStyle.GEMINI_QUERY,
            docs = "aistudio.google.com/apikey",
        ),
        ProviderDefaults(
            id = ProviderId.GROQ,
            baseUrl = "https://api.groq.com/openai/v1/chat/completions",
            defaultModel = "llama-3.3-70b-versatile",
            models = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "qwen/qwen3-32b"),
            authStyle = AuthStyle.BEARER,
            docs = "console.groq.com/keys",
        ),
        ProviderDefaults(
            id = ProviderId.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1/chat/completions",
            defaultModel = "openai/gpt-4o-mini",
            models = listOf(
                "openai/gpt-4o-mini",
                "anthropic/claude-3.5-sonnet",
                "google/gemini-flash-1.5",
                "meta-llama/llama-3.3-70b-instruct",
            ),
            authStyle = AuthStyle.BEARER,
            docs = "openrouter.ai/keys",
        ),
        ProviderDefaults(
            id = ProviderId.CUSTOM,
            baseUrl = "https://example.com/v1/chat/completions",
            defaultModel = "your-model",
            models = emptyList(),
            authStyle = AuthStyle.BEARER,
            docs = "",
        ),
    )

    fun defaultsFor(id: ProviderId): ProviderDefaults = all.first { it.id == id }

    fun fromName(name: String?): ProviderId =
        ProviderId.entries.firstOrNull { it.name == name } ?: ProviderId.OPENAI
}
