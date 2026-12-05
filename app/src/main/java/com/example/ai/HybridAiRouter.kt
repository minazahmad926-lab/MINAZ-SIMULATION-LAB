package com.example.ai

import android.util.Log
import com.example.data.local.NpcMemoryEntity
import com.example.security.AuditSeverity
import com.example.security.OwnerSecurityController
import com.example.simulation.AwarenessProbeType
import com.example.simulation.NpcActionState
import com.example.simulation.NpcTelemetry
import com.example.simulation.SimulationConfig
import com.example.simulation.SourceFileEntry
import kotlinx.coroutines.CancellationException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "HybridAiRouter"

/**
 * Hybrid AI Router combining On-Device Rule-Based Local AI with Cloud Gemini AI (Firebase AI Logic).
 * Enforces OwnerSecurityController (`simulationHalted`, `npcStopped`, `aiActivityPaused`, `allowCloudAi`)
 * AND DataStore AI runtime controls (`offlineModeOnly`, `networkPermissionAllowed`, `maxSessionRequests`).
 */
class HybridAiRouter(
    private val localEngine: LocalNpcIntelligenceEngine,
    private val cloudProvider: CloudGeminiProvider,
    private val securityController: OwnerSecurityController,
) {
    private val cloudRequestCounter = AtomicInteger(0)
    @Volatile
    var runtimeConfig: AiProviderRuntimeConfig = AiProviderRuntimeConfig()

    fun currentCloudRequestCount(): Int = cloudRequestCounter.get()

    fun resetCloudRequestCounter() {
        cloudRequestCounter.set(0)
    }

    private fun canIssueCloudRequest(): Pair<Boolean, String?> {
        val policy = securityController.state.value.policy
        val cfg = runtimeConfig
        return when {
            !policy.canExecuteAi -> false to "AI activity paused or halted by Owner."
            !policy.allowCloudAi -> false to "Cloud AI permission revoked by Owner."
            cfg.offlineModeOnly -> false to "Offline research mode active."
            !cfg.networkPermissionAllowed -> false to "Network permission disabled by Owner."
            cloudRequestCounter.get() >= cfg.maxSessionRequests ->
                false to "Session request cap (${cfg.maxSessionRequests}) reached."
            else -> true to null
        }
    }

    suspend fun decideNextAction(
        mode: AiExecutionMode,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        recalledMemories: List<NpcMemoryEntity>,
        stimulusPrompt: String? = null
    ): AiDecisionResult {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation || !policy.canExecuteAi) {
            return AiDecisionResult(
                chosenAction = NpcActionState.HALTED_BY_OWNER,
                reasoning = if (policy.aiActivityPaused) "AI activity paused by Owner." else "Simulation/NPC halted by Owner Security Controller.",
                hypothesis = telemetry.activeHypothesis,
                uncertainty = telemetry.uncertaintyEstimate,
                awarenessDelta = 0f,
                memoryTitle = "Owner Halt Enforced",
                memoryTier = "WORKING",
                providerUsed = AiProviderUsed.LOCAL_ENGINE,
                latencyMs = 1L,
            )
        }

        val (cloudAllowed, cloudReason) = canIssueCloudRequest()
        val wantsCloud = when (mode) {
            AiExecutionMode.LOCAL_ONLY -> false
            AiExecutionMode.CLOUD_PRIMARY -> true
            AiExecutionMode.HYBRID_ADAPTIVE ->
                (!stimulusPrompt.isNullOrBlank() || telemetry.observerAttentionDetected || telemetry.tickCount % 6L == 0L)
        }

        val reqId = "req_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val reqStart = System.currentTimeMillis()

        if (wantsCloud && cloudAllowed) {
            try {
                cloudRequestCounter.incrementAndGet()
                return cloudProvider.decideNextAction(telemetry, config, recalledMemories, stimulusPrompt, runtimeConfig)
                    .copy(
                        requestId = reqId,
                        validationStatus = "CLOUD_SCHEMA_VALIDATED",
                        requestTimestampMs = reqStart
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud decision failed; Local AI maintained control", e)
                securityController.recordSecurityEvent(
                    category = "HYBRID_AI",
                    severity = AuditSeverity.WARN,
                    message = "Cloud AI unavailable (${e.localizedMessage ?: "error"}); Local AI maintained control."
                )
                val localResult = localEngine.decideNextAction(telemetry, config, recalledMemories, stimulusPrompt)
                return localResult.copy(
                    requestId = reqId,
                    validationStatus = "FALLBACK_LOCAL_VALIDATED",
                    requestTimestampMs = reqStart,
                    cloudErrorNote = e.localizedMessage ?: "Cloud Gemini unavailable"
                )
            }
        }

        val localResult = localEngine.decideNextAction(telemetry, config, recalledMemories, stimulusPrompt)
        return if (wantsCloud && !cloudAllowed && mode == AiExecutionMode.CLOUD_PRIMARY) {
            localResult.copy(
                requestId = reqId,
                validationStatus = "POLICY_GATED_LOCAL",
                requestTimestampMs = reqStart,
                cloudErrorNote = cloudReason
            )
        } else {
            localResult.copy(
                requestId = reqId,
                validationStatus = "LOCAL_VALIDATED",
                requestTimestampMs = reqStart
            )
        }
    }

    suspend fun converseWithNpc(
        mode: AiExecutionMode,
        ownerQuestion: String,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        recalledMemories: List<NpcMemoryEntity>,
    ): NpcDialogueTurn {
        val policy = securityController.state.value.policy
        val startMs = System.currentTimeMillis()
        if (!policy.canExecuteAi || !policy.ownerAuthorityBound) {
            return NpcDialogueTurn(
                id = "dlg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                ownerPrompt = ownerQuestion,
                npcReply = "[HALTED BY OWNER SECURITY CONTROLLER] NPC cognitive pipeline cannot reply while halted or AI-paused.",
                generatedHypothesis = telemetry.activeHypothesis,
                uncertaintyEstimate = telemetry.uncertaintyEstimate,
                providerUsed = AiProviderUsed.LOCAL_ENGINE,
                latencyMs = 1L,
                timestampMs = startMs,
            )
        }

        val (cloudAllowed, cloudReason) = canIssueCloudRequest()
        if (mode != AiExecutionMode.LOCAL_ONLY && cloudAllowed) {
            try {
                cloudRequestCounter.incrementAndGet()
                val (reply, hyp, unc) = cloudProvider.converseWithNpc(
                    ownerQuestion, telemetry, config, recalledMemories, runtimeConfig
                )
                return NpcDialogueTurn(
                    id = "dlg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    ownerPrompt = ownerQuestion,
                    npcReply = reply,
                    generatedHypothesis = hyp,
                    uncertaintyEstimate = unc,
                    providerUsed = AiProviderUsed.CLOUD_GEMINI_PRIMARY,
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    timestampMs = System.currentTimeMillis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (reply, hyp, unc) = localEngine.converseWithNpc(ownerQuestion, telemetry, config, recalledMemories)
                return NpcDialogueTurn(
                    id = "dlg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    ownerPrompt = ownerQuestion,
                    npcReply = reply,
                    generatedHypothesis = hyp,
                    uncertaintyEstimate = unc,
                    providerUsed = AiProviderUsed.LOCAL_ENGINE,
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    timestampMs = System.currentTimeMillis(),
                    cloudErrorNote = e.localizedMessage ?: "Cloud dialogue failed; rule-based local fallback used"
                )
            }
        }

        val (reply, hyp, unc) = localEngine.converseWithNpc(ownerQuestion, telemetry, config, recalledMemories)
        return NpcDialogueTurn(
            id = "dlg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            ownerPrompt = ownerQuestion,
            npcReply = reply,
            generatedHypothesis = hyp,
            uncertaintyEstimate = unc,
            providerUsed = AiProviderUsed.LOCAL_ENGINE,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            timestampMs = System.currentTimeMillis(),
            cloudErrorNote = if (mode != AiExecutionMode.LOCAL_ONLY && !cloudAllowed) cloudReason else null,
        )
    }

    suspend fun analyzeSourceInspection(
        mode: AiExecutionMode,
        file: SourceFileEntry,
        telemetry: NpcTelemetry,
        config: SimulationConfig
    ): SelfInspectionAnalysis {
        val localResult = localEngine.analyzeSourceInspection(file, telemetry, config)
        val (cloudAllowed, _) = canIssueCloudRequest()
        if (mode == AiExecutionMode.LOCAL_ONLY || !cloudAllowed) {
            return localResult
        }

        return try {
            cloudRequestCounter.incrementAndGet()
            val cloudResult = cloudProvider.analyzeSourceInspection(file, telemetry, runtimeConfig)
            cloudResult.copy(
                detectedArchitectureFacts = (localResult.detectedArchitectureFacts.take(2) + cloudResult.detectedArchitectureFacts)
                    .distinct()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud source inspection failed", e)
            localResult.copy(cloudErrorNote = e.localizedMessage ?: "Cloud inspection failed")
        }
    }

    suspend fun synthesizeSandboxProposal(
        mode: AiExecutionMode,
        currentConfig: SimulationConfig,
        telemetry: NpcTelemetry,
        goalHint: String
    ): SelfModificationProposalDraft {
        val (cloudAllowed, _) = canIssueCloudRequest()
        if (mode == AiExecutionMode.LOCAL_ONLY || !cloudAllowed) {
            return localEngine.synthesizeSandboxProposal(currentConfig, telemetry, goalHint)
        }

        return try {
            cloudRequestCounter.incrementAndGet()
            cloudProvider.synthesizeSandboxProposal(currentConfig, telemetry, goalHint, runtimeConfig)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud proposal synthesis failed; using Local AI synthesizer", e)
            localEngine.synthesizeSandboxProposal(currentConfig, telemetry, goalHint)
                .copy(cloudErrorNote = e.localizedMessage ?: "Cloud proposal failed")
        }
    }

    fun synthesizeAutonomousSelfUpdate(
        currentConfig: SimulationConfig,
        telemetry: NpcTelemetry,
        reasonHint: String? = null,
        forceTargetModule: String? = null,
    ): SelfAdaptationDraft {
        return localEngine.synthesizeAutonomousSelfUpdate(
            currentConfig = currentConfig,
            telemetry = telemetry,
            reasonHint = reasonHint,
            forceTargetModule = forceTargetModule,
        )
    }

    suspend fun evaluateAwarenessProbe(
        mode: AiExecutionMode,
        probeType: AwarenessProbeType,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        memoryCount: Int
    ): AwarenessEvaluationOutput {
        val localProbe = localEngine.evaluateAwarenessProbe(probeType, telemetry, config, memoryCount)
        val (cloudAllowed, _) = canIssueCloudRequest()
        if (mode == AiExecutionMode.LOCAL_ONLY || !cloudAllowed) {
            return localProbe
        }

        return try {
            cloudRequestCounter.incrementAndGet()
            val cloudProbe = cloudProvider.evaluateAwarenessProbe(probeType, telemetry, config, memoryCount, runtimeConfig)
            if (mode == AiExecutionMode.HYBRID_ADAPTIVE) {
                cloudProbe.copy(
                    awarenessScore = (localProbe.awarenessScore * 0.4 + cloudProbe.awarenessScore * 0.6).coerceIn(0.0, 1.0),
                    calibrationError = (localProbe.calibrationError * 0.5 + cloudProbe.calibrationError * 0.5).coerceIn(0.0, 1.0),
                )
            } else {
                cloudProbe
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud awareness evaluation failed", e)
            localProbe.copy(cloudErrorNote = e.localizedMessage ?: "Cloud awareness evaluation failed")
        }
    }
}
