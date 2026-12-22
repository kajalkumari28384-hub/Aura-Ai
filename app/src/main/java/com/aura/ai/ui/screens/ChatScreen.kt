package com.aura.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.MainActivity
import com.aura.ai.data.db.entity.ChatMessageEntity
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.ConfirmDialog
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.ChatViewModel

@Composable
fun ChatScreen(
    onBack: () -> Unit,
    vm: ChatViewModel = viewModel(factory = ChatViewModel.factory()),
) {
    val messages by vm.messages.collectAsState()
    val streaming by vm.streamingText.collectAsState()
    val busy by vm.busy.collectAsState()
    val status by vm.status.collectAsState()
    val lastSaved by vm.lastSaved.collectAsState()
    val provider by vm.activeProvider.collectAsState()
    val confirmation by com.aura.ai.di.ServiceLocator.confirmationManager.state.collectAsState()

    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Consume text shared from other apps (one-shot).
    val shared by MainActivity.pendingSharedText.collectAsState()
    LaunchedEffect(shared) {
        val text = shared
        if (!text.isNullOrBlank()) {
            input = text
            MainActivity.pendingSharedText.value = null
        }
    }

    // Keep the newest message visible.
    LaunchedEffect(messages.size, streaming != null) {
        val target = if (streaming != null) messages.size else (messages.size - 1).coerceAtLeast(0)
        if (messages.isNotEmpty() || streaming != null) {
            listState.animateScrollToItem(target)
        }
    }

    confirmation?.let { req ->
        ConfirmDialog(
            question = req.question,
            detail = req.detail,
            onConfirm = { com.aura.ai.di.ServiceLocator.confirmationManager.respond(req.id, true) },
            onDecline = { com.aura.ai.di.ServiceLocator.confirmationManager.respond(req.id, false) },
        )
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "AI Chat",
                onBack = onBack,
                actions = {
                    StatusPill(
                        text = if (provider.hasKey) provider.id.display else "OFFLINE",
                        color = if (provider.hasKey) AuraColors.Cyan else AuraColors.Warning,
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = { vm.clearHistorySafe() }) {
                        Icon(Icons.Filled.Delete, "Clear chat", tint = AuraColors.TextSecondary)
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
                .imePadding(),
        ) {
            if (lastSaved != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AuraColors.Success.copy(alpha = 0.12f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Save, null, tint = AuraColors.Success, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Auto-saved: ${lastSaved!!.name}",
                        color = AuraColors.Success,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty() && streaming == null) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "AI se baat karein…",
                                style = MaterialTheme.typography.titleMedium,
                                color = AuraColors.TextSecondary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (provider.hasKey) {
                                    "${provider.id.display} · ${provider.model} — streaming ON"
                                } else {
                                    "API key nahi hai — offline commands chalenge:\n\"YouTube kholo\", \"Volume up\", \"Screen padho\""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AuraColors.TextMuted,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
                items(messages, key = { it.id }) { msg ->
                    MessageBubble(msg)
                }
                if (streaming != null) {
                    item {
                        StreamingBubble(streaming ?: "")
                    }
                }
            }

            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = AuraColors.Cyan,
                    trackColor = Color.Transparent,
                )
            }

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AuraColors.BackgroundElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text("Message ya command…", color = AuraColors.TextMuted)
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
                    maxLines = 4,
                )
                Spacer(Modifier.width(8.dp))
                if (busy) {
                    IconButton(
                        onClick = { vm.stopStreaming() },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AuraColors.Danger.copy(alpha = 0.18f)),
                    ) {
                        Icon(Icons.Filled.Stop, "Stop", tint = AuraColors.Danger)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val text = input
                            if (text.isNotBlank()) {
                                input = ""
                                vm.send(text)
                            }
                        },
                        enabled = input.isNotBlank(),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AuraColors.Cyan.copy(alpha = 0.18f)),
                    ) {
                        Icon(Icons.Filled.Send, "Send", tint = AuraColors.Cyan)
                    }
                }
            }
            if (status.isNotBlank()) {
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessageEntity) {
    val isUser = msg.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp,
                    ),
                )
                .background(
                    if (isUser) AuraColors.Cyan.copy(alpha = 0.16f)
                    else AuraColors.SurfaceHigh,
                )
                .border(
                    1.dp,
                    if (isUser) AuraColors.Cyan.copy(alpha = 0.4f) else AuraColors.GlassBorder,
                    RoundedCornerShape(16.dp),
                )
                .padding(12.dp),
        ) {
            Text(
                msg.content,
                color = AuraColors.TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (msg.provider != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    msg.provider + (if (msg.pending) " · sending" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = AuraColors.TextMuted,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Box(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                .background(AuraColors.Purple.copy(alpha = 0.12f))
                .border(1.dp, AuraColors.Purple.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                .padding(12.dp),
        ) {
            Column {
                Text(
                    text,
                    color = AuraColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "▌ streaming…",
                    color = AuraColors.PurpleSoft,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
