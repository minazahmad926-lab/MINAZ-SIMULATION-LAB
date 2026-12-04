package com.example.simulation

import android.content.Context
import com.example.ai.AiExecutionMode
import com.example.ai.HybridAiRouter
import com.example.ai.SelfInspectionAnalysis
import com.example.data.local.MemoryTier
import com.example.security.AuditSeverity
import com.example.security.OwnerSecurityController
import com.example.security.SourceInspectionBoundary
import java.security.MessageDigest

/**
 * Actual Source-Code Inspection Engine.
 * Reads real bundled simulation source files via AssetManager strictly through
 * OwnerSecurityController.authorizeSourceInspection(). Security modules and credentials
 * are never bundled in assets and are permanently rejected by SourceInspectionBoundary.
 */
class SourceCodeInspector(
    private val context: Context,
    private val securityController: OwnerSecurityController,
    private val hybridAiRouter: HybridAiRouter,
    private val memoryRepository: FiveMemoryRepository,
) {
    private val symbolRegex = Regex("^(?:func|var|const|class_name|@export|\"module\")\\s+([A-Za-z0-9_]+)")

    fun listInspectablePaths(): List<String> = SourceInspectionBoundary.listInspectablePaths()

    fun readSourceFile(requestedPath: String): Result<SourceFileEntry> {
        return when (val gate = securityController.authorizeSourceInspection(requestedPath)) {
            is SourceInspectionBoundary.BoundaryCheck.Denied -> {
                Result.failure(SecurityException(gate.reason))
            }
            is SourceInspectionBoundary.BoundaryCheck.Allowed -> {
                try {
                    val liveOverride = if (gate.normalizedAssetPath == "inspectable_sources/NpcBehaviorConfig.json") {
                        java.io.File(context.filesDir, "primary_config/NpcBehaviorConfig.json")
                    } else {
                        null
                    }
                    val content = if (liveOverride != null && liveOverride.exists()) {
                        liveOverride.readText()
                    } else {
                        context.assets.open(gate.normalizedAssetPath)
                            .bufferedReader()
                            .use { it.readText() }
                    }
                    val lines = content.lines()
                    val symbols = lines.mapNotNull { line ->
                        symbolRegex.find(line.trim())?.groupValues?.getOrNull(1)
                    }.distinct()
                    val digest = MessageDigest.getInstance("SHA-256")
                        .digest(content.toByteArray(Charsets.UTF_8))
                        .joinToString("") { "%02x".format(it) }
                    Result.success(
                        SourceFileEntry(
                            path = gate.normalizedAssetPath,
                            content = content,
                            sha256 = digest,
                            lineCount = lines.size,
                            extractedSymbols = symbols,
                        )
                    )
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }
    }

    suspend fun inspectAndAnalyze(
        ownerUid: String,
        requestedPath: String,
        aiMode: AiExecutionMode,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
    ): Result<Pair<SourceFileEntry, SelfInspectionAnalysis>> {
        val fileResult = readSourceFile(requestedPath)
        val file = fileResult.getOrElse { return Result.failure(it) }

        val analysis = hybridAiRouter.analyzeSourceInspection(
            mode = aiMode,
            file = file,
            telemetry = telemetry,
            config = config,
        )

        securityController.recordSecurityEvent(
            category = "SOURCE_INSPECT",
            severity = AuditSeverity.INFO,
            message = "Inspected '${file.path}' (${file.lineCount} lines, ${analysis.providerUsed.label})."
        )

        memoryRepository.recordMemory(
            ownerUid = ownerUid,
            tier = MemoryTier.REFLECTIVE,
            title = "Source Audit: ${file.path.substringAfterLast('/')}",
            content = "${analysis.summary} Facts: ${analysis.detectedArchitectureFacts.take(3).joinToString(" | ")}",
            salience = analysis.selfModelConsistencyScore,
            position = telemetry.position,
            sourceTag = "source_inspector"
        )

        return Result.success(file to analysis)
    }
}
