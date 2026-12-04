package com.example.intelligence

import com.example.data.local.CandidateEvaluationEntity
import com.example.data.local.MemoryTier
import com.example.data.local.NpcLearningRecordEntity
import com.example.data.local.NpcMemoryEntity
import com.example.simulation.NpcActionState
import com.example.simulation.NpcTelemetry
import com.example.simulation.SimulationConfig
import java.util.UUID
import kotlin.math.abs

data class DecisionExplainabilityBundle(
    val selectedAction: NpcActionState,
    val calibratedConfidence: Float,
    val calibratedUncertainty: Float,
    val candidateEvaluations: List<CandidateEvaluationEntity>,
    val evidenceSummary: String,
    val primaryFactorSummary: String,
)

/**
 * Deterministic Decision Explainability & Calibrated Confidence Engine.
 * Evaluates every candidate action, logs score breakdowns & rejection reasons,
 * and calibrates confidence/uncertainty strictly from telemetry & historical data.
 */
class DecisionExplainabilityEngine {

    fun evaluateCandidates(
        ownerUid: String,
        npcId: String,
        decisionRecordId: String,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        recalledMemories: List<NpcMemoryEntity>,
        learningRecords: List<NpcLearningRecordEntity>,
        visibilityFactor: Float = 1.0f,
        stimulusPrompt: String? = null,
        forcedAction: NpcActionState? = null,
    ): DecisionExplainabilityBundle {
        val now = System.currentTimeMillis()
        val memIdsJson = recalledMemories.take(5).joinToString(prefix = "[", postfix = "]") { it.id }

        // Compute learned utility offsets only from owner-approved or current sandbox telemetry
        fun learnedDelta(action: NpcActionState): Float {
            val matching = learningRecords.filter { it.actionName == action.name && it.ownerApproved }
            if (matching.isEmpty()) return 0f
            val avgReward = matching.map { it.rewardScore }.average().toFloat()
            return (avgReward * 0.12f).coerceIn(-0.18f, 0.22f)
        }

        val beaconFactor = if (telemetry.nearestBeaconDistance < config.sensorRange * visibilityFactor) {
            (1f - (telemetry.nearestBeaconDistance / (config.sensorRange * visibilityFactor).coerceAtLeast(1f)))
                .coerceIn(0.15f, 1.0f) * config.curiosityWeight * 1.35f
        } else {
            0.22f * config.curiosityWeight
        }

        val energyPressure = (1f - telemetry.energy).coerceIn(0f, 1f) * 1.25f
        val reflectScore = if (telemetry.observerAttentionDetected || telemetry.contradictionFlagged) {
            0.91f
        } else {
            (telemetry.awarenessLevel * 0.6f + recalledMemories.count { it.tier == MemoryTier.REFLECTIVE.name } * 0.05f)
                .coerceIn(0.18f, 0.84f)
        }
        val patrolScore = 0.44f + config.explorationBias * 0.38f + (if (telemetry.raycastClearance > 2.5f) 0.08f else -0.10f)
        val interactScore = if (telemetry.nearestBeaconDistance > 3.0f && telemetry.energy > 0.45f) {
            0.52f + config.curiosityWeight * 0.28f
        } else {
            0.30f
        }
        val inspectScore = if (
            telemetry.experimentMode.allowsSourceInspection &&
            (!stimulusPrompt.isNullOrBlank() &&
                ("source" in stimulusPrompt.lowercase() || "code" in stimulusPrompt.lowercase() || "inspect" in stimulusPrompt.lowercase()))
        ) {
            0.96f
        } else if (telemetry.experimentMode.allowsSourceInspection && telemetry.contradictionFlagged) {
            0.88f
        } else {
            0.16f
        }

        val rawScores = listOf(
            NpcActionState.INVESTIGATE_BEACON to (beaconFactor + learnedDelta(NpcActionState.INVESTIGATE_BEACON)).coerceIn(0.05f, 1.0f),
            NpcActionState.CONSERVE_ENERGY to (energyPressure + learnedDelta(NpcActionState.CONSERVE_ENERGY)).coerceIn(0.05f, 1.0f),
            NpcActionState.REFLECT_METACOGNITION to (reflectScore + learnedDelta(NpcActionState.REFLECT_METACOGNITION)).coerceIn(0.05f, 1.0f),
            NpcActionState.PATROL_CHAMBER to (patrolScore + learnedDelta(NpcActionState.PATROL_CHAMBER)).coerceIn(0.05f, 1.0f),
            NpcActionState.INTERACT_OBJECT to (interactScore + learnedDelta(NpcActionState.INTERACT_OBJECT)).coerceIn(0.05f, 1.0f),
            NpcActionState.INSPECT_SOURCE to (inspectScore + learnedDelta(NpcActionState.INSPECT_SOURCE)).coerceIn(0.05f, 1.0f),
        ).sortedByDescending { it.second }

        val chosen = if (forcedAction != null && forcedAction != NpcActionState.HALTED_BY_OWNER) {
            forcedAction
        } else {
            rawScores.first().first
        }

        // Calibration math: confidence scales with top utility margin, visibility, and memory grounding,
        // penalized by contradictions and historical failure rate.
        val topScore = rawScores.first().second
        val secondScore = rawScores.getOrElse(1) { rawScores.first() }.second
        val margin = abs(topScore - secondScore).coerceIn(0f, 0.5f)
        val memoryGrounding = (recalledMemories.size / 6f).coerceIn(0f, 1f) * 0.14f
        val recentFailures = learningRecords.take(8).count { !it.outcomeSuccess } / 8f
        val contradictionPenalty = if (telemetry.contradictionFlagged) 0.24f else 0f
        val visibilityPenalty = (1f - visibilityFactor.coerceIn(0.25f, 1.0f)) * 0.25f

        val calibratedConfidence = (0.48f + margin * 0.85f + memoryGrounding - contradictionPenalty - visibilityPenalty - recentFailures * 0.18f)
            .coerceIn(0.12f, 0.96f)
        val calibratedUncertainty = (1f - calibratedConfidence).coerceIn(0.04f, 0.92f)

        val candidates = rawScores.map { (action, score) ->
            val isSelected = action == chosen
            val rejectReason = if (isSelected) {
                null
            } else {
                when {
                    action == NpcActionState.INSPECT_SOURCE && !telemetry.experimentMode.allowsSourceInspection ->
                        "Disallowed in ${telemetry.experimentMode.code}"
                    action == NpcActionState.CONSERVE_ENERGY && telemetry.energy > 0.6f ->
                        "Energy sufficient (${"%.0f".format(telemetry.energy * 100)}%); conservation unneeded"
                    else ->
                        "Outscored by ${chosen.label} (${"%.2f".format(topScore)} vs ${"%.2f".format(score)})"
                }
            }
            CandidateEvaluationEntity(
                id = "cand_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                ownerUid = ownerUid,
                decisionRecordId = decisionRecordId,
                npcId = npcId,
                actionName = action.name,
                utilityScore = score.toDouble(),
                confidence = if (isSelected) calibratedConfidence.toDouble() else (calibratedConfidence * (score / topScore.coerceAtLeast(0.1f))).toDouble().coerceIn(0.05, 0.9),
                uncertainty = if (isSelected) calibratedUncertainty.toDouble() else (1.0 - (score * 0.65)).coerceIn(0.15, 0.95),
                selected = isSelected,
                rejectionReason = rejectReason,
                evidenceSummary = "beaconDist=${"%.2f".format(telemetry.nearestBeaconDistance)}m, energy=${"%.0f".format(telemetry.energy * 100)}%, clearance=${"%.2f".format(telemetry.raycastClearance)}m, vis=${"%.2f".format(visibilityFactor)}",
                memoryRefsJson = memIdsJson,
                createdAtMs = now
            )
        }

        val evidenceSummary = "Selected ${chosen.label} (score=${"%.2f".format(topScore)}, margin=${"%.2f".format(margin)}, memories=${recalledMemories.size}, vis=${"%.2f".format(visibilityFactor)})."
        val factorSummary = "Primary factors: energy=${"%.0f".format(telemetry.energy * 100)}%, curiosity=${"%.2f".format(config.curiosityWeight)}, beacon=${telemetry.nearestBeaconId}, contradiction=${telemetry.contradictionFlagged}"

        return DecisionExplainabilityBundle(
            selectedAction = chosen,
            calibratedConfidence = calibratedConfidence,
            calibratedUncertainty = calibratedUncertainty,
            candidateEvaluations = candidates,
            evidenceSummary = evidenceSummary,
            primaryFactorSummary = factorSummary,
        )
    }
}
