package com.aura.ai.agent

/** Live, honest state of one agent run — no simulated progress, ever. */
enum class RunStatus { PLANNING, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

enum class StepStatus { PENDING, RUNNING, DONE, FAILED, SKIPPED, CANCELLED }

data class TaskStepState(
    val index: Int,
    val type: String,
    val label: String,
    val status: StepStatus = StepStatus.PENDING,
    val detail: String? = null,
    val attempts: Int = 0,
    val verification: String? = null,
)

data class TaskRunState(
    val id: String,
    val instruction: String,
    val source: String,
    val status: RunStatus = RunStatus.PLANNING,
    val steps: List<TaskStepState> = emptyList(),
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long? = null,
    val reply: String? = null,
    val error: String? = null,
) {
    val progress: Float
        get() = if (steps.isEmpty()) 0f else steps.count {
            it.status == StepStatus.DONE || it.status == StepStatus.FAILED
        } / steps.size.toFloat()

    val currentStepIndex: Int?
        get() = steps.indexOfFirst { it.status == StepStatus.RUNNING }.takeIf { it >= 0 }
}
