package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

enum class AdminSubTab(val label: String) {
    LIVE_MONITOR("Live Monitor"),
    CREATIVE_DESIGN("Creative 3D Lab"),
    SELF_DEV_CODE("Self-Dev & Diff"),
    CIVILIZATION("Civilization & Economy"),
    REASONING_INTENTIONS("Reasoning & Intentions"),
    GOALS_PLANS("Goal Tree & Plans"),
    MEMORY_GRAPH("Memory Graph"),
    HEATMAP("Heatmap"),
    COMPARE_NPCS("Compare NPCs"),
    INTERVENTIONS("Intervention & Audit"),
}

@Composable
fun AdminIntelligenceCenterScreen(viewModel: LabViewModel) {
    val agents by viewModel.agentProfiles.collectAsStateWithLifecycle()
    val selectedNpcId by viewModel.selectedNpcId.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(AdminSubTab.LIVE_MONITOR) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Admin Intelligence Center", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                Text(
                    "Research diagnostics observe computational utility scores, state parameters, and plans. Outputs represent bounded software behavior, never biological consciousness.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // NPC Selector Strip (pinned)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            agents.forEach { npc ->
                FilterChip(
                    selected = selectedNpcId == npc.id,
                    onClick = { viewModel.selectNpc(npc.id) },
                    label = {
                        Text(
                            text = if (npc.frozen) "${npc.id} (FROZEN)" else "${npc.id} · ${npc.name.take(14)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.testTag("select_npc_${npc.id}")
                )
            }
        }

        // Sub-Tab Navigation (pinned)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdminSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                AdminSubTab.LIVE_MONITOR -> LiveNpcMonitorSection(viewModel, selectedNpcId)
                AdminSubTab.CREATIVE_DESIGN -> CreativeDesignLabSection(viewModel, selectedNpcId)
                AdminSubTab.SELF_DEV_CODE -> SelfDevAndDiffReviewSection(viewModel, selectedNpcId)
                AdminSubTab.CIVILIZATION -> CivilizationEconomySection(viewModel, selectedNpcId)
                AdminSubTab.REASONING_INTENTIONS -> ReasoningAndIntentionsSection(viewModel, selectedNpcId)
                AdminSubTab.GOALS_PLANS -> GoalPlanSection(viewModel, selectedNpcId)
                AdminSubTab.MEMORY_GRAPH -> MemoryGraphSection(viewModel, selectedNpcId)
                AdminSubTab.HEATMAP -> BehavioralHeatmapSection(viewModel, selectedNpcId)
                AdminSubTab.COMPARE_NPCS -> MultiNpcComparisonSection(viewModel)
                AdminSubTab.INTERVENTIONS -> AdminInterventionAndAuditSection(viewModel, selectedNpcId)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveNpcMonitorSection(viewModel: LabViewModel, selectedNpcId: String) {
    val agents by viewModel.agentProfiles.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val perceptions by viewModel.npcPerceptions.collectAsStateWithLifecycle()
    val actionResults by viewModel.actionResults.collectAsStateWithLifecycle()
    val personalities by viewModel.npcPersonalities.collectAsStateWithLifecycle()

    val agent = agents.firstOrNull { it.id == selectedNpcId }
    val personality = remember(personalities, selectedNpcId) {
        personalities.firstOrNull { it.npcId == selectedNpcId }
    }
    val latestPerception = remember(perceptions, selectedNpcId) {
        perceptions.firstOrNull { it.npcId == selectedNpcId }
    }
    val recentOutcomes = remember(actionResults, selectedNpcId) {
        actionResults.filter { it.npcId == selectedNpcId }.take(5)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(agent?.name ?: selectedNpcId, style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Text(
                        text = if (agent?.frozen == true) "FROZEN" else (agent?.behaviorMode ?: "AUTONOMOUS"),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (agent?.frozen == true) AlertCrimson else NeonEmerald
                    )
                }
                if (agent != null) {
                    Text(
                        "Position=(${"%.2f".format(agent.posX)}, ${"%.2f".format(agent.posZ)}) · Action=${agent.activeAction}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Zone=${telemetry.activeZoneName} · Weather=${telemetry.weatherType.label} (${"%.1f".format(telemetry.ambientTempC)}°C)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                    personality?.let { p ->
                        Text(
                            "Archetype=${p.archetype} · Home=${p.homeAssetId ?: "None"} · Vehicle=${p.drivingVehicleId ?: "On Foot"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                    }
                    Text("Computational Thought: ${agent.activeThought}", style = MaterialTheme.typography.bodySmall)
                    Text("Active Hypothesis: ${agent.activeHypothesis}", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                }
            }
        }

        if (agent != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Internal Computational State Model", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
                    StateProgressBar("Energy Reserve", agent.energy.toFloat(), NeonEmerald)
                    StateProgressBar("Awareness Index", agent.awarenessLevel.toFloat(), CyberCyan)
                    StateProgressBar("Uncertainty Estimate", agent.uncertaintyEstimate.toFloat(), ElectricAmber)
                    StateProgressBar("Stress Level", agent.stressLevel.toFloat(), AlertCrimson)
                    StateProgressBar("Cognitive Load", agent.cognitiveLoad.toFloat(), CyberCyan)
                    Text(
                        "Emotional Valence Score (bounded computational metric): ${"%.2f".format(agent.emotionalValence)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sensory Perception & Visibility Horizon", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                if (latestPerception != null) {
                    Text(
                        "Zone=${latestPerception.zoneName} · Visibility=${"%.1f".format(latestPerception.visibilityRange)}m · Unexplored Zones=${latestPerception.unknownZonesCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                    Text("Perceived Entities: ${latestPerception.perceivedEntitiesJson}", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        "Live visibility=${"%.1f".format(telemetry.visibilityRangeMeters)}m · Clearance=${"%.2f".format(telemetry.raycastClearance)}m",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    viewModel.labEngine.worldZones.forEach { z ->
                        FilterChip(
                            selected = telemetry.activeZoneName.startsWith(z.name),
                            onClick = {},
                            label = { Text(z.name.take(18), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        Text("Recent Action Execution Outcomes (${recentOutcomes.size})", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
        recentOutcomes.forEach { res ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(res.actionName, style = MaterialTheme.typography.labelMedium, color = if (res.succeeded) NeonEmerald else AlertCrimson)
                        Text("Reward=${"%.2f".format(res.rewardDelta)}", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    }
                    Text(res.outcomeDetail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ReasoningAndIntentionsSection(viewModel: LabViewModel, selectedNpcId: String) {
    val explainability by viewModel.lastExplainability.collectAsStateWithLifecycle()
    val allCandidates by viewModel.candidateEvaluations.collectAsStateWithLifecycle()
    val allIntentions by viewModel.npcIntentions.collectAsStateWithLifecycle()

    val candidates = remember(allCandidates, selectedNpcId) {
        allCandidates.filter { it.npcId == selectedNpcId }.take(12)
    }
    val intentions = remember(allIntentions, selectedNpcId) {
        allIntentions.filter { it.npcId == selectedNpcId }.take(10)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Structured Decision Explainability ($selectedNpcId)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                if (explainability != null && selectedNpcId == "npc_01") {
                    Text(explainability!!.evidenceSummary, style = MaterialTheme.typography.bodySmall, color = NeonEmerald)
                    Text(explainability!!.primaryFactorSummary, style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                    Text(
                        "Calibrated Confidence=${"%.0f".format(explainability!!.calibratedConfidence * 100)}% · Uncertainty=${"%.0f".format(explainability!!.calibratedUncertainty * 100)}%",
                        style = MaterialTheme.typography.labelSmall
                    )
                } else {
                    Text(
                        "Structured candidate utility evaluations & memory references logged cleanly without raw unvalidated chain-of-thought.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Text("Candidate Action Score Breakdown (${candidates.size})", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
        candidates.forEach { cand ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (cand.selected) "SELECTED: ${cand.actionName}" else cand.actionName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (cand.selected) NeonEmerald else CyberCyan
                        )
                        Text("Score=${"%.2f".format(cand.utilityScore)}", style = MaterialTheme.typography.labelSmall)
                    }
                    LinearProgressIndicator(
                        progress = { cand.utilityScore.toFloat().coerceIn(0f, 1f) },
                        color = if (cand.selected) NeonEmerald else CyberCyan,
                        trackColor = ObsidianVoid,
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                    )
                    cand.rejectionReason?.let { rej ->
                        Text("Rejected: $rej", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                    }
                    Text("Evidence: ${cand.evidenceSummary} · Refs: ${cand.memoryRefsJson}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Text("Intention Monitor Timeline (${intentions.size})", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
        intentions.forEach { intent ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${intent.intendedAction} → ${intent.targetLabel}", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                        Text(intent.status, style = MaterialTheme.typography.labelSmall, color = if (intent.status == "ACTIVE") NeonEmerald else CyberCyan)
                    }
                    Text("Expected: ${intent.expectedOutcome}", style = MaterialTheme.typography.bodySmall)
                    Text("Priority=${"%.2f".format(intent.priority)} · Confidence=${"%.0f".format(intent.confidence * 100)}%", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun StateProgressBar(label: String, progress: Float, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text("${"%.0f".format(progress.coerceIn(0f, 1f) * 100)}%", style = MaterialTheme.typography.labelSmall, color = color)
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = color,
            trackColor = ObsidianVoid,
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
        )
    }
}
