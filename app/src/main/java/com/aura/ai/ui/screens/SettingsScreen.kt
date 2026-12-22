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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val active by vm.active.collectAsState()
    val keyInput by vm.keyInput.collectAsState()
    val keyTesting by vm.keyTesting.collectAsState()
    val keyTest by vm.keyTest.collectAsState()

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

            // ------------------------------------------------ Gemini API key
            SectionTitle("GEMINI API KEY")
            Text(
                "Key daalte hi AI samajh kar har command chalayega — " +
                    "app kholna, usme search, ya koi bhi kaam. Key sirf phone " +
                    "mein Android Keystore se encrypt hokar rehti hai.",
                color = AuraColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    if (active.hasKey) "Gemini ON (${active.model})" else "Key not set",
                    if (active.hasKey) AuraColors.Success else AuraColors.Warning,
                )
                Spacer(Modifier.weight(1f))
                if (active.hasKey) {
                    TextButton(onClick = { vm.removeGeminiKey() }) {
                        Text("Remove key", color = AuraColors.Danger, fontSize = 13.sp)
                    }
                }
            }
            if (!active.hasKey || keyInput.isNotBlank()) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = vm::setKeyInput,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("AIza… (Google AI Studio wala key)", color = AuraColors.TextMuted) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AuraColors.TextPrimary,
                        unfocusedTextColor = AuraColors.TextPrimary,
                        focusedBorderColor = AuraColors.Cyan,
                        unfocusedBorderColor = AuraColors.GlassBorder,
                        cursorColor = AuraColors.Cyan,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { vm.saveGeminiKey() },
                        enabled = !keyTesting,
                    ) {
                        Text("Save key", color = AuraColors.Cyan, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    }
                    TextButton(
                        onClick = { vm.testGemini() },
                        enabled = !keyTesting && (active.hasKey || keyInput.isNotBlank()),
                    ) {
                        Text(
                            if (keyTesting) "Testing…" else "Test connection",
                            color = AuraColors.PurpleSoft,
                        )
                    }
                }
                keyTest?.let {
                    Text(
                        if (it.ok) "✓ Connected: ${it.message}" else "✗ ${it.message}",
                        color = if (it.ok) AuraColors.Success else AuraColors.Danger,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Key kahan se lein: aistudio.google.com/apikey → Create API key",
                    color = AuraColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(14.dp))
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
                subtitle = "Downloads/AuraAI folder (TXT/MD/PDF…)",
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
            SectionTitle("BEHAVIOUR")
            PrivacySwitch(
                title = "Offline commands",
                subtitle = "Bina key ke basic commands (volume, app kholo…)",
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
                TextButton(onClick = { vm.resetOrbPosition() }) {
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
                    "Orb expand karke Mic dabayein → continuous sunega, jab tak " +
                        "bolen 'Stop/Ruko'. Text field se bhi command likh sakte hain. " +
                        "Key set karte hi har command AI samajh kar chalayega.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrivacySwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AuraColors.TextPrimary, fontSize = 15.sp)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AuraColors.TextSecondary)
        }
        Spacer(Modifier.padding(horizontal = 4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AuraColors.Background,
                checkedTrackColor = AuraColors.Cyan,
                uncheckedTrackColor = AuraColors.SurfaceHigh,
                uncheckedBorderColor = AuraColors.TextMuted,
            ),
        )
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
