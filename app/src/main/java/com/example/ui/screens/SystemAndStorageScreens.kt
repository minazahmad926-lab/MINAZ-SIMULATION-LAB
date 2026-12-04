package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiExecutionMode
import com.example.ui.LabViewModel
import com.example.ui.signOutOwner
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiProviderConfigScreen(viewModel: LabViewModel) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val aiMode by viewModel.aiMode.collectAsStateWithLifecycle()
    val aiLogs by viewModel.aiResponseLogs.collectAsStateWithLifecycle()

    var selectedModel by remember(settings.selectedCloudModel) { mutableStateOf(settings.selectedCloudModel) }
    var offlineOnly by remember(settings.offlineModeOnly) { mutableStateOf(settings.offlineModeOnly) }
    var networkAllowed by remember(settings.networkPermissionAllowed) { mutableStateOf(settings.networkPermissionAllowed) }
    var maxReqText by remember(settings.maxSessionRequests) { mutableStateOf(settings.maxSessionRequests.toString()) }
    var maxTokensText by remember(settings.maxOutputTokens) { mutableStateOf(settings.maxOutputTokens.toString()) }

    val models = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("AI Provider Configuration", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
        Text(
            text = "Distinguishes deterministic Rule-Based Local Engine from Gemini Language-Model inference. Zero embedded API keys; managed via Firebase AI Logic + App Check.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Execution Routing Mode", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiExecutionMode.entries.forEach { m ->
                        FilterChip(
                            selected = aiMode == m,
                            onClick = { viewModel.setAiMode(m) },
                            label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Cloud Gemini Model Selection", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    models.forEach { mod ->
                        FilterChip(
                            selected = selectedModel == mod,
                            onClick = { selectedModel = mod },
                            label = { Text(mod, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Offline Research Mode Only", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = offlineOnly, onCheckedChange = { offlineOnly = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Network AI Permission Allowed", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = networkAllowed, onCheckedChange = { networkAllowed = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxReqText,
                        onValueChange = { maxReqText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Max Cloud Req/Session") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxTokensText,
                        onValueChange = { maxTokensText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Max Output Tokens") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                var quotaTick by remember { mutableStateOf(0) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cloud requests this session ($quotaTick): ${viewModel.cloudRequestsUsedCount()} / ${settings.maxSessionRequests}".replace(" ($quotaTick)", ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.resetAiRequestCounter()
                            quotaTick++
                        },
                        modifier = Modifier.height(48.dp).testTag("reset_ai_quota_button")
                    ) {
                        Text("Reset Quota", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Button(
                    onClick = {
                        viewModel.updateAiProviderConfig(
                            selectedCloudModel = selectedModel,
                            offlineModeOnly = offlineOnly,
                            networkAllowed = networkAllowed,
                            maxSessionRequests = maxReqText.toIntOrNull() ?: 50,
                            maxOutputTokens = maxTokensText.toIntOrNull() ?: 4096,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_ai_config_button")
                ) {
                    Text("Save AI Provider Policy")
                }
            }
        }

        Text("AI Response Audit Log (${aiLogs.size})", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
        if (aiLogs.isEmpty()) {
            Text("No AI invocations logged yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            aiLogs.take(15).forEach { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${log.requestType} · ${log.modelId}", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                            Text("${log.estimatedTokens} tok · ${log.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                        }
                        Text(log.providerUsed, style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                        Text(log.responseSummary, style = MaterialTheme.typography.bodySmall)
                        log.errorNote?.let { err ->
                            Text("Error/Fallback: $err", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StorageManagementScreen(viewModel: LabViewModel) {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val decisions by viewModel.decisionRecords.collectAsStateWithLifecycle()
    val experiments by viewModel.experiments.collectAsStateWithLifecycle()
    val runs by viewModel.experimentRuns.collectAsStateWithLifecycle()
    val proposals by viewModel.proposals.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val inspections by viewModel.codeInspections.collectAsStateWithLifecycle()
    val aiLogs by viewModel.aiResponseLogs.collectAsStateWithLifecycle()

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportResearchToUri(uri, asCsv = false)
    }
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) viewModel.exportResearchToUri(uri, asCsv = true)
    }
    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importResearchFromUri(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Storage Management & Data Exchange", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
        Text(
            text = "Uses Room SQLite v2 + Jetpack DataStore + Storage Access Framework (zero broad file permissions).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Room Research Database Inventory", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                StatLine("NPC Five-Memory Tiers", memories.size)
                StatLine("NPC Decision History", decisions.size)
                StatLine("Awareness Probes", experiments.size)
                StatLine("Reproducible Experiments (1–10)", runs.size)
                StatLine("Source Code Inspections", inspections.size)
                StatLine("Modification Proposals", proposals.size)
                StatLine("Primary Rollback Snapshots", snapshots.size)
                StatLine("AI Response Logs", aiLogs.size)
            }
        }

        Button(
            onClick = { jsonExportLauncher.launch("minaz_lab_research_export.json") },
            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_json_button")
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Export Complete Research Bundle (JSON)")
        }

        OutlinedButton(
            onClick = { csvExportLauncher.launch("minaz_lab_records.csv") },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_csv_button")
        ) {
            Icon(Icons.Default.Download, contentDescription = null, tint = NeonEmerald)
            Spacer(Modifier.width(8.dp))
            Text("Export Memories, Decisions & Experiments (CSV)")
        }

        OutlinedButton(
            onClick = { jsonImportLauncher.launch(arrayOf("application/json", "text/*")) },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("import_json_button")
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null, tint = ElectricAmber)
            Spacer(Modifier.width(8.dp))
            Text("Import Verified Research Bundle (JSON)")
        }
    }
}

@Composable
private fun StatLine(label: String, count: Int) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = NeonEmerald)
    }
}

@Composable
fun AppSettingsScreen(viewModel: LabViewModel) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()

    var tickText by remember(settings.tickCadenceMs) { mutableStateOf(settings.tickCadenceMs.toString()) }
    var seedText by remember(settings.deterministicSeed) { mutableStateOf(settings.deterministicSeed.toString()) }
    var persistMem by remember(settings.persistMemoriesEnabled) { mutableStateOf(settings.persistMemoriesEnabled) }
    var autoSync by remember(settings.autoSyncCloudEnabled) { mutableStateOf(settings.autoSyncCloudEnabled) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Application Settings", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Simulation & Persistence Preferences (DataStore)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = tickText,
                    onValueChange = { tickText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Simulation Tick Interval (ms, 100..2000)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = seedText,
                    onValueChange = { seedText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Deterministic Seed") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Persist NPC Memories", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = persistMem, onCheckedChange = { persistMem = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Sync Approved Records to Firestore", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoSync, onCheckedChange = { autoSync = it })
                }
                Button(
                    onClick = {
                        viewModel.updateAppSettings(
                            deterministicSeed = seedText.toLongOrNull() ?: 42019L,
                            tickCadenceMs = tickText.toLongOrNull() ?: 160L,
                            persistMemoriesEnabled = persistMem,
                            autoSyncCloudEnabled = autoSync,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Application Settings")
                }
            }
        }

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
                    Text("Authenticated Human Owner", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    Text(security.policy.ownerDisplayName.ifBlank { "Lab Owner" }, style = MaterialTheme.typography.titleMedium)
                    Text(security.policy.ownerEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = { signOutOwner(credentialManager, scope) },
                    modifier = Modifier.height(48.dp).testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = AlertCrimson)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(id = R.string.sign_out))
                }
            }
        }
    }
}
