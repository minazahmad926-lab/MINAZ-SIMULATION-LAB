package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.simulation.ExperimentMode
import com.example.simulation.WorldEventType
import com.example.ui.LabViewModel
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExperimentConfigScreen(viewModel: LabViewModel) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    var seedInput by remember(settings.deterministicSeed) { mutableStateOf(settings.deterministicSeed.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Experiment Configuration", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Awareness Disclosure Mode (Modes A–D)", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                ExperimentMode.entries.forEach { mode ->
                    FilterChip(
                        selected = telemetry.experimentMode == mode,
                        onClick = { viewModel.setExperimentMode(mode) },
                        label = { Text("${mode.code}: ${mode.title}") },
                        modifier = Modifier.fillMaxWidth().testTag("config_mode_${mode.name.lowercase()}")
                    )
                }
                Text(
                    text = telemetry.experimentMode.disclosureBanner
                        ?: "MODE A: No simulation disclosure provided to NPC.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonEmerald
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Environmental Perturbations & Reproducibility Seed", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WorldEventType.entries.forEach { evt ->
                        FilterChip(
                            selected = telemetry.activeWorldEvent == evt,
                            onClick = { viewModel.triggerWorldEvent(evt) },
                            label = { Text(evt.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = seedInput,
                    onValueChange = { seedInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Deterministic Reproducibility Seed") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val parsed = seedInput.toLongOrNull() ?: 42019L
                        viewModel.updateAppSettings(
                            deterministicSeed = parsed,
                            tickCadenceMs = settings.tickCadenceMs,
                            persistMemoriesEnabled = settings.persistMemoriesEnabled,
                            autoSyncCloudEnabled = settings.autoSyncCloudEnabled,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Reproducibility Seed")
                }
            }
        }
    }
}

@Composable
fun DecisionHistoryScreen(viewModel: LabViewModel) {
    val decisions by viewModel.decisionRecords.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    val filtered = remember(decisions, query) {
        if (query.isBlank()) decisions else decisions.filter {
            it.actionName.contains(query, ignoreCase = true) ||
                it.reasoning.contains(query, ignoreCase = true) ||
                it.locationLabel.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("NPC Decision History (${decisions.size})", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Filter decision history") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("decision_search_input")
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No recorded decisions match the filter yet. Run a cognitive cycle or stimulus.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { dec ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(dec.actionName, style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                                Text("${dec.providerUsed} · ${dec.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                            }
                            Text(dec.reasoning, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Location: ${dec.locationLabel} · ΔAwareness=${"%.3f".format(dec.awarenessDelta)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonEmerald
                            )
                        }
                    }
                }
            }
        }
    }
}
