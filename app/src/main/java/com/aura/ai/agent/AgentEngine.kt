package com.aura.ai.agent

import com.aura.ai.accessibility.NodeScanner
import com.aura.ai.accessibility.AuraAccessibilityService
import com.aura.ai.ai.AiRepository
import com.aura.ai.ai.ChatMessage
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import com.aura.ai.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class PlanException(message: String, val raw: String? = null) : Exception(message)

/**
 * Observe → Plan → Act → Verify engine.
 *
 * - Offline rules run first (works with no API key).
 * - Otherwise the configured AI provider plans a validated JSON action list.
 * - Every step executes through [ActionExecutor], is verified, retried on
 *   transient errors and reported live through [current].
 * - [CancelBus] invalidates pending work immediately (voice/orb/notification).
 */
class AgentEngine(
    private val ai: AiRepository,
    private val executor: ActionExecutor,
    private val localPlanner: LocalPlanner,
    private val prefs: UserPrefs,
    private val voice: VoiceManager,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _current = MutableStateFlow<TaskRunState?>(null)
    val current: StateFlow<TaskRunState?> = _current

    private val _history = MutableStateFlow<List<TaskRunState>>(emptyList())
    val history: StateFlow<List<TaskRunState>> = _history

    private var runJob: Job? = null

    @Volatile
    private var activeRunId: String? = null

    /** Conversation context so follow-ups like "isme search kar X" resolve. */
    @Volatile
    private var lastInstruction: String? = null

    @Volatile
    private var lastLaunchedApp: String? = null

    private val cancelListener = CancelBus.Listener {
        runJob?.cancel(CancellationException("cancelled by user"))
    }

    init {
        CancelBus.addListener(cancelListener)
    }

    val isRunning: Boolean get() = runJob?.isActive == true

    fun submit(instruction: String, source: String = "text") {
        val trimmed = instruction.trim()
        if (trimmed.isEmpty()) return
        AppLogger.i(TAG, "submit($source): $trimmed")
        // A new instruction supersedes any run in flight.
        runJob?.cancel(CancellationException("superseded"))
        CancelBus.reset()
        activeRunId = null
        runJob = scope.launch { run(trimmed, source) }
    }

    fun cancel(reason: String = "user") = CancelBus.cancel(reason)

    fun pause() = CancelBus.pause()

    fun resume() = CancelBus.resume()

    // ------------------------------------------------------------------ run

    private suspend fun run(instruction: String, source: String) {
        val runId = UUID.randomUUID().toString()
        activeRunId = runId
        var run = TaskRunState(
            id = runId,
            instruction = instruction,
            source = source,
            status = RunStatus.PLANNING,
        )
        put(run)

        try {
            val settings = prefs.current()

            // ---- PLAN ----
            // AI (Gemini etc.) plans FIRST when a key is configured so it can
            // understand anything with screen context; offline rules are the
            // fallback (and the primary path when no key exists yet).
            val context = PlannerContext(previous = lastInstruction, lastApp = lastLaunchedApp)
            lastInstruction = instruction
            var steps: List<AgentAction> = emptyList()
            var plannedReply: String? = null
            var aiError: String? = null

            if (ai.isConfigured()) {
                try {
                    val plan = planWithAi(instruction, context)
                    steps = plan.first
                    plannedReply = plan.second
                    AppLogger.i(TAG, "planned via AI: ${steps.joinToString { it.type }}")
                } catch (t: Throwable) {
                    aiError = t.message
                    AppLogger.w(TAG, "AI planning failed (${t.message}) — offline fallback")
                    val localPlan = if (settings.offlineCommands) {
                        localPlanner.plan(instruction, context.lastApp)
                    } else {
                        null
                    }
                    if (localPlan == null) {
                        finish(
                            run.copy(status = RunStatus.FAILED),
                            reply = null,
                            error = "AI planning failed: ${t.message}",
                        )
                        return
                    }
                    steps = localPlan.actions
                    plannedReply = localPlan.reply
                    AppLogger.i(TAG, "planned offline after AI error: ${steps.joinToString { it.type }}")
                }
            } else {
                val localPlan = if (settings.offlineCommands) {
                    localPlanner.plan(instruction, context.lastApp)
                } else {
                    null
                }
                if (localPlan == null) {
                    finish(
                        run.copy(status = RunStatus.FAILED),
                        reply = null,
                        error = aiError ?: LocalPlanner.offlineHelp(),
                    )
                    return
                }
                steps = localPlan.actions
                plannedReply = localPlan.reply
                AppLogger.i(TAG, "planned offline: ${steps.joinToString { it.type }}")
            }

            if (steps.isEmpty()) {
                finish(
                    run.copy(status = RunStatus.COMPLETED),
                    reply = plannedReply ?: "Koi action zaroori nahi tha.",
                    error = null,
                )
                return
            }

            run = run.copy(
                status = RunStatus.RUNNING,
                steps = steps.mapIndexed { index, action ->
                    TaskStepState(index = index, type = action.type, label = action.label())
                },
            )
            put(run)

            // ---- ACT + VERIFY ----
            val readNotes = mutableListOf<String>()
            for (index in steps.indices) {
                CancelBus.checkCancelled()
                while (CancelBus.isPaused && !CancelBus.isCancelled) {
                    delay(200)
                }
                CancelBus.checkCancelled()

                val action = steps[index]
                run = updateStep(run, index) { it.copy(status = StepStatus.RUNNING) }
                put(run)

                var outcome: ActionExecutor.ExecOutcome? = null
                var attempt = 0
                val maxAttempts = 1 + settings.maxRetries.coerceIn(0, 3)
                while (attempt < maxAttempts) {
                    attempt++
                    outcome = try {
                        executor.execute(action)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        ActionExecutor.ExecOutcome.Err("${t.javaClass.simpleName}: ${t.message}")
                    }
                    if (outcome is ActionExecutor.ExecOutcome.Ok) break
                    val err = outcome as ActionExecutor.ExecOutcome.Err
                    if (!err.retryable || attempt >= maxAttempts) break
                    run = updateStep(run, index) {
                        it.copy(
                            status = StepStatus.RUNNING,
                            attempts = attempt,
                            detail = "retry $attempt after: ${err.message}",
                        )
                    }
                    put(run)
                    delay(350L * attempt)
                }

                when (val result = outcome) {
                    is ActionExecutor.ExecOutcome.Ok -> {
                        run = updateStep(run, index) {
                            it.copy(
                                status = StepStatus.DONE,
                                attempts = attempt,
                                detail = result.detail,
                                verification = result.verification,
                            )
                        }
                        put(run)
                        when (action) {
                            is AgentAction.ReadScreen -> result.verification?.let { readNotes.add(it) }
                            is AgentAction.LaunchApp -> lastLaunchedApp = action.query
                            else -> Unit
                        }
                    }

                    is ActionExecutor.ExecOutcome.Err -> {
                        run = updateStep(run, index) {
                            it.copy(
                                status = StepStatus.FAILED,
                                attempts = attempt,
                                detail = result.message,
                            )
                        }
                        run = run.copy(
                            steps = run.steps.mapIndexed { i, s ->
                                if (i > index && s.status == StepStatus.PENDING) {
                                    s.copy(status = StepStatus.SKIPPED)
                                } else {
                                    s
                                }
                            },
                        )
                        finish(
                            run.copy(status = RunStatus.FAILED),
                            reply = null,
                            error = "Step ${index + 1} (${action.type}) failed: ${result.message}",
                        )
                        return
                    }

                    null -> {
                        finish(
                            run.copy(status = RunStatus.FAILED),
                            reply = null,
                            error = "step $index produced no outcome (unexpected)",
                        )
                        return
                    }
                }
            }

            // ---- DONE ----
            val reply = buildReply(plannedReply, steps, readNotes)
            finish(run.copy(status = RunStatus.COMPLETED), reply = reply, error = null)
        } catch (c: CancellationException) {
            val cancelled = run.copy(
                status = RunStatus.CANCELLED,
                steps = run.steps.map {
                    if (it.status == StepStatus.PENDING || it.status == StepStatus.RUNNING) {
                        it.copy(status = StepStatus.CANCELLED)
                    } else {
                        it
                    }
                },
                endedAt = System.currentTimeMillis(),
                reply = "Cancelled — sab pending actions invalidate ho gaye.",
            )
            put(cancelled)
            addHistory(cancelled)
            AppLogger.w(TAG, "run cancelled: $instruction")
        } catch (t: Throwable) {
            AppLogger.e(TAG, "run failed", t)
            finish(
                run.copy(status = RunStatus.FAILED),
                reply = null,
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    // -------------------------------------------------------------- planning

    private suspend fun planWithAi(
        instruction: String,
        context: PlannerContext,
    ): Pair<List<AgentAction>, String> {
        val observation = try {
            withContext(Dispatchers.Main) {
                AuraAccessibilityService.instance?.capture()
            }
        } catch (t: Throwable) {
            null
        }
        val obsJson = observation?.let { NodeScanner.toPromptJson(it) }

        val base = listOf(
            ChatMessage("system", PlannerPrompt.system()),
            ChatMessage("user", PlannerPrompt.user(instruction, obsJson, context)),
        )

        var lastError = "unknown"
        var lastRaw: String? = null
        repeat(2) { attempt ->
            val messages = if (attempt == 0) {
                base
            } else {
                base + listOf(
                    ChatMessage("assistant", lastError),
                    ChatMessage(
                        "user",
                        "Your previous reply was invalid: $lastError. " +
                            "Reply again with ONLY the JSON object.",
                    ),
                )
            }
            val completion = ai.clientFor().complete(messages, ai.currentModel(), maxTokens = 1600)
            if (!completion.ok) {
                throw PlanException(completion.error ?: "AI provider error")
            }
            lastRaw = completion.text
            when (val parsed = PlanParser.parse(completion.text)) {
                is PlanParse.Ok -> return parsed.steps to parsed.reply
                is PlanParse.Bad -> {
                    lastError = parsed.error
                    AppLogger.w(TAG, "plan parse failed (attempt ${attempt + 1}): ${parsed.error}")
                }
            }
        }
        throw PlanException(
            "AI ne valid action plan nahi diya: $lastError",
            raw = lastRaw?.take(600),
        )
    }

    // -------------------------------------------------------------- helpers

    private fun buildReply(planned: String?, steps: List<AgentAction>, readNotes: List<String>): String {
        val base = planned ?: "Task complete — ${steps.size} action(s) run."
        return if (readNotes.isNotEmpty()) {
            base + "\n\n" + readNotes.joinToString("\n")
        } else {
            base
        }
    }

    private fun finish(state: TaskRunState, reply: String?, error: String?) {
        val final = state.copy(
            endedAt = System.currentTimeMillis(),
            reply = reply ?: state.reply,
            error = error,
        )
        put(final)
        addHistory(final)
        AppLogger.i(TAG, "run ${final.status}: ${final.instruction}")
        if (final.status != RunStatus.CANCELLED) {
            val spoken = reply ?: error?.let { "Task fail hua. $it" }
            if (!spoken.isNullOrBlank()) {
                voice.speakAuto(spoken)
            }
        }
    }

    private fun put(state: TaskRunState) {
        // Drop updates from superseded runs so the newest run always wins.
        if (state.id == activeRunId) {
            _current.value = state
        }
    }

    private fun addHistory(state: TaskRunState) {
        _history.update { old ->
            val without = old.filterNot { it.id == state.id }
            (without + state).sortedByDescending { it.startedAt }.take(30)
        }
    }

    private fun updateStep(
        run: TaskRunState,
        index: Int,
        transform: (TaskStepState) -> TaskStepState,
    ): TaskRunState = run.copy(
        steps = run.steps.mapIndexed { i, s -> if (i == index) transform(s) else s },
    )

    companion object {
        private const val TAG = "AgentEngine"
    }
}
