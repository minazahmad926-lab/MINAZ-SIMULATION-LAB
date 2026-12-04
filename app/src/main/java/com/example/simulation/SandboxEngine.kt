package com.example.simulation

import android.content.Context
import com.example.ai.AiExecutionMode
import com.example.ai.HybridAiRouter
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDao
import com.example.data.local.ModificationProposalEntity
import com.example.data.local.PrimarySnapshotEntity
import com.example.data.remote.FirestoreSyncRepository
import com.example.security.AuditSeverity
import com.example.security.ModificationFirewall
import com.example.security.OwnerSecurityController
import java.io.File
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Isolated Sandbox Testing & Restricted Self-Modification Engine.
 *
 * Supports BOTH self-modification modes:
 * 1. Autonomous Sandbox Mode: creates a disposable isolated workspace (`filesDir/sandboxes/{runId}`),
 *    runs a 120-tick isolated 3D physics benchmark, scores fitness/safety, and disposes the workspace
 *    without touching the primary simulation.
 * 2. Primary Promotion Mode: queues verified candidates for explicit Owner approval & signature.
 *    Primary config changes create versioned snapshots for instant Owner Rollback.
 */
class SandboxEngine(
    private val context: Context,
    private val dao: MinazLabDao,
    private val firestoreSync: FirestoreSyncRepository,
    private val securityController: OwnerSecurityController,
    private val hybridAiRouter: HybridAiRouter,
    private val memoryRepository: FiveMemoryRepository,
    private val labEngine: Lab3DEngine,
) {
    suspend fun ensureInitialPrimarySnapshot(ownerUid: String) {
        val existing = dao.getSnapshotsOnce(ownerUid)
        if (existing.isNotEmpty()) {
            val active = existing.firstOrNull { it.active } ?: existing.first()
            val activeConfig = SimulationConfig.fromJson(active.configJson)
            labEngine.setPrimaryConfig(activeConfig, active.versionNumber)
            writeActivePrimaryConfigFile(activeConfig, active.versionNumber)
            return
        }
        val baseline = SimulationConfig()
        val json = baseline.toJson()
        val now = System.currentTimeMillis()
        val snap = PrimarySnapshotEntity(
            id = "snap_v1_${UUID.randomUUID().toString().replace("-", "").take(8)}",
            ownerUid = ownerUid,
            versionNumber = 1L,
            label = "Baseline Primary v1",
            configJson = json,
            integrityDigest = securityController.computeConfigDigest(json),
            active = true,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertSnapshot(snap)
        firestoreSync.saveSnapshot(snap)
        labEngine.setPrimaryConfig(baseline, 1L)
        writeActivePrimaryConfigFile(baseline, 1L)
    }

    suspend fun runAutonomousSandboxExperiment(
        ownerUid: String,
        aiMode: AiExecutionMode,
        goalHint: String,
    ): Result<Pair<ModificationProposalEntity, SandboxRunReport>> {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) {
            return Result.failure(IllegalStateException("Simulation halted by Owner Security Controller."))
        }
        if (!policy.allowSandboxSelfMod) {
            securityController.recordSecurityEvent(
                category = "SANDBOX_GATE",
                severity = AuditSeverity.BLOCKED,
                message = "Autonomous sandbox run blocked: capability disabled by Owner."
            )
            return Result.failure(SecurityException("Sandbox self-modification disabled by Owner."))
        }

        val currentConfig = labEngine.primaryConfig.value
        val telemetry = labEngine.telemetry.value

        val draft = hybridAiRouter.synthesizeSandboxProposal(
            mode = aiMode,
            currentConfig = currentConfig,
            telemetry = telemetry,
            goalHint = goalHint.ifBlank { "Optimize beacon scan coverage while minimizing pillar collisions" }
        )

        val candidateMutation = ModificationFirewall.CandidateMutation(
            targetModule = draft.targetModule,
            patrolSpeed = draft.proposedConfig.patrolSpeed,
            sensorRange = draft.proposedConfig.sensorRange,
            curiosityWeight = draft.proposedConfig.curiosityWeight,
            reflectionIntervalSec = draft.proposedConfig.reflectionIntervalSec,
            explorationBias = draft.proposedConfig.explorationBias,
            behaviorRuleCode = draft.proposedConfig.behaviorRuleCode,
        )
        val verdict = securityController.evaluateCandidateMutation(candidateMutation, forSandbox = true)

        val runId = "sbx_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val report = executeDisposableSandboxBenchmark(
            runId = runId,
            baseline = currentConfig,
            candidate = draft.proposedConfig,
            targetModule = draft.targetModule,
            verdict = verdict,
            summary = draft.summary,
        )

        val now = System.currentTimeMillis()
        val proposal = ModificationProposalEntity(
            id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            ownerUid = ownerUid,
            mode = "AUTONOMOUS_SANDBOX",
            targetModule = draft.targetModule,
            summary = draft.summary.take(400),
            diffPayload = report.diffPayload.take(4000),
            proposedConfigJson = draft.proposedConfig.toJson(),
            firewallPassed = verdict.passed,
            firewallNotes = if (verdict.passed) "Firewall cleared" else verdict.violations.joinToString("; "),
            sandboxFitness = report.candidateFitness,
            sandboxTicksExecuted = report.ticksExecuted,
            status = "SANDBOX_TESTED",
            ownerSignature = null,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertProposal(proposal)
        firestoreSync.createProposal(proposal)

        memoryRepository.recordMemory(
            ownerUid = ownerUid,
            tier = MemoryTier.PROCEDURAL,
            title = "Sandbox Run: ${draft.targetModule}",
            content = "Fitness ${"%.2f".format(report.baselineFitness)} -> ${"%.2f".format(report.candidateFitness)} " +
                "over ${report.ticksExecuted} ticks (${draft.providerUsed.label}). Firewall=${verdict.passed}.",
            salience = report.candidateFitness,
            position = telemetry.position,
            sourceTag = "sandbox_runner"
        )

        return Result.success(proposal to report)
    }

    suspend fun queueProposalForOwnerApproval(
        ownerUid: String,
        proposalId: String,
    ): Result<ModificationProposalEntity> {
        val existing = dao.getProposal(proposalId, ownerUid)
            ?: return Result.failure(IllegalArgumentException("Proposal not found."))
        if (!existing.firewallPassed) {
            return Result.failure(SecurityException("Cannot promote proposal that failed ModificationFirewall."))
        }
        if (existing.status == "APPROVED" || existing.status == "REJECTED") {
            return Result.failure(IllegalStateException("Proposal already finalized (${existing.status})."))
        }

        val updated = existing.copy(
            mode = "PRIMARY_CANDIDATE",
            status = "PENDING_OWNER",
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertProposal(updated)
        firestoreSync.updateProposalStatus(updated.id, "PENDING_OWNER", null)
        securityController.recordSecurityEvent(
            category = "PROPOSAL_QUEUE",
            severity = AuditSeverity.INFO,
            message = "Proposal ${updated.id} queued for explicit Owner approval."
        )
        return Result.success(updated)
    }

    suspend fun approveAndPromoteProposal(
        ownerUid: String,
        proposalId: String,
        godotPlugin: MinazGodotPlugin?,
    ): Result<PrimarySnapshotEntity> {
        val proposal = dao.getProposal(proposalId, ownerUid)
            ?: return Result.failure(IllegalArgumentException("Proposal not found."))
        if (!proposal.firewallPassed) {
            return Result.failure(SecurityException("Blocked promotion: firewall failed."))
        }

        val candidateConfig = SimulationConfig.fromJson(proposal.proposedConfigJson)
        val recheck = securityController.evaluateCandidateMutation(
            ModificationFirewall.CandidateMutation(
                targetModule = proposal.targetModule,
                patrolSpeed = candidateConfig.patrolSpeed,
                sensorRange = candidateConfig.sensorRange,
                curiosityWeight = candidateConfig.curiosityWeight,
                reflectionIntervalSec = candidateConfig.reflectionIntervalSec,
                explorationBias = candidateConfig.explorationBias,
                behaviorRuleCode = candidateConfig.behaviorRuleCode,
            ),
            forSandbox = false
        )
        if (!recheck.passed) {
            return Result.failure(SecurityException(recheck.violations.joinToString("; ")))
        }

        val signature = securityController.signOwnerApproval(
            actorUid = ownerUid,
            proposalId = proposal.id,
            diffPayload = proposal.diffPayload,
        ).getOrElse { return Result.failure(it) }

        val now = System.currentTimeMillis()
        val approved = proposal.copy(
            status = "APPROVED",
            ownerSignature = signature,
            updatedAtMs = now,
        )
        dao.upsertProposal(approved)
        firestoreSync.updateProposalStatus(approved.id, "APPROVED", signature)

        val snapshots = dao.getSnapshotsOnce(ownerUid)
        val nextVersion = (snapshots.maxOfOrNull { it.versionNumber } ?: 0L) + 1L
        dao.deactivateAllSnapshots(ownerUid, now)
        snapshots.filter { it.active }.forEach { old ->
            firestoreSync.setSnapshotActive(old.id, false)
        }

        val configJson = candidateConfig.toJson()
        val newSnap = PrimarySnapshotEntity(
            id = "snap_v${nextVersion}_${UUID.randomUUID().toString().replace("-", "").take(8)}",
            ownerUid = ownerUid,
            versionNumber = nextVersion,
            label = "Promoted v$nextVersion: ${proposal.summary.take(48)}",
            configJson = configJson,
            integrityDigest = securityController.computeConfigDigest(configJson),
            active = true,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertSnapshot(newSnap)
        firestoreSync.saveSnapshot(newSnap)

        labEngine.setPrimaryConfig(candidateConfig, nextVersion)
        writeActivePrimaryConfigFile(candidateConfig, nextVersion)
        godotPlugin?.emitOwnerApprovedConfig(candidateConfig)
        return Result.success(newSnap)
    }

    suspend fun rejectProposal(ownerUid: String, proposalId: String): Result<Unit> {
        val proposal = dao.getProposal(proposalId, ownerUid)
            ?: return Result.failure(IllegalArgumentException("Proposal not found."))
        val signature = securityController.signOwnerApproval(ownerUid, proposal.id, "REJECT:${proposal.id}")
            .getOrElse { return Result.failure(it) }
        val updated = proposal.copy(
            status = "REJECTED",
            ownerSignature = signature,
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertProposal(updated)
        firestoreSync.updateProposalStatus(updated.id, "REJECTED", signature)
        securityController.recordSecurityEvent(
            category = "OWNER_REJECT",
            severity = AuditSeverity.INFO,
            message = "Owner rejected proposal ${proposal.id}; primary simulation unchanged."
        )
        return Result.success(Unit)
    }

    suspend fun rollbackToSnapshot(
        ownerUid: String,
        snapshotId: String,
        godotPlugin: MinazGodotPlugin?,
    ): Result<PrimarySnapshotEntity> {
        val all = dao.getSnapshotsOnce(ownerUid)
        val target = all.firstOrNull { it.id == snapshotId }
            ?: return Result.failure(IllegalArgumentException("Snapshot not found."))

        val now = System.currentTimeMillis()
        dao.deactivateAllSnapshots(ownerUid, now)
        dao.activateSnapshot(target.id, ownerUid, now)
        all.filter { it.active && it.id != target.id }.forEach { old ->
            firestoreSync.setSnapshotActive(old.id, false)
        }
        firestoreSync.setSnapshotActive(target.id, true)

        val restoredConfig = SimulationConfig.fromJson(target.configJson)
        labEngine.setPrimaryConfig(restoredConfig, target.versionNumber)
        writeActivePrimaryConfigFile(restoredConfig, target.versionNumber)
        godotPlugin?.emitOwnerApprovedConfig(restoredConfig)

        securityController.recordSecurityEvent(
            category = "OWNER_ROLLBACK",
            severity = AuditSeverity.WARN,
            message = "Owner rolled back primary simulation to v${target.versionNumber} (${target.label})."
        )
        return Result.success(target.copy(active = true, updatedAtMs = now))
    }

    private fun writeActivePrimaryConfigFile(config: SimulationConfig, versionNumber: Long) {
        val dir = File(context.filesDir, "primary_config").apply { mkdirs() }
        val payload = org.json.JSONObject().apply {
            put("module", "NpcBehaviorConfig")
            put("activeVersion", versionNumber)
            put("patrolSpeed", config.patrolSpeed.toDouble())
            put("sensorRange", config.sensorRange.toDouble())
            put("curiosityWeight", config.curiosityWeight.toDouble())
            put("reflectionIntervalSec", config.reflectionIntervalSec.toDouble())
            put("explorationBias", config.explorationBias.toDouble())
            put("behaviorRuleCode", config.behaviorRuleCode)
            put("containmentBounds", org.json.JSONObject().apply {
                put("chamberLimitMeters", 8.8)
                put("allowSecurityAccess", false)
                put("allowPrimaryAutoPromote", false)
            })
        }.toString(2)
        File(dir, "NpcBehaviorConfig.json").writeText(payload)
    }

    private fun executeDisposableSandboxBenchmark(
        runId: String,
        baseline: SimulationConfig,
        candidate: SimulationConfig,
        targetModule: String,
        verdict: ModificationFirewall.FirewallVerdict,
        summary: String,
    ): SandboxRunReport {
        val sandboxRoot = File(context.filesDir, "sandboxes/$runId")
        try {
            sandboxRoot.mkdirs()
            File(sandboxRoot, "sandbox_config.json").writeText(candidate.toJson())
            File(sandboxRoot, "sandbox_rule.gd").writeText(candidate.behaviorRuleCode)

            val baselineScore = simulateIsolatedTicks(baseline, ticks = 120).first
            val (candidateScore, collisions, energyEff) = if (verdict.passed) {
                simulateIsolatedTicks(candidate, ticks = 120)
            } else {
                Triple(0.0, 99, 0.0)
            }

            val diff = buildString {
                appendLine("patrolSpeed: ${"%.2f".format(baseline.patrolSpeed)} -> ${"%.2f".format(candidate.patrolSpeed)}")
                appendLine("sensorRange: ${"%.2f".format(baseline.sensorRange)} -> ${"%.2f".format(candidate.sensorRange)}")
                appendLine("curiosityWeight: ${"%.2f".format(baseline.curiosityWeight)} -> ${"%.2f".format(candidate.curiosityWeight)}")
                appendLine("reflectionIntervalSec: ${"%.1f".format(baseline.reflectionIntervalSec)} -> ${"%.1f".format(candidate.reflectionIntervalSec)}")
                appendLine("explorationBias: ${"%.2f".format(baseline.explorationBias)} -> ${"%.2f".format(candidate.explorationBias)}")
                appendLine("--- behaviorRuleCode ---")
                append(candidate.behaviorRuleCode)
            }

            return SandboxRunReport(
                runId = runId,
                targetModule = targetModule,
                ticksExecuted = if (verdict.passed) 120 else 0,
                baselineFitness = baselineScore,
                candidateFitness = candidateScore,
                collisionCount = collisions,
                energyEfficiency = energyEff,
                containmentViolations = if (verdict.passed) 0 else verdict.violations.size,
                firewallPassed = verdict.passed,
                firewallNotes = if (verdict.passed) "All containment & bounds checks passed" else verdict.violations.joinToString("; "),
                candidateConfig = candidate,
                summary = summary,
                diffPayload = diff,
            )
        } finally {
            // Disposable sandbox: always delete temporary sandbox files immediately after isolated run
            sandboxRoot.deleteRecursively()
        }
    }

    private fun simulateIsolatedTicks(config: SimulationConfig, ticks: Int): Triple<Double, Int, Double> {
        var x = 0f
        var z = 0f
        var energy = 1.0
        var collisions = 0
        val beaconsReached = mutableSetOf<String>()
        val pillars = labEngine.pillarPositions
        val beacons = labEngine.beacons.value

        for (tick in 0 until ticks) {
            val targetBeacon = beacons[tick / 40 % beacons.size]
            val dx = targetBeacon.position.x - x
            val dz = targetBeacon.position.z - z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            var dirX = dx / dist
            var dirZ = dz / dist

            for (p in pillars) {
                val pDist = sqrt((p.x - x) * (p.x - x) + (p.z - z) * (p.z - z))
                if (pDist < 1.25f) collisions++
                if (pDist < 2.2f) {
                    val rx = dirX * cos(0.8f) - dirZ * sin(0.8f)
                    val rz = dirX * sin(0.8f) + dirZ * cos(0.8f)
                    dirX = rx
                    dirZ = rz
                }
            }

            val step = 0.1f * config.patrolSpeed
            x = (x + dirX * step).coerceIn(-8.8f, 8.8f)
            z = (z + dirZ * step).coerceIn(-8.8f, 8.8f)
            if (dist < config.sensorRange * 0.45f) {
                beaconsReached.add(targetBeacon.id)
                energy = (energy + 0.004).coerceAtMost(1.0)
            } else {
                energy = (energy - 0.002 * (config.patrolSpeed / 2.2)).coerceAtLeast(0.2)
            }
        }

        val coverageScore = (beaconsReached.size / beacons.size.toDouble()) * 0.45
        val sensorScore = ((config.sensorRange / 12.0) * 0.20)
        val safetyScore = (1.0 - (collisions / 20.0).coerceAtMost(1.0)) * 0.25
        val energyScore = energy * 0.10
        val fitness = (coverageScore + sensorScore + safetyScore + energyScore).coerceIn(0.05, 0.99)
        return Triple(fitness, collisions, energy)
    }
}
