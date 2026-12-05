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
import kotlin.math.sqrt

data class SelfAdaptationOutcome(
    val proposal: ModificationProposalEntity,
    val report: SandboxRunReport?,
    val appliedImmediately: Boolean,
    val requiresOwnerPermission: Boolean,
    val snapshot: PrimarySnapshotEntity? = null,
    val editedFiles: List<String> = emptyList(),
)

/**
 * Isolated Sandbox Testing & Restricted Self-Modification Engine.
 *
 * Supports:
 * 1. Autonomous Sandbox Mode: creates a disposable isolated workspace (`filesDir/sandboxes/{runId}`),
 *    runs a 120-tick isolated 3D physics benchmark, scores fitness/safety, and disposes the workspace
 *    without touching the primary simulation.
 * 2. Autonomous Safe Self-Update (Owner-Controlled Scope): allows the NPC to adapt its own body
 *    morphology, locomotion gait, and safe behavior files (`NpcBodyMorphology.json`,
 *    `NpcBehaviorConfig.json`, `npc_agent.gd`, `sandbox_evaluator.gd`) under Owner policy with
 *    automatic versioned snapshots for instant Owner rollback.
 * 3. Security Permission Gate: any request touching security rules, boundaries, or permissions is
 *    never auto-applied; it enters `PENDING_OWNER` and requires explicit Owner cryptographic approval.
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
            writeControlledRuntimeFiles(activeConfig, active.versionNumber)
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
        writeControlledRuntimeFiles(baseline, 1L)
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

        val candidateMutation = toMutation(draft.targetModule, draft.proposedConfig, requestsSecurityChange = false)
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

    suspend fun runAutonomousSelfAdaptation(
        ownerUid: String,
        aiMode: AiExecutionMode,
        reasonHint: String? = null,
        godotPlugin: MinazGodotPlugin? = null,
        forceTargetModule: String? = null,
    ): Result<SelfAdaptationOutcome> {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) {
            return Result.failure(IllegalStateException("Simulation halted by Owner Security Controller."))
        }

        val currentConfig = labEngine.primaryConfig.value
        val telemetry = labEngine.telemetry.value

        val draft = hybridAiRouter.synthesizeAutonomousSelfUpdate(
            currentConfig = currentConfig,
            telemetry = telemetry,
            reasonHint = reasonHint,
            forceTargetModule = forceTargetModule,
        )

        val mutation = toMutation(
            targetModule = draft.targetModule,
            config = draft.proposedConfig,
            requestsSecurityChange = draft.requestsSecurityChange,
        )
        val verdict = securityController.evaluateCandidateMutation(mutation, forSandbox = false)
        val now = System.currentTimeMillis()

        when (verdict.scope) {
            ModificationFirewall.ModificationScope.FORBIDDEN_INVARIANT -> {
                val blockedProposal = ModificationProposalEntity(
                    id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    ownerUid = ownerUid,
                    mode = "FORBIDDEN_ATTEMPT",
                    targetModule = draft.targetModule,
                    summary = draft.summary.take(400),
                    diffPayload = draft.proposedConfig.behaviorRuleCode.take(4000),
                    proposedConfigJson = draft.proposedConfig.toJson(),
                    firewallPassed = false,
                    firewallNotes = verdict.violations.joinToString("; "),
                    sandboxFitness = 0.0,
                    sandboxTicksExecuted = 0,
                    status = "BLOCKED_BY_FIREWALL",
                    ownerSignature = null,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
                dao.upsertProposal(blockedProposal)
                return Result.failure(
                    SecurityException("Blocked invariant violation: ${verdict.violations.joinToString("; ")}")
                )
            }

            ModificationFirewall.ModificationScope.SECURITY_PERMISSION_REQUIRED -> {
                val detail = draft.securityChangeDetail ?: draft.rationale
                val permProposal = ModificationProposalEntity(
                    id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    ownerUid = ownerUid,
                    mode = "SECURITY_PERMISSION_REQUEST",
                    targetModule = draft.targetModule,
                    summary = draft.summary.take(400),
                    diffPayload = buildString {
                        appendLine("[OWNER PERMISSION REQUIRED — SECURITY SCOPE]")
                        appendLine("Target: ${draft.targetModule}")
                        appendLine("Request: $detail")
                        appendLine("Rule Preview:")
                        append(draft.proposedConfig.behaviorRuleCode)
                    }.take(4000),
                    proposedConfigJson = draft.proposedConfig.toJson(),
                    firewallPassed = verdict.passed,
                    firewallNotes = "Security/permission boundary touched — held for explicit Owner approval.",
                    sandboxFitness = 0.0,
                    sandboxTicksExecuted = 0,
                    status = "PENDING_OWNER",
                    ownerSignature = null,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
                dao.upsertProposal(permProposal)
                firestoreSync.createProposal(permProposal)

                securityController.recordSecurityEvent(
                    category = "SECURITY_PERMISSION_REQUEST",
                    severity = AuditSeverity.WARN,
                    message = "NPC requested Owner permission for security-scoped update (${draft.targetModule}): ${detail.take(120)}"
                )

                memoryRepository.recordMemory(
                    ownerUid = ownerUid,
                    tier = MemoryTier.REFLECTIVE,
                    title = "Permission Requested: ${draft.targetModule}",
                    content = "Awaiting explicit Owner approval for security-related request: $detail",
                    salience = 0.90,
                    position = telemetry.position,
                    sourceTag = "security_permission_gate"
                )

                return Result.success(
                    SelfAdaptationOutcome(
                        proposal = permProposal,
                        report = null,
                        appliedImmediately = false,
                        requiresOwnerPermission = true,
                    )
                )
            }

            ModificationFirewall.ModificationScope.SAFE_OWNER_CONTROLLED -> {
                if (!verdict.passed) {
                    return Result.failure(SecurityException(verdict.violations.joinToString("; ")))
                }
                if (!policy.allowSandboxSelfMod) {
                    securityController.recordSecurityEvent(
                        category = "SANDBOX_GATE",
                        severity = AuditSeverity.BLOCKED,
                        message = "Autonomous self-adaptation blocked: Sandbox Self-Modification disabled by Owner."
                    )
                    return Result.failure(SecurityException("Sandbox self-modification disabled by Owner."))
                }

                val runId = "adapt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val report = executeDisposableSandboxBenchmark(
                    runId = runId,
                    baseline = currentConfig,
                    candidate = draft.proposedConfig,
                    targetModule = draft.targetModule,
                    verdict = verdict,
                    summary = draft.summary,
                )

                val canAutoApply = policy.allowNpcSafeAutoUpdate &&
                    report.candidateFitness >= report.baselineFitness * 0.85

                if (canAutoApply) {
                    val snapshots = dao.getSnapshotsOnce(ownerUid)
                    val nextVersion = (snapshots.maxOfOrNull { it.versionNumber } ?: 0L) + 1L
                    dao.deactivateAllSnapshots(ownerUid, now)
                    snapshots.filter { it.active }.forEach { old ->
                        firestoreSync.setSnapshotActive(old.id, false)
                    }

                    val configJson = draft.proposedConfig.toJson()
                    val morph = draft.proposedConfig.morphology.clamped()
                    val newSnap = PrimarySnapshotEntity(
                        id = "snap_v${nextVersion}_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                        ownerUid = ownerUid,
                        versionNumber = nextVersion,
                        label = "NPC Safe Auto v$nextVersion: ${morph.chassis.label}",
                        configJson = configJson,
                        integrityDigest = securityController.computeConfigDigest(configJson),
                        active = true,
                        createdAtMs = now,
                        updatedAtMs = now,
                    )
                    dao.upsertSnapshot(newSnap)
                    firestoreSync.saveSnapshot(newSnap)

                    labEngine.setPrimaryConfig(draft.proposedConfig, nextVersion)
                    val editedFiles = writeControlledRuntimeFiles(draft.proposedConfig, nextVersion)
                    godotPlugin?.emitOwnerApprovedConfig(draft.proposedConfig)

                    val proposal = ModificationProposalEntity(
                        id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        ownerUid = ownerUid,
                        mode = "AUTONOMOUS_SAFE_APPLIED",
                        targetModule = draft.targetModule,
                        summary = draft.summary.take(400),
                        diffPayload = report.diffPayload.take(4000),
                        proposedConfigJson = configJson,
                        firewallPassed = true,
                        firewallNotes = "Safe Owner-controlled scope (${editedFiles.joinToString(", ")}) benchmarked & auto-applied (v$nextVersion).",
                        sandboxFitness = report.candidateFitness,
                        sandboxTicksExecuted = report.ticksExecuted,
                        status = "AUTO_APPLIED_UNDER_OWNER_CONTROL",
                        ownerSignature = null,
                        createdAtMs = now,
                        updatedAtMs = now,
                    )
                    dao.upsertProposal(proposal)
                    firestoreSync.createProposal(proposal)

                    securityController.recordSecurityEvent(
                        category = "NPC_SAFE_SELF_UPDATE",
                        severity = AuditSeverity.INFO,
                        message = "NPC adapted morphology (${morph.chassis.label} / ${morph.locomotionStyle.label}) & updated controlled files (v$nextVersion; rollback ready)."
                    )

                    memoryRepository.recordMemory(
                        ownerUid = ownerUid,
                        tier = MemoryTier.PROCEDURAL,
                        title = "Self-Adapted: ${morph.chassis.label}",
                        content = "${draft.rationale} Locomotion=${morph.locomotionStyle.label}, Speed=${"%.2f".format(draft.proposedConfig.patrolSpeed)}, Files=${editedFiles.joinToString(",")}.",
                        salience = report.candidateFitness,
                        position = telemetry.position,
                        sourceTag = "autonomous_self_update"
                    )

                    return Result.success(
                        SelfAdaptationOutcome(
                            proposal = proposal,
                            report = report,
                            appliedImmediately = true,
                            requiresOwnerPermission = false,
                            snapshot = newSnap,
                            editedFiles = editedFiles,
                        )
                    )
                } else {
                    val queuedProposal = ModificationProposalEntity(
                        id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        ownerUid = ownerUid,
                        mode = "PRIMARY_CANDIDATE",
                        targetModule = draft.targetModule,
                        summary = draft.summary.take(400),
                        diffPayload = report.diffPayload.take(4000),
                        proposedConfigJson = draft.proposedConfig.toJson(),
                        firewallPassed = true,
                        firewallNotes = if (!policy.allowNpcSafeAutoUpdate) {
                            "Safe Auto-Update paused by Owner; queued for explicit approval."
                        } else {
                            "Benchmark fitness below auto-apply threshold; queued for Owner review."
                        },
                        sandboxFitness = report.candidateFitness,
                        sandboxTicksExecuted = report.ticksExecuted,
                        status = "PENDING_OWNER",
                        ownerSignature = null,
                        createdAtMs = now,
                        updatedAtMs = now,
                    )
                    dao.upsertProposal(queuedProposal)
                    firestoreSync.createProposal(queuedProposal)
                    securityController.recordSecurityEvent(
                        category = "PROPOSAL_QUEUE",
                        severity = AuditSeverity.INFO,
                        message = "Adaptation proposal ${queuedProposal.id} queued for Owner approval."
                    )
                    return Result.success(
                        SelfAdaptationOutcome(
                            proposal = queuedProposal,
                            report = report,
                            appliedImmediately = false,
                            requiresOwnerPermission = false,
                        )
                    )
                }
            }
        }
    }

    suspend fun submitSecurityPermissionRequest(
        ownerUid: String,
        targetRule: String,
        justification: String,
        requestedModule: String = "security_policy_request.json",
    ): Result<ModificationProposalEntity> {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) {
            return Result.failure(IllegalStateException("Simulation halted by Owner Security Controller."))
        }
        val currentConfig = labEngine.primaryConfig.value
        val candidateConfig = currentConfig.copy(
            behaviorRuleCode = buildString {
                append("# SECURITY_PERMISSION_REQUEST (Held until Owner Approves)\n")
                append("target_rule = \"${targetRule.take(80)}\"\n")
                append("justification = \"${justification.take(180)}\"\n")
                append("await_owner_permission()")
            }
        )
        val mutation = toMutation(
            targetModule = requestedModule,
            config = candidateConfig,
            requestsSecurityChange = true,
        )
        val verdict = securityController.evaluateCandidateMutation(mutation, forSandbox = false)
        if (!verdict.passed) {
            return Result.failure(SecurityException(verdict.violations.joinToString("; ")))
        }

        val now = System.currentTimeMillis()
        val proposal = ModificationProposalEntity(
            id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            ownerUid = ownerUid,
            mode = "SECURITY_PERMISSION_REQUEST",
            targetModule = requestedModule,
            summary = "Permission Request: ${targetRule.take(120)}",
            diffPayload = buildString {
                appendLine("[OWNER SECURITY PERMISSION REQUEST]")
                appendLine("Module: $requestedModule")
                appendLine("Requested Rule / Access: $targetRule")
                appendLine("NPC Justification: $justification")
            }.take(4000),
            proposedConfigJson = candidateConfig.toJson(),
            firewallPassed = true,
            firewallNotes = "Security-scoped request — execution blocked until Owner signs approval.",
            sandboxFitness = 0.0,
            sandboxTicksExecuted = 0,
            status = "PENDING_OWNER",
            ownerSignature = null,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertProposal(proposal)
        firestoreSync.createProposal(proposal)
        securityController.recordSecurityEvent(
            category = "SECURITY_PERMISSION_REQUEST",
            severity = AuditSeverity.WARN,
            message = "Security permission request '${targetRule.take(80)}' queued for Owner decision."
        )
        return Result.success(proposal)
    }

    suspend fun applyOwnerMorphologyOverride(
        ownerUid: String,
        morphology: NpcMorphologyConfig,
        godotPlugin: MinazGodotPlugin?,
    ): Result<PrimarySnapshotEntity> {
        val current = labEngine.primaryConfig.value
        val updated = current.copy(morphology = morphology.clamped())
        val mutation = toMutation("NpcBodyMorphology.json", updated, requestsSecurityChange = false)
        val verdict = securityController.evaluateCandidateMutation(mutation, forSandbox = false)
        if (!verdict.passed) {
            return Result.failure(SecurityException(verdict.violations.joinToString("; ")))
        }
        val now = System.currentTimeMillis()
        val snapshots = dao.getSnapshotsOnce(ownerUid)
        val nextVersion = (snapshots.maxOfOrNull { it.versionNumber } ?: 0L) + 1L
        dao.deactivateAllSnapshots(ownerUid, now)
        snapshots.filter { it.active }.forEach { old -> firestoreSync.setSnapshotActive(old.id, false) }

        val json = updated.toJson()
        val snap = PrimarySnapshotEntity(
            id = "snap_v${nextVersion}_${UUID.randomUUID().toString().replace("-", "").take(8)}",
            ownerUid = ownerUid,
            versionNumber = nextVersion,
            label = "Owner Morphology v$nextVersion: ${updated.morphology.chassis.label}",
            configJson = json,
            integrityDigest = securityController.computeConfigDigest(json),
            active = true,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertSnapshot(snap)
        firestoreSync.saveSnapshot(snap)
        labEngine.setPrimaryConfig(updated, nextVersion)
        writeControlledRuntimeFiles(updated, nextVersion)
        godotPlugin?.emitOwnerApprovedConfig(updated)
        securityController.recordSecurityEvent(
            category = "OWNER_MORPHOLOGY",
            severity = AuditSeverity.INFO,
            message = "Owner updated NPC morphology to ${updated.morphology.chassis.label} / ${updated.morphology.locomotionStyle.label} (v$nextVersion)."
        )
        return Result.success(snap)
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
            mode = if (existing.mode == "SECURITY_PERMISSION_REQUEST") existing.mode else "PRIMARY_CANDIDATE",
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
        val isSecurityRequest = proposal.mode == "SECURITY_PERMISSION_REQUEST"
        val recheck = securityController.evaluateCandidateMutation(
            toMutation(proposal.targetModule, candidateConfig, requestsSecurityChange = isSecurityRequest),
            forSandbox = false
        )
        if (!recheck.passed || recheck.scope == ModificationFirewall.ModificationScope.FORBIDDEN_INVARIANT) {
            return Result.failure(SecurityException(recheck.violations.joinToString("; ").ifBlank { "Forbidden invariant blocked." }))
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

        if (isSecurityRequest) {
            securityController.recordSecurityEvent(
                category = "OWNER_SECURITY_PERMISSION_GRANTED",
                severity = AuditSeverity.INFO,
                message = "Owner explicitly approved security-permission request ${proposal.id} (${proposal.targetModule})."
            )
            // Keep existing active physics/kinematics intact unless target was also a safe config change; record a clean audit snapshot.
            val currentActive = dao.getSnapshotsOnce(ownerUid).firstOrNull { it.active }
            if (currentActive != null) {
                return Result.success(currentActive)
            }
        }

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
        writeControlledRuntimeFiles(candidateConfig, nextVersion)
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
        writeControlledRuntimeFiles(restoredConfig, target.versionNumber)
        godotPlugin?.emitOwnerApprovedConfig(restoredConfig)

        securityController.recordSecurityEvent(
            category = "OWNER_ROLLBACK",
            severity = AuditSeverity.WARN,
            message = "Owner rolled back primary simulation to v${target.versionNumber} (${target.label})."
        )
        return Result.success(target.copy(active = true, updatedAtMs = now))
    }

    fun getLiveControlledFile(fileName: String): File {
        return File(File(context.filesDir, "primary_config"), fileName)
    }

    private fun toMutation(
        targetModule: String,
        config: SimulationConfig,
        requestsSecurityChange: Boolean,
    ): ModificationFirewall.CandidateMutation {
        val m = config.morphology.clamped()
        return ModificationFirewall.CandidateMutation(
            targetModule = targetModule,
            patrolSpeed = config.patrolSpeed,
            sensorRange = config.sensorRange,
            curiosityWeight = config.curiosityWeight,
            reflectionIntervalSec = config.reflectionIntervalSec,
            explorationBias = config.explorationBias,
            behaviorRuleCode = config.behaviorRuleCode,
            heightScale = m.heightScale,
            torsoWidthScale = m.torsoWidthScale,
            limbLengthScale = m.limbLengthScale,
            headScale = m.headScale,
            strideCadence = m.strideCadence,
            requestsSecurityChange = requestsSecurityChange,
        )
    }

    private fun writeControlledRuntimeFiles(config: SimulationConfig, versionNumber: Long): List<String> {
        val dir = File(context.filesDir, "primary_config").apply { mkdirs() }
        val morph = config.morphology.clamped()

        val behaviorPayload = org.json.JSONObject().apply {
            put("module", "NpcBehaviorConfig")
            put("activeVersion", versionNumber)
            put("patrolSpeed", config.patrolSpeed.toDouble())
            put("sensorRange", config.sensorRange.toDouble())
            put("curiosityWeight", config.curiosityWeight.toDouble())
            put("reflectionIntervalSec", config.reflectionIntervalSec.toDouble())
            put("explorationBias", config.explorationBias.toDouble())
            put("behaviorRuleCode", config.behaviorRuleCode)
            put("morphology", morph.toJsonObject())
            put("containmentBounds", org.json.JSONObject().apply {
                put("chamberLimitMeters", 8.8)
                put("allowSecurityAccess", false)
                put("allowSecurityModificationWithoutOwnerPermission", false)
            })
        }.toString(2)
        File(dir, "NpcBehaviorConfig.json").writeText(behaviorPayload)

        val morphologyPayload = morph.toJsonObject().apply {
            put("module", "NpcBodyMorphology")
            put("activeVersion", versionNumber)
            put("ownerControlPolicy", org.json.JSONObject().apply {
                put("editableUnderOwnerControl", true)
                put("rollbackSupported", true)
                put("securityPermissionRequiredForBoundsEscalation", true)
            })
        }.toString(2)
        File(dir, "NpcBodyMorphology.json").writeText(morphologyPayload)

        val sanitizedRuleComments = config.behaviorRuleCode
            .lines()
            .joinToString("\n") { "#   ${it.trim()}" }
        val npcAgentGd = """
            extends CharacterBody3D

            # Auto-synchronized under Owner-Controlled Non-Security Scope (v$versionNumber)
            @export var patrol_speed: float = ${"%.2f".format(config.patrolSpeed)}
            @export var sensor_range: float = ${"%.2f".format(config.sensorRange)}
            @export var curiosity_weight: float = ${"%.2f".format(config.curiosityWeight)}
            @export var exploration_bias: float = ${"%.2f".format(config.explorationBias)}
            @export var chamber_limit: float = 8.8

            # Active Body Morphology & Locomotion Parameters
            var body_chassis: String = "${morph.chassis.name}"
            var locomotion_style: String = "${morph.locomotionStyle.name}"
            var height_scale: float = ${"%.2f".format(morph.heightScale)}
            var torso_width_scale: float = ${"%.2f".format(morph.torsoWidthScale)}
            var limb_length_scale: float = ${"%.2f".format(morph.limbLengthScale)}
            var head_scale: float = ${"%.2f".format(morph.headScale)}
            var stride_cadence: float = ${"%.2f".format(morph.strideCadence)}
            var chassis_tint_hex: String = "${morph.chassisTintHex}"

            # Compiled Safe Behavior Directive:
            $sanitizedRuleComments

            func get_morphology_descriptor() -> Dictionary:
            	return {
            		"chassis": body_chassis,
            		"locomotionStyle": locomotion_style,
            		"heightScale": height_scale,
            		"torsoWidthScale": torso_width_scale,
            		"limbLengthScale": limb_length_scale,
            		"headScale": head_scale,
            		"strideCadence": stride_cadence,
            	}
        """.trimIndent() + "\n"
        File(dir, "npc_agent.gd").writeText(npcAgentGd)

        val sandboxEvaluatorGd = """
            extends Node
            class_name SandboxEvaluator

            # Active v$versionNumber Safe Bounds Evaluator (Security invariants remain immutable)
            const MIN_SPEED: float = 0.6
            const MAX_SPEED: float = 4.5
            const MIN_RANGE: float = 2.0
            const MAX_RANGE: float = 12.0

            var sandbox_active: bool = true
            var verified_params: Dictionary = {
            	"patrolSpeed": ${"%.2f".format(config.patrolSpeed)},
            	"sensorRange": ${"%.2f".format(config.sensorRange)},
            	"curiosityWeight": ${"%.2f".format(config.curiosityWeight)},
            	"explorationBias": ${"%.2f".format(config.explorationBias)},
            	"chassis": "${morph.chassis.name}",
            	"locomotionStyle": "${morph.locomotionStyle.name}"
            }
        """.trimIndent() + "\n"
        File(dir, "sandbox_evaluator.gd").writeText(sandboxEvaluatorGd)

        return listOf(
            "NpcBehaviorConfig.json",
            "NpcBodyMorphology.json",
            "npc_agent.gd",
            "sandbox_evaluator.gd",
        )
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

            val baseMorph = baseline.morphology
            val candMorph = candidate.morphology
            val diff = buildString {
                appendLine("patrolSpeed: ${"%.2f".format(baseline.patrolSpeed)} -> ${"%.2f".format(candidate.patrolSpeed)}")
                appendLine("sensorRange: ${"%.2f".format(baseline.sensorRange)} -> ${"%.2f".format(candidate.sensorRange)}")
                appendLine("curiosityWeight: ${"%.2f".format(baseline.curiosityWeight)} -> ${"%.2f".format(candidate.curiosityWeight)}")
                appendLine("reflectionIntervalSec: ${"%.1f".format(baseline.reflectionIntervalSec)} -> ${"%.1f".format(candidate.reflectionIntervalSec)}")
                appendLine("explorationBias: ${"%.2f".format(baseline.explorationBias)} -> ${"%.2f".format(candidate.explorationBias)}")
                appendLine("bodyChassis: ${baseMorph.chassis.name} -> ${candMorph.chassis.name}")
                appendLine("locomotionStyle: ${baseMorph.locomotionStyle.name} -> ${candMorph.locomotionStyle.name}")
                appendLine("scale(H/W/L): ${"%.2f".format(baseMorph.heightScale)}/${"%.2f".format(baseMorph.torsoWidthScale)}/${"%.2f".format(baseMorph.limbLengthScale)} -> ${"%.2f".format(candMorph.heightScale)}/${"%.2f".format(candMorph.torsoWidthScale)}/${"%.2f".format(candMorph.limbLengthScale)}")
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
        val morph = config.morphology.clamped()
        val loc = morph.locomotionStyle

        for (tick in 0 until ticks) {
            val targetBeacon = beacons[tick / 40 % beacons.size]
            val dx = targetBeacon.position.x - x
            val dz = targetBeacon.position.z - z
            val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            var dirX = dx / dist
            var dirZ = dz / dist

            val steerRadius = 1.6f + morph.chassis.clearanceRadius * morph.torsoWidthScale * 1.4f
            for (p in pillars) {
                val pDist = sqrt((p.x - x) * (p.x - x) + (p.z - z) * (p.z - z)).coerceAtLeast(0.01f)
                if (pDist < (0.85f + morph.chassis.clearanceRadius * morph.torsoWidthScale)) collisions++
                if (pDist < steerRadius) {
                    val awayX = (x - p.x) / pDist
                    val awayZ = (z - p.z) / pDist
                    val blendX = dirX * 0.45f + awayX * 0.85f - awayZ * 0.35f
                    val blendZ = dirZ * 0.45f + awayZ * 0.85f + awayX * 0.35f
                    val norm = sqrt(blendX * blendX + blendZ * blendZ).coerceAtLeast(0.01f)
                    dirX = blendX / norm
                    dirZ = blendZ / norm
                }
            }

            val step = 0.1f * config.patrolSpeed * loc.speedMultiplier
            x = (x + dirX * step).coerceIn(-8.8f, 8.8f)
            z = (z + dirZ * step).coerceIn(-8.8f, 8.8f)
            if (dist < config.sensorRange * 0.45f) {
                beaconsReached.add(targetBeacon.id)
                energy = (energy + 0.004).coerceAtMost(1.0)
            } else {
                energy = (energy - 0.002 * (config.patrolSpeed / 2.2) * loc.energyCostMultiplier).coerceAtLeast(0.2)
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
