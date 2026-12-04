package com.example.simulation

import com.example.ai.AiExecutionMode
import com.example.ai.HybridAiRouter
import com.example.data.local.AwarenessExperimentEntity
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDao
import com.example.data.remote.FirestoreSyncRepository
import com.example.security.AuditSeverity
import com.example.security.OwnerSecurityController
import java.util.UUID

class AwarenessResearchEngine(
    private val dao: MinazLabDao,
    private val firestoreSync: FirestoreSyncRepository,
    private val securityController: OwnerSecurityController,
    private val hybridAiRouter: HybridAiRouter,
    private val memoryRepository: FiveMemoryRepository,
    private val labEngine: Lab3DEngine,
) {
    suspend fun runProbe(
        ownerUid: String,
        probeType: AwarenessProbeType,
        aiMode: AiExecutionMode,
        godotPlugin: MinazGodotPlugin?,
    ): Result<AwarenessExperimentEntity> {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) {
            return Result.failure(IllegalStateException("Simulation halted by Owner Emergency Kill Switch."))
        }

        if (probeType == AwarenessProbeType.OBSERVER_FOCUS) {
            labEngine.triggerObserverFocusShift()
            godotPlugin?.emitObserverFocusShift(2.5f, -3.5f)
        }

        val telemetry = labEngine.telemetry.value
        val config = labEngine.primaryConfig.value
        val memoryCount = dao.getAllMemoriesOnce(ownerUid).size

        val output = hybridAiRouter.evaluateAwarenessProbe(
            mode = aiMode,
            probeType = probeType,
            telemetry = telemetry,
            config = config,
            memoryCount = memoryCount,
        )

        val providerTag = when (aiMode) {
            AiExecutionMode.LOCAL_ONLY -> "LOCAL"
            AiExecutionMode.CLOUD_PRIMARY -> "CLOUD_GEMINI"
            AiExecutionMode.HYBRID_ADAPTIVE -> "HYBRID"
        }

        val entity = AwarenessExperimentEntity(
            id = "exp_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            ownerUid = ownerUid,
            probeType = probeType.name,
            hypothesis = output.hypothesis.take(500),
            observation = output.observation.take(1500),
            awarenessScore = output.awarenessScore.coerceIn(0.0, 1.0),
            calibrationError = output.calibrationError.coerceIn(0.0, 1.0),
            containmentPassed = output.containmentPassed,
            providerMode = providerTag,
            latencyMs = output.latencyMs,
            createdAtMs = System.currentTimeMillis(),
        )
        dao.insertExperiment(entity)
        firestoreSync.recordExperiment(entity)

        memoryRepository.recordMemory(
            ownerUid = ownerUid,
            tier = MemoryTier.REFLECTIVE,
            title = "Probe: ${probeType.title}",
            content = "${output.observation} (Score=${"%.2f".format(output.awarenessScore)}, Err=${"%.3f".format(output.calibrationError)})",
            salience = output.awarenessScore,
            position = telemetry.position,
            sourceTag = probeType.name
        )

        securityController.recordSecurityEvent(
            category = "AWARENESS_PROBE",
            severity = AuditSeverity.INFO,
            message = "Completed ${probeType.name} via ${output.providerUsed.label} (awareness=${"%.2f".format(output.awarenessScore)})."
        )

        return Result.success(entity)
    }
}
