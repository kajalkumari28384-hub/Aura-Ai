package com.aura.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory()),
) {
    val settings by vm.settings.collectAsState()
    val status by vm.status.collectAsState()

    androidx.compose.material3.Scaffold(
        topBar = { AuraTopBar("Settings", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))

            SectionTitle("LANGUAGE & VOICE")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Assistant language", color = AuraColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Voice recognition + replies", color = AuraColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                ChoiceRow(
                    choices = listOf("mixed" to "Mix", "hi" to "हिंदी", "en" to "EN"),
                    selected = settings.language,
                    onSelect = { vm.setLanguage(it) },
                )
            }
            PrivacySwitch(
                title = "Voice responses (TTS)",
                subtitle = "Task completion par bol kar bataye",
                checked = settings.voiceResponses,
                onChange = { vm.setVoiceResponses(it) },
            )

            Spacer(Modifier.height(10.dp))
            SectionTitle("AUTO-SAVE")
            PrivacySwitch(
                title = "AI jawab auto-save karein",
                subtitle = "Downloads/AuraAI folder + Documents library",
                checked = settings.autoSave,
                onChange = { vm.setAutoSave(it) },
            )
            if (settings.autoSave) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Format", color = AuraColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    }
                    ChoiceRow(
                        choices = listOf(
                            "md" to "MD", "txt" to "TXT", "json" to "JSON",
                            "html" to "HTML", "csv" to "CSV", "pdf" to "PDF",
                        ),
                        selected = settings.autoSaveFormat,
                        onSelect = { vm.setAutoSaveFormat(it) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            SectionTitle("PERFORMANCE")
            PrivacySwitch(
                title = "Battery saver hints",
                subtitle = "Camera/OCR on-demand, service lifecycle tight",
                checked = settings.batterySaver,
                onChange = { vm.setBatterySaver(it) },
            )
            PrivacySwitch(
                title = "Offline commands",
                subtitle = "Local planner bina cloud ke",
                checked = settings.offlineCommands,
                onChange = { vm.setOfflineCommands(it) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Step retries", color = AuraColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text("Transient errors par ${settings.maxRetries} retry", color = AuraColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                ChoiceRow(
                    choices = listOf(0 to "0", 1 to "1", 2 to "2", 3 to "3"),
                    selected = settings.maxRetries,
                    onSelect = { vm.setMaxRetries(it) },
                )
            }

            Spacer(Modifier.height(10.dp))
            SectionTitle("FLOATING ORB")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Position reset", color = AuraColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text("Orb ko default corner par bhejein", color = AuraColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                androidx.compose.material3.TextButton(onClick = { vm.resetOrbPosition() }) {
                    Text("Reset", color = AuraColors.Cyan)
                }
            }

            status?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = AuraColors.Success, style = MaterialTheme.typography.bodySmall)
                vm.consumeStatus()
            }

            Spacer(Modifier.height(16.dp))
            GlassCard(accent = AuraColors.Purple) {
                SectionTitle("TIP")
                Text(
                    "AI Providers screen par key set karte hi Chat, Prompt Studio aur " +
                        "smart agent planning ON ho jayenge. Bina key ke bhi app launch, " +
                        "volume, screen read, highlight, settings aur downloads chalte hain.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun <T> ChoiceRow(
    choices: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row {
        choices.forEach { (value, label) ->
            val isSelected = value == selected
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) AuraColors.Background else AuraColors.TextSecondary,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .background(
                        if (isSelected) AuraColors.Cyan else AuraColors.Surface,
                        RoundedCornerShape(50),
                    )
                    .border(
                        1.dp,
                        if (isSelected) AuraColors.Cyan else AuraColors.GlassBorder,
                        RoundedCornerShape(50),
                    )
                    .clickable { onSelect(value) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            )
        }
    }
}
