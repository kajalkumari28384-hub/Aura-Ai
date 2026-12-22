package com.aura.ai.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.accessibility.ScreenObservation
import com.aura.ai.screen.CaptureState
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.EmptyState
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.ScreenIntelViewModel

@Composable
fun ScreenIntelScreen(
    onBack: () -> Unit,
    vm: ScreenIntelViewModel = viewModel(factory = ScreenIntelViewModel.factory()),
) {
    val connected by vm.accessibilityConnected.collectAsState()
    val observation by vm.observation.collectAsState()
    val status by vm.actionStatus.collectAsState()
    val mode by vm.mode.collectAsState()
    val overlayGranted by vm.overlayGranted.collectAsState()
    val captureState by vm.captureState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var query by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshOverlay()
                vm.captureNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            vm.startOcrCapture(result.resultCode, result.data!!)
        }
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Screen Intelligence",
                onBack = onBack,
                actions = {
                    StatusPill(
                        if (connected) "● A11y ON" else "○ A11y OFF",
                        if (connected) AuraColors.Success else AuraColors.Warning,
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = { vm.captureNow() }) {
                        Icon(Icons.Filled.Refresh, "Recapture", tint = AuraColors.Cyan)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background)
                .padding(horizontal = 16.dp),
        ) {
            if (!connected) {
                EmptyState(
                    icon = Icons.Filled.CenterFocusStrong,
                    title = "Accessibility service off hai",
                    subtitle = "Settings → AURA → Accessibility → \"AURA Screen Intelligence\" enable karein, phir yahan Refresh dabayein.",
                )
                return@Column
            }

            Spacer(Modifier.height(10.dp))

            // Modes + actions
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChip("Guide", mode == "guide") { vm.setMode("guide") }
                ModeChip("Highlight", mode == "highlight") { vm.setMode("highlight") }
                ModeChip("Assisted", mode == "assisted") {
                    vm.setMode("guide")
                    vm.highlightAllVisible()
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search + highlight
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Option ka naam likhein…", color = AuraColors.TextMuted, fontSize = 13.sp) },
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
                Spacer(Modifier.width(8.dp))
                AuraButton(text = "Highlight", onClick = { vm.highlightQuery(query) })
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuraButton(text = "All visible", onClick = { vm.highlightAllVisible() }, accent = AuraColors.Purple)
                AuraButton(text = "Clear", onClick = { vm.clearHighlight() }, accent = AuraColors.TextSecondary)
                AuraButton(text = "Back", onClick = { vm.goBack() }, accent = AuraColors.Warning)
            }

            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuraButton(text = "Scroll ⌄", onClick = { vm.performScroll("down") }, accent = AuraColors.Cyan)
                AuraButton(text = "Scroll ⌃", onClick = { vm.performScroll("up") }, accent = AuraColors.Cyan)
            }

            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = AuraColors.CyanSoft)
            }

            Spacer(Modifier.height(12.dp))

            // OCR capture
            GlassCard(accent = AuraColors.Purple) {
                SectionTitle("ML Kit OCR (MediaProjection, one frame)")
                when (val cs = captureState) {
                    is CaptureState.Idle -> Text(
                        "Screen ke text ko on-device OCR se padhein (Devanagari + Latin). " +
                            "Ek frame capture hokar turant band ho jaata hai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraColors.TextSecondary,
                    )

                    is CaptureState.Capturing -> Text("⏳ ${cs.message}", color = AuraColors.PurpleSoft)
                    is CaptureState.Error -> Text("✗ ${cs.message}", color = AuraColors.Danger)
                    is CaptureState.Done -> {
                        Text(
                            "✓ OCR done (${cs.result.recognizer}) — ${cs.result.text.length} chars",
                            color = AuraColors.Success,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            cs.result.text.take(600).ifBlank { "(no text found on screen)" },
                            style = MaterialTheme.typography.bodySmall,
                            color = AuraColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 10,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AuraButton(
                                text = "Highlight match",
                                onClick = {
                                    cs.result.text.lineSequence()
                                        .map { it.trim() }
                                        .firstOrNull { it.length in 3..40 }
                                        ?.let { vm.highlightOcrText(it) }
                                },
                            )
                            AuraButton(text = "New capture", onClick = { vm.resetCaptureState() }, accent = AuraColors.Purple)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                AuraButton(
                    text = "Capture screen + OCR",
                    onClick = {
                        val manager = context.getSystemService(MediaProjectionManager::class.java)
                        projectionLauncher.launch(manager.createScreenCaptureIntent())
                    },
                    icon = Icons.Filled.CenterFocusStrong,
                    accent = AuraColors.Cyan,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Observation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle("Observation (latest capture)")
                if (observation != null) {
                    Text(
                        "${observation!!.nodes.size} nodes",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuraColors.TextMuted,
                    )
                }
            }

            val obs: ScreenObservation? = observation
            if (obs == null) {
                Text(
                    "Refresh par screen ka structured observation banega — " +
                        "yahi AI planner ko milta hai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextMuted,
                )
                Spacer(Modifier.height(20.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AuraColors.Surface)
                                .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                        ) {
                            Text(
                                "package: ${obs.packageName ?: "?"}",
                                color = AuraColors.Cyan,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                obs.visibleText.take(500).replace("\n", " · "),
                                color = AuraColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 6,
                            )
                        }
                    }
                    itemsIndexed(obs.nodes.filter { it.text.isNotBlank() || it.clickable || it.editable }) { index, node ->
                        NodeRow(index = index, node = node, onClick = {
                            query = node.text.ifBlank { node.desc }
                            vm.highlightQuery(query)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) AuraColors.Background else AuraColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) AuraColors.Cyan else AuraColors.Surface)
            .border(1.dp, if (selected) AuraColors.Cyan else AuraColors.GlassBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun NodeRow(index: Int, node: com.aura.ai.accessibility.NodeDescriptor, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AuraColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "#${node.index}",
            color = AuraColors.TextMuted,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(42.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                (node.text.ifBlank { node.desc }).take(70),
                color = AuraColors.TextPrimary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
            Text(
                buildString {
                    append(node.className)
                    if (node.viewId.isNotBlank()) append(" · ${node.viewId}")
                    if (node.clickable) append(" · clickable")
                    if (node.scrollable) append(" · scrollable")
                    if (node.editable) append(" · editable")
                },
                color = AuraColors.TextMuted,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        Text(
            node.bounds.take(24),
            color = AuraColors.PurpleSoft,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
        )
    }
}
