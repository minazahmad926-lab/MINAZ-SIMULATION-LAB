package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.creation.AssetCategory
import com.example.creation.DiffLineKind
import com.example.creation.DiffUtility
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreativeDesignLabSection(viewModel: LabViewModel, selectedNpcId: String) {
    val personalities by viewModel.npcPersonalities.collectAsStateWithLifecycle()
    val assets by viewModel.generatedAssets.collectAsStateWithLifecycle()
    val tasks by viewModel.constructionTasks.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()

    val profile = remember(personalities, selectedNpcId) { personalities.firstOrNull { it.npcId == selectedNpcId } }
    val activeTasks = remember(tasks) { tasks.filter { it.status == "IN_PROGRESS" } }
    var designObjective by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Personality Profile & Autonomous Traits
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Personality & Design Profile ($selectedNpcId)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Text(profile?.archetype ?: "Initializing...", style = MaterialTheme.typography.labelMedium, color = NeonEmerald)
                }
                if (profile != null) {
                    Text(
                        "Goals Completed=${profile.completedGoalCount} · Failed=${profile.failedGoalCount} · Stagnation=${profile.stagnationCounter}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                    Text(
                        "Curiosity=${"%.2f".format(profile.curiosity)} · Creativity=${"%.2f".format(profile.creativity)} · Caution=${"%.2f".format(profile.caution)} · Coop=${"%.2f".format(profile.cooperativeness)} · Analytical=${"%.2f".format(profile.analyticalBias)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        "Home=${profile.homeAssetId ?: "None yet"} · Vehicle=${profile.drivingVehicleId ?: "None"} · Settlement=${profile.settlementId ?: "Unaligned"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                }
            }
        }

        // Creative 3D Fabrication Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Procedural 3D Creation Engine", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                OutlinedTextField(
                    value = designObjective,
                    onValueChange = { designObjective = it },
                    label = { Text("Custom architectural / mechanical objective (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("creative_objective_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.fabricateAsset(selectedNpcId, AssetCategory.HOUSE, designObjective) },
                        enabled = security.policy.canCreateWorldAssets,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier.height(48.dp).testTag("build_house_button")
                    ) {
                        Icon(Icons.Default.HomeWork, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Build House")
                    }
                    Button(
                        onClick = { viewModel.fabricateAsset(selectedNpcId, AssetCategory.VEHICLE, designObjective) },
                        enabled = security.policy.canCreateWorldAssets,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                        modifier = Modifier.height(48.dp).testTag("build_vehicle_button")
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Build Vehicle")
                    }
                    OutlinedButton(
                        onClick = { viewModel.fabricateAsset(selectedNpcId, AssetCategory.MACHINE, designObjective) },
                        enabled = security.policy.canCreateWorldAssets,
                        modifier = Modifier.height(48.dp).testTag("build_machine_button")
                    ) {
                        Icon(Icons.Default.PrecisionManufacturing, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Solar Machine")
                    }
                    OutlinedButton(
                        onClick = { viewModel.fabricateAsset(selectedNpcId, AssetCategory.TOOL, designObjective) },
                        enabled = security.policy.canCreateWorldAssets,
                        modifier = Modifier.height(48.dp).testTag("build_tool_button")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Survey Tool")
                    }
                }
                if (!security.policy.canCreateWorldAssets) {
                    Text(
                        "Autonomous world creation disabled by Owner Security Switch.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AlertCrimson
                    )
                }
            }
        }

        // Active Construction Sites
        if (activeTasks.isNotEmpty()) {
            Text("Active Staged Construction (${activeTasks.size})", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
            activeTasks.forEach { task ->
                val pct = (task.workCompleted / task.workRequired.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${task.stageLabel} · Lead=${task.leadNpcId}", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                            Text("${(pct * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                        }
                        LinearProgressIndicator(
                            progress = { pct },
                            color = ElectricAmber,
                            trackColor = ObsidianVoid,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text("Cost: ${task.resourceCostSummary} · Helpers: ${task.helperNpcIdsJson}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Generated Houses, Vehicles, Tools & Machines Registry
        Text("Generated 3D World Assets (${assets.size})", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
        if (assets.isEmpty()) {
            Text(
                "No generated 3D assets yet. Trigger a creation above or let autonomous agents build once resources accumulate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            assets.forEach { asset ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("asset_card_${asset.id}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${asset.title} (v${asset.version})", style = MaterialTheme.typography.titleSmall, color = CyberCyan, modifier = Modifier.weight(1f))
                            Text(
                                text = "${asset.assetType} · ${asset.status}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (asset.status == "ACTIVE") NeonEmerald else ElectricAmber
                            )
                        }
                        Text(asset.designConcept, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Pos=(${"%.1f".format(asset.posX)}, ${"%.1f".format(asset.posZ)}) · Mass=${asset.massKg.toInt()}kg · Structural=${asset.structuralValid} · CollisionClear=${asset.collisionValid}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            "Novelty=${"%.2f".format(asset.noveltyScore)} · Integrity=${"%.2f".format(asset.integrityScore)} · Efficiency=${"%.2f".format(asset.efficiencyScore)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonEmerald
                        )
                        if (asset.isVehicle) {
                            Text(
                                "Vehicle: Speed=${"%.2f".format(asset.vehicleSpeed)}/${"%.2f".format(asset.vehicleMaxSpeed)}m/s · Fuel=${"%.0f".format(asset.vehicleFuel * 100)}% · Wear=${"%.0f".format(asset.vehicleWear * 100)}% · Driver=${asset.driverNpcId ?: "Parked"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricAmber
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (asset.isVehicle && asset.status == "ACTIVE") {
                                OutlinedButton(
                                    onClick = { viewModel.toggleVehicleDriver(asset.id, selectedNpcId) },
                                    modifier = Modifier.height(48.dp).testTag("drive_vehicle_${asset.id}")
                                ) {
                                    Text(if (asset.driverNpcId == selectedNpcId) "Park" else "Drive ($selectedNpcId)")
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.repairAsset(asset.id, selectedNpcId) },
                                modifier = Modifier.height(48.dp).testTag("repair_asset_${asset.id}")
                            ) {
                                Text("Repair/Refuel")
                            }
                            OutlinedButton(
                                onClick = { viewModel.redesignAsset(asset.id) },
                                enabled = security.policy.canCreateWorldAssets,
                                modifier = Modifier.height(48.dp).testTag("redesign_asset_${asset.id}")
                            ) {
                                Text("Redesign v${asset.version + 1}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SelfDevAndDiffReviewSection(viewModel: LabViewModel, selectedNpcId: String) {
    val codeProposals by viewModel.codeProposals.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()

    var objectiveInput by remember { mutableStateOf("") }
    var useSideBySideDiff by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sandboxed Software Self-Development", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                Text(
                    "NPC generates new GDScript modules inside isolated sandboxes, runs static AST/security firewall + 4 behavioral tests, and produces a live diff for Owner HMAC promotion.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = objectiveInput,
                    onValueChange = { objectiveInput = it },
                    label = { Text("Capability gap or optimization objective (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("self_dev_objective_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.runSelfDevSandboxCycle(selectedNpcId, objectiveInput) },
                        enabled = security.policy.canGenerateSandboxCode,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("run_self_dev_button")
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate & Test Module")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = useSideBySideDiff,
                        onClick = { useSideBySideDiff = true },
                        label = { Text("Side-by-Side Diff") },
                        modifier = Modifier.testTag("diff_mode_side_by_side")
                    )
                    FilterChip(
                        selected = !useSideBySideDiff,
                        onClick = { useSideBySideDiff = false },
                        label = { Text("Unified Diff") },
                        modifier = Modifier.testTag("diff_mode_unified")
                    )
                }
            }
        }

        if (codeProposals.isEmpty()) {
            Text(
                "No self-developed code modules yet. Run 'Generate & Test Module' above or enable MODE D.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            codeProposals.forEach { prop ->
                val statusColor = when (prop.status) {
                    "APPROVED" -> NeonEmerald
                    "PENDING_OWNER" -> ElectricAmber
                    else -> AlertCrimson
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("code_proposal_${prop.id}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prop.capabilityGap, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                                Text("${prop.targetFilePath} · ${prop.artifactType} · Author=${prop.authorNpcId}", style = MaterialTheme.typography.labelSmall)
                            }
                            Text(prop.status, style = MaterialTheme.typography.labelMedium, color = statusColor)
                        }
                        Text(prop.designSpec, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "StaticCheck=${prop.staticAnalysisPassed} · Tests=${prop.testPassedCount}/${prop.testTotalCount} · Benchmark=${"%.2f".format(prop.baselineScore)}->${"%.2f".format(prop.candidateScore)} (${"%+.2f".format(prop.performanceDelta)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (prop.staticAnalysisPassed && prop.testPassedCount == prop.testTotalCount) NeonEmerald else AlertCrimson
                        )
                        Text(prop.testReport, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        // Diff Renderer (Side-by-Side or Unified)
                        if (useSideBySideDiff) {
                            val rows = remember(prop.originalContent, prop.proposedContent) {
                                DiffUtility.sideBySideDiff(prop.originalContent, prop.proposedContent).take(45)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianVoid)
                                    .padding(8.dp)
                                    .horizontalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                rows.forEach { row ->
                                    val bg = when (row.kind) {
                                        DiffLineKind.ADDED -> NeonEmerald.copy(alpha = 0.14f)
                                        DiffLineKind.REMOVED -> AlertCrimson.copy(alpha = 0.16f)
                                        DiffLineKind.MODIFIED -> ElectricAmber.copy(alpha = 0.14f)
                                        DiffLineKind.EQUAL -> Color.Transparent
                                    }
                                    Row(
                                        modifier = Modifier.background(bg).padding(horizontal = 4.dp, vertical = 1.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "${row.leftLineNum?.toString()?.padStart(3) ?: "   "} | ${row.leftText.take(36).padEnd(36)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = if (row.kind == DiffLineKind.REMOVED || row.kind == DiffLineKind.MODIFIED) AlertCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${row.rightLineNum?.toString()?.padStart(3) ?: "   "} | ${row.rightText.take(44)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = if (row.kind == DiffLineKind.ADDED || row.kind == DiffLineKind.MODIFIED) NeonEmerald else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = prop.unifiedDiff.take(2400),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ObsidianVoid)
                                    .padding(10.dp)
                                    .horizontalScroll(rememberScrollState())
                            )
                        }

                        prop.ownerSignature?.let { sig ->
                            Text("Owner HMAC Signature: ${sig.take(32)}...", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (prop.status == "PENDING_OWNER") {
                                Button(
                                    onClick = { viewModel.approveCodeArtifact(prop.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("approve_code_${prop.id}")
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Approve & Promote")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.rejectCodeArtifact(prop.id, "Declined in Owner Diff Review") },
                                    modifier = Modifier.height(48.dp).testTag("reject_code_${prop.id}")
                                ) {
                                    Text("Reject")
                                }
                            } else if (prop.status == "APPROVED") {
                                OutlinedButton(
                                    onClick = { viewModel.rollbackCodeArtifact(prop.id, "Owner manual rollback") },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("rollback_code_${prop.id}")
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = AlertCrimson)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Rollback Promoted Module")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CivilizationEconomySection(viewModel: LabViewModel, selectedNpcId: String) {
    val inventories by viewModel.resourceInventories.collectAsStateWithLifecycle()
    val transactions by viewModel.economicTransactions.collectAsStateWithLifecycle()
    val settlements by viewModel.settlements.collectAsStateWithLifecycle()
    val agents by viewModel.agentProfiles.collectAsStateWithLifecycle()

    var settlementName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Civilization Actions ($selectedNpcId)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                OutlinedTextField(
                    value = settlementName,
                    onValueChange = { settlementName = it },
                    label = { Text("Settlement Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settlement_name_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.harvestResourcesForNpc(selectedNpcId) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier.height(48.dp).testTag("harvest_resources_button")
                    ) {
                        Text("Harvest Sector")
                    }
                    Button(
                        onClick = { viewModel.foundSettlementForNpc(selectedNpcId, settlementName) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                        modifier = Modifier.height(48.dp).testTag("found_settlement_button")
                    ) {
                        Text("Found / Sync Settlement")
                    }
                    val peerId = agents.firstOrNull { it.id != selectedNpcId }?.id
                    if (peerId != null) {
                        OutlinedButton(
                            onClick = { viewModel.executeNpcTrade(selectedNpcId, peerId, "ALLOY", 4.0, 2.0) },
                            modifier = Modifier.height(48.dp).testTag("trade_alloy_button")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Trade 4 Alloy -> $peerId")
                        }
                    }
                }
            }
        }

        // Settlements
        Text("Active Settlements (${settlements.size})", style = MaterialTheme.typography.titleSmall, color = NeonEmerald)
        settlements.forEach { stl ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stl.name, style = MaterialTheme.typography.titleSmall, color = NeonEmerald)
                        Text("Prosperity=${"%.0f".format(stl.prosperityScore * 100)}%", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    }
                    Text("Founder=${stl.founderNpcId} · Governance=${stl.governanceType} · Center=(${"%.1f".format(stl.centerX)}, ${"%.1f".format(stl.centerZ)})", style = MaterialTheme.typography.labelSmall)
                    Text("Members: ${stl.memberNpcIdsJson} · SharedAssets: ${stl.sharedAssetIdsJson}", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                }
            }
        }

        // Resource Inventories
        Text("Resource Inventories (${inventories.size})", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
        inventories.forEach { inv ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${inv.holderType}: ${inv.holderId}", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                        Text("${"%.1f".format(inv.credits)} cr", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                    }
                    Text(
                        "Alloy=${"%.1f".format(inv.alloyUnits)} · Timber=${"%.1f".format(inv.timberUnits)} · Crystal=${"%.1f".format(inv.crystalUnits)} · Cells=${"%.1f".format(inv.energyCells)} · Shards=${"%.1f".format(inv.dataShards)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Economic Transactions Ledger
        Text("Audited Economic Ledger (${transactions.size})", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
        transactions.take(20).forEach { tx ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${tx.txType} · ${tx.resourceType}", style = MaterialTheme.typography.labelMedium, color = NeonEmerald)
                        Text("${tx.fromHolderId} -> ${tx.toHolderId}", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    }
                    Text(tx.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
