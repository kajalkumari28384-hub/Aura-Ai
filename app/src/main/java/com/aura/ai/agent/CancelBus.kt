package com.aura.ai.agent

import com.aura.ai.core.util.AppLogger
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide emergency control bus.
 *
 * Stop / Ruko / Bas karo / Cancel / Band karo (from voice partial results, the
 * floating orb, the notification or the app) all funnel into [cancel], which
 * synchronously notifies listeners. The agent coroutine job is a listener, so
 * cancellation is immediate and never waits for a cloud AI response.
 *
 * Pause / Resume are cooperative flags checked between (and inside) steps.
 */
object CancelBus {

    fun interface Listener {
        fun onCancel()
    }

    private val listeners = CopyOnWriteArrayList<Listener>()
    private val cancelled = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)

    val isCancelled: Boolean get() = cancelled.get()
    val isPaused: Boolean get() = paused.get()

    /** Multi-word cancellation phrases (any position inside the utterance). */
    private val CANCEL_PHRASES: List<String> = listOf(
        "stop karo", "stop karo ab", "bas karo", "band karo", "band karo ab",
        "ruk jao", "cancel karo", "cancel kar do", "cancel it",
        "बंद करो", "बस करो", "रुको जाओ", "रोक दो",
    )

    /** Single cancellation words — only honoured in short utterances. */
    private val CANCEL_SINGLES: Set<String> = setOf(
        "stop", "ruko", "ruk", "cancel", "bas",
        "रुको", "बस", "रोको", "बंद",
    )

    /** All recognised cancellation words, for UI display. */
    val CANCEL_WORDS: List<String> = (CANCEL_SINGLES.toList() + CANCEL_PHRASES).distinct()

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    /** Cancels everything in flight. Safe to call from any thread, any number of times. */
    fun cancel(reason: String = "user") {
        if (cancelled.getAndSet(true)) return
        AppLogger.w(TAG, "CANCEL requested ($reason) — invalidating ${listeners.size} listener(s)")
        paused.set(false)
        listeners.forEach { listener ->
            try {
                listener.onCancel()
            } catch (t: Throwable) {
                AppLogger.e(TAG, "cancel listener failed", t)
            }
        }
    }

    fun pause() {
        paused.set(true)
        AppLogger.i(TAG, "paused")
    }

    fun resume() {
        paused.set(false)
        AppLogger.i(TAG, "resumed")
    }

    /** Clears the cancelled flag for a new run. */
    fun reset() {
        cancelled.set(false)
        paused.set(false)
    }

    /** Throws [kotlinx.coroutines.CancellationException] when a cancel has been requested. */
    fun checkCancelled() {
        if (cancelled.get()) {
            throw kotlinx.coroutines.CancellationException("cancelled by user")
        }
    }

    /**
     * True when a partial/final utterance is a cancellation.
     *
     * Multi-word phrases ("bas karo", "band karo") match anywhere; single
     * words ("stop", "ruko", "bas") only match in short utterances (≤3 tokens)
     * or at the very start/end — so "search for stop signs please" is NOT a
     * cancellation while "Please stop now" is.
     */
    fun looksLikeCancel(text: String): Boolean {
        val normalized = text.lowercase()
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isEmpty()) return false
        if (CANCEL_PHRASES.any { normalized.contains(it) }) return true
        val tokens = normalized.split(' ')
        if (tokens.size > 3) {
            return tokens.first() in CANCEL_SINGLES || tokens.last() in CANCEL_SINGLES
        }
        return tokens.any { it in CANCEL_SINGLES }
    }

    private const val TAG = "CancelBus"
}
