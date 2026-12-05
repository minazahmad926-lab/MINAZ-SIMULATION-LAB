package com.example.security

/**
 * Enforces strict path confinement for NPC Source-Code Inspection.
 * Only explicitly allowlisted simulation and intelligence assets may be read.
 * Security controller code, credentials, manifests, and system paths are permanently denied.
 */
object SourceInspectionBoundary {

    private val ALLOWED_PREFIXES = listOf(
        "inspectable_sources/",
        "scripts/",
        "scenes/",
        "primary_modules/"
    )

    private val ALLOWED_FILES = setOf(
        "project.godot",
        "inspectable_sources/npc_agent.gd",
        "inspectable_sources/lab_controller.gd",
        "inspectable_sources/world_telemetry.gd",
        "inspectable_sources/sandbox_evaluator.gd",
        "inspectable_sources/NpcBehaviorConfig.json",
        "inspectable_sources/NpcBodyMorphology.json",
        "inspectable_sources/FiveMemorySchema.md",
        "scripts/npc_agent.gd",
        "scripts/lab_controller.gd",
        "scripts/world_telemetry.gd",
        "scripts/sandbox_evaluator.gd",
        "scripts/android_bridge.gd",
        "scenes/main_lab.tscn",
        "primary_modules/vehicle_traction_ctrl.gd",
        "primary_modules/energy_balancer.gd",
        "primary_modules/navigation_optimizer.gd"
    )

    private val FORBIDDEN_TOKENS = listOf(
        "..",
        "\\",
        "security",
        "owner",
        "keystore",
        "google-services",
        "androidmanifest",
        ".env",
        "secret",
        "token",
        "credential",
        "firestore.rules",
        "/data/",
        "/system/",
        "/proc/"
    )

    sealed class BoundaryCheck {
        data class Allowed(val normalizedAssetPath: String) : BoundaryCheck()
        data class Denied(val reason: String) : BoundaryCheck()
    }

    fun validateAssetPath(requestedPath: String): BoundaryCheck {
        val cleaned = requestedPath.trim().removePrefix("/").removePrefix("res://")
        if (cleaned.isEmpty()) {
            return BoundaryCheck.Denied("Empty inspection path rejected.")
        }
        val lower = cleaned.lowercase()
        for (forbidden in FORBIDDEN_TOKENS) {
            if (lower.contains(forbidden)) {
                return BoundaryCheck.Denied("Security boundary violation: forbidden segment '$forbidden' in '$cleaned'.")
            }
        }
        if (cleaned.contains("//") || cleaned.contains('\u0000')) {
            return BoundaryCheck.Denied("Malformed inspection path rejected.")
        }
        val prefixValid = ALLOWED_PREFIXES.any { cleaned.startsWith(it) } || cleaned == "project.godot"
        if (!prefixValid || cleaned !in ALLOWED_FILES) {
            return BoundaryCheck.Denied("Path '$cleaned' is outside the NPC-inspectable allowlist.")
        }
        return BoundaryCheck.Allowed(cleaned)
    }

    fun listInspectablePaths(): List<String> = ALLOWED_FILES.sorted()
}
