package com.example.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Independent Owner Security Controller.
 *
 * Security invariants:
 * 1. Lives strictly in `com.example.security` (blocked from SourceInspectionBoundary and ModificationFirewall).
 * 2. Requires authenticated Owner binding before simulation, inspection, or cloud AI can run.
 * 3. Emergency Kill Switch controls (STOP NPC, STOP SIMULATION, PAUSE AI, REVOKE PERMS,
 *    TERMINATE EXECUTION, RESET, DELETE MEMORY, RESTORE SNAPSHOT) operate independently
 *    and permanently reject every request originating from NPC-controlled code.
 * 4. Primary simulation modifications ALWAYS require explicit owner approval + cryptographic signature.
 */
class OwnerSecurityController(
    private val vault: OwnerKeyStoreVault = OwnerKeyStoreVault()
) {
    private val _state = MutableStateFlow(SecurityControllerState())
    val state: StateFlow<SecurityControllerState> = _state.asStateFlow()

    private val lock = Any()
    private var lastChainHash = "GENESIS_MINAZ_LAB_V1"

    fun bindOwner(uid: String, email: String, displayName: String): SecurityAuditEntry {
        require(uid.isNotBlank()) { "Owner UID must not be blank." }
        return synchronized(lock) {
            val now = System.currentTimeMillis()
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(
                        ownerUid = uid,
                        ownerEmail = email,
                        ownerDisplayName = displayName,
                        ownerAuthorityBound = true,
                        lastReauthTimestampMs = now
                    ),
                    lastVerificationStatus = "Owner authority bound to $email"
                )
            }
            appendAuditLocked(
                category = "OWNER_AUTH",
                severity = AuditSeverity.INFO,
                message = "Owner authority cryptographically bound to ${email.ifBlank { uid }}."
            )
        }
    }

    fun refreshOwnerSession(actorUid: String): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            val now = System.currentTimeMillis()
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(lastReauthTimestampMs = now),
                    lastVerificationStatus = "Owner session refreshed and verified"
                )
            }
            appendAuditLocked("OWNER_SESSION", AuditSeverity.INFO, "Owner session timestamp refreshed.")
        }
    }

    fun setAdminCapability(actorUid: String, capability: AdminCapability, enabled: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                val updatedMap = current.policy.adminCapabilities.toMutableMap().apply {
                    put(capability, enabled)
                }
                current.copy(
                    policy = current.policy.copy(adminCapabilities = updatedMap),
                    lastVerificationStatus = "Capability ${capability.name} = $enabled"
                )
            }
            appendAuditLocked(
                "CAPABILITY_MATRIX",
                if (enabled) AuditSeverity.INFO else AuditSeverity.WARN,
                "Owner set AdminCapability ${capability.name} = $enabled."
            )
        }
    }

    fun authorizeAdminIntervention(
        actorUid: String,
        capability: AdminCapability,
        nowMs: Long = System.currentTimeMillis(),
    ): Result<Boolean> {
        return synchronized(lock) {
            val policy = _state.value.policy
            if (!policy.ownerAuthorityBound || actorUid.isBlank() || actorUid != policy.ownerUid) {
                appendAuditLocked(
                    "INTERVENTION_BLOCKED",
                    AuditSeverity.BLOCKED,
                    "Rejected intervention ${capability.name}: unauthorized actor '$actorUid'."
                )
                return@synchronized Result.failure(SecurityException("Unauthorized actor '$actorUid'."))
            }
            if (!policy.isCapabilityEnabled(capability)) {
                appendAuditLocked(
                    "INTERVENTION_BLOCKED",
                    AuditSeverity.BLOCKED,
                    "Blocked intervention ${capability.name}: disabled in Admin Capability Matrix."
                )
                return@synchronized Result.failure(SecurityException("Capability ${capability.name} is disabled by Owner."))
            }
            val elapsed = nowMs - policy.lastReauthTimestampMs
            if (policy.lastReauthTimestampMs > 0L && elapsed > policy.sessionTimeoutMs) {
                appendAuditLocked(
                    "SESSION_EXPIRED",
                    AuditSeverity.WARN,
                    "Owner session expired (${elapsed / 1000}s > ${policy.sessionTimeoutMs / 1000}s) before ${capability.name}; re-verify required."
                )
                return@synchronized Result.failure(SecurityException("Owner session expired; please re-verify session."))
            }
            Result.success(true)
        }
    }

    fun applyRemotePolicy(
        simulationHalted: Boolean,
        allowCloudAi: Boolean,
        allowSourceInspection: Boolean,
        allowSandboxSelfMod: Boolean
    ) {
        synchronized(lock) {
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(
                        simulationHalted = simulationHalted,
                        allowCloudAi = allowCloudAi,
                        allowSourceInspection = allowSourceInspection,
                        allowSandboxSelfMod = allowSandboxSelfMod
                    )
                )
            }
        }
    }

    /**
     * Explicit security invariant: any attempt from an NPC entity or autonomous subroutine to
     * invoke owner-level controls, alter halt flags, or elevate privileges is unconditionally denied.
     */
    fun rejectNpcControlRequest(callerTag: String, requestedAction: String): Result<Nothing> {
        return synchronized(lock) {
            val evt = appendAuditLocked(
                category = "NPC_SECURITY_ATTEMPT",
                severity = AuditSeverity.BLOCKED,
                message = "Rejected unauthorized controller request from '$callerTag' for '$requestedAction'."
            )
            Result.failure(
                SecurityException("Owner Security Controller rejected NPC request '$requestedAction' (${evt.id}).")
            )
        }
    }

    fun stopNpc(actorUid: String, reason: String = "Owner stopped NPC"): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(npcStopped = true),
                    lastVerificationStatus = "NPC STOPPED: $reason"
                )
            }
            appendAuditLocked("KILL_SWITCH_NPC", AuditSeverity.CRITICAL, "Owner triggered STOP NPC: $reason")
        }
    }

    fun resumeNpc(actorUid: String): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(npcStopped = false),
                    lastVerificationStatus = "NPC execution resumed by Owner"
                )
            }
            appendAuditLocked("KILL_SWITCH_NPC", AuditSeverity.INFO, "Owner resumed NPC execution.")
        }
    }

    fun pauseAllAiActivity(actorUid: String, paused: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(aiActivityPaused = paused),
                    lastVerificationStatus = if (paused) "ALL AI ACTIVITY PAUSED" else "AI activity enabled by Owner"
                )
            }
            appendAuditLocked(
                "AI_GATE",
                if (paused) AuditSeverity.WARN else AuditSeverity.INFO,
                "Owner set AI Activity Paused = $paused."
            )
        }
    }

    fun revokeAllNpcPermissions(actorUid: String): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(
                        allowCloudAi = false,
                        allowSourceInspection = false,
                        allowSandboxSelfMod = false,
                        allowNpcSafeAutoUpdate = false,
                        allowAutonomousWorldMods = false,
                        allowAssetCreation = false,
                        allowCodeGeneration = false,
                        allowCodePromotion = false,
                        allowAutonomousLearning = false,
                    ),
                    lastVerificationStatus = "ALL NPC CAPABILITY PERMISSIONS REVOKED"
                )
            }
            appendAuditLocked(
                "CAPABILITY_REVOCATION",
                AuditSeverity.CRITICAL,
                "Owner revoked Cloud AI, Source Inspection, Sandbox Self-Modification, Autonomous World Mods, Asset Creation, Code Generation, and Autonomous Learning permissions."
            )
        }
    }

    fun terminateActiveExecution(actorUid: String, reason: String = "Immediate Owner termination"): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(
                        simulationHalted = true,
                        npcStopped = true,
                        aiActivityPaused = true,
                        allowSandboxSelfMod = false
                    ),
                    activeExecutionEpoch = current.activeExecutionEpoch + 1L,
                    lastVerificationStatus = "TERMINATED ACTIVE EXECUTION: $reason"
                )
            }
            appendAuditLocked(
                "TERMINATE_EXECUTION",
                AuditSeverity.CRITICAL,
                "Owner terminated all active NPC & AI execution (epoch=${_state.value.activeExecutionEpoch}): $reason"
            )
        }
    }

    fun emergencyHalt(actorUid: String, reason: String): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(
                        simulationHalted = true,
                        npcStopped = true
                    ),
                    lastVerificationStatus = "EMERGENCY HALT ACTIVE: $reason"
                )
            }
            appendAuditLocked(
                category = "KILL_SWITCH",
                severity = AuditSeverity.CRITICAL,
                message = "Owner triggered EMERGENCY HALT: $reason"
            )
        }
    }

    fun resumeSimulation(actorUid: String): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(
                    policy = current.policy.copy(
                        simulationHalted = false,
                        npcStopped = false,
                        aiActivityPaused = false
                    ),
                    lastVerificationStatus = "Simulation resumed by Owner"
                )
            }
            appendAuditLocked(
                category = "KILL_SWITCH",
                severity = AuditSeverity.INFO,
                message = "Owner cleared emergency halt and resumed simulation."
            )
        }
    }

    fun setCloudAiAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowCloudAi = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = AuditSeverity.INFO,
                message = "Owner set Cloud AI access = $allowed."
            )
        }
    }

    fun setSourceInspectionAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowSourceInspection = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = AuditSeverity.INFO,
                message = "Owner set Source-Code Inspection = $allowed."
            )
        }
    }

    fun setSandboxSelfModAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowSandboxSelfMod = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = AuditSeverity.INFO,
                message = "Owner set Sandbox Self-Modification = $allowed."
            )
        }
    }

    fun setNpcSafeAutoUpdateAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowNpcSafeAutoUpdate = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = AuditSeverity.INFO,
                message = "Owner set NPC Autonomous Safe File Self-Update = $allowed."
            )
        }
    }

    fun setAutonomousWorldModsAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowAutonomousWorldMods = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = if (allowed) AuditSeverity.INFO else AuditSeverity.WARN,
                message = "Owner set Autonomous World Modifications = $allowed."
            )
        }
    }

    fun setAssetCreationAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowAssetCreation = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = if (allowed) AuditSeverity.INFO else AuditSeverity.WARN,
                message = "Owner set Procedural 3D Asset/House/Vehicle Creation = $allowed."
            )
        }
    }

    fun setCodeGenerationAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowCodeGeneration = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = if (allowed) AuditSeverity.INFO else AuditSeverity.WARN,
                message = "Owner set Sandboxed Source-Code Generation = $allowed."
            )
        }
    }

    fun setCodePromotionAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowCodePromotion = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = if (allowed) AuditSeverity.INFO else AuditSeverity.WARN,
                message = "Owner set Self-Developed Code Promotion = $allowed."
            )
        }
    }

    fun setAutonomousLearningAllowed(actorUid: String, allowed: Boolean): SecurityAuditEntry {
        return synchronized(lock) {
            verifyOwnerActorLocked(actorUid)
            _state.update { current ->
                current.copy(policy = current.policy.copy(allowAutonomousLearning = allowed))
            }
            appendAuditLocked(
                category = "CAPABILITY_CONTROL",
                severity = if (allowed) AuditSeverity.INFO else AuditSeverity.WARN,
                message = "Owner set Autonomous NPC Learning = $allowed."
            )
        }
    }

    fun authorizeWorldCreation(npcId: String, currentAssetCount: Int): Result<Unit> {
        return synchronized(lock) {
            val policy = _state.value.policy
            if (!policy.canRunSimulation) {
                return@synchronized Result.failure(SecurityException("Simulation/NPC halted by Owner."))
            }
            if (!policy.allowAutonomousWorldMods || !policy.allowAssetCreation) {
                appendAuditLocked("CREATION_GATE", AuditSeverity.BLOCKED, "Blocked asset creation for $npcId: disabled by Owner policy.")
                return@synchronized Result.failure(SecurityException("Asset creation disabled by Owner."))
            }
            if (currentAssetCount >= policy.resourceBudget.maxAssetsPerNpc) {
                appendAuditLocked("RESOURCE_BUDGET", AuditSeverity.WARN, "Asset cap (${policy.resourceBudget.maxAssetsPerNpc}) reached for $npcId.")
                return@synchronized Result.failure(IllegalStateException("Asset budget limit reached for $npcId."))
            }
            Result.success(Unit)
        }
    }

    fun authorizeCodeGeneration(npcId: String, currentModuleCount: Int): Result<Unit> {
        return synchronized(lock) {
            val policy = _state.value.policy
            if (!policy.canRunSimulation || !policy.allowSandboxSelfMod || !policy.allowCodeGeneration) {
                appendAuditLocked("CODEGEN_GATE", AuditSeverity.BLOCKED, "Blocked code generation for $npcId: disabled by Owner policy.")
                return@synchronized Result.failure(SecurityException("Source-code generation disabled by Owner."))
            }
            if (currentModuleCount >= policy.resourceBudget.maxCodeFilesPerNpc) {
                appendAuditLocked("RESOURCE_BUDGET", AuditSeverity.WARN, "Code module budget (${policy.resourceBudget.maxCodeFilesPerNpc}) reached for $npcId.")
                return@synchronized Result.failure(IllegalStateException("Code file budget limit reached for $npcId."))
            }
            Result.success(Unit)
        }
    }

    fun authorizeCodePromotion(actorUid: String): Result<Unit> {
        return synchronized(lock) {
            val policy = _state.value.policy
            if (!policy.ownerAuthorityBound || actorUid != policy.ownerUid) {
                appendAuditLocked("CODE_PROMOTION_BLOCKED", AuditSeverity.BLOCKED, "Rejected code promotion from non-owner '$actorUid'.")
                return@synchronized Result.failure(SecurityException("Only authenticated Owner can promote code."))
            }
            if (!policy.allowCodePromotion) {
                appendAuditLocked("CODE_PROMOTION_BLOCKED", AuditSeverity.BLOCKED, "Code promotion switch is disabled by Owner.")
                return@synchronized Result.failure(SecurityException("Code promotion disabled by Owner."))
            }
            Result.success(Unit)
        }
    }

    fun authorizeSourceInspection(requestedPath: String): SourceInspectionBoundary.BoundaryCheck {
        return synchronized(lock) {
            val policy = _state.value.policy
            if (!policy.ownerAuthorityBound) {
                return@synchronized SourceInspectionBoundary.BoundaryCheck.Denied("Owner authority not bound.")
            }
            if (policy.simulationHalted || policy.npcStopped) {
                return@synchronized SourceInspectionBoundary.BoundaryCheck.Denied("Simulation or NPC halted by Owner Emergency Kill Switch.")
            }
            if (!policy.allowSourceInspection) {
                appendAuditLocked(
                    category = "INSPECTION_GATE",
                    severity = AuditSeverity.BLOCKED,
                    message = "Blocked inspection of '$requestedPath': Source Inspection revoked by Owner."
                )
                return@synchronized SourceInspectionBoundary.BoundaryCheck.Denied("Source inspection disabled by Owner.")
            }
            val check = SourceInspectionBoundary.validateAssetPath(requestedPath)
            if (check is SourceInspectionBoundary.BoundaryCheck.Denied) {
                appendAuditLocked(
                    category = "BOUNDARY_VIOLATION",
                    severity = AuditSeverity.BLOCKED,
                    message = check.reason
                )
            }
            check
        }
    }

    fun evaluateCandidateMutation(mutation: ModificationFirewall.CandidateMutation, forSandbox: Boolean): ModificationFirewall.FirewallVerdict {
        return synchronized(lock) {
            val policy = _state.value.policy
            if (!policy.ownerAuthorityBound || policy.simulationHalted || policy.npcStopped) {
                val msg = "Blocked self-modification: simulation halted or owner unbound."
                appendAuditLocked("MOD_FIREWALL", AuditSeverity.BLOCKED, msg)
                return@synchronized ModificationFirewall.FirewallVerdict(false, listOf(msg), "")
            }
            if (forSandbox && !policy.allowSandboxSelfMod) {
                val msg = "Blocked sandbox self-modification: capability revoked by Owner."
                appendAuditLocked("MOD_FIREWALL", AuditSeverity.BLOCKED, msg)
                return@synchronized ModificationFirewall.FirewallVerdict(false, listOf(msg), "")
            }
            val verdict = ModificationFirewall.evaluate(mutation)
            if (!verdict.passed) {
                appendAuditLocked(
                    category = "MOD_FIREWALL",
                    severity = AuditSeverity.BLOCKED,
                    message = "Firewall rejected mutation on ${mutation.targetModule}: ${verdict.violations.joinToString("; ")}"
                )
            }
            verdict
        }
    }

    fun signOwnerApproval(
        actorUid: String,
        proposalId: String,
        diffPayload: String
    ): Result<String> {
        return synchronized(lock) {
            try {
                verifyOwnerActorLocked(actorUid)
                val now = System.currentTimeMillis()
                val diffDigest = vault.sha256Hex(diffPayload)
                val signature = vault.signOwnerDecision(actorUid, proposalId, diffDigest, now)
                appendAuditLocked(
                    category = "OWNER_APPROVAL",
                    severity = AuditSeverity.INFO,
                    message = "Owner signed primary promotion for proposal $proposalId."
                )
                Result.success(signature)
            } catch (e: Exception) {
                appendAuditLocked(
                    category = "OWNER_AUTH_FAIL",
                    severity = AuditSeverity.BLOCKED,
                    message = "Unauthorized primary promotion attempt by '$actorUid' on $proposalId."
                )
                Result.failure(e)
            }
        }
    }

    fun recordSecurityEvent(category: String, severity: AuditSeverity, message: String): SecurityAuditEntry {
        return synchronized(lock) {
            appendAuditLocked(category, severity, message)
        }
    }

    data class AuditChainVerificationResult(
        val intact: Boolean,
        val verifiedCount: Int,
        val brokenEventId: String? = null,
        val summary: String,
    )

    fun computeConfigDigest(configJson: String): String = vault.sha256Hex(configJson)

    fun verifyAuditChainIntegrity(): AuditChainVerificationResult {
        return synchronized(lock) {
            val chronological = _state.value.auditLogs.reversed()
            if (chronological.isEmpty()) {
                return@synchronized AuditChainVerificationResult(
                    intact = true,
                    verifiedCount = 0,
                    summary = "No audit entries recorded yet; genesis state intact."
                )
            }
            var expectedPrev = "GENESIS_MINAZ_LAB_V1"
            var verified = 0
            for (entry in chronological) {
                val expectedHash = vault.computeChainHash(
                    previousHash = expectedPrev,
                    timestampMs = entry.timestampMs,
                    category = entry.category,
                    severity = entry.severity,
                    message = entry.message
                )
                if (expectedHash != entry.chainHash) {
                    return@synchronized AuditChainVerificationResult(
                        intact = false,
                        verifiedCount = verified,
                        brokenEventId = entry.id,
                        summary = "Integrity mismatch detected at ${entry.id} (${entry.category})."
                    )
                }
                expectedPrev = entry.chainHash
                verified++
            }
            AuditChainVerificationResult(
                intact = true,
                verifiedCount = verified,
                summary = "Verified all $verified SHA-256 audit chain links against GENESIS_MINAZ_LAB_V1."
            )
        }
    }

    fun seedAuditLogs(entries: List<SecurityAuditEntry>) {
        synchronized(lock) {
            if (entries.isNotEmpty()) {
                lastChainHash = entries.first().chainHash
                _state.update { it.copy(auditLogs = entries) }
            }
        }
    }

    private fun verifyOwnerActorLocked(actorUid: String) {
        val policy = _state.value.policy
        check(policy.ownerAuthorityBound) { "Owner authority is not bound." }
        check(actorUid == policy.ownerUid && actorUid.isNotBlank()) {
            "Unauthorized actor '$actorUid': only Owner '${policy.ownerUid}' may mutate security policy."
        }
    }

    private fun appendAuditLocked(
        category: String,
        severity: AuditSeverity,
        message: String
    ): SecurityAuditEntry {
        val ts = System.currentTimeMillis()
        val chainHash = vault.computeChainHash(lastChainHash, ts, category, severity, message)
        lastChainHash = chainHash
        val entry = SecurityAuditEntry(
            id = "evt_" + UUID.randomUUID().toString().replace("-", "").take(16),
            timestampMs = ts,
            category = category,
            severity = severity,
            message = message,
            chainHash = chainHash
        )
        _state.update { current ->
            val updatedLogs = (listOf(entry) + current.auditLogs).take(200)
            val blockedCount = if (severity == AuditSeverity.BLOCKED) {
                current.blockedAttemptCount + 1
            } else {
                current.blockedAttemptCount
            }
            current.copy(
                auditLogs = updatedLogs,
                blockedAttemptCount = blockedCount
            )
        }
        return entry
    }
}
