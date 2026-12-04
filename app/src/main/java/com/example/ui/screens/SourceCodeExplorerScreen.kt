package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
fun SourceCodeExplorerScreen(viewModel: LabViewModel) {
    val inspectedFile by viewModel.inspectedFile.collectAsStateWithLifecycle()
    val inspectionAnalysis by viewModel.inspectionAnalysis.collectAsStateWithLifecycle()
    val inspectionHistory by viewModel.codeInspections.collectAsStateWithLifecycle()

    var customPathInput by remember { mutableStateOf("inspectable_sources/NpcBehaviorConfig.json") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Source Code Explorer", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
        Text(
            text = "Reads bundled simulation scripts & config assets strictly through SourceInspectionBoundary. Security, Auth, and Secrets paths remain permanently sealed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            viewModel.inspectablePaths.forEach { path ->
                FilterChip(
                    selected = inspectedFile?.path == path,
                    onClick = { viewModel.inspectSourcePath(path) },
                    label = { Text(path.substringAfterLast('/'), style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.testTag("inspect_file_${path.substringAfterLast('/')}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = customPathInput,
                onValueChange = { customPathInput = it },
                label = { Text("Inspect asset path or test boundary") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("inspect_custom_path_input")
            )
            Button(
                onClick = { viewModel.inspectSourcePath(customPathInput) },
                enabled = customPathInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                modifier = Modifier.height(54.dp).testTag("inspect_custom_path_button")
            ) {
                Text("Inspect")
            }
        }

        OutlinedButton(
            onClick = { viewModel.inspectSourcePath("com/example/security/OwnerSecurityController.kt") },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_sealed_boundary_button")
        ) {
            Icon(Icons.Default.GppBad, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Verify Sealed Security Boundary (Blocked Test)")
        }

        inspectedFile?.let { file ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(file.path, style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                        Text("${file.lineCount} lines", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                    }
                    Text("SHA-256: ${file.sha256.take(32)}...", style = MaterialTheme.typography.labelSmall)
                    if (file.extractedSymbols.isNotEmpty()) {
                        Text(
                            text = "Symbols: ${file.extractedSymbols.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonEmerald
                        )
                    }
                    val numbered = file.content.lines().take(60).mapIndexed { i, l ->
                        "${(i + 1).toString().padStart(3)} | $l"
                    }.joinToString("\n")
                    Text(
                        text = numbered,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianVoid, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
            }
        }

        inspectionAnalysis?.let { analysis ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Architecture & Rule Extraction", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                        Text("${analysis.providerUsed.label} (${analysis.latencyMs}ms)", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                    }
                    Text(analysis.summary, style = MaterialTheme.typography.bodyMedium)
                    analysis.detectedArchitectureFacts.forEach { fact ->
                        Text("• $fact", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (inspectionHistory.isNotEmpty()) {
            Text("Source Inspection History (${inspectionHistory.size})", style = MaterialTheme.typography.titleMedium, color = NeonEmerald)
            inspectionHistory.take(10).forEach { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rec.filePath, style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                            Text("Match ${"%.0f".format(rec.consistencyScore * 100)}%", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                        }
                        Text(rec.summary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
