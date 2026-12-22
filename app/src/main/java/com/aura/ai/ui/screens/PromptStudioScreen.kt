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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.data.db.entity.PromptEntity
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.PromptStudioViewModel

@Composable
fun PromptStudioScreen(
    onBack: () -> Unit,
    vm: PromptStudioViewModel = viewModel(factory = PromptStudioViewModel.factory()),
) {
    val input by vm.input.collectAsState()
    val output by vm.output.collectAsState()
    val busy by vm.busy.collectAsState()
    val status by vm.status.collectAsState()
    val mode by vm.mode.collectAsState()
    val history by vm.history.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val search by vm.searchQuery.collectAsState()
    val clipboard = LocalClipboardManager.current

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Prompt Studio",
                onBack = onBack,
                actions = {
                    StatusPill(
                        if (com.aura.ai.di.ServiceLocator.aiRepository.isConfigured()) "AI ON" else "LOCAL",
                        if (com.aura.ai.di.ServiceLocator.aiRepository.isConfigured()) AuraColors.Cyan else AuraColors.Purple,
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

            // Mode selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeTab("Improve idea", mode == PromptStudioViewModel.Mode.IMPROVE) {
                    vm.setMode(PromptStudioViewModel.Mode.IMPROVE)
                }
                ModeTab("Translate", mode == PromptStudioViewModel.Mode.TRANSLATE) {
                    vm.setMode(PromptStudioViewModel.Mode.TRANSLATE)
                }
            }

            Spacer(Modifier.height(10.dp))

            TextField(
                value = input,
                onValueChange = { vm.setInput(it) },
                modifier = Modifier.fillMaxWidth().height(130.dp),
                placeholder = {
                    Text(
                        "Casual idea likhein — Hindi/English/Hinglish dono chalega…\n" +
                            "jaise: \"ek youtube downloader prompt bana do\"",
                        color = AuraColors.TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = AuraColors.Surface,
                    unfocusedContainerColor = AuraColors.Surface,
                    focusedIndicatorColor = AuraColors.Cyan,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = AuraColors.Cyan,
                    focusedTextColor = AuraColors.TextPrimary,
                    unfocusedTextColor = AuraColors.TextPrimary,
                ),
            )

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuraButton(
                    text = if (busy) "Working…" else if (mode == PromptStudioViewModel.Mode.IMPROVE) "Enhance ✦" else "Translate",
                    onClick = { vm.run() },
                    modifier = Modifier.weight(1f),
                    enabled = !busy && input.isNotBlank(),
                )
                AuraButton(
                    text = "Save",
                    onClick = { vm.saveAsTemplate() },
                    modifier = Modifier.weight(1f),
                    accent = AuraColors.Purple,
                    enabled = input.isNotBlank(),
                )
            }

            if (busy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = AuraColors.Purple,
                    trackColor = Color.Transparent,
                )
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(status, style = MaterialTheme.typography.bodySmall, color = AuraColors.Cyan)
            }

            if (output.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                GlassCard(accent = AuraColors.Purple) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle("RESULT")
                        Row {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(output))
                            }) {
                                Icon(Icons.Filled.ContentCopy, "Copy", tint = AuraColors.Cyan, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, output)
                                }
                                val ctx = com.aura.ai.di.ServiceLocator.appContext
                                ctx.startActivity(
                                    android.content.Intent.createChooser(send, "Share prompt")
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }) {
                                Icon(Icons.Filled.Share, "Share", tint = AuraColors.Cyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Text(
                        output,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AuraColors.TextPrimary,
                        fontFamily = if (output.startsWith("#")) FontFamily.Default else FontFamily.Monospace,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Templates
            SectionTitle("TEMPLATES")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                vm.templates.take(3).forEach { t ->
                    Text(
                        t.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraColors.PurpleSoft,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AuraColors.Purple.copy(alpha = 0.10f))
                            .border(1.dp, AuraColors.Purple.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable { vm.useTemplate(t) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.templates.drop(3).take(3).forEach { t ->
                    Text(
                        t.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraColors.CyanSoft,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AuraColors.Cyan.copy(alpha = 0.08f))
                            .border(1.dp, AuraColors.Cyan.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                            .clickable { vm.useTemplate(t) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.templates.drop(6).take(2).forEach { t ->
                    Text(
                        t.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraColors.Warning,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AuraColors.Warning.copy(alpha = 0.08f))
                            .border(1.dp, AuraColors.Warning.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                            .clickable { vm.useTemplate(t) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Search
            TextField(
                value = search,
                onValueChange = { vm.setSearch(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("History search…", color = AuraColors.TextMuted, fontSize = 13.sp) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = AuraColors.Surface,
                    unfocusedContainerColor = AuraColors.Surface,
                    focusedIndicatorColor = AuraColors.Cyan,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = AuraColors.Cyan,
                    focusedTextColor = AuraColors.TextPrimary,
                    unfocusedTextColor = AuraColors.TextPrimary,
                ),
            )

            Spacer(Modifier.height(12.dp))

            if (favorites.isNotEmpty()) {
                SectionTitle("FAVOURITES")
                favorites.forEach { p ->
                    PromptRow(p, onFavorite = { vm.toggleFavorite(p) }, onDelete = { vm.delete(p) }) {
                        vm.setInput(p.input)
                        if (p.output.isNotBlank()) vm.setOutputForRestore(p.output)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(8.dp))
            }

            SectionTitle("HISTORY (${history.size})")
            if (history.isEmpty()) {
                Text(
                    "Abhi kuch save nahi hua — Enhance karke Save dabayein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextMuted,
                    modifier = Modifier.padding(bottom = 20.dp),
                )
            } else {
                history.forEach { p ->
                    PromptRow(p, onFavorite = { vm.toggleFavorite(p) }, onDelete = { vm.delete(p) }) {
                        vm.setInput(p.input)
                        vm.setOutputForRestore(p.output)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(8.dp))
                AuraButton(
                    text = "Clear history",
                    onClick = { vm.clearHistory() },
                    danger = true,
                    accent = AuraColors.Danger,
                )
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ModeTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) AuraColors.Background else AuraColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) AuraColors.Cyan else AuraColors.Surface)
            .border(1.dp, if (selected) AuraColors.Cyan else AuraColors.GlassBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PromptRow(
    prompt: PromptEntity,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    onUse: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AuraColors.Surface)
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onUse)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                prompt.title,
                style = MaterialTheme.typography.titleMedium,
                color = AuraColors.TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
            )
            Text(
                prompt.output.take(80).ifBlank { prompt.input.take(80) },
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextSecondary,
                maxLines = 2,
            )
        }
        IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) {
            Icon(
                if (prompt.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                "Favorite",
                tint = if (prompt.favorite) AuraColors.Warning else AuraColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Filled.Delete, "Delete", tint = AuraColors.Danger, modifier = Modifier.size(16.dp))
        }
    }
}
