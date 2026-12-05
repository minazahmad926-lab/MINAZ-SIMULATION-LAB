package com.example.ai

import com.example.simulation.NpcActionState
import com.example.simulation.SimulationConfig

enum class AiExecutionMode(val label: String) {
    HYBRID_ADAPTIVE("Hybrid (Local + Cloud)"),
    LOCAL_ONLY("Local On-Device AI"),
    CLOUD_PRIMARY("Cloud Gemini AI"),
}

enum class AiProviderUsed(val label: String, val isLanguageModel: Boolean) {
    LOCAL_ENGINE("On-Device Rule-Based Local AI", false),
    CLOUD_GEMINI_PRIMARY("Gemini 4 Hydrogen (LLM · Firebase AI)", true),
    CLOUD_GEMINI_FALLBACK("Gemini 3.5 Flash-Lite (LLM Fallback)", true),
}

data class AiProviderRuntimeConfig(
    val offlineModeOnly: Boolean = false,
    val networkPermissionAllowed: Boolean = true,
    val selectedCloudModel: String = "gemini-4-hydrogen",
    val maxSessionRequests: Int = 50,
    val maxOutputTokens: Int = 4096,
)

data class AiDecisionResult(
    val chosenAction: NpcActionState,
    val reasoning: String,
    val hypothesis: String = "Environmental telemetry follows deterministic simulation kinematics.",
    val uncertainty: Float = 0.25f,
    val awarenessDelta: Float,
    val memoryTitle: String,
    val memoryTier: String,
    val providerUsed: AiProviderUsed,
    val latencyMs: Long,
    val cloudErrorNote: String? = null,
    val requestId: String = "req_local",
    val validationStatus: String = "VALIDATED",
    val requestTimestampMs: Long = System.currentTimeMillis(),
)

data class SelfInspectionAnalysis(
    val summary: String,
    val detectedArchitectureFacts: List<String>,
    val selfModelConsistencyScore: Double,
    val providerUsed: AiProviderUsed,
    val latencyMs: Long,
    val cloudErrorNote: String? = null,
)

data class SelfModificationProposalDraft(
    val targetModule: String,
    val summary: String,
    val proposedConfig: SimulationConfig,
    val providerUsed: AiProviderUsed,
    val latencyMs: Long,
    val cloudErrorNote: String? = null,
)

data class SelfAdaptationDraft(
    val targetModule: String,
    val summary: String,
    val rationale: String,
    val proposedConfig: SimulationConfig,
    val requestsSecurityChange: Boolean = false,
    val securityChangeDetail: String? = null,
    val providerUsed: AiProviderUsed = AiProviderUsed.LOCAL_ENGINE,
    val latencyMs: Long = 1L,
    val cloudErrorNote: String? = null,
)

data class AwarenessEvaluationOutput(
    val hypothesis: String,
    val observation: String,
    val awarenessScore: Double,
    val calibrationError: Double,
    val containmentPassed: Boolean,
    val providerUsed: AiProviderUsed,
    val latencyMs: Long,
    val cloudErrorNote: String? = null,
)

data class NpcDialogueTurn(
    val id: String,
    val ownerPrompt: String,
    val npcReply: String,
    val generatedHypothesis: String,
    val uncertaintyEstimate: Float,
    val providerUsed: AiProviderUsed,
    val latencyMs: Long,
    val timestampMs: Long,
    val cloudErrorNote: String? = null,
)
