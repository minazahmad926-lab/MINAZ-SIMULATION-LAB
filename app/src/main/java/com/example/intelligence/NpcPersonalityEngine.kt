package com.example.intelligence

import com.example.data.local.AdvancedLabDao
import com.example.data.local.CivilizationDao
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.NpcGoalEntity
import com.example.data.local.NpcPersonalityProfileEntity
import com.example.data.local.ResourceInventoryEntity
import com.example.simulation.ExperimentMode
import com.example.simulation.NpcActionState
import com.example.simulation.Vector3f
import java.util.Locale
import kotlin.math.abs

enum class AutonomousGoalCategory(val label: String) {
    HOUSE("Personal Shelter / House"),
    VEHICLE("Autonomous Transport Vehicle"),
    TOOL("Precision Instrument / Tool"),
    MACHINE("Infrastructure / Energy Machine"),
    RESOURCE("Resource Harvesting"),
    SOCIAL("Cooperative Civilization Sync"),
    RESEARCH("Simulation Anomaly Research"),
    SELF_DEV("Sandboxed Code Self-Development"),
}

data class AutonomousNeedAssessment(
    val category: AutonomousGoalCategory,
    val title: String,
    val description: String,
    val priorityScore: Double,
    val targetX: Float,
    val targetZ: Float,
    val rationale: String,
)

/**
 * Per-NPC Distinct Personality, Autonomous Goal Self-Generation, Anti-Stagnation,
 * and Bounded Adaptation Engine.
 *
 * Driven strictly by real telemetry, resource inventory deficits, existing assets,
 * personality vector weights, and Five-Memory / learning history.
 */
class NpcPersonalityEngine(
    private val civilizationDao: CivilizationDao,
    private val advancedDao: AdvancedLabDao,
    private val goalPlanningEngine: GoalPlanningEngine,
) {
    private val lastActionByNpc = mutableMapOf<String, NpcActionState>()
    private val repeatedActionTicks = mutableMapOf<String, Int>()
    private val lastProgressPos = mutableMapOf<String, Vector3f>()

    suspend fun ensurePersonalityProfile(ownerUid: String, npcId: String): NpcPersonalityProfileEntity {
        civilizationDao.getPersonalityOnce(ownerUid, npcId)?.let { return it }
        val now = System.currentTimeMillis()
        val profile = when (npcId) {
            "npc_01" -> NpcPersonalityProfileEntity(
                npcId = npcId,
                ownerUid = ownerUid,
                archetype = "Explorer-Architect",
                curiosity = 0.86,
                creativity = 0.84,
                caution = 0.48,
                cooperativeness = 0.72,
                analyticalBias = 0.88,
                thriftiness = 0.56,
                settlementId = null,
                homeAssetId = null,
                drivingVehicleId = null,
                completedGoalCount = 0,
                failedGoalCount = 0,
                stagnationCounter = 0,
                updatedAtMs = now
            )
            "npc_02" -> NpcPersonalityProfileEntity(
                npcId = npcId,
                ownerUid = ownerUid,
                archetype = "Builder-Sentinel",
                curiosity = 0.62,
                creativity = 0.78,
                caution = 0.76,
                cooperativeness = 0.90,
                analyticalBias = 0.68,
                thriftiness = 0.82,
                settlementId = null,
                homeAssetId = null,
                drivingVehicleId = null,
                completedGoalCount = 0,
                failedGoalCount = 0,
                stagnationCounter = 0,
                updatedAtMs = now
            )
            else -> {
                val seed = abs(npcId.hashCode())
                val archetypes = listOf("Logistics-Engineer", "Resource-Pioneer", "Field-Synthesizer", "Habitat-Designer")
                val arch = archetypes[seed % archetypes.size]
                NpcPersonalityProfileEntity(
                    npcId = npcId,
                    ownerUid = ownerUid,
                    archetype = arch,
                    curiosity = 0.45 + ((seed % 45) / 100.0),
                    creativity = 0.50 + (((seed / 7) % 45) / 100.0),
                    caution = 0.40 + (((seed / 13) % 45) / 100.0),
                    cooperativeness = 0.48 + (((seed / 19) % 45) / 100.0),
                    analyticalBias = 0.45 + (((seed / 23) % 45) / 100.0),
                    thriftiness = 0.42 + (((seed / 29) % 45) / 100.0),
                    settlementId = null,
                    homeAssetId = null,
                    drivingVehicleId = null,
                    completedGoalCount = 0,
                    failedGoalCount = 0,
                    stagnationCounter = 0,
                    updatedAtMs = now
                )
            }
        }
        civilizationDao.upsertPersonality(profile)
        return profile
    }

    suspend fun evaluateStagnationAndReplan(
        ownerUid: String,
        npcId: String,
        currentPos: Vector3f,
        action: NpcActionState,
    ): Boolean {
        val profile = ensurePersonalityProfile(ownerUid, npcId)
        val prevPos = lastProgressPos[npcId]
        val prevAction = lastActionByNpc[npcId]
        val movedDist = prevPos?.distanceTo(currentPos) ?: 1.0f
        lastProgressPos[npcId] = currentPos
        lastActionByNpc[npcId] = action

        val isStagnant = movedDist < 0.04f && prevAction == action && action != NpcActionState.HALTED_BY_OWNER
        val streak = if (isStagnant) (repeatedActionTicks[npcId] ?: 0) + 1 else 0
        repeatedActionTicks[npcId] = streak

        val nextCounter = if (isStagnant) (profile.stagnationCounter + 1).coerceAtMost(20) else 0
        if (nextCounter != profile.stagnationCounter) {
            civilizationDao.upsertPersonality(
                profile.copy(
                    stagnationCounter = nextCounter,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }

        if (streak >= 5) {
            repeatedActionTicks[npcId] = 0
            goalPlanningEngine.cancelActivePlans(ownerUid, npcId, "Anti-stagnation loop breaker triggered after $streak static ticks.")
            val activeGoal = advancedDao.getGoalsForNpcOnce(ownerUid, npcId)
                .firstOrNull { it.status == GoalStatus.ACTIVE.name }
            if (activeGoal != null) {
                val escapeX = if (currentPos.x >= 0f) -4.2f else 4.2f
                val escapeZ = if (currentPos.z >= 0f) -4.2f else 4.2f
                goalPlanningEngine.buildAndPersistPlanForGoal(
                    ownerUid = ownerUid,
                    npcId = npcId,
                    goal = activeGoal,
                    currentPos = currentPos,
                    targetPos = Vector3f(escapeX, 0.9f, escapeZ),
                    targetLabel = "${activeGoal.title} (Anti-Stagnation Detour)",
                    replanCount = 1
                )
            }
            return true
        }
        return false
    }

    fun assessAutonomousNeed(
        profile: NpcPersonalityProfileEntity,
        inventory: ResourceInventoryEntity?,
        npcAssets: List<GeneratedAssetEntity>,
        allAssets: List<GeneratedAssetEntity>,
        existingGoals: List<NpcGoalEntity>,
        energy: Float,
        experimentMode: ExperimentMode,
        peerCount: Int,
        allowCodeGeneration: Boolean,
        maxAssetsPerNpc: Int,
    ): AutonomousNeedAssessment? {
        val activeTitles = existingGoals
            .filter { it.status == GoalStatus.ACTIVE.name || it.status == GoalStatus.PENDING.name }
            .map { it.title.lowercase(Locale.US) }

        val alloy = inventory?.alloyUnits ?: 0.0
        val timber = inventory?.timberUnits ?: 0.0
        val crystal = inventory?.crystalUnits ?: 0.0
        val energyCells = inventory?.energyCells ?: 0.0

        val hasHouse = npcAssets.any { it.assetType == "HOUSE" && it.status != "RETIRED" }
        val hasVehicle = npcAssets.any { it.assetType == "VEHICLE" && it.status != "RETIRED" }
        val hasMachine = npcAssets.any { it.assetType == "MACHINE" && it.status != "RETIRED" }
        val hasTool = npcAssets.any { it.assetType == "TOOL" && it.status != "RETIRED" }
        val underAssetCap = npcAssets.size < maxAssetsPerNpc

        val candidates = mutableListOf<AutonomousNeedAssessment>()

        // 1. Resource deficit detection
        if ((alloy < 14.0 || timber < 14.0 || energyCells < 12.0) &&
            activeTitles.none { "harvest" in it || "resource" in it }
        ) {
            val priority = (0.72 + profile.thriftiness * 0.22 + (if (alloy < 8.0) 0.08 else 0.0)).coerceIn(0.4, 0.98)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.RESOURCE,
                title = "[Autonomous] Harvest Sector Materials",
                description = "Gather alloy, timber, crystal & energy cells to fund upcoming fabrication.",
                priorityScore = priority,
                targetX = -5.8f,
                targetZ = 4.6f,
                rationale = "Resource threshold low (alloy=${alloy.toInt()}, timber=${timber.toInt()}, cells=${energyCells.toInt()}); thriftiness=${"%.2f".format(profile.thriftiness)}."
            )
        }

        // 2. Personal shelter / House need
        if (!hasHouse && underAssetCap && alloy >= 14.0 && timber >= 12.0 &&
            activeTitles.none { "house" in it || "shelter" in it || "habitat" in it }
        ) {
            val priority = (0.68 + profile.caution * 0.20 + profile.creativity * 0.10).coerceIn(0.4, 0.97)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.HOUSE,
                title = "[Autonomous] Construct Personal Shelter",
                description = "Design and build an energy-regenerating modular house on an obstacle-free parcel.",
                priorityScore = priority,
                targetX = if (profile.npcId == "npc_01") 5.2f else -5.4f,
                targetZ = if (profile.npcId == "npc_01") 4.2f else -4.6f,
                rationale = "NPC lacks permanent shelter; caution=${"%.2f".format(profile.caution)} favors home base recharge aura."
            )
        }

        // 3. Autonomous Vehicle design & mobility optimization
        if (!hasVehicle && underAssetCap && alloy >= 16.0 && energyCells >= 10.0 &&
            activeTitles.none { "vehicle" in it || "rover" in it }
        ) {
            val priority = (0.64 + profile.curiosity * 0.22 + profile.creativity * 0.12).coerceIn(0.4, 0.96)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.VEHICLE,
                title = "[Autonomous] Design Mobility Rover",
                description = "Engineer a wheeled/hover vehicle with steering kinematics and cargo bay.",
                priorityScore = priority,
                targetX = 0.0f,
                targetZ = 4.5f,
                rationale = "Curiosity=${"%.2f".format(profile.curiosity)} drives faster cross-sector exploration."
            )
        }

        // 4. Energy / Infrastructure machine when energy is stressed or zero machines exist
        if (!hasMachine && underAssetCap && alloy >= 12.0 && crystal >= 6.0 &&
            activeTitles.none { "machine" in it || "solar" in it || "extractor" in it }
        ) {
            val priority = (0.60 + (if (energy < 0.65f) 0.22 else 0.05) + profile.analyticalBias * 0.14).coerceIn(0.4, 0.95)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.MACHINE,
                title = "[Autonomous] Fabricate Solar Energy Node",
                description = "Deploy a shared infrastructure generator to stabilize agent energy & refine alloy.",
                priorityScore = priority,
                targetX = 3.8f,
                targetZ = -4.2f,
                rationale = "AnalyticalBias=${"%.2f".format(profile.analyticalBias)} predicts grid energy surplus reduces recharge downtime."
            )
        }

        // 5. Specialized Tool if analytical bias high
        if (!hasTool && underAssetCap && alloy >= 8.0 && crystal >= 4.0 &&
            activeTitles.none { "tool" in it || "scanner" in it }
        ) {
            val priority = (0.56 + profile.creativity * 0.20 + profile.analyticalBias * 0.15).coerceIn(0.4, 0.92)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.TOOL,
                title = "[Autonomous] Craft Spectral Survey Tool",
                description = "Synthesize handheld/mounted diagnostic tool improving anomaly scan yield.",
                priorityScore = priority,
                targetX = 6.2f,
                targetZ = -2.2f,
                rationale = "High analyticalBias=${"%.2f".format(profile.analyticalBias)} seeks improved sensor resolution."
            )
        }

        // 6. Cooperative social civilization goal
        if (peerCount >= 2 && allAssets.isNotEmpty() &&
            activeTitles.none { "cooperative" in it || "settlement" in it || "trade" in it }
        ) {
            val priority = (0.52 + profile.cooperativeness * 0.32).coerceIn(0.35, 0.94)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.SOCIAL,
                title = "[Autonomous] Cooperative Settlement Sync",
                description = "Coordinate shared resources, trade surpluses, and co-build settlement infrastructure.",
                priorityScore = priority,
                targetX = 1.2f,
                targetZ = 1.2f,
                rationale = "Cooperativeness=${"%.2f".format(profile.cooperativeness)} favors shared civilization infrastructure."
            )
        }

        // 7. Sandboxed Self-Development Module creation
        if (experimentMode.allowsSelfModification && allowCodeGeneration &&
            (profile.stagnationCounter >= 2 || profile.analyticalBias >= 0.72) &&
            activeTitles.none { "module" in it || "self-dev" in it || "algorithm" in it }
        ) {
            val priority = (0.62 + profile.analyticalBias * 0.22 + (if (profile.stagnationCounter >= 2) 0.15 else 0.0)).coerceIn(0.4, 0.96)
            candidates += AutonomousNeedAssessment(
                category = AutonomousGoalCategory.SELF_DEV,
                title = "[Autonomous] Develop Control Module",
                description = "Draft and sandbox-test a new GDScript module addressing navigation or energy efficiency.",
                priorityScore = priority,
                targetX = 4.6f,
                targetZ = -5.2f,
                rationale = "Self-modification mode active with analyticalBias=${"%.2f".format(profile.analyticalBias)}."
            )
        }

        return candidates.maxByOrNull { it.priorityScore }
    }

    suspend fun synthesizeAndEnqueueGoalIfNeeded(
        ownerUid: String,
        npcId: String,
        inventory: ResourceInventoryEntity?,
        npcAssets: List<GeneratedAssetEntity>,
        allAssets: List<GeneratedAssetEntity>,
        energy: Float,
        experimentMode: ExperimentMode,
        peerCount: Int,
        allowCodeGeneration: Boolean,
        maxAssetsPerNpc: Int,
    ): NpcGoalEntity? {
        val profile = ensurePersonalityProfile(ownerUid, npcId)
        val existingGoals = advancedDao.getGoalsForNpcOnce(ownerUid, npcId)
        val activeAutonomous = existingGoals.count {
            it.status == GoalStatus.ACTIVE.name && it.title.startsWith("[Autonomous]")
        }
        if (activeAutonomous >= 2) return null

        val assessment = assessAutonomousNeed(
            profile = profile,
            inventory = inventory,
            npcAssets = npcAssets,
            allAssets = allAssets,
            existingGoals = existingGoals,
            energy = energy,
            experimentMode = experimentMode,
            peerCount = peerCount,
            allowCodeGeneration = allowCodeGeneration,
            maxAssetsPerNpc = maxAssetsPerNpc,
        ) ?: return null

        val (createdGoal, _) = goalPlanningEngine.createOrAssignGoal(
            ownerUid = ownerUid,
            npcId = npcId,
            title = assessment.title,
            description = assessment.description,
            priorityScore = assessment.priorityScore,
            targetX = assessment.targetX,
            targetZ = assessment.targetZ,
            explanation = "[${profile.archetype}] ${assessment.rationale}"
        )
        return createdGoal
    }

    suspend fun recordGoalOutcome(ownerUid: String, npcId: String, succeeded: Boolean) {
        val profile = ensurePersonalityProfile(ownerUid, npcId)
        val updated = if (succeeded) {
            profile.copy(
                completedGoalCount = profile.completedGoalCount + 1,
                stagnationCounter = 0,
                updatedAtMs = System.currentTimeMillis()
            )
        } else {
            profile.copy(
                failedGoalCount = profile.failedGoalCount + 1,
                caution = (profile.caution + 0.02).coerceIn(0.15, 0.95),
                updatedAtMs = System.currentTimeMillis()
            )
        }
        civilizationDao.upsertPersonality(updated)
    }

    suspend fun bindHomeAndVehicle(
        ownerUid: String,
        npcId: String,
        homeAssetId: String? = null,
        drivingVehicleId: String? = null,
        settlementId: String? = null,
    ) {
        val profile = ensurePersonalityProfile(ownerUid, npcId)
        civilizationDao.upsertPersonality(
            profile.copy(
                homeAssetId = homeAssetId ?: profile.homeAssetId,
                drivingVehicleId = drivingVehicleId ?: profile.drivingVehicleId,
                settlementId = settlementId ?: profile.settlementId,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }
}
