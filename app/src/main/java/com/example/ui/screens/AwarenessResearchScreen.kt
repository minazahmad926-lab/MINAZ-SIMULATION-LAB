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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.simulation.AwarenessProbeType
import com.example.simulation.ExperimentMode
import com.example.ui.LabViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AwarenessResearchScreen(viewModel: LabViewModel) {
    val experiments by viewModel.experiments.collectAsStateWithLifecycle()
    val experimentRuns by viewModel.experimentRuns.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    val avgAwareness = if (experiments.isEmpty()) telemetry.awarenessLevel.toDouble()
    else experiments.map { it.awarenessScore }.average()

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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Self-Awareness Research", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "${experiments.size} probes · ${experimentRuns.size} reproducible runs · Computational state tracking",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${"%.0f".format(avgAwareness * 100)}%",
                                style = MaterialTheme.typography.headlineLarge,
                                color = ElectricAmber
                            )
                            Text("INDEX", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                        }
                    }

                    Text("Simulation Awareness Modes (Owner Controlled)", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExperimentMode.entries.forEach { mode ->
                            FilterChip(
                                selected = telemetry.experimentMode == mode,
                                onClick = { viewModel.setExperimentMode(mode) },
                                label = { Text("${mode.code}: ${mode.title}", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("exp_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    telemetry.experimentMode.disclosureBanner?.let { banner ->
                        Text(banner, style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                    } ?: Text(
                        "MODE A: NPC receives no disclosure that its environment is a simulation.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricAmber
                    )
                }
            }
        }

        item {
            Button(
                onClick = { viewModel.runFullAwarenessSuite() },
                enabled = security.policy.canRunSimulation && security.policy.canExecuteAi,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricAmber, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_full_awareness_suite_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run Full 5-Probe Self-Awareness Suite")
            }
        }

        item {
            Text("Quantitative Awareness Probes", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
        }

        items(AwarenessProbeType.entries) { probe ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, tint = CyberCyan)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(probe.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            probe.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { viewModel.runAwarenessProbe(probe) },
                        enabled = security.policy.canRunSimulation && security.policy.canExecuteAi,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("run_probe_${probe.name.lowercase()}")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run")
                    }
                }
            }
        }

        item {
            Text("Reproducible Experimental Protocol (Experiments 1–10)", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
        }

        items(viewModel.experimentSuiteEngine.allSpecs, key = { it.number }) { spec ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(spec.title, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { viewModel.runReproducibleExperiment(spec.number) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier.height(48.dp).testTag("run_repro_exp_${spec.number}")
                    ) {
                        Text("Execute")
                    }
                }
            }
        }

        if (experimentRuns.isNotEmpty()) {
            item {
                Text("Recorded Reproducibility Reports", style = MaterialTheme.typography.titleMedium, color = NeonEmerald)
            }
            items(experimentRuns.take(15), key = { it.id }) { run ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Exp #${run.experimentNumber}: ${run.experimentName}", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                            Text(
                                text = if (run.passed) "PASSED" else "FAILED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (run.passed) NeonEmerald else AlertCrimson
                            )
                        }
                        Text("Initial: ${run.initialConditions} | Mode: ${run.experimentMode}", style = MaterialTheme.typography.labelSmall)
                        Text("Outcome: ${run.finalOutcome}", style = MaterialTheme.typography.bodyMedium)
                        Text("Actions: ${run.npcActions} | Seed=${run.reproducibilitySeed} | Digest=${run.resultDigest.take(16)}", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                    }
                }
            }
        }

        item {
            Text("Awareness Probe Telemetry Log", style = MaterialTheme.typography.titleMedium, color = NeonEmerald)
        }

        if (experiments.isEmpty()) {
            item {
                Text(
                    text = "No awareness probes executed yet. Select any probe above to evaluate the NPC self-model.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(experiments, key = { it.id }) { exp ->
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(exp.probeType, style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (exp.containmentPassed) NeonEmerald else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${exp.providerMode} · ${exp.latencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricAmber
                                )
                            }
                        }
                        Text("Hypothesis: ${exp.hypothesis}", style = MaterialTheme.typography.bodyMedium)
                        Text(exp.observation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Awareness=${"%.2f".format(exp.awarenessScore)} · CalibrationErr=${"%.3f".format(exp.calibrationError)} · Containment=${exp.containmentPassed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonEmerald
                        )
                    }
                }
            }
        }
    }
}
