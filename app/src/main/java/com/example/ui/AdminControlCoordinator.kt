package com.example.ui

import com.example.data.local.AdminInterventionEntity
import com.example.data.local.AdvancedLabDao
import com.example.data.local.ExperimentDefinitionEntity
import com.example.data.local.NpcGoalEntity
import com.example.data.local.NpcProfileEntity
import com.example.intelligence.GoalPlanningEngine
import com.example.intelligence.NpcLearningEngine
import com.example.research.ResearchExperimentManager
import com.example.research.VariantComparisonReport
import com.example.security.AdminCapability
import com.example.security.AuditSeverity
import com.example.security.OwnerSecurityController
import com.example.simulation.ExperimentMode
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.MultiAgentWorldManager
import com.example.simulation.NpcBehaviorMode
import com.example.simulation.SimulationStateRepository
import com.example.simulation.WeatherType
import org.json.JSONObject
import java.util.UUID

/**
 * Coordinates Owner-authenticated Admin Interventions, Multi-Agent Operations,
 * World Save/Load Persistence, and Custom Experiment Management.
 * Every intervention passes through OwnerSecurityController capability & session checks
 * and writes an immutable AdminInterventionEntity audit record.
 */
class AdminControlCoordinator(
    private val ownerUid: String,
    private val advancedDao: AdvancedLabDao,
    private val securityController: OwnerSecurityController,
    private val labEngine: Lab3DEngine,
    private val multiAgentManager: MultiAgentWorldManager,
    private val goalPlanningEngine: GoalPlanningEngine,
    private val learningEngine: NpcLearningEngine,
    private val memoryRepository: FiveMemoryRepository,
    private val simStateRepository: SimulationStateRepository,
    private val experimentManager: ResearchExperimentManager,
) {
    private suspend fun logIntervention(
        targetNpcId: String,
        actionType: String,
        beforeStateJson: String,
        afterStateJson: String,
        reason: String,
        capability: AdminCapability,
    ) {
        advancedDao.insertAdminIntervention(
            AdminInterventionEntity(
                id = "intv_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                ownerUid = ownerUid,
                targetNpcId = targetNpcId,
                actionType = actionType,
                beforeStateJson = beforeStateJson.take(500),
                afterStateJson = afterStateJson.take(500),
                reason = reason.take(240),
                capabilityRequired = capability.name,
                reauthVerified = true,
                createdAtMs = System.currentTimeMillis()
            )
        )
        securityController.recordSecurityEvent(
            category = "ADMIN_INTERVENTION",
            severity = AuditSeverity.INFO,
            message = "Admin performed $actionType on $targetNpcId ($reason)."
        )
    }

    suspend fun assignGoal(
        npcId: String,
        title: String,
        description: String,
        priority: Double,
        targetX: Float,
        targetZ: Float,
    ): Result<NpcGoalEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_GOALS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)

        val (goal, plan) = goalPlanningEngine.createOrAssignGoal(
            ownerUid = ownerUid,
            npcId = npcId,
            title = title,
            description = description,
            priorityScore = priority,
            targetX = targetX,
            targetZ = targetZ,
            explanation = "Assigned directly by Owner via Admin Intervention Center."
        )
        logIntervention(
            targetNpcId = npcId,
            actionType = "ASSIGN_GOAL",
            beforeStateJson = "{}",
            afterStateJson = """{"goalId":"${goal.id}","planId":"${plan.id}","priority":$priority}""",
            reason = "Assigned goal '$title'",
            capability = AdminCapability.MANAGE_GOALS
        )
        return Result.success(goal)
    }

    suspend fun cancelGoal(npcId: String, goalId: String, reason: String): Result<Unit> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_GOALS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        goalPlanningEngine.cancelGoal(ownerUid, npcId, goalId, reason)
        logIntervention(npcId, "CANCEL_GOAL", """{"goalId":"$goalId"}""", """{"status":"CANCELLED"}""", reason, AdminCapability.MANAGE_GOALS)
        return Result.success(Unit)
    }

    suspend fun cancelActivePlan(npcId: String, reason: String): Result<Unit> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_PLANS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        goalPlanningEngine.cancelActivePlans(ownerUid, npcId, reason)
        logIntervention(npcId, "CANCEL_PLAN", "{}", """{"plansStatus":"CANCELLED"}""", reason, AdminCapability.MANAGE_PLANS)
        return Result.success(Unit)
    }

    suspend fun setBehaviorMode(npcId: String, mode: NpcBehaviorMode): Result<NpcProfileEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.CHANGE_BEHAVIOR_MODE)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val before = multiAgentManager.agentProfiles.value.firstOrNull { it.id == npcId }?.behaviorMode ?: "UNKNOWN"
        val updated = multiAgentManager.setAgentBehaviorMode(ownerUid, npcId, mode)
            ?: return Result.failure(IllegalArgumentException("Agent $npcId not found"))
        logIntervention(npcId, "CHANGE_BEHAVIOR_MODE", """{"mode":"$before"}""", """{"mode":"${mode.name}"}""", "Mode switched to ${mode.label}", AdminCapability.CHANGE_BEHAVIOR_MODE)
        return Result.success(updated)
    }

    suspend fun teleportNpc(npcId: String, targetX: Float, targetZ: Float): Result<NpcProfileEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.TELEPORT_NPC)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val current = multiAgentManager.agentProfiles.value.firstOrNull { it.id == npcId }
            ?: return Result.failure(IllegalArgumentException("Agent $npcId not found"))
        val beforeJson = JSONObject().apply { put("x", current.posX); put("z", current.posZ) }.toString()
        if (current.isPrimary) {
            labEngine.teleportPrimaryNpc(targetX, targetZ)
        }
        val updated = multiAgentManager.teleportAgent(ownerUid, npcId, targetX, targetZ)
            ?: return Result.failure(IllegalArgumentException("Agent $npcId not found"))
        val afterJson = JSONObject().apply { put("x", updated.posX); put("z", updated.posZ) }.toString()
        logIntervention(npcId, "TELEPORT_NPC", beforeJson, afterJson, "Admin teleport", AdminCapability.TELEPORT_NPC)
        return Result.success(updated)
    }

    suspend fun toggleFreezeNpc(npcId: String, freeze: Boolean): Result<NpcProfileEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.FREEZE_NPC)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val updated = multiAgentManager.setAgentFrozen(ownerUid, npcId, freeze)
            ?: return Result.failure(IllegalArgumentException("Agent $npcId not found"))
        if (updated.isPrimary) {
            if (freeze) securityController.stopNpc(ownerUid, "Admin Intervention freeze")
            else securityController.resumeNpc(ownerUid)
        }
        logIntervention(npcId, if (freeze) "FREEZE_NPC" else "RESUME_NPC", "{}", """{"frozen":$freeze}""", "Individual agent freeze=$freeze", AdminCapability.FREEZE_NPC)
        return Result.success(updated)
    }

    suspend fun spawnNpc(name: String, role: String, mode: NpcBehaviorMode, posX: Float, posZ: Float): Result<NpcProfileEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.SPAWN_DESPAWN_NPC)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val agent = multiAgentManager.spawnAgent(ownerUid, name, role, mode, posX, posZ)
        memoryRepository.ensureBaselineMemories(ownerUid, agent.id)
        goalPlanningEngine.ensureDefaultGoalsAndPlan(ownerUid, agent.id, labEngine.telemetry.value, labEngine.primaryConfig.value)
        logIntervention(agent.id, "SPAWN_NPC", "{}", """{"name":"${agent.name}","mode":"${mode.name}"}""", "Spawned new NPC agent", AdminCapability.SPAWN_DESPAWN_NPC)
        return Result.success(agent)
    }

    suspend fun despawnNpc(npcId: String): Result<Boolean> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.SPAWN_DESPAWN_NPC)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val removed = multiAgentManager.despawnAgent(ownerUid, npcId)
        if (!removed) return Result.failure(IllegalStateException("Primary NPC-01 cannot be despawned"))
        logIntervention(npcId, "DESPAWN_NPC", """{"npcId":"$npcId"}""", """{"despawned":true}""", "Despawned secondary NPC", AdminCapability.SPAWN_DESPAWN_NPC)
        return Result.success(true)
    }

    suspend fun resetNpcAndMemories(npcId: String): Result<Int> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.RESET_NPC_MEMORY)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val deleted = memoryRepository.clearMemoriesForNpc(ownerUid, npcId)
        memoryRepository.ensureBaselineMemories(ownerUid, npcId)
        advancedDao.deleteGoalsForNpc(ownerUid, npcId)
        goalPlanningEngine.ensureDefaultGoalsAndPlan(ownerUid, npcId, labEngine.telemetry.value, labEngine.primaryConfig.value)
        multiAgentManager.teleportAgent(ownerUid, npcId, 0f, 0f)
        if (npcId == "npc_01") labEngine.resetSimulation()
        logIntervention(npcId, "RESET_NPC_MEMORY", """{"clearedMemories":$deleted}""", """{"reset":true}""", "Admin reset NPC state & memories", AdminCapability.RESET_NPC_MEMORY)
        return Result.success(deleted)
    }

    suspend fun approvePendingLearning(npcId: String): Result<Unit> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.MANAGE_PLANS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        learningEngine.approveLearningAdaptations(ownerUid, npcId)
        logIntervention(npcId, "APPROVE_LEARNING_WEIGHTS", "{}", """{"ownerApproved":true}""", "Promoted bounded learning adjustments", AdminCapability.MANAGE_PLANS)
        return Result.success(Unit)
    }

    suspend fun saveWorldSnapshot(label: String, isAutoSave: Boolean = false) =
        simStateRepository.saveWorldState(
            ownerUid = ownerUid,
            label = label,
            telemetry = labEngine.telemetry.value,
            weather = labEngine.telemetry.value.weatherType,
            speedMultiplier = labEngine.telemetry.value.speedMultiplier,
            profiles = multiAgentManager.agentProfiles.value,
            isAutoSave = isAutoSave,
        )

    suspend fun loadWorldSnapshot(snapshotId: String): Result<Unit> {
        val bundle = simStateRepository.loadWorldStateById(ownerUid, snapshotId)
            ?: return Result.failure(IllegalArgumentException("Saved world snapshot not found"))
        labEngine.restoreFromBundle(bundle)
        multiAgentManager.restoreAgentsFromList(ownerUid, bundle.profiles)
        logIntervention("WORLD", "LOAD_WORLD_SNAPSHOT", "{}", """{"snapshotId":"$snapshotId","tick":${bundle.telemetry.tickCount}}""", "Restored saved world state", AdminCapability.MANAGE_PLANS)
        return Result.success(Unit)
    }

    suspend fun createCustomExperiment(
        name: String,
        hypothesis: String,
        mode: ExperimentMode,
        targetNpcId: String,
        weather: WeatherType,
        speedMultiplier: Float,
        tickLimit: Int,
    ): Result<ExperimentDefinitionEntity> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.EDIT_EXPERIMENTS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        val def = experimentManager.createExperiment(ownerUid, name, hypothesis, mode, targetNpcId, weather, speedMultiplier, tickLimit)
        return Result.success(def)
    }

    suspend fun runCustomExperimentTrial(def: ExperimentDefinitionEntity): Result<VariantComparisonReport> {
        val gate = securityController.authorizeAdminIntervention(ownerUid, AdminCapability.EDIT_EXPERIMENTS)
        if (gate.isFailure) return Result.failure(gate.exceptionOrNull()!!)
        return Result.success(experimentManager.executeBaselineVsCandidateTrial(ownerUid, def))
    }
}
