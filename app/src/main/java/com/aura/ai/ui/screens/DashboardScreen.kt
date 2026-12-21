package com.aura.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.agent.CancelBus
import com.aura.ai.di.ServiceLocator
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.EnergyOrb
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.nav.Routes
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.DashboardViewModel

@Composable
fun DashboardScreen(
    onNavigate: (String) -> Unit,
    vm: DashboardViewModel = viewModel(factory = DashboardViewModel.factory()),
) {
    val a11y by vm.a11y.collectAsState()
    val overlay by vm.overlay.collectAsState()
    val providerReady by vm.providerReady.collectAsState()
    val orbRunning by vm.orbRunning.collectAsState()
    val taskStatus by vm.taskStatus.collectAsState()
    val settings by vm.settings.collectAsState()
    var command by remember { mutableStateOf("") }

    androidx.compose.material3.Scaffold { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EnergyOrb(size = 54.dp, amplitude = 0.2f, active = true)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "AURA AI",
                            style = MaterialTheme.typography.headlineMedium,
                            color = AuraColors.TextPrimary,
                            letterSpacing = 3.sp,
                        )
                        Text(
                            "Universal Mobile Agent",
                            style = MaterialTheme.typography.bodySmall,
                            color = AuraColors.TextSecondary,
                        )
                    }
                }
                IconButton(onClick = { onNavigate(Routes.SETTINGS) }) {
                    Icon(Icons.Filled.Settings, "Settings", tint = AuraColors.TextSecondary)
                }
            }

            Spacer(Modifier.height(14.dp))

            // Status strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(
                    if (a11y) "● Screen ON" else "○ Screen OFF",
                    if (a11y) AuraColors.Success else AuraColors.Warning,
                )
                StatusPill(
                    if (overlay) "● Orb perm" else "○ Orb perm",
                    if (overlay) AuraColors.Success else AuraColors.Warning,
                )
                StatusPill(
                    if (providerReady) "● AI key" else "○ Offline mode",
                    if (providerReady) AuraColors.Cyan else AuraColors.Purple,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Live task card
            GlassTile(
                title = "Live Task",
                subtitle = taskStatus,
                accent = if (CancelBus.isPaused) AuraColors.Warning else AuraColors.Cyan,
                onClick = { onNavigate(Routes.TASKS) },
            ) {
                if (ServiceLocator.agentEngine.isRunning) {
                    val run = ServiceLocator.agentEngine.current.collectAsState().value
                    if (run != null && run.steps.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { run.progress },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = AuraColors.Cyan,
                            trackColor = AuraColors.SurfaceHigh,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Quick command
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuraColors.GlassFill)
                    .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
            ) {
                Text(
                    "Quick command (Hindi / English / Hinglish)",
                    style = MaterialTheme.typography.labelLarge,
                    color = AuraColors.Cyan,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = command,
                        onValueChange = { command = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text("YouTube kholo / Screen padho…", color = AuraColors.TextMuted, fontSize = 13.sp)
                        },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = AuraColors.Surface,
                            unfocusedContainerColor = AuraColors.Surface,
                            focusedIndicatorColor = AuraColors.Cyan,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            cursorColor = AuraColors.Cyan,
                            focusedTextColor = AuraColors.TextPrimary,
                            unfocusedTextColor = AuraColors.TextPrimary,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (command.isNotBlank()) {
                                vm.quickCommand(command)
                                command = ""
                                onNavigate(Routes.TASKS)
                            }
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AuraColors.Cyan.copy(alpha = 0.18f)),
                    ) {
                        Icon(Icons.Filled.Send, "Run", tint = AuraColors.Cyan)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickChip("Volume up") { vm.quickCommand("volume up") }
                    QuickChip("Read screen") { vm.quickCommand("read screen") }
                    QuickChip("Settings") { vm.quickCommand("open settings") }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Grid of destinations
            val tiles = listOf(
                NavTile("AI Chat", "Stream AI answers, auto-save", Icons.Filled.Chat, Routes.CHAT),
                NavTile("Voice", "Bolen ya ruko — voice control", Icons.Filled.Mic, Routes.VOICE),
                NavTile("Screen Intelligence", "Observe, highlight, OCR", Icons.Filled.ScreenShare, Routes.SCREEN_INTEL),
                NavTile("Gesture Control", "Camera air-cursor + pinch", Icons.Filled.Gesture, Routes.GESTURE),
                NavTile("Prompt Studio", "Idea → professional prompt", Icons.Filled.AutoAwesome, Routes.PROMPTS),
                NavTile("Task Monitor", "Live steps, retries, verify", Icons.Filled.History, Routes.TASKS),
                NavTile("Documents", "Saved TXT/PDF/MD/JSON…", Icons.Filled.Folder, Routes.DOCUMENTS),
                NavTile("Memory", "Preferences yaad rakhta hai", Icons.Filled.Memory, Routes.MEMORY),
                NavTile("AI Providers", "OpenAI · Gemini · Groq · OpenRouter", Icons.Filled.Code, Routes.PROVIDERS),
                NavTile("Permissions", "Sab grants ek jagah", Icons.Filled.VerifiedUser, Routes.PERMISSIONS),
                NavTile("Privacy", "Data control & policy", Icons.Filled.Shield, Routes.PRIVACY),
                NavTile("Settings", "Language, voice, auto-save…", Icons.Filled.Tune, Routes.SETTINGS),
                NavTile("Diagnostics", "Logs + device info", Icons.Filled.Security, Routes.DIAGNOSTICS),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles.chunked(2).forEach { rowTiles ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowTiles.forEach { tile ->
                            NavTileView(
                                tile = tile,
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(tile.route) },
                            )
                        }
                        if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Orb control
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AuraButton(
                    text = if (orbRunning) "Orb band karein" else "Floating Orb chalu karein",
                    onClick = { if (orbRunning) vm.stopOrb() else vm.startOrb() },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.PowerSettingsNew,
                    accent = if (orbRunning) AuraColors.Danger else AuraColors.Purple,
                )
                AuraButton(
                    text = "Voice",
                    onClick = { onNavigate(Routes.VOICE) },
                    icon = Icons.Filled.Mic,
                    accent = AuraColors.Cyan,
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                if (settings.offlineCommands) "Offline commands: ON (bina API key ke bhi basic control)"
                else "Offline commands: OFF",
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextMuted,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

private data class NavTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String,
)

@Composable
private fun NavTileView(tile: NavTile, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AuraColors.GlassFill)
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(13.dp),
    ) {
        Icon(tile.icon, contentDescription = null, tint = AuraColors.Cyan, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            tile.title,
            style = MaterialTheme.typography.titleMedium,
            color = AuraColors.TextPrimary,
            fontSize = 14.sp,
            maxLines = 1,
        )
        Text(
            tile.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = AuraColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 2,
        )
    }
}

@Composable
private fun GlassTile(
    title: String,
    subtitle: String,
    accent: AuraColorsColor,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AuraColors.GlassFill)
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AutoAwesome, null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
        }
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = AuraColors.TextPrimary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = AuraColors.PurpleSoft,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(AuraColors.Purple.copy(alpha = 0.12f))
            .border(1.dp, AuraColors.Purple.copy(alpha = 0.4f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

// Alias to keep GlassTile's parameter type readable
private typealias AuraColorsColor = androidx.compose.ui.graphics.Color
