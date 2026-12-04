package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.MemoryTier
import com.example.simulation.NpcActionState
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GoalPlanSection(viewModel: LabViewModel, selectedNpcId: String) {
    val allGoals by viewModel.npcGoals.collectAsStateWithLifecycle()
    val allPlans by viewModel.npcPlans.collectAsStateWithLifecycle()
    val allSteps by viewModel.npcPlanSteps.collectAsStateWithLifecycle()

    val goals = remember(allGoals, selectedNpcId) { allGoals.filter { it.npcId == selectedNpcId } }
    val plans = remember(allPlans, selectedNpcId) { allPlans.filter { it.npcId == selectedNpcId } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Hierarchical Goal Tree ($selectedNpcId)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        if (goals.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "No goals registered yet for $selectedNpcId.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            goals.forEach { goal ->
                val statusColor = when (goal.status) {
                    "ACTIVE" -> NeonEmerald
                    "COMPLETED" -> CyberCyan
                    "BLOCKED", "FAILED", "CANCELLED" -> AlertCrimson
                    else -> ElectricAmber
                }
                val indentPadding = if (goal.parentGoalId != null) 16.dp else 0.dp
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = indentPadding)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(goal.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text(goal.status, style = MaterialTheme.typography.labelSmall, color = statusColor)
                        }
                        Text(goal.description, style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(
                            progress = { goal.priorityScore.toFloat().coerceIn(0f, 1f) },
                            color = statusColor,
                            trackColor = ObsidianVoid,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "Priority=${"%.2f".format(goal.priorityScore)} · Retries=${goal.retryCount}/${goal.maxRetries} · Deps=${goal.dependencyIdsJson}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(goal.explanation, style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                    }
                }
            }
        }

        Text("Multi-Step Plans & Replanning History", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
        if (plans.isEmpty()) {
            Text("No active plans for $selectedNpcId.", style = MaterialTheme.typography.bodyMedium)
        } else {
            plans.take(6).forEach { plan ->
                val steps = remember(allSteps, plan.id) { allSteps.filter { it.planId == plan.id } }
                val planColor = when (plan.status) {
                    "ACTIVE" -> NeonEmerald
                    "REPLANNING" -> ElectricAmber
                    "COMPLETED" -> CyberCyan
                    else -> AlertCrimson
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(plan.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("${plan.status} (Replan #${plan.replanCount})", style = MaterialTheme.typography.labelSmall, color = planColor)
                        }
                        Text(plan.validationSummary, style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                        steps.forEach { step ->
                            val stepColor = when (step.status) {
                                "COMPLETED" -> NeonEmerald
                                "ACTIVE" -> CyberCyan
                                "FAILED" -> AlertCrimson
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianVoid.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "#${step.stepIndex + 1} ${step.targetLabel} (${step.actionName})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = stepColor
                                    )
                                    Text(step.expectedOutcome, style = MaterialTheme.typography.labelSmall)
                                    step.failureReason?.let { fail ->
                                        Text("Failure: $fail", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                                    }
                                }
                                Text(step.status, style = MaterialTheme.typography.labelSmall, color = stepColor)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemoryGraphSection(viewModel: LabViewModel, selectedNpcId: String) {
    val allMemories by viewModel.memories.collectAsStateWithLifecycle()
    val allRelations by viewModel.memoryRelations.collectAsStateWithLifecycle()
    val retrievalLogs by viewModel.memoryRetrievalLogs.collectAsStateWithLifecycle()

    val npcMemories = remember(allMemories, selectedNpcId) {
        allMemories.filter { it.npcId == selectedNpcId }.take(14)
    }
    val npcRelations = remember(allRelations, selectedNpcId) {
        allRelations.filter { it.npcId == selectedNpcId }
    }
    val npcLogs = remember(retrievalLogs, selectedNpcId) {
        retrievalLogs.filter { it.npcId == selectedNpcId }.take(8)
    }
    val (validCount, anomalousCount) = remember(allMemories) {
        viewModel.verifyMemoryIntegritySummary()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Isolated Memory Graph ($selectedNpcId)", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                Text(
                    "Nodes: ${npcMemories.size} · Links: ${npcRelations.size} · Integrity Check: $validCount valid / $anomalousCount anomalous",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (anomalousCount == 0) NeonEmerald else AlertCrimson
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                .background(ObsidianVoid)
                .testTag("memory_graph_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (npcMemories.isNotEmpty()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rx = size.width * 0.36f
                    val ry = size.height * 0.34f
                    val positions = npcMemories.mapIndexed { idx, mem ->
                        val angle = (2.0 * Math.PI * idx / npcMemories.size.coerceAtLeast(1)).toFloat()
                        mem.id to Offset(cx + cos(angle) * rx, cy + sin(angle) * ry)
                    }.toMap()

                    // Draw edges
                    npcRelations.forEach { rel ->
                        val p1 = positions[rel.fromMemoryId]
                        val p2 = positions[rel.toMemoryId]
                        if (p1 != null && p2 != null) {
                            drawLine(
                                color = ElectricAmber.copy(alpha = 0.65f),
                                start = p1,
                                end = p2,
                                strokeWidth = (rel.strength.toFloat() * 4f).coerceIn(1.5f, 4.5f)
                            )
                        }
                    }

                    // Draw memory nodes color-coded by tier
                    npcMemories.forEach { mem ->
                        val pos = positions[mem.id] ?: return@forEach
                        val nodeColor = when (mem.tier) {
                            MemoryTier.REFLECTIVE.name -> ElectricAmber
                            MemoryTier.PROCEDURAL.name -> NeonEmerald
                            MemoryTier.SEMANTIC.name -> CyberCyan
                            MemoryTier.EPISODIC.name -> Color(0xFFA78BFA)
                            else -> Color(0xFF94A3B8)
                        }
                        drawCircle(color = nodeColor.copy(alpha = 0.25f), radius = 16f, center = pos)
                        drawCircle(color = nodeColor, radius = 8f, center = pos)
                    }
                }
            }
            if (npcMemories.isEmpty()) {
                Text(
                    "No memory nodes for $selectedNpcId yet.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        Text("Recent Memory Retrieval Audit (${npcLogs.size})", style = MaterialTheme.typography.titleSmall, color = ElectricAmber)
        npcLogs.forEach { log ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Query: ${log.queryText}", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                    Text(
                        "Top Similarity=${"%.3f".format(log.topSimilarityScore)} · Latency=${log.latencyMs}ms · Hits=${log.matchedMemoryIdsJson}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BehavioralHeatmapSection(viewModel: LabViewModel, selectedNpcId: String) {
    val samples by viewModel.heatmapSamples.collectAsStateWithLifecycle()
    var filterSelectedNpcOnly by remember { mutableStateOf(true) }
    var selectedActionFilter by remember { mutableStateOf<NpcActionState?>(null) }
    var windowMs by remember { mutableStateOf(0L) } // 0 = all, 60_000 = 1m, 300_000 = 5m

    val filtered = remember(samples, selectedNpcId, filterSelectedNpcOnly, selectedActionFilter, windowMs) {
        val now = System.currentTimeMillis()
        samples.filter { s ->
            val npcOk = !filterSelectedNpcOnly || s.npcId == selectedNpcId
            val actOk = selectedActionFilter == null || s.actionState == selectedActionFilter
            val timeOk = windowMs == 0L || (now - s.timestampMs) <= windowMs
            npcOk && actOk && timeOk
        }
    }

    val cellCounts = remember(filtered) {
        filtered.groupingBy { it.gridX to it.gridZ }.eachCount()
    }
    val maxDensity = (cellCounts.values.maxOrNull() ?: 1).coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("21×21 Spatial Behavioral Heatmap", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = filterSelectedNpcOnly,
                onClick = { filterSelectedNpcOnly = !filterSelectedNpcOnly },
                label = { Text(if (filterSelectedNpcOnly) "Scope: $selectedNpcId" else "Scope: All NPCs") }
            )
            listOf(0L to "All Time", 60_000L to "Last 1m", 300_000L to "Last 5m").forEach { (win, lbl) ->
                FilterChip(
                    selected = windowMs == win,
                    onClick = { windowMs = win },
                    label = { Text(lbl) }
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedActionFilter == null,
                onClick = { selectedActionFilter = null },
                label = { Text("All Actions") }
            )
            listOf(
                NpcActionState.PATROL_CHAMBER,
                NpcActionState.INVESTIGATE_BEACON,
                NpcActionState.CONSERVE_ENERGY,
                NpcActionState.REFLECT_METACOGNITION
            ).forEach { act ->
                FilterChip(
                    selected = selectedActionFilter == act,
                    onClick = { selectedActionFilter = act },
                    label = { Text(act.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                .background(ObsidianVoid)
                .testTag("behavioral_heatmap_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellW = size.width / 21f
                val cellH = size.height / 21f
                cellCounts.forEach { (coord, count) ->
                    val gx = (coord.first + 10).coerceIn(0, 20)
                    val gz = (coord.second + 10).coerceIn(0, 20)
                    val intensity = (count.toFloat() / maxDensity.toFloat()).coerceIn(0.15f, 1.0f)
                    val heatColor = when {
                        intensity > 0.72f -> AlertCrimson.copy(alpha = 0.85f)
                        intensity > 0.40f -> ElectricAmber.copy(alpha = 0.75f)
                        else -> CyberCyan.copy(alpha = 0.45f + intensity * 0.4f)
                    }
                    drawRect(
                        color = heatColor,
                        topLeft = Offset(gx * cellW, gz * cellH),
                        size = Size(cellW, cellH)
                    )
                }
            }
        }
        Text(
            "Samples plotted: ${filtered.size} · Peak cell visits: $maxDensity",
            style = MaterialTheme.typography.labelSmall,
            color = NeonEmerald
        )
    }
}
