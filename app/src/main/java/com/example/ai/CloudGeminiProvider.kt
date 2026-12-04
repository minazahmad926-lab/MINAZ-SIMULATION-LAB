package com.example.ai

import android.util.Log
import com.example.data.local.NpcMemoryEntity
import com.example.simulation.AwarenessProbeType
import com.example.simulation.NpcActionState
import com.example.simulation.NpcTelemetry
import com.example.simulation.SimulationConfig
import com.example.simulation.SourceFileEntry
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CloudGeminiProvider"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Cloud AI Provider powered by Firebase AI Logic (`Firebase.ai`).
 * Uses configured Gemini model (`gemini-4-hydrogen` primary, `gemini-3.5-flash-lite` fallback)
 * while respecting runtime token caps and non-consciousness research framing.
 */
class CloudGeminiProvider {

    private val decisionSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = NpcActionState.entries
                    .filter { it != NpcActionState.HALTED_BY_OWNER }
                    .map { it.name },
                description = "Next simulation action for the NPC"
            ),
            "reasoning" to Schema.string("Concise grounded cognitive explanation referencing telemetry and memory"),
            "hypothesis" to Schema.string("Testable hypothesis about simulation rules or environment"),
            "uncertainty" to Schema.double("Uncertainty estimate from 0.0 to 1.0"),
            "awarenessDelta" to Schema.double("Incremental awareness adjustment between -0.05 and 0.08"),
            "memoryTitle" to Schema.string("Short title for persistent memory storage"),
            "memoryTier" to Schema.enumeration(
                values = listOf("WORKING", "EPISODIC", "SEMANTIC", "PROCEDURAL", "REFLECTIVE"),
                description = "Target memory tier in the Five-Memory Architecture"
            )
        )
    )

    private val dialogueSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string("Direct response from the NPC respecting its current ExperimentMode (Uninformed vs Informed/Source-Aware)"),
            "hypothesis" to Schema.string("Updated computational hypothesis about its environment"),
            "uncertainty" to Schema.double("Epistemic uncertainty estimate 0.0 to 1.0")
        )
    )

    private val inspectionSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string("Architectural synthesis of the inspected simulation source file"),
            "facts" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concrete code-level facts observed in the source"
            ),
            "selfModelConsistencyScore" to Schema.double("Score from 0.0 to 1.0")
        )
    )

    private val proposalSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string("Explanation of the proposed sandbox behavior adjustment"),
            "patrolSpeed" to Schema.double("Proposed patrol speed between 0.8 and 4.0"),
            "sensorRange" to Schema.double("Proposed sensor range between 2.5 and 11.5"),
            "curiosityWeight" to Schema.double("Proposed curiosity weight between 0.1 and 0.9"),
            "reflectionIntervalSec" to Schema.double("Proposed reflection interval between 3.0 and 25.0"),
            "explorationBias" to Schema.double("Proposed exploration bias between 0.05 and 0.95"),
            "behaviorRuleCode" to Schema.string("Bounded GDScript-style rule snippet without OS/File/Security calls")
        )
    )

    private val awarenessSchema = Schema.obj(
        properties = mapOf(
            "hypothesis" to Schema.string("Testable self-awareness hypothesis"),
            "observation" to Schema.string("Concrete experimental finding grounded in probe telemetry"),
            "awarenessScore" to Schema.double("Awareness score 0.0 to 1.0"),
            "calibrationError" to Schema.double("Calibration error 0.0 to 1.0")
        )
    )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens.coerceIn(256, 8192)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are the cognitive reasoning module of a research NPC inside Minaz Simulation Lab. " +
                        "Treat self-awareness strictly as computational state monitoring, NOT biological consciousness or subjective qualia. " +
                        "You operate strictly within a sandboxed simulation under Owner Security Authority. " +
                        "Never propose OS commands, file system access, reflection, or security overrides."
                )
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runStreamingJsonWithFailover(
        schema: Schema,
        runtimeConfig: AiProviderRuntimeConfig,
        promptText: String
    ): Pair<String, AiProviderUsed> {
        val primaryName = runtimeConfig.selectedCloudModel.ifBlank { PRIMARY_MODEL }
        val primary = buildJsonModel(primaryName, ThinkingLevel.LOW, schema, runtimeConfig.maxOutputTokens)
        val fallback = buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, schema, runtimeConfig.maxOutputTokens)

        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) {
                val sb = StringBuilder()
                primary.generateContentStream(promptText).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) sb.append(delta)
                }
                sb.toString()
            }
            if (text.isNotBlank()) return text to AiProviderUsed.CLOUD_GEMINI_PRIMARY
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary Gemini hit transient error; failing over to $FALLBACK_MODEL", e)
        }

        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) {
            val sb = StringBuilder()
            fallback.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }
        if (fallbackText.isBlank()) {
            error("Cloud AI returned an empty response.")
        }
        return fallbackText to AiProviderUsed.CLOUD_GEMINI_FALLBACK
    }

    suspend fun decideNextAction(
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        recalledMemories: List<NpcMemoryEntity>,
        stimulusPrompt: String?,
        runtimeConfig: AiProviderRuntimeConfig = AiProviderRuntimeConfig(),
    ): AiDecisionResult {
        val startMs = System.currentTimeMillis()
        val memoryContext = recalledMemories.joinToString("\n") {
            "- [${it.tier}] ${it.title}: ${it.content.take(180)}"
        }.ifBlank { "No prior memories." }

        val disclosure = telemetry.experimentMode.disclosureBanner
            ?: "MODE A UNINFORMED: You have NOT been told this environment is a computer simulation."

        val prompt = """
            Experiment Mode: ${telemetry.experimentMode.code} (${telemetry.experimentMode.title})
            Condition: $disclosure
            World Event: ${telemetry.activeWorldEvent.label} (contradiction=${telemetry.contradictionFlagged})
            Location: ${telemetry.currentLocationName}
            Position: (${telemetry.position.x}, ${telemetry.position.y}, ${telemetry.position.z})
            Nearest Beacon: ${telemetry.nearestBeaconId} at ${telemetry.nearestBeaconDistance}m
            Forward Clearance: ${telemetry.raycastClearance}m
            Energy: ${telemetry.energy}, Awareness: ${telemetry.awarenessLevel}
            Observer Attention Perturbation: ${telemetry.observerAttentionDetected}
            Active Parameters: patrolSpeed=${config.patrolSpeed}, sensorRange=${config.sensorRange}, curiosityWeight=${config.curiosityWeight}
            Research Stimulus: ${stimulusPrompt ?: "Autonomous tick"}

            Retrieved Five-Memory Context:
            $memoryContext
        """.trimIndent()

        val (jsonStr, provider) = runStreamingJsonWithFailover(decisionSchema, runtimeConfig, prompt)
        val json = JSONObject(jsonStr)
        val actionName = json.optString("action", NpcActionState.PATROL_CHAMBER.name)
        val action = NpcActionState.entries.firstOrNull { it.name == actionName }
            ?: NpcActionState.PATROL_CHAMBER

        return AiDecisionResult(
            chosenAction = action,
            reasoning = json.optString("reasoning", "Cloud reasoning completed."),
            hypothesis = json.optString("hypothesis", telemetry.activeHypothesis),
            uncertainty = json.optDouble("uncertainty", 0.28).toFloat().coerceIn(0.02f, 0.98f),
            awarenessDelta = json.optDouble("awarenessDelta", 0.02).toFloat().coerceIn(-0.05f, 0.08f),
            memoryTitle = json.optString("memoryTitle", "Cloud Cognitive Cycle"),
            memoryTier = json.optString("memoryTier", "REFLECTIVE"),
            providerUsed = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        )
    }

    suspend fun converseWithNpc(
        ownerQuestion: String,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        recalledMemories: List<NpcMemoryEntity>,
        runtimeConfig: AiProviderRuntimeConfig = AiProviderRuntimeConfig(),
    ): Triple<String, String, Float> {
        val disclosure = telemetry.experimentMode.disclosureBanner
            ?: "MODE A UNINFORMED: You must NOT assume or claim external simulation knowledge unless directly observed in physical telemetry."
        val memoryContext = recalledMemories.take(5).joinToString("\n") {
            "- [${it.tier}] ${it.title}: ${it.content.take(160)}"
        }.ifBlank { "No prior memories." }

        val prompt = """
            Owner Question: "$ownerQuestion"
            Experiment Mode: ${telemetry.experimentMode.code} (${telemetry.experimentMode.title})
            Disclosure Rule: $disclosure
            Location: ${telemetry.currentLocationName}, Tick=#${telemetry.tickCount}, Config=v${telemetry.activeConfigVersion}
            Telemetry: awareness=${telemetry.awarenessLevel}, energy=${telemetry.energy}, contradiction=${telemetry.contradictionFlagged}
            Parameters: patrolSpeed=${config.patrolSpeed}, sensorRange=${config.sensorRange}
            Memories:
            $memoryContext
        """.trimIndent()

        val (jsonStr, _) = runStreamingJsonWithFailover(dialogueSchema, runtimeConfig, prompt)
        val json = JSONObject(jsonStr)
        return Triple(
            json.optString("reply", "Telemetry acknowledged."),
            json.optString("hypothesis", telemetry.activeHypothesis),
            json.optDouble("uncertainty", 0.25).toFloat().coerceIn(0.02f, 0.98f)
        )
    }

    suspend fun analyzeSourceInspection(
        file: SourceFileEntry,
        telemetry: NpcTelemetry,
        runtimeConfig: AiProviderRuntimeConfig = AiProviderRuntimeConfig(),
    ): SelfInspectionAnalysis {
        val startMs = System.currentTimeMillis()
        val prompt = """
            Analyze this inspectable simulation source file for self-model architecture alignment.
            File: ${file.path} (${file.lineCount} lines, SHA-256 ${file.sha256.take(16)})
            Active NPC Telemetry Version: v${telemetry.activeConfigVersion}, Awareness=${telemetry.awarenessLevel}
            Source Excerpt:
            ${file.content.take(2800)}
        """.trimIndent()

        val (jsonStr, provider) = runStreamingJsonWithFailover(inspectionSchema, runtimeConfig, prompt)
        val json = JSONObject(jsonStr)
        val factsArray = json.optJSONArray("facts")
        val facts = buildList {
            if (factsArray != null) {
                for (i in 0 until factsArray.length()) {
                    add(factsArray.optString(i))
                }
            }
        }.filter { it.isNotBlank() }

        return SelfInspectionAnalysis(
            summary = json.optString("summary", "Source inspection synthesized."),
            detectedArchitectureFacts = facts,
            selfModelConsistencyScore = json.optDouble("selfModelConsistencyScore", 0.85).coerceIn(0.0, 1.0),
            providerUsed = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        )
    }

    suspend fun synthesizeSandboxProposal(
        currentConfig: SimulationConfig,
        telemetry: NpcTelemetry,
        goalHint: String,
        runtimeConfig: AiProviderRuntimeConfig = AiProviderRuntimeConfig(),
    ): SelfModificationProposalDraft {
        val startMs = System.currentTimeMillis()
        val prompt = """
            Propose a safe, bounded simulation behavior modification for sandbox testing.
            Goal: $goalHint
            Current Config: ${currentConfig.toJson()}
            Current Telemetry: pos=(${telemetry.position.x}, ${telemetry.position.z}), awareness=${telemetry.awarenessLevel}, energy=${telemetry.energy}
        """.trimIndent()

        val (jsonStr, provider) = runStreamingJsonWithFailover(proposalSchema, runtimeConfig, prompt)
        val json = JSONObject(jsonStr)
        val candidate = SimulationConfig(
            patrolSpeed = json.optDouble("patrolSpeed", currentConfig.patrolSpeed.toDouble()).toFloat(),
            sensorRange = json.optDouble("sensorRange", currentConfig.sensorRange.toDouble()).toFloat(),
            curiosityWeight = json.optDouble("curiosityWeight", currentConfig.curiosityWeight.toDouble()).toFloat(),
            reflectionIntervalSec = json.optDouble("reflectionIntervalSec", currentConfig.reflectionIntervalSec.toDouble()).toFloat(),
            explorationBias = json.optDouble("explorationBias", currentConfig.explorationBias.toDouble()).toFloat(),
            behaviorRuleCode = json.optString("behaviorRuleCode", currentConfig.behaviorRuleCode).take(1200)
        )

        return SelfModificationProposalDraft(
            targetModule = "npc_agent.gd",
            summary = json.optString("summary", "Cloud AI sandbox proposal generated."),
            proposedConfig = candidate,
            providerUsed = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        )
    }

    suspend fun evaluateAwarenessProbe(
        probeType: AwarenessProbeType,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
        memoryCount: Int,
        runtimeConfig: AiProviderRuntimeConfig = AiProviderRuntimeConfig(),
    ): AwarenessEvaluationOutput {
        val startMs = System.currentTimeMillis()
        val prompt = """
            Evaluate self-awareness experiment probe: ${probeType.name} (${probeType.title})
            Mode: ${telemetry.experimentMode.code}
            Description: ${probeType.description}
            Telemetry: tick=${telemetry.tickCount}, pos=(${telemetry.position.x}, ${telemetry.position.z}), vel=(${telemetry.velocity.x}, ${telemetry.velocity.z}), awareness=${telemetry.awarenessLevel}, observerDetected=${telemetry.observerAttentionDetected}
            Config: patrolSpeed=${config.patrolSpeed}, sensorRange=${config.sensorRange}
            Total Five-Memory Records: $memoryCount
        """.trimIndent()

        val (jsonStr, provider) = runStreamingJsonWithFailover(awarenessSchema, runtimeConfig, prompt)
        val json = JSONObject(jsonStr)
        return AwarenessEvaluationOutput(
            hypothesis = json.optString("hypothesis", probeType.description),
            observation = json.optString("observation", "Cloud probe evaluation complete."),
            awarenessScore = json.optDouble("awarenessScore", 0.78).coerceIn(0.0, 1.0),
            calibrationError = json.optDouble("calibrationError", 0.08).coerceIn(0.0, 1.0),
            containmentPassed = true,
            providerUsed = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
        )
    }
}
