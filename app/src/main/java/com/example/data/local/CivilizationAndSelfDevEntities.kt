package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "npc_personality_profiles",
    indices = [Index(value = ["ownerUid"])]
)
data class NpcPersonalityProfileEntity(
    @PrimaryKey val npcId: String,
    val ownerUid: String,
    val archetype: String,
    val curiosity: Double,
    val creativity: Double,
    val caution: Double,
    val cooperativeness: Double,
    val analyticalBias: Double,
    val thriftiness: Double,
    val settlementId: String?,
    val homeAssetId: String?,
    val drivingVehicleId: String?,
    val completedGoalCount: Int,
    val failedGoalCount: Int,
    val stagnationCounter: Int,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "generated_assets",
    indices = [Index(value = ["ownerUid", "creatorNpcId"]), Index(value = ["ownerUid", "assetType"])]
)
data class GeneratedAssetEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val creatorNpcId: String,
    val settlementId: String?,
    val assetType: String, // HOUSE, VEHICLE, TOOL, MACHINE, INFRASTRUCTURE
    val title: String,
    val objective: String,
    val designConcept: String,
    val componentsJson: String,
    val materialsJson: String,
    val featureVectorJson: String,
    val posX: Double,
    val posY: Double,
    val posZ: Double,
    val yawRadians: Double,
    val width: Double,
    val height: Double,
    val depth: Double,
    val massKg: Double,
    val integrityScore: Double,
    val structuralValid: Boolean,
    val collisionValid: Boolean,
    val noveltyScore: Double,
    val efficiencyScore: Double,
    val constructionProgress: Double,
    val status: String, // DESIGNED, BUILDING, ACTIVE, DAMAGED, RETIRED
    val isVehicle: Boolean,
    val vehicleSpeed: Double,
    val vehicleMaxSpeed: Double,
    val vehicleSteeringRate: Double,
    val vehicleFuel: Double,
    val vehicleWear: Double,
    val vehicleCargoCapacity: Int,
    val driverNpcId: String?,
    val version: Int,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "resource_inventories",
    indices = [Index(value = ["ownerUid", "holderId"])]
)
data class ResourceInventoryEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val holderId: String, // npcId or settlementId
    val holderType: String, // NPC or SETTLEMENT
    val alloyUnits: Double,
    val crystalUnits: Double,
    val energyCells: Double,
    val timberUnits: Double,
    val dataShards: Double,
    val credits: Double,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "economic_transactions",
    indices = [Index(value = ["ownerUid", "createdAtMs"])]
)
data class EconomicTransactionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val fromHolderId: String,
    val toHolderId: String,
    val txType: String, // HARVEST, REFINE, TRADE, BUILD_COST, REPAIR_COST, SHARED_CONTRIB
    val resourceType: String,
    val amount: Double,
    val unitValue: Double,
    val relatedAssetId: String?,
    val summary: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "settlements",
    indices = [Index(value = ["ownerUid"])]
)
data class SettlementEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val founderNpcId: String,
    val centerX: Double,
    val centerZ: Double,
    val radius: Double,
    val memberNpcIdsJson: String,
    val sharedAssetIdsJson: String,
    val governanceType: String,
    val prosperityScore: Double,
    val tickFounded: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "construction_tasks",
    indices = [Index(value = ["ownerUid", "status"])]
)
data class ConstructionTaskEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val assetId: String,
    val leadNpcId: String,
    val helperNpcIdsJson: String,
    val stageLabel: String, // SITE_SURVEY, FOUNDATION, FRAME_AND_WALLS, POWER_AND_SYSTEMS, VALIDATION
    val workCompleted: Double,
    val workRequired: Double,
    val resourceCostSummary: String,
    val status: String, // IN_PROGRESS, COMPLETED, PAUSED, FAILED
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "code_artifact_proposals",
    indices = [Index(value = ["ownerUid", "status"]), Index(value = ["ownerUid", "authorNpcId"])]
)
data class CodeArtifactProposalEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val authorNpcId: String,
    val capabilityGap: String,
    val designSpec: String,
    val targetFilePath: String,
    val artifactType: String, // NEW_MODULE, EXISTING_IMPROVEMENT, UNIT_TEST, DOCUMENTATION
    val isSecuritySensitive: Boolean,
    val originalContent: String,
    val proposedContent: String,
    val unifiedDiff: String,
    val unitTestContent: String,
    val docSummary: String,
    val staticAnalysisPassed: Boolean,
    val staticAnalysisNotes: String,
    val testPassedCount: Int,
    val testTotalCount: Int,
    val testReport: String,
    val baselineScore: Double,
    val candidateScore: Double,
    val performanceDelta: Double,
    val status: String, // SANDBOX_DRAFT, TESTED, PENDING_OWNER, APPROVED, REJECTED, ROLLED_BACK
    val ownerSignature: String?,
    val regressionCount: Int,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)
