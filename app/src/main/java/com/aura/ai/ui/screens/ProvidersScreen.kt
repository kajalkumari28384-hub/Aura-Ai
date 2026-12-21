package com.aura.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eraser
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.ai.ConnectionTest
import com.aura.ai.ai.ProviderId
import com.aura.ai.ai.ProviderRegistry
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.ProvidersViewModel

@Composable
fun ProvidersScreen(
    onBack: () -> Unit,
    vm: ProvidersViewModel = viewModel(factory = ProvidersViewModel.factory()),
) {
    val active by vm.active.collectAsState()
    val keyInput by vm.keyInput.collectAsState()
    val customUrl by vm.customUrl.collectAsState()
    val test by vm.test.collectAsState()
    val testing by vm.testing.collectAsState()
    val status by vm.status.collectAsState()

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "AI Providers",
                onBack = onBack,
                actions = {
                    StatusPill(
                        if (active.hasKey) "● configured" else "○ no key",
                        if (active.hasKey) AuraColors.Success else AuraColors.Warning,
                    )
                },
            )
        },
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

            Text(
                "API keys kabhi hardcoded nahi hoti — Android Keystore me " +
                    "encrypt hokar rehti hain aur sirf apne provider ko bheji jaati hain.",
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextSecondary,
            )
            Spacer(Modifier.height(12.dp))

            SectionTitle("PROVIDER SELECT")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProviderId.entries.forEach { id ->
                    val selected = active.id == id
                    val hasKey = vm.hasKey(id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) AuraColors.Cyan.copy(alpha = 0.10f) else AuraColors.Surface)
                            .border(
                                1.dp,
                                if (selected) AuraColors.Cyan else AuraColors.GlassBorder,
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { vm.selectProvider(id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                id.display,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) AuraColors.Cyan else AuraColors.TextPrimary,
                                fontSize = 15.sp,
                            )
                            val masked = vm.maskedKey(id)
                            Text(
                                if (masked != null) "key: $masked" else id.keyHint + "… (nahi save)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasKey) AuraColors.Success else AuraColors.TextMuted,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        if (selected) {
                            Icon(Icons.Filled.CheckCircle, null, tint = AuraColors.Cyan, modifier = Modifier.size(18.dp))
                        }
                        if (hasKey) {
                            IconButton(onClick = { vm.removeKey(id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Delete, "Remove key", tint = AuraColors.Danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Model select
            SectionTitle("MODEL — ${active.id.display}")
            val models = vm.modelsFor(active.id)
            if (models.isEmpty()) {
                Text(
                    "Custom endpoint — neeche URL + apna model id likhein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextMuted,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    models.take(3).forEach { m ->
                        ModelChip(
                            label = m.substringAfterLast('/').take(18),
                            selected = active.model == m,
                            onClick = { vm.selectModel(m) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (models.size > 3) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        models.drop(3).take(3).forEach { m ->
                            ModelChip(
                                label = m.substringAfterLast('/').take(18),
                                selected = active.model == m,
                                onClick = { vm.selectModel(m) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (active.id == ProviderId.CUSTOM) {
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = customUrl,
                    onValueChange = { vm.setCustomUrl(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Base chat-completions URL", color = AuraColors.TextSecondary) },
                    singleLine = true,
                    colors = providerFieldColors(),
                )
                Spacer(Modifier.height(6.dp))
                AuraButton(text = "Save URL", onClick = { vm.saveCustomUrl() }, accent = AuraColors.Purple)
            }

            Spacer(Modifier.height(16.dp))

            // API key entry
            SectionTitle("API KEY")
            val masked = vm.maskedKey(active.id)
            if (masked != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Stored: $masked",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AuraColors.Success,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.removeKey(active.id) }) {
                        Icon(Icons.Filled.Eraser, "Delete key", tint = AuraColors.Danger)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            TextField(
                value = keyInput,
                onValueChange = { vm.setKeyInput(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        active.id.keyHint + " paste karein…",
                        color = AuraColors.TextMuted,
                        fontSize = 13.sp,
                    )
                },
                singleLine = true,
                colors = providerFieldColors(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuraButton(
                    text = "Save key (encrypted)",
                    onClick = { vm.saveKey(active.id) },
                    modifier = Modifier.weight(1f),
                    enabled = keyInput.isNotBlank(),
                )
                AuraButton(
                    text = if (testing) "Testing…" else "Test connection",
                    onClick = { vm.test() },
                    modifier = Modifier.weight(1f),
                    enabled = !testing && active.hasKey,
                    accent = AuraColors.Purple,
                )
            }

            if (testing) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = AuraColors.Purple,
                    trackColor = Color.Transparent,
                )
            }

            test?.let { t ->
                Spacer(Modifier.height(10.dp))
                GlassCard(accent = if (t.ok) AuraColors.Success else AuraColors.Danger) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (t.ok) Icons.Filled.Verified else Icons.Filled.CheckCircle,
                            null,
                            tint = if (t.ok) AuraColors.Success else AuraColors.Danger,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                t.message,
                                color = if (t.ok) AuraColors.Success else AuraColors.Danger,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (t.latencyMs > 0) {
                                Text(
                                    "latency: ${t.latencyMs}ms",
                                    color = AuraColors.TextMuted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            if (status.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(status, style = MaterialTheme.typography.bodySmall, color = AuraColors.Cyan)
            }

            Spacer(Modifier.height(14.dp))

            GlassCard(accent = AuraColors.Warning) {
                SectionTitle("KEY KYAN MILEGI?")
                Text(
                    "• OpenAI: platform.openai.com/api-keys\n" +
                        "• Gemini: aistudio.google.com/apikey\n" +
                        "• Groq: console.groq.com/keys\n" +
                        "• OpenRouter: openrouter.ai/keys\n\n" +
                        "Basic offline control (app launch, volume, screen read, " +
                        "highlight, settings, downloads) bina key ke bhi chalta hai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ModelChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) AuraColors.Background else AuraColors.TextSecondary,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) AuraColors.Cyan else AuraColors.Surface)
            .border(1.dp, if (selected) AuraColors.Cyan else AuraColors.GlassBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

@Composable
private fun providerFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = AuraColors.Surface,
    unfocusedContainerColor = AuraColors.Surface,
    focusedIndicatorColor = AuraColors.Cyan,
    unfocusedIndicatorColor = Color.Transparent,
    cursorColor = AuraColors.Cyan,
    focusedTextColor = AuraColors.TextPrimary,
    unfocusedTextColor = AuraColors.TextPrimary,
)
