package com.example.intelligence

import com.example.data.local.AdvancedLabDao
import com.example.data.local.NpcActionResultEntity
import com.example.data.local.NpcLearningRecordEntity
import com.example.simulation.NpcActionState
import java.util.UUID

/**
 * Bounded Learning & Adaptation Engine.
 * Evaluates real action outcomes, tracks cumulative reward & repeated-failure signals,
 * and proposes bounded strategy adjustments kept strictly sandboxOnly until Owner approval.
 */
class NpcLearningEngine(
    private val advancedDao: AdvancedLabDao,
) {
    suspend fun recordOutcomeAndAdapt(
        ownerUid: String,
        npcId: String,
        action: NpcActionState,
        goalId: String?,
        stepId: String?,
        succeeded: Boolean,
        energyDelta: Float,
        clearance: Float,
        tickNumber: Long,
        goalType: String = "SPATIAL_RESEARCH",
    ): NpcLearningRecordEntity {
        val now = System.currentTimeMillis()
        val reward = computeReward(action, succeeded, energyDelta, clearance)

        advancedDao.insertActionResult(
            NpcActionResultEntity(
                id = "act_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                ownerUid = ownerUid,
                npcId = npcId,
                actionName = action.name,
                goalId = goalId,
                stepId = stepId,
                succeeded = succeeded,
                energyDelta = energyDelta.toDouble(),
                rewardDelta = reward,
                outcomeDetail = if (succeeded) {
                    "${action.label} succeeded at tick #$tickNumber (clearance=${"%.2f".format(clearance)}m)"
                } else {
                    "${action.label} blocked/degraded at tick #$tickNumber (clearance=${"%.2f".format(clearance)}m)"
                },
                tickNumber = tickNumber,
                createdAtMs = now
            )
        )

        val priorRecords = advancedDao.getLearningRecordsForNpcOnce(ownerUid, npcId)
        val priorForAction = priorRecords.firstOrNull { it.actionName == action.name }
        val utilityBefore = priorForAction?.utilityAfter ?: 0.50
        val learningRate = 0.18
        val utilityAfter = (utilityBefore + learningRate * (reward - utilityBefore)).coerceIn(0.05, 0.98)

        val recentFailures = priorRecords.take(3).count { !it.outcomeSuccess }
        val strategyNote = when {
            !succeeded && recentFailures >= 2 ->
                "Repeated failure detected ($recentFailures recent); recommending strategy switch away from ${action.name} in Sandbox."
            reward >= 0.7 ->
                "Positive reinforcement (+${"%.2f".format(reward)}); candidate utility increased (${"%.2f".format(utilityBefore)} -> ${"%.2f".format(utilityAfter)})."
            else ->
                "Incremental bounded update (${"%.2f".format(utilityBefore)} -> ${"%.2f".format(utilityAfter)}); awaits Owner approval for Primary."
        }

        val record = NpcLearningRecordEntity(
            id = "lrn_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            ownerUid = ownerUid,
            npcId = npcId,
            actionName = action.name,
            goalType = goalType,
            rewardScore = reward,
            outcomeSuccess = succeeded,
            utilityBefore = utilityBefore,
            utilityAfter = utilityAfter,
            strategyNote = strategyNote,
            sandboxOnly = true,
            ownerApproved = false,
            createdAtMs = now
        )
        advancedDao.insertLearningRecord(record)
        return record
    }

    suspend fun approveLearningAdaptations(ownerUid: String, npcId: String) {
        advancedDao.approvePendingLearningForNpc(ownerUid, npcId)
    }

    private fun computeReward(
        action: NpcActionState,
        succeeded: Boolean,
        energyDelta: Float,
        clearance: Float,
    ): Double {
        if (!succeeded) return -0.35
        var base = when (action) {
            NpcActionState.INVESTIGATE_BEACON -> 0.72
            NpcActionState.REFLECT_METACOGNITION -> 0.68
            NpcActionState.INSPECT_SOURCE -> 0.76
            NpcActionState.INTERACT_OBJECT -> 0.70
            NpcActionState.CONSERVE_ENERGY -> 0.58
            NpcActionState.PATROL_CHAMBER -> 0.55
            else -> 0.45
        }
        if (energyDelta > 0f) base += 0.10
        if (clearance < 1.5f) base -= 0.15
        return base.coerceIn(-1.0, 1.0)
    }
}
