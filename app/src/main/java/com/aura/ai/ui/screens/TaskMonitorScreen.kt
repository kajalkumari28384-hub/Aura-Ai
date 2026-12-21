package com.aura.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.agent.RunStatus
import com.aura.ai.agent.StepStatus
import com.aura.ai.agent.TaskRunState
import com.aura.ai.agent.TaskStepState
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.ConfirmDialog
import com.aura.ai.ui.components.EmptyState
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.TaskViewModel

@Composable
fun TaskMonitorScreen(
    onBack: () -> Unit,
    vm: TaskViewModel = viewModel(factory = TaskViewModel.factory()),
) {
    val run by vm.current.collectAsState()
    val history by vm.history.collectAsState()
    val paused by vm.isPaused.collectAsState()
    val confirmation by vm.confirmation.collectAsState()

    confirmation?.let { req ->
        ConfirmDialog(
            question = req.question,
            detail = req.detail,
            onConfirm = { vm.respondConfirmation(req.id, true) },
            onDecline = { vm.respondConfirmation(req.id, false) },
        )
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Task Monitor",
                onBack = onBack,
                actions = {
                    StatusPill(
                        text = when {
                            run == null -> "IDLE"
                            paused -> "PAUSED"
                            else -> run!!.status.name
                        },
                        color = when {
                            run == null -> AuraColors.TextMuted
                            paused -> AuraColors.Warning
                            run!!.status == RunStatus.COMPLETED -> AuraColors.Success
                            run!!.status == RunStatus.FAILED -> AuraColors.Danger
                            run!!.status == RunStatus.CANCELLED -> AuraColors.Warning
                            else -> AuraColors.Cyan
                        },
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background),
        ) {
            if (run == null) {
                EmptyState(
                    icon = Icons.Filled.PlayArrow,
                    title = "Koi task nahi chal raha",
                    subtitle = "Dashboard se quick command, Chat ya Voice se instruction dein — " +
                        "yahan har step live dikhega (real, fake progress kabhi nahi).",
                )
                if (history.isNotEmpty()) {
                    SectionTitle(
                        "RECENT RUNS",
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    LazyColumn {
                        itemsIndexed(history) { _, h ->
                            HistoryRow(h)
                        }
                    }
                }
            } else {
                val current = run!!
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Spacer(Modifier.height(12.dp))
                    GlassCard(accent = accentFor(current.status)) {
                        Text(
                            current.instruction,
                            style = MaterialTheme.typography.titleMedium,
                            color = AuraColors.TextPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "source: ${current.source}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraColors.TextMuted,
                            )
                            Text(
                                "${current.steps.count { it.status == StepStatus.DONE }}/${current.steps.size} done",
                                style = MaterialTheme.typography.labelMedium,
                                color = AuraColors.Cyan,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { current.progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = accentFor(current.status),
                            trackColor = AuraColors.SurfaceHigh,
                        )
                        current.reply?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = AuraColors.Success)
                        }
                        current.error?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = AuraColors.Danger)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Controls — manual control always wins
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuraButton(
                            text = if (paused) "Resume" else "Pause",
                            onClick = { if (paused) vm.resume() else vm.pause() },
                            modifier = Modifier.weight(1f),
                            accent = if (paused) AuraColors.Success else AuraColors.Warning,
                        )
                        AuraButton(
                            text = "STOP",
                            onClick = { vm.stop() },
                            modifier = Modifier.weight(1f),
                            danger = true,
                            accent = AuraColors.Danger,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    SectionTitle("STEPS (live)")
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(2f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(current.steps) { index, step ->
                        StepRow(index, step)
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
            }
        }
    }
}

private fun accentFor(status: RunStatus) = when (status) {
    RunStatus.COMPLETED -> AuraColors.Success
    RunStatus.FAILED -> AuraColors.Danger
    RunStatus.CANCELLED -> AuraColors.Warning
    RunStatus.PAUSED -> AuraColors.Warning
    else -> AuraColors.Cyan
}

@Composable
private fun StepRow(index: Int, step: TaskStepState) {
    val (icon, color) = when (step.status) {
        StepStatus.DONE -> Icons.Filled.CheckCircle to AuraColors.Success
        StepStatus.FAILED -> Icons.Filled.Error to AuraColors.Danger
        StepStatus.RUNNING -> Icons.Filled.PlayArrow to AuraColors.Cyan
        StepStatus.SKIPPED -> Icons.Filled.SkipNext to AuraColors.TextMuted
        StepStatus.CANCELLED -> Icons.Filled.Cancel to AuraColors.Warning
        StepStatus.PENDING -> Icons.Filled.HourglassBottom to AuraColors.TextMuted
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (step.status == StepStatus.RUNNING) AuraColors.Cyan.copy(alpha = 0.08f) else AuraColors.Surface)
            .border(
                1.dp,
                if (step.status == StepStatus.RUNNING) AuraColors.Cyan.copy(alpha = 0.5f) else AuraColors.GlassBorder,
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${index + 1}. ${step.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = AuraColors.TextPrimary,
                fontSize = 13.sp,
            )
            step.detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = color, fontSize = 11.sp)
            }
            step.verification?.let {
                Text(
                    "verify: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextMuted,
                    fontSize = 10.sp,
                )
            }
        }
        if (step.attempts > 1) {
            Text(
                "×${step.attempts}",
                style = MaterialTheme.typography.labelMedium,
                color = AuraColors.Warning,
            )
        }
    }
}

@Composable
private fun HistoryRow(state: TaskRunState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AuraColors.Surface)
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusPill(
            state.status.name,
            when (state.status) {
                RunStatus.COMPLETED -> AuraColors.Success
                RunStatus.FAILED -> AuraColors.Danger
                RunStatus.CANCELLED -> AuraColors.Warning
                else -> AuraColors.Cyan
            },
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                state.instruction,
                style = MaterialTheme.typography.bodyMedium,
                color = AuraColors.TextPrimary,
                maxLines = 1,
                fontSize = 13.sp,
            )
            Text(
                "${state.steps.size} steps · ${state.error ?: state.reply ?: ""}".take(90),
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextMuted,
                maxLines = 1,
            )
        }
    }
}
