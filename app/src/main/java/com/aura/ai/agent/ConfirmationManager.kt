package com.aura.ai.agent

import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume

data class ConfirmationRequest(
    val id: String,
    val action: AgentAction,
    val question: String,
    val detail: String? = null,
)

/**
 * Blocks a sensitive action (call / message / delete) until the user explicitly
 * confirms in the UI (Chat, Task Monitor or floating orb). Times out to "no"
 * after 60 seconds — silence never means yes.
 */
class ConfirmationManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow<ConfirmationRequest?>(null)
    val state: StateFlow<ConfirmationRequest?> = _state

    private var pending: Pair<ConfirmationRequest, CancellableContinuation<Boolean>>? = null
    private var timeoutJob: kotlinx.coroutines.Job? = null

    /** Suspends until the user decides. Returns false on decline/timeout/cancel. */
    suspend fun request(action: AgentAction, detail: String? = null): Boolean {
        if (!action.isSensitive) return true
        val req = ConfirmationRequest(
            id = UUID.randomUUID().toString(),
            action = action,
            question = questionFor(action, detail),
            detail = detail,
        )
        AppLogger.i(TAG, "confirmation required: ${action.type}")
        return suspendCancellableCoroutine { cont ->
            pending?.second?.resume(false)
            pending = req to cont
            _state.value = req
            cont.invokeOnCancellation {
                if (pending?.first?.id == req.id) {
                    pending = null
                    _state.value = null
                }
            }
            timeoutJob?.cancel()
            timeoutJob = scope.launch {
                delay(60_000)
                AppLogger.w(TAG, "confirmation timed out for ${action.type}")
                respond(req.id, accepted = false)
            }
        }
    }

    /** Called by the UI. Safe from any thread. */
    fun respond(id: String, accepted: Boolean) {
        val current = pending ?: return
        if (current.first.id != id) return
        pending = null
        _state.value = null
        timeoutJob?.cancel()
        timeoutJob = null
        AppLogger.i(TAG, "confirmation ${if (accepted) "ACCEPTED" else "DECLINED"} for ${current.first.action.type}")
        if (current.second.isActive) {
            current.second.resume(accepted)
        }
    }

    private fun questionFor(action: AgentAction, detail: String?): String = when (action) {
        is AgentAction.CallContact -> buildString {
            append(if (action.viaWhatsApp) "WhatsApp chat kholun \"" else "Call karo \"")
            append(action.target)
            append('"')
            detail?.let { append(" — $it") }
            append("?\nYe sensitive action hai, aapki confirmation chahiye.")
        }

        is AgentAction.SendMessage -> buildString {
            append("Message bhejun \"${action.body.take(60)}\" → ${action.contact} (${action.app})?")
            detail?.let { append("\n$it") }
            append("\nYe sensitive action hai, aapki confirmation chahiye.")
        }

        is AgentAction.DeleteDocument -> buildString {
            append("Hataun \"${
                action.uriOrName.takeLast(60)
            }\"? Isko wapas nahi laya ja sakta.")
            detail?.let { append("\n$it") }
        }

        else -> "Chalayen ${action.label()}? Sensitive action hai, confirmation chahiye."
    }

    companion object {
        private const val TAG = "Confirmations"
    }
}
