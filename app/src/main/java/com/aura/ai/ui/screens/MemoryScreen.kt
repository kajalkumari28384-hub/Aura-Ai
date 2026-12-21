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
import androidx.compose.material.icons.filled.Memory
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.data.db.entity.MemoryEntity
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.ConfirmDialog
import com.aura.ai.ui.components.EmptyState
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.MemoryViewModel

@Composable
fun MemoryScreen(
    onBack: () -> Unit,
    vm: MemoryViewModel = viewModel(factory = MemoryViewModel.factory()),
) {
    val memories by vm.memories.collectAsState()
    val search by vm.searchQuery.collectAsState()
    val status by vm.status.collectAsState()
    val exportText by vm.exportText.collectAsState()
    val context = LocalContext.current
    var showWipe by remember { mutableStateOf(false) }
    var newKey by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }

    if (showWipe) {
        ConfirmDialog(
            question = "Saari memories permanently delete karun?",
            detail = "Isko wapas nahi laya ja sakta.",
            onConfirm = {
                vm.clearAll()
                showWipe = false
            },
            onDecline = { showWipe = false },
        )
    }

    exportText?.let { json ->
        LaunchedShare(json)
        vm.consumeExport()
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Personal Memory",
                onBack = onBack,
                actions = {
                    StatusPill("${memories.size} memories", AuraColors.Purple)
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

            SectionTitle("NAYA MEMORY (room DB)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = newKey,
                    onValueChange = { newKey = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("key (jaise: favourite app)", color = AuraColors.TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    colors = memoryFieldColors(),
                )
                Spacer(Modifier.width(8.dp))
                TextField(
                    value = newValue,
                    onValueChange = { newValue = it },
                    modifier = Modifier.weight(1.4f),
                    placeholder = { Text("value", color = AuraColors.TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    colors = memoryFieldColors(),
                )
            }
            Spacer(Modifier.height(8.dp))
            AuraButton(
                text = "Remember",
                onClick = {
                    vm.remember(newKey, newValue, "preference")
                    newKey = ""
                    newValue = ""
                },
                enabled = newKey.isNotBlank() && newValue.isNotBlank(),
                accent = AuraColors.Purple,
            )

            status?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = AuraColors.Success)
                vm.consumeStatus()
            }

            Spacer(Modifier.height(14.dp))

            TextField(
                value = search,
                onValueChange = { vm.setSearch(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search memory…", color = AuraColors.TextMuted, fontSize = 13.sp) },
                singleLine = true,
                colors = memoryFieldColors(),
            )

            Spacer(Modifier.height(12.dp))

            if (memories.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Memory,
                    title = "Memory khali hai",
                    subtitle = "Approved preferences, projects aur favourite apps yahan " +
                        "store hoti hain (Room + aapka control). Edit/delete/export sab available.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(memories, key = { it.id }) { mem ->
                        MemoryRow(
                            memory = mem,
                            onUpdate = { vm.update(mem, it) },
                            onDelete = { vm.delete(mem) },
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuraButton(
                    text = "Export JSON",
                    onClick = { vm.exportAll() },
                    modifier = Modifier.weight(1f),
                    accent = AuraColors.Cyan,
                )
                AuraButton(
                    text = "Wipe all",
                    onClick = { showWipe = true },
                    modifier = Modifier.weight(1f),
                    danger = true,
                    accent = AuraColors.Danger,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LaunchedShare(json: String) {
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(json) {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(android.content.Intent.EXTRA_TEXT, json)
        }
        context.startActivity(
            android.content.Intent.createChooser(intent, "Export memories")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
private fun MemoryRow(
    memory: MemoryEntity,
    onUpdate: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var editing by remember(memory.id) { mutableStateOf(false) }
    var draft by remember(memory.id) { mutableStateOf(memory.value) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AuraColors.Surface)
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                memory.key,
                style = MaterialTheme.typography.titleMedium,
                color = AuraColors.PurpleSoft,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            StatusPill(memory.category, AuraColors.Cyan)
            IconButton(onClick = { editing = !editing }, modifier = Modifier.size(32.dp)) {
                Text("✎", color = AuraColors.Cyan, fontSize = 16.sp)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Delete, "Delete", tint = AuraColors.Danger, modifier = Modifier.size(16.dp))
            }
        }
        if (editing) {
            Spacer(Modifier.height(6.dp))
            TextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                colors = memoryFieldColors(),
            )
            Spacer(Modifier.height(6.dp))
            AuraButton(text = "Save", onClick = {
                onUpdate(draft)
                editing = false
            }, accent = AuraColors.Success)
        } else {
            Text(
                memory.value,
                style = MaterialTheme.typography.bodyMedium,
                color = AuraColors.TextPrimary,
            )
        }
    }
}

@Composable
private fun memoryFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = AuraColors.Surface,
    unfocusedContainerColor = AuraColors.Surface,
    focusedIndicatorColor = AuraColors.Purple,
    unfocusedIndicatorColor = Color.Transparent,
    cursorColor = AuraColors.Purple,
    focusedTextColor = AuraColors.TextPrimary,
    unfocusedTextColor = AuraColors.TextPrimary,
)
