package com.aura.ai.ai

import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Client for every OpenAI-compatible Chat Completions endpoint
 * (OpenAI, Groq, OpenRouter and custom gateways) with real SSE streaming.
 */
class OpenAiCompatibleClient(
    override val providerId: ProviderId,
    private val baseUrlProvider: () -> String,
    private val apiKeyProvider: () -> String?,
    private val authStyle: AuthStyle = AuthStyle.BEARER,
) : AiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun buildRequest(messages: List<ChatMessage>, model: String, temperature: Double, stream: Boolean): Request {
        val url = baseUrlProvider().trim().trimEnd('/')
        val body = JSONObject().apply {
            put("model", model)
            put("temperature", temperature)
            put("stream", stream)
            put(
                "messages",
                JSONArray().apply {
                    messages.forEach { m ->
                        put(JSONObject().put("role", m.role).put("content", m.content))
                    }
                },
            )
        }
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        val key = apiKeyProvider()
        if (!key.isNullOrBlank()) {
            when (authStyle) {
                AuthStyle.BEARER -> builder.header("Authorization", "Bearer $key")
                AuthStyle.GEMINI_QUERY -> builder.header("x-goog-api-key", key)
            }
        }
        builder.header("Accept", "text/event-stream")
        return builder.build()
    }

    override fun stream(messages: List<ChatMessage>, model: String, temperature: Double): Flow<StreamChunk> =
        callbackFlow {
            val started = System.currentTimeMillis()
            val request = buildRequest(messages, model, temperature, stream = true)
            val call = http.newCall(request)
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    AppLogger.e(TAG, "stream failed for $providerId", e)
                    trySend(StreamChunk.Error("Network error: ${e.message ?: "connection failed"}"))
                    close()
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if (!it.isSuccessful) {
                            val err = it.body?.string().orEmpty()
                            trySend(StreamChunk.Error(humanError(it.code, err), it.code))
                            close()
                            return
                        }
                        val source = it.body?.source() ?: run {
                            trySend(StreamChunk.Error("Empty response body"))
                            close()
                            return
                        }
                        val sb = StringBuilder()
                        try {
                            while (true) {
                                val line = source.readUtf8Line() ?: break
                                val trimmed = line.trim()
                                if (trimmed.isEmpty()) continue
                                if (!trimmed.startsWith("data:")) continue
                                val payload = trimmed.removePrefix("data:").trim()
                                if (payload == "[DONE]") break
                                val delta = parseDelta(payload)
                                if (delta.isNotEmpty()) {
                                    sb.append(delta)
                                    trySend(StreamChunk.Delta(delta))
                                }
                            }
                        } catch (e: IOException) {
                            if (sb.isEmpty()) {
                                trySend(StreamChunk.Error("Stream interrupted: ${e.message}"))
                            }
                        }
                        trySend(StreamChunk.Done(sb.toString(), System.currentTimeMillis() - started))
                        close()
                    }
                }
            })
            awaitClose { call.cancel() }
        }.flowOn(Dispatchers.IO)

    override suspend fun complete(messages: List<ChatMessage>, model: String, maxTokens: Int): CompletionResult {
        val url = baseUrlProvider().trim().trimEnd('/')
        val body = JSONObject().apply {
            put("model", model)
            put("temperature", 0.2)
            put("max_tokens", maxTokens)
            put(
                "messages",
                JSONArray().apply {
                    messages.forEach { m ->
                        put(JSONObject().put("role", m.role).put("content", m.content))
                    }
                },
            )
        }
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        val key = apiKeyProvider()
        if (!key.isNullOrBlank()) {
            when (authStyle) {
                AuthStyle.BEARER -> builder.header("Authorization", "Bearer $key")
                AuthStyle.GEMINI_QUERY -> builder.header("x-goog-api-key", key)
            }
        }
        return try {
            http.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    CompletionResult(false, "", humanError(response.code, text))
                } else {
                    val content = extractContent(text)
                    if (content.isNullOrBlank()) {
                        CompletionResult(false, "", "Provider returned no content")
                    } else {
                        CompletionResult(true, content)
                    }
                }
            }
        } catch (e: IOException) {
            CompletionResult(false, "", "Network error: ${e.message}")
        } catch (e: Exception) {
            CompletionResult(false, "", "Parse error: ${e.message}")
        }
    }

    override suspend fun testConnection(model: String): ConnectionTest {
        val started = System.currentTimeMillis()
        val result = complete(
            listOf(ChatMessage("user", "Reply with the single word: ok")),
            model = model,
            maxTokens = 8,
        )
        val latency = System.currentTimeMillis() - started
        return if (result.ok) {
            ConnectionTest(true, "Connected ✓ (${model})", latency)
        } else {
            ConnectionTest(false, result.error ?: "Unknown error", latency)
        }
    }

    private fun parseDelta(payload: String): String {
        return try {
            val obj = JSONObject(payload)
            val choices = obj.optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            val choice = choices.getJSONObject(0)
            val delta = choice.optJSONObject("delta") ?: choice.optJSONObject("message") ?: return ""
            delta.optString("content")
        } catch (t: Throwable) {
            ""
        }
    }

    private fun extractContent(body: String): String? {
        return try {
            val obj = JSONObject(body)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            choices.getJSONObject(0).optJSONObject("message")?.optString("content")
        } catch (t: Throwable) {
            null
        }
    }

    companion object {
        private const val TAG = "OpenAiClient"

        fun humanError(code: Int, body: String): String {
            val detail = try {
                JSONObject(body).optJSONObject("error")?.optString("message") ?: body.take(300)
            } catch (t: Throwable) {
                body.take(300)
            }
            return when (code) {
                401, 403 -> "Authentication failed ($code): API key invalid or expired. $detail"
                404 -> "Endpoint or model not found ($code). Check the base URL and model id. $detail"
                429 -> "Rate limited ($code). Try again shortly. $detail"
                in 500..599 -> "Provider server error ($code). $detail"
                else -> "HTTP $code: $detail"
            }
        }
    }
}
