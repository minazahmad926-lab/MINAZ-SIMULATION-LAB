package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.AdminCapability
import com.example.simulation.NpcBehaviorMode
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@Composable
fun MultiNpcComparisonSection(viewModel: LabViewModel) {
    val agents by viewModel.agentProfiles.collectAsStateWithLifecycle()
    val messages by viewModel.agentMessages.collectAsStateWithLifecycle()
    val relationships by viewModel.npcRelationships.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Multi-NPC Comparison Center (${agents.size} Active)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        agents.forEach { npc ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${npc.name} (${npc.id})", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                        Text(
                            text = if (npc.frozen) "FROZEN" else npc.behaviorMode,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (npc.frozen) AlertCrimson else NeonEmerald
                        )
                    }
                    Text(
                        "Pos=(${"%.1f".format(npc.posX)}, ${"%.1f".format(npc.posZ)}) · Action=${npc.activeAction}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        "Energy=${"%.0f".format(npc.energy * 100)}% · Awareness=${"%.0f".format(npc.awarenessLevel * 100)}% · Uncert=${"%.0f".format(npc.uncertaintyEstimate * 100)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                    Text(
                        "Valence=${"%.2f".format(npc.emotionalValence)} · Stress=${"%.2f".format(npc.stressLevel)} · CogLoad=${"%.2f".format(npc.cognitiveLoad)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
            }
        }

        Text("Multi-Agent Relationships & Comm Log", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
        relationships.forEach { rel ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${rel.sourceNpcId} ↔ ${rel.targetNpcId} · ${rel.relationType} (Trust=${"%.2f".format(rel.trustScore)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonEmerald
                    )
                    Text(rel.lastMessage, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        messages.take(6).forEach { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${msg.fromNpcId} → ${msg.toNpcId} [${msg.topic}]", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    Text(msg.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminInterventionAndAuditSection(viewModel: LabViewModel, selectedNpcId: String) {
    val agents by viewModel.agentProfiles.collectAsStateWithLifecycle()
    val goals by viewModel.npcGoals.collectAsStateWithLifecycle()
    val interventions by viewModel.adminInterventions.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()

    val selectedAgent = agents.firstOrNull { it.id == selectedNpcId }
    val activeGoals = remember(goals, selectedNpcId) {
        goals.filter { it.npcId == selectedNpcId && (it.status == "ACTIVE" || it.status == "PENDING") }
    }

    var goalTitle by remember { mutableStateOf("Survey North Beacon Sector") }
    var goalPriority by remember { mutableFloatStateOf(0.85f) }
    var teleportX by remember { mutableFloatStateOf(2.5f) }
    var teleportZ by remember { mutableFloatStateOf(-2.5f) }
    var spawnName by remember { mutableStateOf("MINAZ-NPC-03") }
    var spawnRole by remember { mutableStateOf("Anomaly Scout") }
    var auditQuery by remember { mutableStateOf("") }
    var pendingConfirmAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val policy = security.policy
    val filteredAudit = remember(interventions, auditQuery) {
        if (auditQuery.isBlank()) interventions else interventions.filter {
            it.targetNpcId.contains(auditQuery, ignoreCase = true) ||
                it.actionType.contains(auditQuery, ignoreCase = true) ||
                it.reason.contains(auditQuery, ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Safe Admin Intervention Center ($selectedNpcId)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                Text(
                    "All interventions enforce Owner session freshness, Capability Matrix permissions, and immutable before/after audit logging.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { viewModel.refreshAdminSession() },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("refresh_owner_session_button")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonEmerald)
                    Spacer(Modifier.width(8.dp))
                    Text("Verify / Refresh Owner Session")
                }
            }
        }

        // 1. Freeze / Resume & Reset & Approve Learning
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isFrozen = selectedAgent?.frozen == true
            Button(
                onClick = {
                    pendingConfirmAction = (if (isFrozen) "Resume $selectedNpcId?" else "Freeze $selectedNpcId?") to {
                        viewModel.toggleFreezeNpc(selectedNpcId, !isFrozen)
                    }
                },
                enabled = policy.isCapabilityEnabled(AdminCapability.FREEZE_NPC),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFrozen) NeonEmerald else AlertCrimson,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_freeze_npc_button")
            ) {
                Icon(if (isFrozen) Icons.Default.PlayCircle else Icons.Default.PauseCircle, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(if (isFrozen) "Resume" else "Freeze")
            }

            OutlinedButton(
                onClick = {
                    pendingConfirmAction = "Reset $selectedNpcId & Memories?" to {
                        viewModel.resetSingleNpc(selectedNpcId)
                    }
                },
                enabled = policy.isCapabilityEnabled(AdminCapability.RESET_NPC_MEMORY),
                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_reset_npc_button")
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, tint = ElectricAmber)
                Spacer(Modifier.width(4.dp))
                Text("Reset NPC")
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    pendingConfirmAction = "Cancel active plans for $selectedNpcId?" to {
                        viewModel.cancelNpcPlans(selectedNpcId, "Owner cancelled plan")
                    }
                },
                enabled = policy.isCapabilityEnabled(AdminCapability.MANAGE_PLANS),
                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_cancel_plan_button")
            ) {
                Text("Cancel Plans")
            }
            OutlinedButton(
                onClick = {
                    pendingConfirmAction = "Promote sandbox learning adaptations to Primary for $selectedNpcId?" to {
                        viewModel.approveLearningAdaptations(selectedNpcId)
                    }
                },
                enabled = policy.isCapabilityEnabled(AdminCapability.MANAGE_PLANS),
                modifier = Modifier.weight(1f).height(48.dp).testTag("admin_approve_learning_button")
            ) {
                Text("Approve Learning")
            }
        }

        // 2. Assign Goal & Behavior Mode
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Assign Goal & Behavior Mode", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
                OutlinedTextField(
                    value = goalTitle,
                    onValueChange = { goalTitle = it },
                    label = { Text("Goal title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_goal_title_input")
                )
                Text("Priority: ${"%.2f".format(goalPriority)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = goalPriority, onValueChange = { goalPriority = it }, valueRange = 0.1f..1.0f)
                Button(
                    onClick = {
                        viewModel.assignNpcGoal(
                            npcId = selectedNpcId,
                            title = goalTitle.ifBlank { "Owner Directed Survey" },
                            description = "Admin assigned directive at priority ${"%.2f".format(goalPriority)}",
                            priority = goalPriority.toDouble(),
                            targetX = teleportX,
                            targetZ = teleportZ
                        )
                    },
                    enabled = policy.isCapabilityEnabled(AdminCapability.MANAGE_GOALS),
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_assign_goal_button")
                ) {
                    Text("Assign Goal to $selectedNpcId")
                }

                if (activeGoals.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeGoals.take(3).forEach { g ->
                            OutlinedButton(
                                onClick = { viewModel.cancelNpcGoal(selectedNpcId, g.id, "Owner cancelled") },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Cancel: ${g.title.take(18)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Text("Behavior Mode", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NpcBehaviorMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedAgent?.behaviorMode == mode.name,
                            enabled = policy.isCapabilityEnabled(AdminCapability.CHANGE_BEHAVIOR_MODE),
                            onClick = { viewModel.setNpcBehaviorMode(selectedNpcId, mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        // 3. Teleport & Multi-Agent Spawn/Despawn
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Teleport & Multi-Agent Spawn", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                Text("Target Coordinates: X=${"%.1f".format(teleportX)}m, Z=${"%.1f".format(teleportZ)}m", style = MaterialTheme.typography.labelSmall)
                Slider(value = teleportX, onValueChange = { teleportX = it }, valueRange = -8.5f..8.5f)
                Slider(value = teleportZ, onValueChange = { teleportZ = it }, valueRange = -8.5f..8.5f)
                Button(
                    onClick = {
                        pendingConfirmAction = "Teleport $selectedNpcId to (${"%.1f".format(teleportX)}, ${"%.1f".format(teleportZ)})?" to {
                            viewModel.teleportNpc(selectedNpcId, teleportX, teleportZ)
                        }
                    },
                    enabled = policy.isCapabilityEnabled(AdminCapability.TELEPORT_NPC),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_teleport_button")
                ) {
                    Text("Teleport $selectedNpcId")
                }

                OutlinedTextField(
                    value = spawnName,
                    onValueChange = { spawnName = it },
                    label = { Text("New Agent Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.spawnNewNpc(spawnName, spawnRole, NpcBehaviorMode.COOPERATIVE_SYNC, teleportX, teleportZ)
                        },
                        enabled = policy.isCapabilityEnabled(AdminCapability.SPAWN_DESPAWN_NPC),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_spawn_npc_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Spawn NPC")
                    }
                    OutlinedButton(
                        onClick = {
                            pendingConfirmAction = "Despawn secondary NPC $selectedNpcId?" to {
                                viewModel.despawnNpc(selectedNpcId)
                            }
                        },
                        enabled = policy.isCapabilityEnabled(AdminCapability.SPAWN_DESPAWN_NPC) && selectedAgent?.isPrimary == false,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("admin_despawn_npc_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = AlertCrimson)
                        Spacer(Modifier.width(4.dp))
                        Text("Despawn")
                    }
                }
            }
        }

        // 4. Filterable Intervention Audit Log
        Text("Intervention Audit Log (${filteredAudit.size})", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
        OutlinedTextField(
            value = auditQuery,
            onValueChange = { auditQuery = it },
            label = { Text("Filter audit by NPC, action type, or reason") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_audit_search_input")
        )
        filteredAudit.take(15).forEach { entry ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${entry.actionType} → ${entry.targetNpcId}", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                        Text(entry.capabilityRequired, style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                    }
                    Text(entry.reason, style = MaterialTheme.typography.bodySmall)
                    Text("Before: ${entry.beforeStateJson} | After: ${entry.afterStateJson}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    pendingConfirmAction?.let { (message, action) ->
        AlertDialog(
            onDismissRequest = { pendingConfirmAction = null },
            title = { Text("Confirm Owner Intervention") },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        action()
                        pendingConfirmAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid)
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmAction = null }) { Text("Cancel") }
            }
        )
    }
}
