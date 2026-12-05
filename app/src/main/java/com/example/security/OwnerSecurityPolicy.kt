package com.example.security

enum class AdminCapability(val label: String, val requiresRecentAuth: Boolean) {
    MANAGE_GOALS("Assign / Edit / Cancel NPC Goals", false),
    MANAGE_PLANS("Cancel / Replan Active Plans", false),
    CHANGE_BEHAVIOR_MODE("Switch NPC Behavior Mode", false),
    TELEPORT_NPC("Teleport NPC Coordinates", false),
    FREEZE_NPC("Freeze / Resume Individual NPC", false),
    SPAWN_DESPAWN_NPC("Spawn / Despawn NPC Agents", true),
    RESET_NPC_MEMORY("Reset Individual NPC / Memory", true),
    EDIT_EXPERIMENTS("Create / Edit / Schedule Experiments", false),
    EXPORT_RESEARCH("Export Research Bundles", false),
    MANAGE_CREATIONS("Manage Houses, Vehicles & 3D Assets", false),
    MANAGE_CIVILIZATION("Manage Economy, Trade & Settlements", false),
    PROMOTE_SELF_DEV_CODE("Approve / Rollback Self-Developed Code", true),
}

data class ResourceBudgetPolicy(
    val maxAssetsPerNpc: Int = 6,
    val maxCodeFilesPerNpc: Int = 5,
    val maxMemoriesPerNpc: Int = 120,
    val maxAiCallsPerHour: Int = 60,
    val maxSandboxCodeLines: Int = 220,
    val regressionRollbackThreshold: Double = 0.15,
)

/**
 * Immutable-core policy enforced exclusively by the independent OwnerSecurityController.
 * NPC-inspectable and sandbox-modifiable modules never hold write access to this policy.
 */
data class OwnerSecurityPolicy(
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerDisplayName: String = "",
    val ownerAuthorityBound: Boolean = false,
    val simulationHalted: Boolean = false,
    val npcStopped: Boolean = false,
    val aiActivityPaused: Boolean = false,
    val allowCloudAi: Boolean = true,
    val allowSourceInspection: Boolean = true,
    val allowSandboxSelfMod: Boolean = true,
    val allowNpcSafeAutoUpdate: Boolean = true,
    val allowAutonomousWorldMods: Boolean = true,
    val allowAssetCreation: Boolean = true,
    val allowCodeGeneration: Boolean = true,
    val allowCodePromotion: Boolean = true,
    val allowAutonomousLearning: Boolean = true,
    val requireExplicitOwnerApprovalForPrimary: Boolean = true,
    val sessionTimeoutMs: Long = 30L * 60L * 1000L,
    val lastReauthTimestampMs: Long = 0L,
    val adminCapabilities: Map<AdminCapability, Boolean> = AdminCapability.entries.associateWith { true },
    val resourceBudget: ResourceBudgetPolicy = ResourceBudgetPolicy(),
) {
    val canRunSimulation: Boolean
        get() = ownerAuthorityBound && !simulationHalted && !npcStopped

    val canExecuteAi: Boolean
        get() = ownerAuthorityBound && !simulationHalted && !npcStopped && !aiActivityPaused

    val canCreateWorldAssets: Boolean
        get() = canRunSimulation && allowAutonomousWorldMods && allowAssetCreation

    val canGenerateSandboxCode: Boolean
        get() = canRunSimulation && allowSandboxSelfMod && allowCodeGeneration

    fun isCapabilityEnabled(capability: AdminCapability): Boolean =
        ownerAuthorityBound && (adminCapabilities[capability] ?: false)
}

enum class AuditSeverity {
    INFO,
    WARN,
    CRITICAL,
    BLOCKED,
}

data class SecurityAuditEntry(
    val id: String,
    val timestampMs: Long,
    val category: String,
    val severity: AuditSeverity,
    val message: String,
    val chainHash: String,
)

data class SecurityControllerState(
    val policy: OwnerSecurityPolicy = OwnerSecurityPolicy(),
    val auditLogs: List<SecurityAuditEntry> = emptyList(),
    val blockedAttemptCount: Int = 0,
    val lastVerificationStatus: String = "Owner key vault ready",
    val activeExecutionEpoch: Long = 1L,
)
