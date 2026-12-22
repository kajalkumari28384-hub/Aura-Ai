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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.EnergyOrb
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.components.VoiceWave
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.VoiceViewModel

@Composable
fun VoiceScreen(
    onBack: () -> Unit,
    vm: VoiceViewModel = viewModel(factory = VoiceViewModel.factory()),
) {
    val listening by vm.listening.collectAsState()
    val partial by vm.partialText.collectAsState()
    val amplitude by vm.amplitude.collectAsState()
    val status by vm.status.collectAsState()
    val lastFinal by vm.lastFinal.collectAsState()
    val continuous by vm.continuous.collectAsState()
    val ttsTest by vm.ttsTest.collectAsState()

    androidx.compose.material3.Scaffold(
        topBar = { AuraTopBar("Voice Assistant", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(20.dp))

            EnergyOrb(
                size = 170.dp,
                amplitude = if (listening) amplitude else 0f,
                active = listening,
            )

            Spacer(Modifier.height(14.dp))

            StatusPill(
                text = when {
                    listening -> "● LISTENING"
                    else -> "○ idle"
                },
                color = if (listening) AuraColors.Success else AuraColors.TextMuted,
            )

            Spacer(Modifier.height(16.dp))

            VoiceWave(amplitude = amplitude, active = listening)

            Spacer(Modifier.height(8.dp))

            Text(
                when {
                    partial.isNotBlank() -> "\"$partial\""
                    lastFinal.isNotBlank() -> "Heard: \"$lastFinal\""
                    else -> "Mic dabaiye ya continuously suniye"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (partial.isNotBlank()) AuraColors.PurpleSoft else AuraColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextMuted,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconButton(
                    onClick = { vm.toggleListening() },
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (listening) AuraColors.Danger.copy(alpha = 0.20f)
                            else AuraColors.Cyan.copy(alpha = 0.18f),
                        )
                        .border(
                            1.5.dp,
                            if (listening) AuraColors.Danger else AuraColors.Cyan,
                            RoundedCornerShape(50),
                        ),
                ) {
                    Icon(
                        imageVector = if (listening) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = if (listening) "Stop listening" else "Start listening",
                        tint = if (listening) AuraColors.Danger else AuraColors.Cyan,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(
                    onClick = { vm.stopSpeaking() },
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AuraColors.SurfaceHigh)
                        .border(1.5.dp, AuraColors.GlassBorder, RoundedCornerShape(50)),
                ) {
                    Icon(
                        Icons.Filled.Stop,
                        "Stop speaking",
                        tint = AuraColors.TextSecondary,
                        modifier = Modifier.size(30.dp),
                    )
                }
                IconButton(
                    onClick = { vm.submitTranscript() },
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AuraColors.Purple.copy(alpha = 0.18f))
                        .border(1.5.dp, AuraColors.Purple, RoundedCornerShape(50)),
                ) {
                    Icon(
                        Icons.Filled.Send,
                        "Send last command",
                        tint = AuraColors.PurpleSoft,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AuraButton(
                    text = "TTS test",
                    onClick = { vm.speakTest() },
                    modifier = Modifier.weight(1f),
                    accent = AuraColors.Purple,
                )
                AuraButton(
                    text = if (continuous) "Continuous: ON" else "Continuous: OFF",
                    onClick = { vm.setContinuous(!continuous) },
                    modifier = Modifier.weight(1f),
                    accent = if (continuous) AuraColors.Success else AuraColors.Cyan,
                )
            }
            if (ttsTest.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(ttsTest, style = MaterialTheme.typography.bodySmall, color = AuraColors.TextMuted)
            }

            Spacer(Modifier.height(20.dp))

            GlassCard(accent = AuraColors.Danger) {
                SectionTitle("EMERGENCY CANCEL — turant kaam karta hai")
                Text(
                    "Bolte hi (partial result par):",
                    style = MaterialTheme.typography.labelLarge,
                    color = AuraColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "• Stop  • Ruko  • Bas karo  • Cancel  • Band karo\n" +
                        "• रुको  • बस  • बंद करो",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AuraColors.PurpleSoft,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Yeh words cloud AI ka wait nahi karte — pending actions, " +
                        "delays aur retries sab turant invalidate ho jaate hain. " +
                        "Floating orb ka STOP button aur notification STOP bhi yahi kaam karte hain.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(14.dp))

            GlassCard(accent = AuraColors.Cyan) {
                SectionTitle("Voice screen commands")
                Text(
                    "• \"YouTube pe shape of you bajao\"\n" +
                        "• \"Screen padho\"\n" +
                        "• \"Volume down\"\n" +
                        "• \"Mother ko WhatsApp kholo\"\n" +
                        "• \"Settings kholo\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AuraColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
