package com.aura.ai.ai

import kotlinx.coroutines.flow.Flow

/** Contract every provider client implements: streaming chat + connection test. */
interface AiClient {
    val providerId: ProviderId

    /** Streams assistant text. Errors arrive as [StreamChunk.Error] and end the flow. */
    fun stream(messages: List<ChatMessage>, model: String, temperature: Double = 0.4): Flow<StreamChunk>

    /** Non-streaming completion (used by the agent planner). */
    suspend fun complete(messages: List<ChatMessage>, model: String, maxTokens: Int = 1200): CompletionResult

    /** Lightweight round-trip that proves the key + endpoint work. */
    suspend fun testConnection(model: String): ConnectionTest
}
