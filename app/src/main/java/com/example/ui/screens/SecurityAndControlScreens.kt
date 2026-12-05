package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.AdminCapability
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@Composable
fun SecurityMonitoringScreen(viewModel: LabViewModel) {
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val auditLogs by viewModel.persistedAuditLogs.collectAsStateWithLifecycle()
    val chainCheck by viewModel.auditChainVerification.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = CyberCyan)
                            Column {
                                Text("Security Monitoring Center", style = MaterialTheme.typography.titleMedium)
                                Text(security.policy.ownerEmail.ifBlank { security.policy.ownerUid }, style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                            }
                        }
                        Text(
                            text = "${security.blockedAttemptCount} BLOCKED",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (security.blockedAttemptCount > 0) AlertCrimson else NeonEmerald
                        )
                    }
                    Text(security.lastVerificationStatus, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Execution Epoch #${security.activeExecutionEpoch} · Owner Sovereignty Active",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Capability Permissions (Owner-Only)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    CapabilityToggleRow(
                        label = "Cloud Gemini AI Access",
                        checked = security.policy.allowCloudAi,
                        tag = "toggle_cloud_ai"
                    ) { viewModel.setCloudAiAllowed(it) }
                    CapabilityToggleRow(
                        label = "Source-Code Inspection",
                        checked = security.policy.allowSourceInspection,
                        tag = "toggle_source_inspection"
                    ) { viewModel.setSourceInspectionAllowed(it) }
                    CapabilityToggleRow(
                        label = "Disposable Sandbox Self-Modification",
                        checked = security.policy.allowSandboxSelfMod,
                        tag = "toggle_sandbox_self_mod"
                    ) { viewModel.setSandboxSelfModAllowed(it) }
                    CapabilityToggleRow(
                        label = "NPC Autonomous Safe Self-Update (Non-Security)",
                        checked = security.policy.allowNpcSafeAutoUpdate,
                        tag = "toggle_npc_safe_auto_update"
                    ) { viewModel.setNpcSafeAutoUpdateAllowed(it) }
                    CapabilityToggleRow(
                        label = "Autonomous World Modifications",
                        checked = security.policy.allowAutonomousWorldMods,
                        tag = "toggle_autonomous_world_mods"
                    ) { viewModel.setAutonomousWorldModsAllowed(it) }
                    CapabilityToggleRow(
                        label = "Procedural 3D Asset / House / Vehicle Creation",
                        checked = security.policy.allowAssetCreation,
                        tag = "toggle_asset_creation"
                    ) { viewModel.setAssetCreationAllowed(it) }
                    CapabilityToggleRow(
                        label = "Sandboxed Source-Code Generation",
                        checked = security.policy.allowCodeGeneration,
                        tag = "toggle_code_generation"
                    ) { viewModel.setCodeGenerationAllowed(it) }
                    CapabilityToggleRow(
                        label = "Owner-Approved Code Promotion",
                        checked = security.policy.allowCodePromotion,
                        tag = "toggle_code_promotion"
                    ) { viewModel.setCodePromotionAllowed(it) }
                    CapabilityToggleRow(
                        label = "Autonomous Experiential Learning",
                        checked = security.policy.allowAutonomousLearning,
                        tag = "toggle_autonomous_learning"
                    ) { viewModel.setAutonomousLearningAllowed(it) }
                    val budget = security.policy.resourceBudget
                    Text(
                        text = "Budgets/NPC: MaxAssets=${budget.maxAssetsPerNpc} · MaxCodeFiles=${budget.maxCodeFilesPerNpc} · MaxMem=${budget.maxMemoriesPerNpc} · MaxAI/hr=${budget.maxAiCallsPerHour} · RollbackDrop>${(budget.regressionRollbackThreshold * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Admin Intervention Capability Matrix", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                    AdminCapability.entries.forEach { cap ->
                        CapabilityToggleRow(
                            label = cap.label,
                            checked = security.policy.isCapabilityEnabled(cap),
                            tag = "toggle_admin_cap_${cap.name.lowercase()}"
                        ) { viewModel.toggleAdminCapability(cap, it) }
                    }
                    OutlinedButton(
                        onClick = { viewModel.refreshAdminSession() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("security_refresh_session_button")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh Owner Reauth Session")
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.verifyAuditChain() },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_audit_chain_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Verify SHA-256 Audit Chain Integrity")
                }
                chainCheck?.let { check ->
                    Text(
                        text = check.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (check.intact) NeonEmerald else AlertCrimson
                    )
                }
            }
        }

        item {
            Text("Tamper-Evident Security Audit Log (${auditLogs.size})", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        }

        items(auditLogs.take(40), key = { it.id }) { evt ->
            val sevColor = when (evt.severity) {
                "BLOCKED", "CRITICAL" -> AlertCrimson
                "WARN" -> ElectricAmber
                else -> NeonEmerald
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${evt.category} · ${evt.severity}", style = MaterialTheme.typography.labelMedium, color = sevColor)
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = sevColor, modifier = Modifier.size(14.dp))
                    }
                    Text(evt.message, style = MaterialTheme.typography.bodyMedium)
                    Text("chain=${evt.chainHash.take(28)}...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CapabilityToggleRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
fun EmergencyControlScreen(viewModel: LabViewModel) {
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    var confirmDeleteMemory by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Emergency Control Center", style = MaterialTheme.typography.headlineSmall, color = AlertCrimson)
        Text(
            text = "Independent Owner Security Controller. Operates outside all NPC-inspectable and NPC-modifiable code; rejects every NPC-originating control request.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(security.lastVerificationStatus, style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
                Text(
                    "SimHalted=${security.policy.simulationHalted} · NpcStopped=${security.policy.npcStopped} · AiPaused=${security.policy.aiActivityPaused}",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // 1. STOP NPC
        Button(
            onClick = { viewModel.stopOrResumeNpc() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (security.policy.npcStopped) NeonEmerald else AlertCrimson,
                contentColor = ObsidianVoid
            ),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_stop_npc")
        ) {
            Icon(if (security.policy.npcStopped) Icons.Default.PlayCircle else Icons.Default.StopCircle, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (security.policy.npcStopped) "RESUME NPC EXECUTION" else "STOP NPC")
        }

        // 2. STOP SIMULATION
        Button(
            onClick = { viewModel.toggleEmergencyHalt("Emergency Control Center STOP SIMULATION") },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (security.policy.simulationHalted) NeonEmerald else AlertCrimson,
                contentColor = ObsidianVoid
            ),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("owner_emergency_halt_button")
        ) {
            Icon(if (security.policy.simulationHalted) Icons.Default.PlayCircle else Icons.Default.PowerSettingsNew, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (security.policy.simulationHalted) "RESUME SIMULATION" else "STOP SIMULATION")
        }

        // 3. PAUSE ALL AI ACTIVITY
        Button(
            onClick = { viewModel.toggleAiActivityPaused() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (security.policy.aiActivityPaused) NeonEmerald else ElectricAmber,
                contentColor = ObsidianVoid
            ),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_pause_ai")
        ) {
            Icon(Icons.Default.PauseCircle, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (security.policy.aiActivityPaused) "RESUME AI ACTIVITY" else "PAUSE ALL AI ACTIVITY")
        }

        // 4. REVOKE NPC PERMISSIONS
        OutlinedButton(
            onClick = { viewModel.revokeAllNpcPermissions() },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_revoke_perms")
        ) {
            Icon(Icons.Default.Block, contentDescription = null, tint = AlertCrimson)
            Spacer(Modifier.width(8.dp))
            Text("REVOKE NPC PERMISSIONS")
        }

        // 5. TERMINATE ACTIVE EXECUTION
        Button(
            onClick = { viewModel.terminateActiveExecution() },
            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = ObsidianVoid),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_terminate_exec")
        ) {
            Icon(Icons.Default.WarningAmber, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("TERMINATE ACTIVE EXECUTION")
        }

        // 6. RESET SIMULATION
        OutlinedButton(
            onClick = { viewModel.resetSimulationWorld() },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_reset_sim")
        ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = CyberCyan)
            Spacer(Modifier.width(8.dp))
            Text("RESET SIMULATION")
        }

        // 7. DELETE NPC MEMORY
        OutlinedButton(
            onClick = { confirmDeleteMemory = true },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_delete_memory")
        ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = AlertCrimson)
            Spacer(Modifier.width(8.dp))
            Text("DELETE NPC MEMORY")
        }

        // 8. RESTORE LAST VERIFIED SNAPSHOT
        OutlinedButton(
            onClick = { viewModel.restoreLastVerifiedSnapshot() },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ctrl_restore_snapshot")
        ) {
            Icon(Icons.Default.Restore, contentDescription = null, tint = NeonEmerald)
            Spacer(Modifier.width(8.dp))
            Text("RESTORE LAST VERIFIED SNAPSHOT")
        }
    }

    if (confirmDeleteMemory) {
        AlertDialog(
            onDismissRequest = { confirmDeleteMemory = false },
            title = { Text("Confirm Delete All NPC Memory") },
            text = { Text("This will permanently erase all persistent NPC memory tiers from Room and synced Firestore.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllNpcMemories()
                        confirmDeleteMemory = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = ObsidianVoid)
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteMemory = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SnapshotRecoveryScreen(viewModel: LabViewModel) {
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val worldSnapshots by viewModel.worldSnapshots.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Snapshot & Recovery Manager", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
            Text(
                text = "Every owner-approved simulation modification produces a SHA-256 verified rollback checkpoint, alongside full world-state checkpoints.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.restoreLastVerifiedSnapshot() },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, tint = NeonEmerald)
                    Spacer(Modifier.width(6.dp))
                    Text("Rollback Primary")
                }
                Button(
                    onClick = { viewModel.saveWorldState("Manual World Checkpoint") },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_world_snapshot_button")
                ) {
                    Text("Save World State")
                }
            }
        }

        if (worldSnapshots.isNotEmpty()) {
            item {
                Text("Saved World & Multi-Agent Checkpoints (${worldSnapshots.size})", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
            }
            items(worldSnapshots.take(8), key = { it.id }) { ws ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ws.label, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                            Text(
                                "Tick #${ws.tickCount} · ${ws.weatherType} · ${"%.1f".format(ws.speedMultiplier)}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.loadWorldState(ws.id) },
                            modifier = Modifier.height(48.dp).testTag("load_world_${ws.id}")
                        ) {
                            Text("Load")
                        }
                    }
                }
            }
        }

        item {
            Text("Primary Config Checkpoints (${snapshots.size})", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        }

        items(snapshots, key = { it.id }) { snap ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = if (snap.active) NeonEmerald else CyberCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("v${snap.versionNumber} · ${snap.label}", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("SHA-256: ${snap.integrityDigest.take(28)}...", style = MaterialTheme.typography.labelSmall)
                    }
                    if (snap.active) {
                        Text("ACTIVE", style = MaterialTheme.typography.labelMedium, color = NeonEmerald)
                    } else {
                        OutlinedButton(
                            onClick = { viewModel.rollbackToSnapshot(snap.id) },
                            modifier = Modifier.height(48.dp).testTag("rollback_v${snap.versionNumber}")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rollback")
                        }
                    }
                }
            }
        }
    }
}
