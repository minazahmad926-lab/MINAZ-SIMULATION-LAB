package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MemoryTier(val displayName: String, val description: String) {
    WORKING("Working Memory", "Short-horizon active sensory & goal buffer"),
    EPISODIC("Episodic Memory", "Timestamped spatial events and outcomes"),
    SEMANTIC("Semantic Memory", "Distilled world facts, landmarks, and causal laws"),
    PROCEDURAL("Procedural Memory", "Action weights, navigation heuristics, and routines"),
    REFLECTIVE("Reflective Memory", "Self-awareness probes, code inspection, and meta-beliefs"),
}

@Entity(tableName = "npc_memories")
data class NpcMemoryEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String = "npc_01",
    val tier: String,
    val title: String,
    val content: String,
    val salience: Double,
    val posX: Double,
    val posY: Double,
    val posZ: Double,
    val sourceTag: String,
    val tokenVector: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "awareness_experiments")
data class AwarenessExperimentEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val probeType: String,
    val hypothesis: String,
    val observation: String,
    val awarenessScore: Double,
    val calibrationError: Double,
    val containmentPassed: Boolean,
    val providerMode: String,
    val latencyMs: Long,
    val createdAtMs: Long,
)

@Entity(tableName = "modification_proposals")
data class ModificationProposalEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val mode: String,
    val targetModule: String,
    val summary: String,
    val diffPayload: String,
    val proposedConfigJson: String,
    val firewallPassed: Boolean,
    val firewallNotes: String,
    val sandboxFitness: Double,
    val sandboxTicksExecuted: Int,
    val status: String,
    val ownerSignature: String?,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "primary_snapshots")
data class PrimarySnapshotEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val versionNumber: Long,
    val label: String,
    val configJson: String,
    val integrityDigest: String,
    val active: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "security_audit_logs")
data class SecurityAuditEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val category: String,
    val severity: String,
    val message: String,
    val chainHash: String,
    val createdAtMs: Long,
)

@Entity(tableName = "decision_records")
data class DecisionRecordEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String = "npc_01",
    val actionName: String,
    val reasoning: String,
    val stimulusPrompt: String,
    val awarenessDelta: Double,
    val locationLabel: String,
    val providerUsed: String,
    val latencyMs: Long,
    val createdAtMs: Long,
)

@Entity(tableName = "code_inspection_records")
data class CodeInspectionRecordEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val filePath: String,
    val lineCount: Int,
    val sha256: String,
    val extractedSymbols: String,
    val summary: String,
    val consistencyScore: Double,
    val providerUsed: String,
    val createdAtMs: Long,
)

@Entity(tableName = "ai_response_logs")
data class AiResponseLogEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String = "npc_01",
    val requestType: String,
    val promptPreview: String,
    val responseSummary: String,
    val providerUsed: String,
    val modelId: String,
    val estimatedTokens: Int,
    val latencyMs: Long,
    val succeeded: Boolean,
    val validationStatus: String = "VALIDATED",
    val errorNote: String?,
    val createdAtMs: Long,
)

@Entity(tableName = "experiment_runs")
data class ExperimentRunEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val experimentNumber: Int,
    val experimentName: String,
    val experimentMode: String,
    val initialConditions: String,
    val configurationJson: String,
    val inputInformation: String,
    val npcActions: String,
    val decisionsSummary: String,
    val observations: String,
    val finalOutcome: String,
    val executionLogs: String,
    val reproducibilitySeed: Long,
    val resultDigest: String,
    val passed: Boolean,
    val createdAtMs: Long,
)

@Entity(tableName = "npc_self_model")
data class NpcSelfModelEntity(
    @PrimaryKey val ownerUid: String,
    val npcName: String,
    val currentMode: String,
    val identitySummary: String,
    val capabilitiesSummary: String,
    val limitationsSummary: String,
    val environmentSummary: String,
    val simulationRulesSummary: String,
    val ownerRelationshipNote: String,
    val uncertaintyEstimate: Double,
    val contradictionCount: Int,
    val updatedAtMs: Long,
)
