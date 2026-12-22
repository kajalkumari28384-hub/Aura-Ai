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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.aura.ai.data.db.entity.DocumentEntity
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.EmptyState
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.DocumentsViewModel

@Composable
fun DocumentsScreen(
    onBack: () -> Unit,
    vm: DocumentsViewModel = viewModel(factory = DocumentsViewModel.factory()),
) {
    val documents by vm.documents.collectAsState()
    val search by vm.searchQuery.collectAsState()
    val status by vm.status.collectAsState()

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Saved Documents",
                onBack = onBack,
                actions = {
                    StatusPill("${documents.size} files", AuraColors.Cyan)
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
            Spacer(Modifier.height(12.dp))
            TextField(
                value = search,
                onValueChange = { vm.setSearch(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search name / format / source…", color = AuraColors.TextMuted, fontSize = 13.sp) },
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

            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = AuraColors.Success)
                vm.consumeStatus()
            }

            Spacer(Modifier.height(12.dp))

            if (documents.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Description,
                    title = "Abhi koi file save nahi hui",
                    subtitle = "AI chat ke jawab auto-save hote hain (Settings → auto-save format). " +
                        "Agent ka save_content action bhi yahin aata hai — Downloads/AuraAI.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(documents, key = { it.id }) { doc ->
                        DocumentRow(
                            doc = doc,
                            onOpen = { vm.open(doc) },
                            onShare = { vm.share(doc) },
                            onDelete = { vm.delete(doc) },
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun DocumentRow(
    doc: DocumentEntity,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AuraColors.Surface)
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AuraColors.Cyan.copy(alpha = 0.12f)),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                doc.format.uppercase().take(4),
                color = AuraColors.Cyan,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                doc.name,
                style = MaterialTheme.typography.titleMedium,
                color = AuraColors.TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
            )
            Text(
                "${formatSize(doc.sizeBytes)} · ${doc.source} · ${doc.format}",
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextMuted,
            )
        }
        IconButton(onClick = onOpen, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Filled.OpenInNew, "Open", tint = AuraColors.Cyan, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Filled.Share, "Share", tint = AuraColors.PurpleSoft, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Filled.Delete, "Delete", tint = AuraColors.Danger, modifier = Modifier.size(18.dp))
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
