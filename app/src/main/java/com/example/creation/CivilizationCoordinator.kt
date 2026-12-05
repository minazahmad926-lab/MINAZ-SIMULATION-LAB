package com.example.creation

import android.content.Context
import com.example.data.local.AdvancedLabDao
import com.example.data.local.CivilizationDao
import com.example.data.local.CodeArtifactProposalEntity
import com.example.data.local.EconomicTransactionEntity
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.MemoryTier
import com.example.data.local.SettlementEntity
import com.example.intelligence.GoalPlanningEngine
import com.example.intelligence.NpcPersonalityEngine
import com.example.security.AdminCapability
import com.example.security.OwnerSecurityController
import com.example.simulation.ExperimentMode
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.MinazGodotPlugin
import com.example.simulation.MultiAgentWorldManager
import com.example.simulation.Vector3f
import com.example.simulation.WorldZoneType

/**
 * Coordinates the Autonomous Civilization, Creative 3D Design, Vehicle Kinematics,
 * Resource Economy, Settlement Growth, and Sandboxed Source-Code Self-Development pipelines.
 */
class CivilizationCoordinator(
    private val context: Context,
    private val ownerUid: String,
    private val civilizationDao: CivilizationDao,
    private val advancedDao: AdvancedLabDao,
    private val securityController: OwnerSecurityController,
    private val labEngine: Lab3DEngine,
    private val multiAgentManager: MultiAgentWorldManager,
    private val memoryRepository: FiveMemoryRepository,
    goalPlanningEngine: GoalPlanningEngine,
) {
    val personalityEngine = NpcPersonalityEngine(civilizationDao, advancedDao, goalPlanningEngine)
    val designEngine = CreativeDesignEngine()
    val worldCreationEngine = WorldCreationAndPhysicsEngine(civilizationDao, designEngine, securityController)
    val civilizationEngine = CivilizationEngine(civilizationDao, advancedDao)
    val selfDevEngine = SelfDevelopmentEngine(context, civilizationDao, securityController)

    private var lastAssetsHash: Int = 0

    suspend fun initializeWorkspace() {
        val agents = multiAgentManager.agentProfiles.value
        val npcIds = (listOf("npc_01", "npc_02") + agents.map { it.id }).distinct()
        npcIds.forEach { npcId ->
            personalityEngine.ensurePersonalityProfile(ownerUid, npcId)
            civilizationEngine.ensureNpcInventory(ownerUid, npcId)
        }
        syncCreationsToEngines(godotPlugin = null, forceEmit = false)
    }

    suspend fun syncCreationsToEngines(godotPlugin: MinazGodotPlugin?, forceEmit: Boolean = false) {
        val assets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
        val settlements = civilizationDao.getSettlementsOnce(ownerUid)
        val tasks = civilizationDao.getConstructionTasksOnce(ownerUid)
        labEngine.syncWorldCreations(assets, settlements, tasks)
        val hash = assets.hashCode()
        if (forceEmit || hash != lastAssetsHash) {
            lastAssetsHash = hash
            godotPlugin?.emitWorldAssets(assets)
        }
    }

    suspend fun stepPhysicsAndConstruction(deltaSec: Float, godotPlugin: MinazGodotPlugin?) {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) return

        val profiles = multiAgentManager.agentProfiles.value
        val npcPositions = profiles.associate {
            it.id to Vector3f(it.posX.toFloat(), it.posY.toFloat(), it.posZ.toFloat())
        }
        val restricted = labEngine.worldZones.filter { it.type == WorldZoneType.RESTRICTED }

        worldCreationEngine.advanceConstructionTasks(ownerUid, npcPositions, workPerStep = 0.45)

        val npcTargets = profiles.associate { p ->
            val dxTarget = if (p.isPrimary) {
                val tel = labEngine.telemetry.value
                Vector3f(tel.position.x + 2.5f * kotlin.math.sin(tel.tickCount * 0.08f), 0.9f, tel.position.z + 2.5f * kotlin.math.cos(tel.tickCount * 0.08f))
            } else {
                Vector3f((p.posX + 2.0).toFloat().coerceIn(-8.0f, 8.0f), 0.9f, (p.posZ - 1.5).toFloat().coerceIn(-8.0f, 8.0f))
            }
            p.id to dxTarget
        }

        val tickSummary = worldCreationEngine.stepVehiclesAndWorldEffects(
            ownerUid = ownerUid,
            deltaSec = deltaSec,
            npcTargets = npcTargets,
            buildings = labEngine.cityBuildings,
            pillars = labEngine.pillarPositions,
            restrictedZones = restricted,
            allowAutonomousRedesign = policy.allowAutonomousWorldMods && policy.allowAssetCreation,
        )

        if (tickSummary.redesignedIds.isNotEmpty()) {
            memoryRepository.recordMemory(
                ownerUid = ownerUid,
                npcId = "npc_01",
                tier = MemoryTier.PROCEDURAL,
                title = "Autonomous Asset Redesign",
                content = "Iterated design on ${tickSummary.redesignedIds.joinToString()} due to low operational efficiency.",
                salience = 0.78,
                position = labEngine.telemetry.value.position,
                sourceTag = "creative_redesign",
                syncToCloud = false
            )
        }

        syncCreationsToEngines(godotPlugin)
    }

    suspend fun stepAutonomousCivilizationCycle(godotPlugin: MinazGodotPlugin?) {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) return

        val tel = labEngine.telemetry.value
        val agents = multiAgentManager.agentProfiles.value
        val allAssets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
        val restricted = labEngine.worldZones.filter { it.type == WorldZoneType.RESTRICTED }

        for (agent in agents) {
            if (agent.frozen) continue
            val npcId = agent.id
            val npcPos = Vector3f(agent.posX.toFloat(), agent.posY.toFloat(), agent.posZ.toFloat())
            val actionState = com.example.simulation.NpcActionState.entries.firstOrNull { it.name == agent.activeAction }
                ?: com.example.simulation.NpcActionState.PATROL_CHAMBER

            val brokeStagnation = personalityEngine.evaluateStagnationAndReplan(ownerUid, npcId, npcPos, actionState)
            if (brokeStagnation) {
                memoryRepository.recordMemory(
                    ownerUid = ownerUid,
                    npcId = npcId,
                    tier = MemoryTier.REFLECTIVE,
                    title = "Anti-Stagnation Detour ($npcId)",
                    content = "Detected repeated static ticks; replanned detour waypoint to prevent loop lock.",
                    salience = 0.72,
                    position = npcPos,
                    sourceTag = "anti_stagnation",
                    syncToCloud = false
                )
            }

            val profile = personalityEngine.ensurePersonalityProfile(ownerUid, npcId)
            val inventory = civilizationEngine.ensureNpcInventory(ownerUid, npcId)
            val npcAssets = allAssets.filter { it.creatorNpcId == npcId && it.status != "RETIRED" }

            // Synthesize autonomous goal based on personality, deficits & assets
            personalityEngine.synthesizeAndEnqueueGoalIfNeeded(
                ownerUid = ownerUid,
                npcId = npcId,
                inventory = inventory,
                npcAssets = npcAssets,
                allAssets = allAssets,
                energy = agent.energy.toFloat(),
                experimentMode = tel.experimentMode,
                peerCount = agents.size,
                allowCodeGeneration = policy.allowCodeGeneration && policy.allowSandboxSelfMod,
                maxAssetsPerNpc = policy.resourceBudget.maxAssetsPerNpc,
            )

            // Harvest nearby sector resources periodically if inventory below ceiling
            if (inventory.alloyUnits < 26.0 || inventory.timberUnits < 24.0 || inventory.energyCells < 22.0) {
                civilizationEngine.harvestNearbyResources(
                    ownerUid = ownerUid,
                    npcId = npcId,
                    pos = npcPos,
                    trees = labEngine.cityTrees,
                    beacons = labEngine.beacons.value,
                    tickCount = tel.tickCount
                )
            }

            // Autonomous world creation if permitted and NPC has surplus resources + goal need
            val updatedInv = civilizationEngine.ensureNpcInventory(ownerUid, npcId)
            if (policy.canCreateWorldAssets && npcAssets.size < policy.resourceBudget.maxAssetsPerNpc) {
                val categoryToBuild: AssetCategory? = when {
                    npcAssets.none { it.assetType == "HOUSE" } && updatedInv.alloyUnits >= 14.0 && updatedInv.timberUnits >= 14.0 ->
                        AssetCategory.HOUSE
                    npcAssets.none { it.assetType == "VEHICLE" } && updatedInv.alloyUnits >= 16.0 && updatedInv.energyCells >= 10.0 && profile.curiosity >= 0.70 ->
                        AssetCategory.VEHICLE
                    npcAssets.none { it.assetType == "MACHINE" } && updatedInv.alloyUnits >= 12.0 && updatedInv.crystalUnits >= 6.0 ->
                        AssetCategory.MACHINE
                    else -> null
                }
                if (categoryToBuild != null) {
                    val res = worldCreationEngine.designAndBuildAsset(
                        ownerUid = ownerUid,
                        creatorNpcId = npcId,
                        category = categoryToBuild,
                        objective = "Autonomous ${categoryToBuild.label} driven by ${profile.archetype}",
                        personality = profile,
                        inventory = updatedInv,
                        buildings = labEngine.cityBuildings,
                        pillars = labEngine.pillarPositions,
                        restrictedZones = restricted,
                        preferredX = (npcPos.x + 2.0f).coerceIn(-7.5f, 7.5f),
                        preferredZ = (npcPos.z - 2.0f).coerceIn(-7.5f, 7.5f),
                    )
                    res.onSuccess { asset ->
                        personalityEngine.recordGoalOutcome(ownerUid, npcId, true)
                        memoryRepository.recordMemory(
                            ownerUid = ownerUid,
                            npcId = npcId,
                            tier = MemoryTier.EPISODIC,
                            title = "Designed ${asset.title}",
                            content = "${asset.designConcept} Novelty=${"%.2f".format(asset.noveltyScore)}, Integrity=${"%.2f".format(asset.integrityScore)}.",
                            salience = 0.80,
                            position = Vector3f(asset.posX.toFloat(), 0.9f, asset.posZ.toFloat()),
                            sourceTag = "creative_engine",
                            syncToCloud = false
                        )
                    }
                }
            }
        }

        // Cooperative peer construction helper, bartering & settlement growth
        val activeTasks = civilizationDao.getConstructionTasksOnce(ownerUid).filter { it.status == "IN_PROGRESS" }
        if (activeTasks.isNotEmpty() && agents.size >= 2) {
            val leadTask = activeTasks.first()
            val helper = agents.firstOrNull { it.id != leadTask.leadNpcId && !it.frozen }
            if (helper != null) {
                worldCreationEngine.addConstructionHelper(ownerUid, leadTask.assetId, helper.id)
                civilizationEngine.strengthenPeerRelationship(ownerUid, leadTask.leadNpcId, helper.id, "Co-constructing asset ${leadTask.assetId}")
            }
        }

        civilizationEngine.autoBarterSurplusAndDeficit(ownerUid)
        if (allAssets.count { it.status == "ACTIVE" } >= 1) {
            civilizationEngine.foundOrUpdateSettlement(
                ownerUid = ownerUid,
                founderNpcId = "npc_01",
                proposedName = "Minaz Alpha Commons",
                centerX = 2.0f,
                centerZ = 2.5f,
                tickCount = tel.tickCount
            )
        }

        // Autonomous Sandboxed Source Self-Development in MODE_D when allowed & not spammed
        val pendingCode = civilizationDao.getCodeProposalsOnce(ownerUid).count { it.status == "PENDING_OWNER" }
        if (tel.experimentMode == ExperimentMode.MODE_D_SELF_MODIFICATION &&
            policy.canGenerateSandboxCode &&
            pendingCode == 0
        ) {
            val profile = personalityEngine.ensurePersonalityProfile(ownerUid, "npc_01")
            selfDevEngine.generateAndTestInSandbox(
                ownerUid = ownerUid,
                authorNpcId = "npc_01",
                telemetry = tel,
                config = labEngine.primaryConfig.value,
                assets = allAssets,
                stagnationCounter = profile.stagnationCounter
            )
        }

        // Post-deploy regression check on active vehicles/world fitness
        val liveFitness = computeLiveWorldFitness(allAssets, tel.energy.toDouble())
        selfDevEngine.monitorPostDeployRegression(ownerUid, liveFitness)

        syncCreationsToEngines(godotPlugin)
    }

    suspend fun triggerDesignAndBuild(
        npcId: String,
        category: AssetCategory,
        objective: String,
        instantComplete: Boolean = false,
    ): Result<GeneratedAssetEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_CREATIONS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)

        val profile = personalityEngine.ensurePersonalityProfile(ownerUid, npcId)
        val inventory = civilizationEngine.ensureNpcInventory(ownerUid, npcId)
        val agent = multiAgentManager.agentProfiles.value.firstOrNull { it.id == npcId }
        val px = agent?.posX?.toFloat() ?: 0f
        val pz = agent?.posZ?.toFloat() ?: 0f
        val restricted = labEngine.worldZones.filter { it.type == WorldZoneType.RESTRICTED }

        return worldCreationEngine.designAndBuildAsset(
            ownerUid = ownerUid,
            creatorNpcId = npcId,
            category = category,
            objective = objective.ifBlank { "Owner-requested ${category.label}" },
            personality = profile,
            inventory = inventory,
            buildings = labEngine.cityBuildings,
            pillars = labEngine.pillarPositions,
            restrictedZones = restricted,
            preferredX = (px + 1.8f).coerceIn(-7.8f, 7.8f),
            preferredZ = (pz + 1.8f).coerceIn(-7.8f, 7.8f),
            instantComplete = instantComplete,
        )
    }

    suspend fun runManualSelfDevCycle(npcId: String, customObjective: String?): Result<CodeArtifactProposalEntity> {
        val profile = personalityEngine.ensurePersonalityProfile(ownerUid, npcId)
        val assets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
        return selfDevEngine.generateAndTestInSandbox(
            ownerUid = ownerUid,
            authorNpcId = npcId,
            telemetry = labEngine.telemetry.value,
            config = labEngine.primaryConfig.value,
            assets = assets,
            stagnationCounter = profile.stagnationCounter,
            customObjective = customObjective
        )
    }

    suspend fun approveCodeArtifact(proposalId: String): Result<CodeArtifactProposalEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.PROMOTE_SELF_DEV_CODE)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        return selfDevEngine.approveAndPromoteArtifact(ownerUid, proposalId)
    }

    suspend fun rejectCodeArtifact(proposalId: String, reason: String): CodeArtifactProposalEntity? =
        selfDevEngine.rejectArtifact(ownerUid, proposalId, reason)

    suspend fun rollbackCodeArtifact(proposalId: String, reason: String): Result<CodeArtifactProposalEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.PROMOTE_SELF_DEV_CODE)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        return selfDevEngine.rollbackArtifact(ownerUid, proposalId, reason)
    }

    suspend fun harvestForNpc(npcId: String) {
        val agent = multiAgentManager.agentProfiles.value.firstOrNull { it.id == npcId }
        val pos = if (agent != null) Vector3f(agent.posX.toFloat(), 0.9f, agent.posZ.toFloat()) else labEngine.telemetry.value.position
        civilizationEngine.harvestNearbyResources(
            ownerUid = ownerUid,
            npcId = npcId,
            pos = pos,
            trees = labEngine.cityTrees,
            beacons = labEngine.beacons.value,
            tickCount = labEngine.telemetry.value.tickCount
        )
    }

    suspend fun executeTrade(sellerId: String, buyerId: String, resourceType: String, amount: Double, unitPrice: Double): Result<EconomicTransactionEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_CIVILIZATION)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        return civilizationEngine.executeNpcTrade(ownerUid, sellerId, buyerId, resourceType, amount, unitPrice)
    }

    suspend fun foundSettlementForNpc(npcId: String, name: String): Result<SettlementEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_CIVILIZATION)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val agent = multiAgentManager.agentProfiles.value.firstOrNull { it.id == npcId }
        val stl = civilizationEngine.foundOrUpdateSettlement(
            ownerUid = ownerUid,
            founderNpcId = npcId,
            proposedName = name,
            centerX = agent?.posX?.toFloat() ?: 0f,
            centerZ = agent?.posZ?.toFloat() ?: 0f,
            tickCount = labEngine.telemetry.value.tickCount
        )
        return Result.success(stl)
    }

    private fun computeLiveWorldFitness(assets: List<GeneratedAssetEntity>, energy: Double): Double {
        val activeEff = assets.filter { it.status == "ACTIVE" }.map { it.efficiencyScore }
        val avgAssetEff = if (activeEff.isNotEmpty()) activeEff.average() else 0.78
        return (avgAssetEff * 0.65 + energy * 0.35).coerceIn(0.25, 0.98)
    }
}
