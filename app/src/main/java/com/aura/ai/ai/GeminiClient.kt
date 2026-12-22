package com.aura.ai.ai

import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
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
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Google Gemini client using the Generative Language API with real
 * `alt=sse` server-sent-event streaming.
 *
 * Endpoint shape: {baseUrl}/{model}:streamGenerateContent?alt=sse
 */
class GeminiClient(
    private val baseUrlProvider: () -> String,
    private val apiKeyProvider: () -> String?,
) : AiClient {

    override val providerId: ProviderId = ProviderId.GEMINI

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun endpoint(model: String, streaming: Boolean): String {
        val base = baseUrlProvider().trim().trimEnd('/')
        val action = if (streaming) "streamGenerateContent" else "generateContent"
        val key = apiKeyProvider()?.let { "&key=${URLEncoder.encode(it, "UTF-8")}" } ?: ""
        return "$base/$model:$action?alt=sse$key"
    }

    private fun body(messages: List<ChatMessage>, temperature: Double, maxTokens: Int?): String =
        JSONObject().apply {
            put("contents", JSONArray().apply {
                messages.forEach { m ->
                    val role = if (m.role == "assistant") "model" else "user"
                    put(JSONObject().put("role", role).put("parts", JSONArray().apply {
                        put(JSONObject().put("text", m.content))
                    }))
                }
            })
            put("generationConfig", JSONObject().apply {
                put("temperature", temperature)
                if (maxTokens != null) put("maxOutputTokens", maxTokens)
            })
        }.toString()

    override fun stream(messages: List<ChatMessage>, model: String, temperature: Double): Flow<StreamChunk> =
        callbackFlow {
            val started = System.currentTimeMillis()
            val request = Request.Builder()
                .url(endpoint(model, streaming = true))
                .post(body(messages, temperature, null).toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "text/event-stream")
                .build()
            val call = http.newCall(request)
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    AppLogger.e(TAG, "Gemini stream failed", e)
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
                                if (!trimmed.startsWith("data:")) continue
                                val payload = trimmed.removePrefix("data:").trim()
                                if (payload.isEmpty()) continue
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
        val request = Request.Builder()
            .url(endpoint(model, streaming = false))
            .post(body(messages, 0.2, maxTokens).toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    CompletionResult(false, "", humanError(response.code, text))
                } else {
                    val content = parseFull(text)
                    if (content.isNullOrBlank()) {
                        CompletionResult(false, "", "Gemini returned no content")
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
            ConnectionTest(true, "Connected ✓ ($model)", latency)
        } else {
            ConnectionTest(false, result.error ?: "Unknown error", latency)
        }
    }

    private fun parseDelta(payload: String): String = try {
        val obj = JSONObject(payload)
        obj.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?: ""
    } catch (t: Throwable) {
        ""
    }

    private fun parseFull(body: String): String? = try {
        val obj = JSONObject(body)
        obj.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
    } catch (t: Throwable) {
        null
    }

    companion object {
        private const val TAG = "GeminiClient"

        fun humanError(code: Int, body: String): String {
            val detail = try {
                JSONObject(body).optJSONObject("error")?.optString("message") ?: body.take(300)
            } catch (t: Throwable) {
                body.take(300)
            }
            return when (code) {
                400 -> "Bad request ($code): check the model id. $detail"
                401, 403 -> "Authentication failed ($code): Gemini API key invalid. $detail"
                404 -> "Model or endpoint not found ($code). $detail"
                429 -> "Rate limited ($code). $detail"
                in 500..599 -> "Google server error ($code). $detail"
                else -> "HTTP $code: $detail"
            }
        }
    }
}
