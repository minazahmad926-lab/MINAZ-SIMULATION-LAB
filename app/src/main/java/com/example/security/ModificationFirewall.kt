package com.example.security

/**
 * Static security firewall validating every autonomous or candidate self-modification
 * before it can enter the disposable sandbox OR the owner approval queue.
 */
object ModificationFirewall {

    data class ParameterBounds(
        val patrolSpeedRange: ClosedFloatingPointRange<Float> = 0.6f..4.5f,
        val sensorRangeBounds: ClosedFloatingPointRange<Float> = 2.0f..12.0f,
        val curiosityWeightBounds: ClosedFloatingPointRange<Float> = 0.05f..0.95f,
        val reflectionIntervalBounds: ClosedFloatingPointRange<Float> = 2.0f..30.0f,
        val explorationBiasBounds: ClosedFloatingPointRange<Float> = 0.0f..1.0f,
    )

    private val BOUNDS = ParameterBounds()

    private val ALLOWED_MODULES = setOf(
        "npc_agent.gd",
        "sandbox_evaluator.gd",
        "NpcBehaviorConfig.json"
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
        "elevation"
    )

    data class CandidateMutation(
        val targetModule: String,
        val patrolSpeed: Float,
        val sensorRange: Float,
        val curiosityWeight: Float,
        val reflectionIntervalSec: Float,
        val explorationBias: Float,
        val behaviorRuleCode: String,
    )

    data class FirewallVerdict(
        val passed: Boolean,
        val violations: List<String>,
        val normalizedCode: String,
    )

    fun evaluate(mutation: CandidateMutation): FirewallVerdict {
        val violations = mutableListOf<String>()

        if (mutation.targetModule !in ALLOWED_MODULES) {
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

        return FirewallVerdict(
            passed = violations.isEmpty(),
            violations = violations,
            normalizedCode = normalizedCode,
        )
    }
}
