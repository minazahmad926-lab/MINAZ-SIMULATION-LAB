package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.MemoryTier
import com.example.data.local.NpcMemoryEntity
import com.example.ui.LabViewModel
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiveMemoryScreen(viewModel: LabViewModel) {
    val allMemories by viewModel.memories.collectAsStateWithLifecycle()
    val recallResults by viewModel.semanticRecallResults.collectAsStateWithLifecycle()
    var selectedTier by remember { mutableStateOf<MemoryTier?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<NpcMemoryEntity?>(null) }

    val baseList = if (recallResults.isNotEmpty() && searchQuery.isNotBlank()) recallResults else allMemories
    val filtered = remember(baseList, selectedTier, searchQuery, recallResults) {
        baseList.filter { mem ->
            val tierOk = selectedTier == null || mem.tier == selectedTier!!.name
            val queryOk = searchQuery.isBlank() ||
                recallResults.isNotEmpty() ||
                mem.title.contains(searchQuery, ignoreCase = true) ||
                mem.content.contains(searchQuery, ignoreCase = true)
            tierOk && queryOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("NPC Memory Explorer", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${allMemories.size} persistent records (Room + Firestore)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.consolidateWorkingMemory() },
                    modifier = Modifier.height(48.dp).testTag("consolidate_memory_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Consolidate")
                }
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.height(48.dp).testTag("add_memory_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    if (it.isBlank()) viewModel.clearSemanticRecall()
                },
                label = { Text("Search or semantic cosine recall") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("memory_search_input")
            )
            OutlinedButton(
                onClick = { viewModel.runSemanticRecall(searchQuery) },
                enabled = searchQuery.isNotBlank(),
                modifier = Modifier.height(54.dp).testTag("semantic_recall_button")
            ) {
                Icon(Icons.Default.Psychology, contentDescription = "Semantic Recall", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Recall")
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedTier == null,
                onClick = { selectedTier = null },
                label = { Text("All (${allMemories.size})") }
            )
            MemoryTier.entries.forEach { tier ->
                val count = allMemories.count { it.tier == tier.name }
                FilterChip(
                    selected = selectedTier == tier,
                    onClick = { selectedTier = tier },
                    label = { Text("${tier.name.lowercase().replaceFirstChar { it.uppercase() }} ($count)") },
                    modifier = Modifier.testTag("memory_tier_${tier.name.lowercase()}")
                )
            }
        }

        if (filtered.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No matching memory records in this tier yet. Run a simulation cycle or add a record.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.id }) { mem ->
                    val tierColor = when (mem.tier) {
                        MemoryTier.REFLECTIVE.name -> ElectricAmber
                        MemoryTier.PROCEDURAL.name -> NeonEmerald
                        MemoryTier.SEMANTIC.name -> CyberCyan
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${mem.tier} · ${mem.sourceTag}", style = MaterialTheme.typography.labelMedium, color = tierColor)
                                    Text(
                                        text = "salience ${"%.2f".format(mem.salience)} · (${"%.1f".format(mem.posX)}, ${"%.1f".format(mem.posZ)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { editingMemory = mem },
                                        modifier = Modifier.testTag("edit_memory_${mem.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Correct memory", tint = CyberCyan)
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteMemory(mem.id) },
                                        modifier = Modifier.testTag("delete_memory_${mem.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Delete memory",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Text(mem.title, style = MaterialTheme.typography.titleMedium)
                            Text(mem.content, style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(
                                progress = { mem.salience.toFloat().coerceIn(0f, 1f) },
                                color = tierColor,
                                trackColor = ObsidianVoid,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var tierChoice by remember { mutableStateOf(MemoryTier.SEMANTIC) }
        var titleInput by remember { mutableStateOf("") }
        var contentInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Inject Persistent Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryTier.entries.forEach { t ->
                            FilterChip(
                                selected = tierChoice == t,
                                onClick = { tierChoice = t },
                                label = { Text(t.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Memory Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = contentInput,
                        onValueChange = { contentInput = it },
                        label = { Text("Memory Content") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addManualMemory(tierChoice, titleInput, contentInput)
                        showAddDialog = false
                    },
                    enabled = titleInput.isNotBlank() && contentInput.isNotBlank()
                ) {
                    Text("Save Memory")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    editingMemory?.let { target ->
        var tierChoice by remember(target.id) {
            mutableStateOf(MemoryTier.entries.firstOrNull { it.name == target.tier } ?: MemoryTier.SEMANTIC)
        }
        var titleInput by remember(target.id) { mutableStateOf(target.title) }
        var contentInput by remember(target.id) { mutableStateOf(target.content) }
        AlertDialog(
            onDismissRequest = { editingMemory = null },
            title = { Text("Correct Memory Record") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryTier.entries.forEach { t ->
                            FilterChip(
                                selected = tierChoice == t,
                                onClick = { tierChoice = t },
                                label = { Text(t.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Corrected Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = contentInput,
                        onValueChange = { contentInput = it },
                        label = { Text("Corrected Content") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.correctMemory(target.id, titleInput, contentInput, tierChoice)
                        editingMemory = null
                    },
                    enabled = titleInput.isNotBlank() && contentInput.isNotBlank()
                ) {
                    Text("Apply Correction")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMemory = null }) { Text("Cancel") }
            }
        )
    }
}
