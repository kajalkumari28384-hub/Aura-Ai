package com.aura.ai.ai

/** One chat message exchanged with a provider. */
data class ChatMessage(
    val role: String, // "system" | "user" | "assistant"
    val content: String,
)

/** Chunks streamed back from a provider. */
sealed class StreamChunk {
    data class Delta(val text: String) : StreamChunk()
    data class Done(val fullText: String, val latencyMs: Long) : StreamChunk()
    data class Error(val message: String, val code: Int? = null) : StreamChunk()
}

/** Result of a "Test connection" call against a provider. */
data class ConnectionTest(
    val ok: Boolean,
    val message: String,
    val latencyMs: Long = 0,
)

/** Full (non-streaming) completion used by the agent planner. */
data class CompletionResult(
    val ok: Boolean,
    val text: String,
    val error: String? = null,
)
