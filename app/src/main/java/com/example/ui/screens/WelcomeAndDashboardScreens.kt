package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.LabRoute
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@Composable
fun WelcomeScreen(
    viewModel: LabViewModel,
    onNavigate: (LabRoute) -> Unit,
) {
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_lab_banner_1796250111772),
            contentDescription = "MINAZ Simulation Lab Banner",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(16.dp))
        )

        Text("MINAZ SIMULATION LAB", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
        Text(
            text = "Controlled AI Research Environment: Virtual City + 3D Simulation, Persistent Five-Memory Architecture, Bounded Source Inspection, and Owner-Sovereign Self-Modification.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Research & Epistemic Notice", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                Text(
                    "Simulated self-awareness, self-model updates, and metacognitive reflection in this laboratory measure computational state tracking only — never biological consciousness or subjective experience.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Initialization Checklist", style = MaterialTheme.typography.titleMedium, color = NeonEmerald)
                InitRow("Owner Identity Bound", security.policy.ownerEmail.ifBlank { security.policy.ownerUid })
                InitRow("Security Isolation Boundary", "Active (Non-NPC-Editable Kotlin Security Layer)")
                InitRow("Persistent Storage", "Room DB v2 + DataStore + Zero-Trust Firestore")
                InitRow("Simulation Modes", "Modes A (Uninformed), B (Informed), C (Source-Aware), D (Self-Mod)")
                InitRow("Workspace State", if (settings.welcomeCompleted) "Initialized" else "Ready for Initialization")
            }
        }

        Button(
            onClick = {
                viewModel.markWelcomeCompleted()
                onNavigate(LabRoute.DASHBOARD)
            },
            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("initialize_workspace_button")
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Enter Main Research Dashboard")
        }
    }
}

@Composable
private fun InitRow(title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainDashboardScreen(
    viewModel: LabViewModel,
    onNavigate: (LabRoute) -> Unit,
) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val decisions by viewModel.decisionRecords.collectAsStateWithLifecycle()
    val inspections by viewModel.codeInspections.collectAsStateWithLifecycle()
    val proposals by viewModel.proposals.collectAsStateWithLifecycle()
    val auditLogs by viewModel.persistedAuditLogs.collectAsStateWithLifecycle()
    val aiMode by viewModel.aiMode.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()

    val hour = telemetry.simTimeHours.toInt().coerceIn(0, 23)
    val minute = ((telemetry.simTimeHours - hour) * 60).toInt().coerceIn(0, 59)
    val simTimeStr = "%02d:%02d (Tick #%d)".format(hour, minute, telemetry.tickCount)

    val aiStatusText = when {
        security.policy.aiActivityPaused -> "PAUSED BY OWNER"
        settings.offlineModeOnly || !settings.networkPermissionAllowed -> "LOCAL OFFLINE (${aiMode.label})"
        security.policy.allowCloudAi -> "ONLINE · ${aiMode.label}"
        else -> "CLOUD LOCKED · LOCAL ONLY"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Main Research Dashboard", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)

        if (!settings.welcomeCompleted) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(LabRoute.WELCOME) }
                    .testTag("dashboard_welcome_prompt_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuOpen, contentDescription = null, tint = ElectricAmber, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Workspace Initialization Checklist Ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricAmber
                        )
                        Text(
                            text = "Tap to review Research Notice, Epistemic Guardrails & confirm setup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // NPC Status & Objective Summary
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "NPC: ${telemetry.activeAction.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (security.policy.canRunSimulation) NeonEmerald else AlertCrimson
                    )
                    Text(telemetry.experimentMode.code, style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                }
                Text("Location: ${telemetry.currentLocationName}", style = MaterialTheme.typography.bodyMedium)
                Text("Objective / Thought: ${telemetry.activeThought}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Sim Time: $simTimeStr", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                Text("AI Provider: $aiStatusText", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
            }
        }

        // KPI Grid covering Memory, Decision, Inspection, Proposals, Security Events
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashTile("Memories", memories.size.toString(), CyberCyan, Modifier.weight(1f)) { onNavigate(LabRoute.MEMORY_EXPLORER) }
            DashTile("Decisions", decisions.size.toString(), NeonEmerald, Modifier.weight(1f)) { onNavigate(LabRoute.DECISION_HISTORY) }
            DashTile("Inspected", inspections.size.toString(), ElectricAmber, Modifier.weight(1f)) { onNavigate(LabRoute.SOURCE_EXPLORER) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashTile("Proposals", proposals.size.toString(), CyberCyan, Modifier.weight(1f)) { onNavigate(LabRoute.APPROVAL_CENTER) }
            DashTile("Security Evts", auditLogs.size.toString(), AlertCrimson, Modifier.weight(1f)) { onNavigate(LabRoute.SECURITY_CENTER) }
            DashTile("Awareness", "${"%.0f".format(telemetry.awarenessLevel * 100)}%", ElectricAmber, Modifier.weight(1f)) { onNavigate(LabRoute.AWARENESS_RESEARCH) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashTile("Admin Lab", "Center", CyberCyan, Modifier.weight(1f)) { onNavigate(LabRoute.ADMIN_CENTER) }
            DashTile("Exp Suite", "Trials", NeonEmerald, Modifier.weight(1f)) { onNavigate(LabRoute.CUSTOM_EXPERIMENTS) }
            DashTile("Snapshots", "World", ElectricAmber, Modifier.weight(1f)) { onNavigate(LabRoute.SNAPSHOT_MANAGER) }
        }

        // Active Permissions Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                    Text("Active Capability Permissions", style = MaterialTheme.typography.titleMedium)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { onNavigate(LabRoute.SECURITY_CENTER) }, label = {
                        Text("Cloud AI: ${if (security.policy.allowCloudAi) "ON" else "OFF"}")
                    })
                    AssistChip(onClick = { onNavigate(LabRoute.SOURCE_EXPLORER) }, label = {
                        Text("Source Inspect: ${if (security.policy.allowSourceInspection) "ON" else "OFF"}")
                    })
                    AssistChip(onClick = { onNavigate(LabRoute.CODE_MOD_LAB) }, label = {
                        Text("Sandbox Mod: ${if (security.policy.allowSandboxSelfMod) "ON" else "OFF"}")
                    })
                    AssistChip(onClick = { onNavigate(LabRoute.EMERGENCY_CENTER) }, label = {
                        Text("NPC Stopped: ${security.policy.npcStopped}")
                    })
                }
            }
        }

        // Quick Directory to All Laboratory Modules (20-Screen Suite)
        Text("All Laboratory Modules", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabRoute.entries.filter { it != LabRoute.DASHBOARD }.forEach { screen ->
                AssistChip(
                    onClick = { onNavigate(screen) },
                    leadingIcon = { Icon(screen.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(screen.shortLabel) },
                    modifier = Modifier.testTag("dash_nav_${screen.route}")
                )
            }
        }
    }
}

@Composable
private fun DashTile(
    title: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent)
        }
    }
}
