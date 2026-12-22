package com.aura.ai.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.core.util.LogEntry
import com.aura.ai.di.ServiceLocator
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.InfoRow
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.DiagnosticsViewModel

@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    vm: DiagnosticsViewModel = viewModel(factory = DiagnosticsViewModel.factory()),
) {
    val logs by vm.logs.collectAsState()
    val test by vm.test.collectAsState()
    val testing by vm.testing.collectAsState()
    val a11y by vm.a11yConnected.collectAsState()
    val context = LocalContext.current
    val device = vm.device
    val provider = ServiceLocator.aiRepository.active.collectAsState().value

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Diagnostics",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { vm.testProvider() }) {
                        Icon(Icons.Filled.Refresh, "Test provider", tint = AuraColors.Cyan)
                    }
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
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            ) {
                item {
                    GlassCard(accent = AuraColors.Cyan) {
                        SectionTitle("DEVICE")
                        InfoRow("Model", device.model)
                        InfoRow("Device", device.device)
                        InfoRow("Android SDK", "${device.sdk}")
                        InfoRow("ABI", device.abi)
                        InfoRow("RAM", "${device.totalRamMb} MB${if (device.lowRam) " (low-ram)" else ""}")
                        InfoRow("A11y service", if (a11y) "connected" else "OFF", if (a11y) AuraColors.Success else AuraColors.Warning)
                        InfoRow("Provider", "${provider.id.display} · ${provider.model.ifBlank { "-" }}")
                        InfoRow("API key", if (provider.hasKey) "configured" else "none", if (provider.hasKey) AuraColors.Success else AuraColors.Warning)
                        InfoRow("Orb", if (com.aura.ai.overlay.OrbService.running.collectAsState().value) "running" else "stopped")
                        InfoRow("Engine", ServiceLocator.agentEngine.let { if (it.isRunning) "agent active" else "idle" })
                    }
                }

                item {
                    GlassCard(accent = AuraColors.Purple) {
                        SectionTitle("PROVIDER TEST")
                        if (testing) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = AuraColors.Purple,
                                trackColor = Color.Transparent,
                            )
                        } else {
                            AuraButton(
                                text = if (test == null) "Test connection" else "Retest",
                                onClick = { vm.testProvider() },
                                enabled = provider.hasKey,
                                accent = AuraColors.Purple,
                            )
                        }
                        test?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                it.message,
                                color = if (it.ok) AuraColors.Success else AuraColors.Danger,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle("LIVE LOG (${logs.size})")
                        Row {
                            IconButton(onClick = { copyLogs(context, vm.copyLogs()) }) {
                                Icon(Icons.Filled.ContentCopy, "Copy logs", tint = AuraColors.Cyan, modifier = Modifier.height(18.dp))
                            }
                            StatusPill("ring buffer", AuraColors.TextMuted)
                        }
                    }
                }

                items(logs.asReversed(), key = { it.timestamp to it.tag }) { entry ->
                    LogRow(entry)
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val color = when (entry.level) {
        "E" -> AuraColors.Danger
        "W" -> AuraColors.Warning
        else -> AuraColors.TextSecondary
    }
    Text(
        text = entry.formatted(),
        color = color,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(AuraColors.Surface.copy(alpha = 0.7f))
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}

private fun copyLogs(context: Context, logs: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("AURA logs", logs))
}
