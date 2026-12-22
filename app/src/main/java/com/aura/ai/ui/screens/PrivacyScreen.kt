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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.SettingsViewModel

@Composable
fun PrivacyScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory()),
) {
    val settings by vm.settings.collectAsState()
    val status by vm.status.collectAsState()

    androidx.compose.material3.Scaffold(
        topBar = { AuraTopBar("Privacy & Data", onBack) },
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

            GlassCard(accent = AuraColors.Cyan) {
                SectionTitle("POLICY (seedha baat)")
                Text(
                    "• AURA ka data aapke phone se bahar sirf tab jaata hai jab aap " +
                        "khud AI provider choose karein aur usse message bhejein.\n" +
                        "• Screen observation (text + element list) planning AI ko tabhi " +
                        "bheja jaata hai jab aap koi screen wala instruction dein — " +
                        "koi bhi screenshot ya OCR text persist nahi hota.\n" +
                        "• AURA passwords, OTP ya hidden recording kabhi nahi maangta " +
                        "ya collect karta. Sensitive actions (call / message / delete) " +
                        "hamesha explicit confirmation ke baad hi chalte hain.\n" +
                        "• API keys sirf Android Keystore se encrypt hokar store hoti hain.\n" +
                        "• Sab kuch aap yahan se wipe kar sakte hain.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                    lineHeight = 19.sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            SectionTitle("CONTROLS")

            PrivacySwitch(
                title = "Personal Memory store karein",
                subtitle = "Room DB me approved preferences/projects",
                checked = settings.memoryEnabled,
                onChange = { vm.setMemoryEnabled(it) },
            )
            PrivacySwitch(
                title = "Chat history store karein",
                subtitle = "OFF par messages sirf session me rahenge",
                checked = settings.storeChatHistory,
                onChange = { vm.setStoreChat(it) },
            )
            PrivacySwitch(
                title = "Auto-save AI jawab",
                subtitle = "Completed responses Downloads/AuraAI me save",
                checked = settings.autoSave,
                onChange = { vm.setAutoSave(it) },
            )
            PrivacySwitch(
                title = "Offline commands",
                subtitle = "Bina cloud ke basic control chalta hai",
                checked = settings.offlineCommands,
                onChange = { vm.setOfflineCommands(it) },
            )

            Spacer(Modifier.height(16.dp))

            SectionTitle("DANGER ZONE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DangerButton("Clear chat", Modifier.weight(1f)) { vm.clearChat() }
                DangerButton("Clear memory", Modifier.weight(1f)) { vm.clearMemory() }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DangerButton("Clear logs", Modifier.weight(1f)) { vm.clearLogs() }
                DangerButton("Wipe ALL local data", Modifier.weight(1f)) { vm.wipeEverything() }
            }

            status?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = AuraColors.Success)
                vm.consumeStatus()
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun PrivacySwitch(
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
private fun DangerButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(AuraColors.Danger.copy(alpha = 0.10f))
            .border(1.dp, AuraColors.Danger.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
    ) {
        Text(label, color = AuraColors.Danger, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
