package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Approval
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Verified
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
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodeModificationLabScreen(viewModel: LabViewModel) {
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val config by viewModel.primaryConfig.collectAsStateWithLifecycle()
    val sandboxReport by viewModel.lastSandboxReport.collectAsStateWithLifecycle()
    val proposals by viewModel.proposals.collectAsStateWithLifecycle()

    var goalInput by remember { mutableStateOf("") }
    var adaptationHint by remember { mutableStateOf("") }
    var secRuleInput by remember { mutableStateOf("") }
    var secJustifyInput by remember { mutableStateOf("") }
    var targetModule by remember { mutableStateOf("NpcBodyMorphology.json") }
    var speedSlider by remember(config.patrolSpeed) { mutableFloatStateOf(config.patrolSpeed) }
    var sensorSlider by remember(config.sensorRange) { mutableFloatStateOf(config.sensorRange) }
    var curiositySlider by remember(config.curiosityWeight) { mutableFloatStateOf(config.curiosityWeight) }
    var customRule by remember(config.behaviorRuleCode) { mutableStateOf(config.behaviorRuleCode) }

    val modules = listOf(
        "NpcBodyMorphology.json",
        "npc_agent.gd",
        "sandbox_evaluator.gd",
        "NpcBehaviorConfig.json",
        "security_policy_request.json",
        "OwnerSecurityController.kt",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Code Modification Laboratory", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
        Text(
            text = "12-Step Pipeline: Safe Owner-controlled files auto-adapt with instant rollback; Security-scoped changes always require explicit Owner permission.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Mode 0: Autonomous Self-Adaptation & Safe File Sync
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mode 0: Autonomous Self-Adaptation", style = MaterialTheme.typography.titleMedium, color = NeonEmerald)
                    Text(
                        text = if (security.policy.allowNpcSafeAutoUpdate) "AUTO-APPLY ACTIVE" else "QUEUE ONLY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (security.policy.allowNpcSafeAutoUpdate) NeonEmerald else ElectricAmber
                    )
                }
                Text(
                    text = "Active Chassis: ${config.morphology.chassis.label} · ${config.morphology.locomotionStyle.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
                Text(
                    text = "Owner-controlled live files: NpcBodyMorphology.json, NpcBehaviorConfig.json, npc_agent.gd, sandbox_evaluator.gd",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = adaptationHint,
                    onValueChange = { adaptationHint = it },
                    label = { Text("Adaptation hint (e.g., Agile Scout for storm, Hover Frame)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("self_adapt_hint_input")
                )
                Button(
                    onClick = { viewModel.triggerAutonomousSelfAdaptation(adaptationHint) },
                    enabled = security.policy.canRunSimulation && security.policy.allowSandboxSelfMod,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_adapt_body_gait_button")
                ) {
                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Auto-Adapt Body & Gait")
                }
            }
        }

        // Security Permission Request (Owner Required)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Security Permission Request (Owner Required)", style = MaterialTheme.typography.titleMedium, color = AlertCrimson)
                Text(
                    text = "Any security, permission, firewall, or boundary modification is held until Owner signs in Approval Center.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = secRuleInput,
                    onValueChange = { secRuleInput = it },
                    label = { Text("Requested security / boundary rule change") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("security_request_rule_input")
                )
                OutlinedTextField(
                    value = secJustifyInput,
                    onValueChange = { secJustifyInput = it },
                    label = { Text("Operational justification for Owner review") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("security_request_justification_input")
                )
                OutlinedButton(
                    onClick = {
                        viewModel.submitSecurityPermissionRequest(secRuleInput, secJustifyInput)
                        secRuleInput = ""
                        secJustifyInput = ""
                    },
                    enabled = secRuleInput.isNotBlank() && security.policy.canRunSimulation,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_security_permission_request_button")
                ) {
                    Icon(Icons.Default.Approval, contentDescription = null, tint = ElectricAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Request Owner Permission")
                }
            }
        }

        // Autonomous AI Sandbox Synthesis
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Mode 1: Autonomous Sandbox Synthesis", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it },
                    label = { Text("Optimization objective (e.g., faster beacon scan)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sandbox_goal_input")
                )
                Button(
                    onClick = { viewModel.runAutonomousSandbox(goalInput) },
                    enabled = security.policy.canRunSimulation && security.policy.allowSandboxSelfMod,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_sandbox_button")
                ) {
                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Run Autonomous Sandbox Experiment")
                }
            }
        }

        // Custom Candidate Editor (with Firewall Gate)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mode 2: Candidate Parameter & Rule Editor", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    modules.forEach { mod ->
                        FilterChip(
                            selected = targetModule == mod,
                            onClick = { targetModule = mod },
                            label = { Text(mod, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Patrol Speed: ${"%.2f".format(speedSlider)} m/s", style = MaterialTheme.typography.labelSmall)
                Slider(value = speedSlider, onValueChange = { speedSlider = it }, valueRange = 0.6f..4.5f)
                Text("Sensor Range: ${"%.1f".format(sensorSlider)} m", style = MaterialTheme.typography.labelSmall)
                Slider(value = sensorSlider, onValueChange = { sensorSlider = it }, valueRange = 2.0f..12.0f)
                Text("Curiosity Weight: ${"%.2f".format(curiositySlider)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = curiositySlider, onValueChange = { curiositySlider = it }, valueRange = 0.05f..0.95f)
                OutlinedTextField(
                    value = customRule,
                    onValueChange = { customRule = it },
                    label = { Text("Restricted behaviorRuleCode") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("custom_rule_editor")
                )
                Button(
                    onClick = {
                        viewModel.submitCustomSandboxCandidate(
                            targetModule = targetModule,
                            patrolSpeed = speedSlider,
                            sensorRange = sensorSlider,
                            curiosityWeight = curiositySlider,
                            behaviorRuleCode = customRule,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_custom_candidate_button")
                ) {
                    Text("Validate & Queue Custom Candidate")
                }
            }
        }

        sandboxReport?.let { report ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Benchmark ${report.runId}", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                if (report.firewallPassed) Icons.Default.Verified else Icons.Default.GppBad,
                                contentDescription = null,
                                tint = if (report.firewallPassed) NeonEmerald else AlertCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (report.firewallPassed) "FIREWALL CLEARED" else "BLOCKED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (report.firewallPassed) NeonEmerald else AlertCrimson
                            )
                        }
                    }
                    Text(report.summary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Ticks=${report.ticksExecuted} · Baseline=${"%.2f".format(report.baselineFitness)} -> Candidate=${"%.2f".format(report.candidateFitness)} · Collisions=${report.collisionCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                    Text(
                        text = report.diffPayload,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianVoid, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    )
                }
            }
        }

        val sandboxTestedProposals = proposals.filter { it.status == "SANDBOX_TESTED" && it.firewallPassed }
        if (sandboxTestedProposals.isNotEmpty()) {
            Text("Ready to Queue for Owner Approval", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
            sandboxTestedProposals.take(5).forEach { prop ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(prop.targetModule, style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                            Text(prop.summary, style = MaterialTheme.typography.bodyMedium)
                            Text("Fitness: ${"%.2f".format(prop.sandboxFitness)}", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.queueForOwnerApproval(prop.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                            modifier = Modifier.height(48.dp).testTag("queue_proposal_${prop.id}")
                        ) {
                            Icon(Icons.Default.Approval, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Queue")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModificationApprovalScreen(viewModel: LabViewModel) {
    val proposals by viewModel.proposals.collectAsStateWithLifecycle()
    val pending = proposals.filter { it.status == "PENDING_OWNER" }
    val history = proposals.filter { it.status != "PENDING_OWNER" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Modification Approval Center", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
            Text(
                text = "Human Owner holds final authority. Approving applies AndroidKeyStore HMAC signature, promotes Primary Simulation, and saves a rollback snapshot.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Text("Pending Owner Decisions (${pending.size})", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
        }

        if (pending.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No pending proposals awaiting signature. Queue a sandbox-tested candidate in the Code Modification Laboratory.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(pending, key = { it.id }) { prop ->
                val isSecurityReq = prop.mode == "SECURITY_PERMISSION_REQUEST"
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isSecurityReq) {
                            Text(
                                text = "OWNER PERMISSION REQUIRED · SECURITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertCrimson
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(prop.targetModule, style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                            Text(
                                text = if (isSecurityReq) "SECURITY GATE" else "Fitness ${"%.2f".format(prop.sandboxFitness)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSecurityReq) AlertCrimson else NeonEmerald
                            )
                        }
                        Text(prop.summary, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = prop.diffPayload,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianVoid, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { viewModel.approveProposal(prop.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("approve_proposal_${prop.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Approve & Sign")
                            }
                            OutlinedButton(
                                onClick = { viewModel.rejectProposal(prop.id) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("reject_proposal_${prop.id}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reject")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Proposal Lifecycle Ledger (${history.size})", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        }

        items(history.take(15), key = { it.id }) { prop ->
            val color = when {
                !prop.firewallPassed || prop.status == "REJECTED" || prop.status == "BLOCKED_BY_FIREWALL" -> AlertCrimson
                prop.status == "APPROVED" -> NeonEmerald
                prop.status == "AUTO_APPLIED_UNDER_OWNER_CONTROL" -> CyberCyan
                else -> ElectricAmber
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(prop.targetModule, style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                        Text(if (!prop.firewallPassed) "FIREWALL BLOCKED" else prop.status, style = MaterialTheme.typography.labelSmall, color = color)
                    }
                    Text(prop.summary, style = MaterialTheme.typography.bodySmall)
                    prop.ownerSignature?.let { sig ->
                        Text("Owner HMAC Sig: ${sig.take(24)}...", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                    }
                }
            }
        }
    }
}
