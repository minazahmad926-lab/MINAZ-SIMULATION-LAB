package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "npc_profiles",
    indices = [Index(value = ["ownerUid"])]
)
data class NpcProfileEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val role: String,
    val behaviorMode: String,
    val frozen: Boolean,
    val posX: Double,
    val posY: Double,
    val posZ: Double,
    val yawRadians: Double,
    val energy: Double,
    val awarenessLevel: Double,
    val uncertaintyEstimate: Double,
    val emotionalValence: Double,
    val stressLevel: Double,
    val cognitiveLoad: Double,
    val activeAction: String,
    val activeGoalId: String?,
    val activePlanId: String?,
    val activeThought: String,
    val activeHypothesis: String,
    val isPrimary: Boolean,
    val spawnedAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "npc_goals",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class NpcGoalEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val parentGoalId: String?,
    val title: String,
    val description: String,
    val priorityScore: Double,
    val status: String,
    val dependencyIdsJson: String,
    val retryCount: Int,
    val maxRetries: Int,
    val explanation: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "npc_plans",
    indices = [Index(value = ["ownerUid", "npcId", "goalId"])]
)
data class NpcPlanEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val goalId: String,
    val title: String,
    val status: String,
    val currentStepIndex: Int,
    val replanCount: Int,
    val validationSummary: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "npc_plan_steps",
    indices = [Index(value = ["ownerUid", "planId", "npcId"])]
)
data class NpcPlanStepEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val planId: String,
    val npcId: String,
    val stepIndex: Int,
    val actionName: String,
    val targetLabel: String,
    val targetX: Double,
    val targetZ: Double,
    val expectedOutcome: String,
    val status: String,
    val failureReason: String?,
    val executedAtMs: Long,
)

@Entity(
    tableName = "npc_intentions",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class NpcIntentionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val goalId: String?,
    val planId: String?,
    val intendedAction: String,
    val targetLabel: String,
    val priority: Double,
    val confidence: Double,
    val expectedOutcome: String,
    val expiresAtMs: Long,
    val status: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "npc_perceptions",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class NpcPerceptionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val zoneId: String,
    val zoneName: String,
    val weatherType: String,
    val visibilityRange: Double,
    val perceivedEntitiesJson: String,
    val unknownZonesCount: Int,
    val raycastClearance: Double,
    val anomalyDetected: Boolean,
    val tickNumber: Long,
    val createdAtMs: Long,
)

@Entity(
    tableName = "npc_learning_records",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class NpcLearningRecordEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val actionName: String,
    val goalType: String,
    val rewardScore: Double,
    val outcomeSuccess: Boolean,
    val utilityBefore: Double,
    val utilityAfter: Double,
    val strategyNote: String,
    val sandboxOnly: Boolean,
    val ownerApproved: Boolean,
    val createdAtMs: Long,
)

@Entity(
    tableName = "npc_relationships",
    indices = [Index(value = ["ownerUid", "sourceNpcId", "targetNpcId"])]
)
data class NpcRelationshipEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val sourceNpcId: String,
    val targetNpcId: String,
    val relationType: String,
    val trustScore: Double,
    val interactionCount: Int,
    val lastMessage: String,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "npc_action_results",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class NpcActionResultEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val actionName: String,
    val goalId: String?,
    val stepId: String?,
    val succeeded: Boolean,
    val energyDelta: Double,
    val rewardDelta: Double,
    val outcomeDetail: String,
    val tickNumber: Long,
    val createdAtMs: Long,
)

@Entity(
    tableName = "admin_interventions",
    indices = [Index(value = ["ownerUid", "targetNpcId"])]
)
data class AdminInterventionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val targetNpcId: String,
    val actionType: String,
    val beforeStateJson: String,
    val afterStateJson: String,
    val reason: String,
    val capabilityRequired: String,
    val reauthVerified: Boolean,
    val createdAtMs: Long,
)

@Entity(
    tableName = "experiment_definitions",
    indices = [Index(value = ["ownerUid"])]
)
data class ExperimentDefinitionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val hypothesis: String,
    val mode: String,
    val targetNpcId: String,
    val weatherOverride: String,
    val speedMultiplier: Double,
    val tickLimit: Int,
    val version: Int,
    val paused: Boolean,
    val scheduledAtMs: Long?,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "experiment_metrics",
    indices = [Index(value = ["ownerUid", "experimentDefId"])]
)
data class ExperimentMetricEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val experimentDefId: String,
    val runId: String,
    val variantLabel: String,
    val metricName: String,
    val metricValue: Double,
    val tickNumber: Long,
    val createdAtMs: Long,
)

@Entity(
    tableName = "candidate_evaluations",
    indices = [Index(value = ["ownerUid", "decisionRecordId", "npcId"])]
)
data class CandidateEvaluationEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val decisionRecordId: String,
    val npcId: String,
    val actionName: String,
    val utilityScore: Double,
    val confidence: Double,
    val uncertainty: Double,
    val selected: Boolean,
    val rejectionReason: String?,
    val evidenceSummary: String,
    val memoryRefsJson: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "memory_relations",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class MemoryRelationEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val fromMemoryId: String,
    val toMemoryId: String,
    val relationType: String,
    val strength: Double,
    val createdAtMs: Long,
)

@Entity(
    tableName = "memory_retrieval_logs",
    indices = [Index(value = ["ownerUid", "npcId"])]
)
data class MemoryRetrievalLogEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val npcId: String,
    val queryText: String,
    val matchedMemoryIdsJson: String,
    val topSimilarityScore: Double,
    val latencyMs: Long,
    val createdAtMs: Long,
)

@Entity(
    tableName = "world_snapshots",
    indices = [Index(value = ["ownerUid"])]
)
data class WorldSnapshotEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val label: String,
    val worldStateJson: String,
    val npcStatesJson: String,
    val weatherType: String,
    val simTimeHours: Double,
    val speedMultiplier: Double,
    val tickCount: Long,
    val isAutoSave: Boolean,
    val createdAtMs: Long,
)
