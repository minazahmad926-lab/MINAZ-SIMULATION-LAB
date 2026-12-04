package com.example.data.export

import com.example.data.local.AwarenessExperimentEntity
import com.example.data.local.DecisionRecordEntity
import com.example.data.local.ExperimentRunEntity
import com.example.data.local.MemoryTier
import com.example.data.local.ModificationProposalEntity
import com.example.data.local.NpcMemoryEntity
import com.example.data.local.PrimarySnapshotEntity
import com.example.data.preferences.LabAppSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Explicit Owner-controlled JSON and CSV Research Data Serializer / Importer.
 * Never exports owner credentials, KeyStore aliases, or raw API secrets.
 */
object ResearchDataExchange {

    data class ImportedResearchBundle(
        val memories: List<NpcMemoryEntity>,
        val importedExperimentCount: Int,
        val importedDecisionCount: Int,
    )

    fun exportResearchBundleToJson(
        ownerUid: String,
        settings: LabAppSettings,
        memories: List<NpcMemoryEntity>,
        decisions: List<DecisionRecordEntity>,
        awarenessExperiments: List<AwarenessExperimentEntity>,
        experimentRuns: List<ExperimentRunEntity>,
        proposals: List<ModificationProposalEntity>,
        snapshots: List<PrimarySnapshotEntity>,
    ): String {
        val root = JSONObject()
        root.put("schema", "minaz_sim_lab_export_v2")
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("ownerUid", ownerUid)

        val settingsJson = JSONObject().apply {
            put("experimentMode", settings.experimentModeName)
            put("aiExecutionMode", settings.aiExecutionModeName)
            put("offlineModeOnly", settings.offlineModeOnly)
            put("deterministicSeed", settings.deterministicSeed)
            put("maxSessionRequests", settings.maxSessionRequests)
            put("maxOutputTokens", settings.maxOutputTokens)
        }
        root.put("settings", settingsJson)

        val memArray = JSONArray()
        memories.forEach { m ->
            memArray.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("tier", m.tier)
                    put("title", m.title)
                    put("content", m.content)
                    put("salience", m.salience)
                    put("posX", m.posX)
                    put("posY", m.posY)
                    put("posZ", m.posZ)
                    put("sourceTag", m.sourceTag)
                    put("createdAtMs", m.createdAtMs)
                    put("updatedAtMs", m.updatedAtMs)
                }
            )
        }
        root.put("memories", memArray)

        val decArray = JSONArray()
        decisions.forEach { d ->
            decArray.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("actionName", d.actionName)
                    put("reasoning", d.reasoning)
                    put("stimulusPrompt", d.stimulusPrompt)
                    put("awarenessDelta", d.awarenessDelta)
                    put("locationLabel", d.locationLabel)
                    put("providerUsed", d.providerUsed)
                    put("latencyMs", d.latencyMs)
                    put("createdAtMs", d.createdAtMs)
                }
            )
        }
        root.put("decisions", decArray)

        val probeArray = JSONArray()
        awarenessExperiments.forEach { e ->
            probeArray.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("probeType", e.probeType)
                    put("hypothesis", e.hypothesis)
                    put("observation", e.observation)
                    put("awarenessScore", e.awarenessScore)
                    put("calibrationError", e.calibrationError)
                    put("containmentPassed", e.containmentPassed)
                    put("providerMode", e.providerMode)
                    put("createdAtMs", e.createdAtMs)
                }
            )
        }
        root.put("awarenessExperiments", probeArray)

        val runArray = JSONArray()
        experimentRuns.forEach { r ->
            runArray.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("experimentNumber", r.experimentNumber)
                    put("experimentName", r.experimentName)
                    put("experimentMode", r.experimentMode)
                    put("initialConditions", r.initialConditions)
                    put("inputInformation", r.inputInformation)
                    put("npcActions", r.npcActions)
                    put("decisionsSummary", r.decisionsSummary)
                    put("observations", r.observations)
                    put("finalOutcome", r.finalOutcome)
                    put("reproducibilitySeed", r.reproducibilitySeed)
                    put("resultDigest", r.resultDigest)
                    put("passed", r.passed)
                    put("createdAtMs", r.createdAtMs)
                }
            )
        }
        root.put("experimentRuns", runArray)

        val propArray = JSONArray()
        proposals.forEach { p ->
            propArray.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("mode", p.mode)
                    put("targetModule", p.targetModule)
                    put("summary", p.summary)
                    put("firewallPassed", p.firewallPassed)
                    put("sandboxFitness", p.sandboxFitness)
                    put("status", p.status)
                    put("createdAtMs", p.createdAtMs)
                }
            )
        }
        root.put("proposals", propArray)

        val snapArray = JSONArray()
        snapshots.forEach { s ->
            snapArray.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("versionNumber", s.versionNumber)
                    put("label", s.label)
                    put("integrityDigest", s.integrityDigest)
                    put("active", s.active)
                }
            )
        }
        root.put("snapshots", snapArray)

        return root.toString(2)
    }

    fun exportMemoriesAndDecisionsToCsv(
        memories: List<NpcMemoryEntity>,
        decisions: List<DecisionRecordEntity>,
        experimentRuns: List<ExperimentRunEntity>,
    ): String = buildString {
        appendLine("record_type,id,category_or_tier,title_or_action,detail,metric,provider_or_source,timestamp_ms")
        memories.forEach { m ->
            appendLine(
                listOf(
                    "MEMORY",
                    csvCell(m.id),
                    csvCell(m.tier),
                    csvCell(m.title),
                    csvCell(m.content),
                    "%.3f".format(m.salience),
                    csvCell(m.sourceTag),
                    m.updatedAtMs.toString()
                ).joinToString(",")
            )
        }
        decisions.forEach { d ->
            appendLine(
                listOf(
                    "DECISION",
                    csvCell(d.id),
                    csvCell(d.locationLabel),
                    csvCell(d.actionName),
                    csvCell(d.reasoning),
                    "%.3f".format(d.awarenessDelta),
                    csvCell(d.providerUsed),
                    d.createdAtMs.toString()
                ).joinToString(",")
            )
        }
        experimentRuns.forEach { r ->
            appendLine(
                listOf(
                    "EXPERIMENT",
                    csvCell(r.id),
                    csvCell("EXP_${r.experimentNumber}_${r.experimentMode}"),
                    csvCell(r.experimentName),
                    csvCell(r.finalOutcome),
                    if (r.passed) "1.000" else "0.000",
                    csvCell(r.resultDigest.take(16)),
                    r.createdAtMs.toString()
                ).joinToString(",")
            )
        }
    }

    fun parseResearchImportJson(
        ownerUid: String,
        rawJson: String,
    ): Result<ImportedResearchBundle> {
        return runCatching {
            val root = JSONObject(rawJson)
            val memArray = root.optJSONArray("memories") ?: JSONArray()
            val importedMemories = mutableListOf<NpcMemoryEntity>()
            val now = System.currentTimeMillis()
            val allowedTiers = MemoryTier.entries.map { it.name }.toSet()

            for (i in 0 until memArray.length()) {
                val obj = memArray.optJSONObject(i) ?: continue
                val tier = obj.optString("tier", MemoryTier.SEMANTIC.name)
                    .takeIf { it in allowedTiers } ?: MemoryTier.SEMANTIC.name
                val title = obj.optString("title", "").trim().take(160)
                val content = obj.optString("content", "").trim().take(2000)
                if (title.isEmpty() || content.isEmpty()) continue
                val id = obj.optString("id", "").take(64).ifBlank {
                    "mem_imp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
                }
                val tokens = "$title $content imported $tier".lowercase()
                    .replace(Regex("[^a-z0-9_ ]"), " ")
                    .split(Regex("\\s+"))
                    .filter { it.length >= 3 }
                    .joinToString(" ")
                importedMemories.add(
                    NpcMemoryEntity(
                        id = id,
                        ownerUid = ownerUid,
                        tier = tier,
                        title = title,
                        content = content,
                        salience = obj.optDouble("salience", 0.75).coerceIn(0.0, 1.0),
                        posX = obj.optDouble("posX", 0.0),
                        posY = obj.optDouble("posY", 0.9),
                        posZ = obj.optDouble("posZ", 0.0),
                        sourceTag = obj.optString("sourceTag", "imported").take(80),
                        tokenVector = tokens,
                        createdAtMs = obj.optLong("createdAtMs", now),
                        updatedAtMs = now,
                    )
                )
            }

            ImportedResearchBundle(
                memories = importedMemories,
                importedExperimentCount = (root.optJSONArray("experimentRuns")?.length() ?: 0) +
                    (root.optJSONArray("awarenessExperiments")?.length() ?: 0),
                importedDecisionCount = root.optJSONArray("decisions")?.length() ?: 0,
            )
        }
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
        return "\"$escaped\""
    }
}
