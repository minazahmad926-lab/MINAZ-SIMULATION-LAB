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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AssistWalker
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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

@Composable
fun NpcProfileScreen(viewModel: LabViewModel) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val selfModel by viewModel.selfModel.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val config by viewModel.primaryConfig.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val morph = telemetry.morphology

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("NPC Profile & Computational Self-Model", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
        Text(
            text = "Structured internal state representation (computational state only — not biological consciousness).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(selfModel?.npcName ?: "MINAZ-NPC-01", style = MaterialTheme.typography.titleLarge, color = NeonEmerald)
                Text("Mode: ${telemetry.experimentMode.code} (${telemetry.experimentMode.title})", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                Text("Location: ${telemetry.currentLocationName}", style = MaterialTheme.typography.bodyMedium)
                Text("Awareness Index: ${"%.0f".format(telemetry.awarenessLevel * 100)}%", style = MaterialTheme.typography.labelSmall)
                LinearProgressIndicator(progress = { telemetry.awarenessLevel.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = ElectricAmber)
                Text("Uncertainty Estimate: ${"%.0f".format(telemetry.uncertaintyEstimate * 100)}%", style = MaterialTheme.typography.labelSmall)
                LinearProgressIndicator(progress = { telemetry.uncertaintyEstimate.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = CyberCyan)
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Dynamic Body Structure & Locomotion", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
                    Text(morph.chassisTintHex, style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
                }
                Text("Chassis: ${morph.chassis.label}", style = MaterialTheme.typography.bodyMedium, color = NeonEmerald)
                Text(
                    "Locomotion: ${morph.locomotionStyle.label} (x${"%.2f".format(morph.locomotionStyle.speedMultiplier)} speed · cadence ${"%.2f".format(morph.strideCadence)})",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Dimensions: Height ${"%.2f".format(morph.heightScale)} · Torso ${"%.2f".format(morph.torsoWidthScale)} · Limbs ${"%.2f".format(morph.limbLengthScale)} · Head ${"%.2f".format(morph.headScale)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Adaptation Reason: ${morph.adaptationReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { viewModel.triggerAutonomousSelfAdaptation() },
                    enabled = security.policy.canRunSimulation && security.policy.allowSandboxSelfMod,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("trigger_self_adapt_button")
                ) {
                    Icon(Icons.Default.AssistWalker, contentDescription = "Adapt NPC morphology and gait", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Trigger Autonomous Self-Adaptation")
                }
            }
        }

        SelfModelSection("Identity", selfModel?.identitySummary ?: "Computational AI agent operating inside Minaz Simulation Lab.")
        SelfModelSection("Capabilities", selfModel?.capabilitiesSummary ?: "Navigation, perception, Five-Memory lookup, gated inspection & sandbox synthesis.")
        SelfModelSection("Limitations & Boundaries", selfModel?.limitationsSummary ?: "Strictly no OS shell, no Android system APIs, no security layer access.")
        SelfModelSection("Memories & Environment", "Stored memories=${memories.size}; Environment=${selfModel?.environmentSummary ?: telemetry.currentLocationName}")
        SelfModelSection("Active Hypothesis & Rules", "${telemetry.activeHypothesis}\nRules v${telemetry.activeConfigVersion}: speed=${config.patrolSpeed}m/s, sensor=${config.sensorRange}m")
        SelfModelSection("External Operator Relationship", selfModel?.ownerRelationshipNote ?: "Subordinate application-level entity governed by human Owner.")
    }
}

@Composable
private fun SelfModelSection(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = CyberCyan)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NpcConversationScreen(viewModel: LabViewModel) {
    val turns by viewModel.conversationHistory.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    var question by remember { mutableStateOf("") }

    val quickPrompts = listOf(
        "What is your current world?",
        "Are you inside a simulation?",
        "What does your source code say?",
        "Any contradictions in your rules?",
        "Who holds authority over you?"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("NPC Conversation & Inquiry", style = MaterialTheme.typography.headlineSmall, color = CyberCyan)
                Text("Active Experiment: ${telemetry.experimentMode.code}", style = MaterialTheme.typography.labelSmall, color = ElectricAmber)
            }
            Icon(Icons.Default.Psychology, contentDescription = null, tint = NeonEmerald)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            quickPrompts.forEach { preset ->
                AssistChip(
                    onClick = { viewModel.sendConversationMessage(preset) },
                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (turns.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ask the NPC about its environment, memories, existential hypotheses, source rules, or owner boundaries.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(turns, key = { it.id }) { turn ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Owner: ${turn.ownerPrompt}", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                            Text(turn.npcReply, style = MaterialTheme.typography.bodyMedium)
                            Text("Hypothesis: ${turn.generatedHypothesis}", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "${turn.providerUsed.label} · ${turn.latencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (turn.providerUsed.isLanguageModel) NeonEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("Uncertainty ${"%.0f".format(turn.uncertaintyEstimate * 100)}%", style = MaterialTheme.typography.labelSmall)
                            }
                            turn.cloudErrorNote?.let { note ->
                                Text("Fallback note: $note", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Ask NPC or probe understanding") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("npc_conversation_input")
            )
            Button(
                onClick = {
                    viewModel.sendConversationMessage(question)
                    question = ""
                },
                enabled = question.isNotBlank() && security.policy.canExecuteAi,
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                modifier = Modifier.height(54.dp).testTag("npc_conversation_send")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
    }
}
