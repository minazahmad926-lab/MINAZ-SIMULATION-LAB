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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.simulation.ExperimentMode
import com.example.simulation.WeatherType
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomExperimentsScreen(viewModel: LabViewModel) {
    val definitions by viewModel.experimentDefinitions.collectAsStateWithLifecycle()
    val report by viewModel.lastComparisonReport.collectAsStateWithLifecycle()
    val learningRecords by viewModel.learningRecords.collectAsStateWithLifecycle()
    val aiLogs by viewModel.aiResponseLogs.collectAsStateWithLifecycle()
    val selectedNpcId by viewModel.selectedNpcId.collectAsStateWithLifecycle()

    var expName by remember { mutableStateOf("Storm Visibility Calibration") }
    var expHypothesis by remember { mutableStateOf("Magnetic storm degrades sensor range and increases epistemic uncertainty.") }
    var selectedMode by remember { mutableStateOf(ExperimentMode.MODE_C_SOURCE_AWARE) }
    var selectedWeather by remember { mutableStateOf(WeatherType.MAGNETIC_STORM) }
    var speedMultiplier by remember { mutableFloatStateOf(2.0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Custom Experiment Suite & Analytics", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)

        // Create Custom Experiment Form
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create Custom Experiment Definition", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                OutlinedTextField(
                    value = expName,
                    onValueChange = { expName = it },
                    label = { Text("Experiment Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_exp_name_input")
                )
                OutlinedTextField(
                    value = expHypothesis,
                    onValueChange = { expHypothesis = it },
                    label = { Text("Falsifiable Hypothesis") },
                    modifier = Modifier.fillMaxWidth().testTag("custom_exp_hypothesis_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExperimentMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.code, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeatherType.entries.forEach { w ->
                        FilterChip(
                            selected = selectedWeather == w,
                            onClick = { selectedWeather = w },
                            label = { Text(w.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Trial Speed Multiplier: ${"%.1f".format(speedMultiplier)}x", style = MaterialTheme.typography.labelSmall)
                Slider(value = speedMultiplier, onValueChange = { speedMultiplier = it }, valueRange = 0.5f..4.0f)
                Button(
                    onClick = {
                        viewModel.createCustomExperiment(
                            name = expName.ifBlank { "Custom Experiment" },
                            hypothesis = expHypothesis.ifBlank { "Hypothesis under evaluation" },
                            mode = selectedMode,
                            targetNpcId = selectedNpcId,
                            weather = selectedWeather,
                            speedMultiplier = speedMultiplier,
                            tickLimit = 30
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_custom_exp_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Custom Experiment")
                }
            }
        }

        // Statistical Comparison Result
        report?.let { rep ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Baseline vs Candidate Statistical Report: ${rep.experimentName}", style = MaterialTheme.typography.titleSmall, color = NeonEmerald)
                    Text(
                        "Baseline (n=${rep.baselineStats.sampleCount}): mean=${"%.3f".format(rep.baselineStats.mean)}, stdDev=${"%.3f".format(rep.baselineStats.stdDev)}, 95% CI=[${"%.3f".format(rep.baselineStats.ci95Low)}, ${"%.3f".format(rep.baselineStats.ci95High)}]",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        "Candidate (n=${rep.candidateStats.sampleCount}): mean=${"%.3f".format(rep.candidateStats.mean)}, stdDev=${"%.3f".format(rep.candidateStats.stdDev)}, 95% CI=[${"%.3f".format(rep.candidateStats.ci95Low)}, ${"%.3f".format(rep.candidateStats.ci95High)}]",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                    Text(
                        "Delta Mean=${"%.3f".format(rep.deltaMean)} (${if (rep.improved) "IMPROVED" else "DEGRADED"})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (rep.improved) NeonEmerald else AlertCrimson
                    )
                }
            }
        }

        // Saved Definitions List
        Text("Saved Experiment Definitions (${definitions.size})", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        definitions.forEach { def ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${def.name} (v${def.version})", style = MaterialTheme.typography.titleSmall)
                            Text("${def.mode} · ${def.weatherOverride} · ${def.targetNpcId}", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                        }
                        Row {
                            IconButton(onClick = { viewModel.cloneCustomExperiment(def) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Clone experiment", tint = CyberCyan)
                            }
                            IconButton(onClick = { viewModel.toggleCustomExperimentPaused(def) }) {
                                Icon(
                                    if (def.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (def.paused) "Resume experiment" else "Pause experiment",
                                    tint = ElectricAmber
                                )
                            }
                            IconButton(onClick = { viewModel.deleteCustomExperiment(def.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete experiment", tint = AlertCrimson)
                            }
                        }
                    }
                    Text(def.hypothesis, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { viewModel.runCustomExperimentComparison(def) },
                        enabled = !def.paused,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(if (def.paused) "Paused — Resume to Run Trial" else "Run Baseline vs Candidate Trial")
                    }
                }
            }
        }

        // Bounded Learning & AI Performance Monitor
        Text("Bounded Learning & Adaptation Log (${learningRecords.size})", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
        learningRecords.take(8).forEach { rec ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${rec.npcId} · ${rec.actionName}", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                        Text(
                            if (rec.ownerApproved) "APPROVED PRIMARY" else "SANDBOX ONLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (rec.ownerApproved) NeonEmerald else ElectricAmber
                        )
                    }
                    Text(rec.strategyNote, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Reward=${"%.2f".format(rec.rewardScore)} · Utility ${"%.2f".format(rec.utilityBefore)} → ${"%.2f".format(rec.utilityAfter)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
            }
        }

        Text("AI Output Validation & Performance Telemetry (${aiLogs.size})", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        aiLogs.take(6).forEach { log ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${log.requestType} (${log.npcId})", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                        Text("${log.latencyMs}ms · ${log.validationStatus}", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                    }
                    Text("${log.providerUsed} · ~${log.estimatedTokens} tok", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
