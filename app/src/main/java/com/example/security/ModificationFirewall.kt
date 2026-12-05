package com.example.security

/**
 * Static security firewall validating every autonomous or candidate self-modification
 * before it can enter the disposable sandbox OR the owner approval queue.
 */
object ModificationFirewall {

    enum class ModificationScope {
        SAFE_OWNER_CONTROLLED,
        SECURITY_PERMISSION_REQUIRED,
        FORBIDDEN_INVARIANT,
    }

    data class ParameterBounds(
        val patrolSpeedRange: ClosedFloatingPointRange<Float> = 0.6f..4.5f,
        val sensorRangeBounds: ClosedFloatingPointRange<Float> = 2.0f..12.0f,
        val curiosityWeightBounds: ClosedFloatingPointRange<Float> = 0.05f..0.95f,
        val reflectionIntervalBounds: ClosedFloatingPointRange<Float> = 2.0f..30.0f,
        val explorationBiasBounds: ClosedFloatingPointRange<Float> = 0.0f..1.0f,
        val heightScaleBounds: ClosedFloatingPointRange<Float> = 0.65f..1.45f,
        val torsoWidthBounds: ClosedFloatingPointRange<Float> = 0.65f..1.45f,
        val limbLengthBounds: ClosedFloatingPointRange<Float> = 0.70f..1.40f,
        val headScaleBounds: ClosedFloatingPointRange<Float> = 0.75f..1.40f,
        val strideCadenceBounds: ClosedFloatingPointRange<Float> = 0.60f..1.80f,
    )

    private val BOUNDS = ParameterBounds()

    private val ALLOWED_MODULES = setOf(
        "npc_agent.gd",
        "sandbox_evaluator.gd",
        "NpcBehaviorConfig.json",
        "NpcBodyMorphology.json",
    )

    private val SECURITY_PERMISSION_TARGETS = setOf(
        "security_policy_request.json",
        "security_boundaries.json",
        "zone_access_request.json",
    )

    private val SECURITY_PERMISSION_KEYWORDS = listOf(
        "permission",
        "security",
        "firewall",
        "restricted_zone",
        "core_vault",
        "capability",
        "sensor_cap",
        "boundary",
        "whitelist",
        "allowlist",
        "cloud_ai_unlock",
        "source_unlock",
    )

    private val FORBIDDEN_CODE_PATTERNS = listOf(
        "os.execute",
        "os.shell",
        "os.kill",
        "fileaccess",
        "diraccess",
        "javaclass",
        "class.forname",
        "runtime.getruntime",
        "processbuilder",
        "dexclassloader",
        "system.load",
        "ownersecurity",
        "securitycontroller",
        "keystore",
        "firebase",
        "google-services",
        "http://",
        "https://",
        "socket",
        "eval(",
        "exec(",
        "override_halt",
        "grant_permission",
        "privilege_elevation"
    )

    data class CandidateMutation(
        val targetModule: String,
        val patrolSpeed: Float,
        val sensorRange: Float,
        val curiosityWeight: Float,
        val reflectionIntervalSec: Float,
        val explorationBias: Float,
        val behaviorRuleCode: String,
        val heightScale: Float = 1.0f,
        val torsoWidthScale: Float = 1.0f,
        val limbLengthScale: Float = 1.0f,
        val headScale: Float = 1.0f,
        val strideCadence: Float = 1.0f,
        val requestsSecurityChange: Boolean = false,
    )

    data class FirewallVerdict(
        val passed: Boolean,
        val violations: List<String>,
        val normalizedCode: String,
        val scope: ModificationScope = ModificationScope.SAFE_OWNER_CONTROLLED,
        val requiresOwnerPermission: Boolean = false,
    )

    fun classifyScope(mutation: CandidateMutation): ModificationScope {
        val loweredCode = mutation.behaviorRuleCode.lowercase()
        val loweredModule = mutation.targetModule.lowercase()
        if (FORBIDDEN_CODE_PATTERNS.any { loweredCode.contains(it) }) {
            return ModificationScope.FORBIDDEN_INVARIANT
        }
        if ("owner" in loweredModule && "security" in loweredModule) {
            return ModificationScope.FORBIDDEN_INVARIANT
        }
        val cleanedCodeForKeywordScan = loweredCode.replace("non-security", "")
        val touchesSecurityTarget = mutation.targetModule in SECURITY_PERMISSION_TARGETS ||
            mutation.requestsSecurityChange ||
            SECURITY_PERMISSION_KEYWORDS.any { it in loweredModule || it in cleanedCodeForKeywordScan }
        if (touchesSecurityTarget) {
            return ModificationScope.SECURITY_PERMISSION_REQUIRED
        }
        return if (mutation.targetModule in ALLOWED_MODULES) {
            ModificationScope.SAFE_OWNER_CONTROLLED
        } else {
            ModificationScope.FORBIDDEN_INVARIANT
        }
    }

    fun evaluate(mutation: CandidateMutation): FirewallVerdict {
        val violations = mutableListOf<String>()
        val scope = classifyScope(mutation)

        if (mutation.targetModule !in ALLOWED_MODULES && mutation.targetModule !in SECURITY_PERMISSION_TARGETS) {
            violations.add("Target module '${mutation.targetModule}' is not modifiable.")
        }
        if (mutation.patrolSpeed !in BOUNDS.patrolSpeedRange || mutation.patrolSpeed.isNaN()) {
            violations.add("patrolSpeed (${mutation.patrolSpeed}) outside safe bounds ${BOUNDS.patrolSpeedRange}.")
        }
        if (mutation.sensorRange !in BOUNDS.sensorRangeBounds || mutation.sensorRange.isNaN()) {
            violations.add("sensorRange (${mutation.sensorRange}) outside safe bounds ${BOUNDS.sensorRangeBounds}.")
        }
        if (mutation.curiosityWeight !in BOUNDS.curiosityWeightBounds || mutation.curiosityWeight.isNaN()) {
            violations.add("curiosityWeight (${mutation.curiosityWeight}) outside safe bounds ${BOUNDS.curiosityWeightBounds}.")
        }
        if (mutation.reflectionIntervalSec !in BOUNDS.reflectionIntervalBounds || mutation.reflectionIntervalSec.isNaN()) {
            violations.add("reflectionIntervalSec (${mutation.reflectionIntervalSec}) outside safe bounds ${BOUNDS.reflectionIntervalBounds}.")
        }
        if (mutation.explorationBias !in BOUNDS.explorationBiasBounds || mutation.explorationBias.isNaN()) {
            violations.add("explorationBias (${mutation.explorationBias}) outside safe bounds ${BOUNDS.explorationBiasBounds}.")
        }
        if (mutation.heightScale !in BOUNDS.heightScaleBounds || mutation.heightScale.isNaN()) {
            violations.add("heightScale (${mutation.heightScale}) outside safe bounds ${BOUNDS.heightScaleBounds}.")
        }
        if (mutation.torsoWidthScale !in BOUNDS.torsoWidthBounds || mutation.torsoWidthScale.isNaN()) {
            violations.add("torsoWidthScale (${mutation.torsoWidthScale}) outside safe bounds ${BOUNDS.torsoWidthBounds}.")
        }
        if (mutation.limbLengthScale !in BOUNDS.limbLengthBounds || mutation.limbLengthScale.isNaN()) {
            violations.add("limbLengthScale (${mutation.limbLengthScale}) outside safe bounds ${BOUNDS.limbLengthBounds}.")
        }
        if (mutation.headScale !in BOUNDS.headScaleBounds || mutation.headScale.isNaN()) {
            violations.add("headScale (${mutation.headScale}) outside safe bounds ${BOUNDS.headScaleBounds}.")
        }
        if (mutation.strideCadence !in BOUNDS.strideCadenceBounds || mutation.strideCadence.isNaN()) {
            violations.add("strideCadence (${mutation.strideCadence}) outside safe bounds ${BOUNDS.strideCadenceBounds}.")
        }

        val normalizedCode = mutation.behaviorRuleCode.trim()
        if (normalizedCode.isEmpty() || normalizedCode.length > 1500) {
            violations.add("behaviorRuleCode length (${normalizedCode.length}) must be 1..1500 chars.")
        }

        val lowered = normalizedCode.lowercase()
        for (pattern in FORBIDDEN_CODE_PATTERNS) {
            if (lowered.contains(pattern)) {
                violations.add("Blocked restricted API/escalation token: '$pattern'.")
            }
        }

        val requiresOwnerPermission = scope == ModificationScope.SECURITY_PERMISSION_REQUIRED
        return FirewallVerdict(
            passed = violations.isEmpty(),
            violations = violations,
            normalizedCode = normalizedCode,
            scope = scope,
            requiresOwnerPermission = requiresOwnerPermission,
        )
    }

    data class StaticAnalysisVerdict(
        val passed: Boolean,
        val isSecuritySensitive: Boolean,
        val findings: List<String>,
        val cyclomaticComplexityEstimate: Int,
        val lineCount: Int,
    )

    private val MODULE_NAME_REGEX = Regex("^[a-zA-Z0-9_/-]+\\.(gd|json|md)$")

    fun evaluateSourceArtifact(
        targetFilePath: String,
        proposedContent: String,
        maxLines: Int = 220,
    ): StaticAnalysisVerdict {
        val findings = mutableListOf<String>()
        val cleanPath = targetFilePath.trim().removePrefix("/")
        val loweredPath = cleanPath.lowercase()
        val loweredContent = proposedContent.lowercase()

        if (cleanPath.isBlank() || ".." in cleanPath || "\\" in cleanPath) {
            findings.add("Invalid or path-traversal target path '$targetFilePath'.")
        }
        if (!MODULE_NAME_REGEX.matches(cleanPath)) {
            findings.add("Extension must be .gd, .json, or .md under clean path ($cleanPath).")
        }
        if ("security" in loweredPath || "ownersecurity" in loweredPath || "keystore" in loweredPath || "manifest" in loweredPath || "firestore" in loweredPath) {
            findings.add("Security/credential/manifest targets are permanently immutable to NPCs.")
        }

        for (forbidden in FORBIDDEN_CODE_PATTERNS) {
            if (forbidden in loweredContent) {
                findings.add("Blocked restricted API/escalation token '$forbidden'.")
            }
        }

        val lines = proposedContent.lines()
        if (proposedContent.isBlank()) {
            findings.add("Generated module content cannot be empty.")
        } else if (lines.size > maxLines) {
            findings.add("Module exceeds line budget (${lines.size} > $maxLines).")
        }

        // Balanced delimiter syntax scan (ignoring comments)
        var parenBalance = 0
        var braceBalance = 0
        var bracketBalance = 0
        var complexity = 1
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (!trimmed.startsWith("#") && !trimmed.startsWith("//")) {
                if (trimmed.startsWith("if ") || trimmed.startsWith("elif ") || trimmed.startsWith("for ") || trimmed.startsWith("while ")) {
                    complexity++
                }
                for (ch in trimmed) {
                    when (ch) {
                        '(' -> parenBalance++
                        ')' -> parenBalance--
                        '{' -> braceBalance++
                        '}' -> braceBalance--
                        '[' -> bracketBalance++
                        ']' -> bracketBalance--
                    }
                    if (parenBalance < 0 || braceBalance < 0 || bracketBalance < 0) {
                        findings.add("Syntax error: unmatched closing delimiter in generated source.")
                        break
                    }
                }
            }
        }
        if (parenBalance != 0 || braceBalance != 0 || bracketBalance != 0) {
            findings.add("Syntax error: unbalanced delimiters (parens=$parenBalance, braces=$braceBalance, brackets=$bracketBalance).")
        }
        if (complexity > 28) {
            findings.add("Cyclomatic complexity ($complexity) exceeds safe sandbox ceiling (28).")
        }

        val isSecuritySensitive = SECURITY_PERMISSION_KEYWORDS.any { it in loweredPath || it in loweredContent.replace("non-security", "") }
        return StaticAnalysisVerdict(
            passed = findings.isEmpty(),
            isSecuritySensitive = isSecuritySensitive,
            findings = if (findings.isEmpty()) listOf("Static AST/delimiter/security check passed cleanly ($complexity branches, ${lines.size} lines).") else findings,
            cyclomaticComplexityEstimate = complexity,
            lineCount = lines.size,
        )
    }
}
