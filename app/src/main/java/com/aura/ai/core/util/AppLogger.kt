package com.aura.ai.core.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One structured log line kept in memory for the Diagnostics screen. */
data class LogEntry(
    val timestamp: Long,
    val level: String,
    val tag: String,
    val message: String,
) {
    fun formatted(): String {
        val t = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timestamp))
        return "$t [$level] $tag: $message"
    }
}

/**
 * Lightweight in-memory ring buffer logger.
 * Everything the agent does is logged here so the user can audit real behaviour.
 */
object AppLogger {

    private const val MAX_ENTRIES = 600

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries

    fun i(tag: String, message: String) = log("I", tag, message)
    fun d(tag: String, message: String) = log("D", tag, message)
    fun w(tag: String, message: String) = log("W", tag, message)
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val suffix = throwable?.let { " (${it.javaClass.simpleName}: ${it.message})" } ?: ""
        log("E", tag, message + suffix)
        throwable?.printStackTrace()
    }

    private fun log(level: String, tag: String, message: String) {
        val entry = LogEntry(System.currentTimeMillis(), level, tag, message)
        _entries.update { old ->
            val next = old + entry
            if (next.size > MAX_ENTRIES) next.takeLast(MAX_ENTRIES) else next
        }
        android.util.Log.println(
            when (level) {
                "E" -> android.util.Log.ERROR
                "W" -> android.util.Log.WARN
                "D" -> android.util.Log.DEBUG
                else -> android.util.Log.INFO
            },
            "AURA/$tag",
            message,
        )
    }

    fun dump(): String = _entries.value.joinToString("\n") { it.formatted() }

    fun clear() = _entries.update { emptyList() }
}
