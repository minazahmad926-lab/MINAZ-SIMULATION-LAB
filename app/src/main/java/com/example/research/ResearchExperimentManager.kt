package com.example.research

import com.example.data.local.AdvancedLabDao
import com.example.data.local.ExperimentDefinitionEntity
import com.example.data.local.ExperimentMetricEntity
import com.example.simulation.ExperimentMode
import com.example.simulation.Lab3DEngine
import com.example.simulation.WeatherType
import java.util.UUID
import kotlin.math.sqrt

data class StatisticalSummary(
    val sampleCount: Int,
    val mean: Double,
    val stdDev: Double,
    val ci95Low: Double,
    val ci95High: Double,
)

data class VariantComparisonReport(
    val experimentName: String,
    val baselineStats: StatisticalSummary,
    val candidateStats: StatisticalSummary,
    val deltaMean: Double,
    val improved: Boolean,
)

/**
 * Custom Experiment Lifecycle & Comparative Statistical Analytics Engine.
 * Supports creating, editing, cloning, pausing/resuming, deleting, scheduling,
 * versioning experiment definitions, and computing sample mean, stdDev, and 95% CI.
 */
class ResearchExperimentManager(
    private val advancedDao: AdvancedLabDao,
    private val labEngine: Lab3DEngine,
) {
    suspend fun createExperiment(
        ownerUid: String,
        name: String,
        hypothesis: String,
        mode: ExperimentMode,
        targetNpcId: String,
        weatherOverride: WeatherType,
        speedMultiplier: Float,
        tickLimit: Int,
        scheduledAtMs: Long? = null,
    ): ExperimentDefinitionEntity {
        val now = System.currentTimeMillis()
        val def = ExperimentDefinitionEntity(
            id = "expdef_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            ownerUid = ownerUid,
            name = name.take(100),
            hypothesis = hypothesis.take(400),
            mode = mode.name,
            targetNpcId = targetNpcId,
            weatherOverride = weatherOverride.name,
            speedMultiplier = speedMultiplier.coerceIn(0.5f, 4.0f).toDouble(),
            tickLimit = tickLimit.coerceIn(10, 200),
            version = 1,
            paused = false,
            scheduledAtMs = scheduledAtMs,
            createdAtMs = now,
            updatedAtMs = now
        )
        advancedDao.upsertExperimentDefinition(def)
        return def
    }

    suspend fun cloneExperiment(definition: ExperimentDefinitionEntity): ExperimentDefinitionEntity {
        val now = System.currentTimeMillis()
        val cloned = definition.copy(
            id = "expdef_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            name = "${definition.name} (Clone v${definition.version + 1})",
            version = definition.version + 1,
            paused = false,
            createdAtMs = now,
            updatedAtMs = now
        )
        advancedDao.upsertExperimentDefinition(cloned)
        return cloned
    }

    suspend fun togglePaused(definition: ExperimentDefinitionEntity): ExperimentDefinitionEntity {
        val updated = definition.copy(
            paused = !definition.paused,
            updatedAtMs = System.currentTimeMillis()
        )
        advancedDao.upsertExperimentDefinition(updated)
        return updated
    }

    suspend fun bumpVersionAndSave(definition: ExperimentDefinitionEntity, newHypothesis: String): ExperimentDefinitionEntity {
        val updated = definition.copy(
            hypothesis = newHypothesis.take(400),
            version = definition.version + 1,
            updatedAtMs = System.currentTimeMillis()
        )
        advancedDao.upsertExperimentDefinition(updated)
        return updated
    }

    suspend fun deleteExperiment(ownerUid: String, id: String) {
        advancedDao.deleteExperimentDefinition(id, ownerUid)
    }

    suspend fun executeBaselineVsCandidateTrial(
        ownerUid: String,
        definition: ExperimentDefinitionEntity,
    ): VariantComparisonReport {
        val now = System.currentTimeMillis()
        val runId = "trial_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val prevMode = labEngine.telemetry.value.experimentMode
        val prevWeather = labEngine.telemetry.value.weatherType
        val prevSpeed = labEngine.telemetry.value.speedMultiplier

        val mode = ExperimentMode.entries.firstOrNull { it.name == definition.mode } ?: ExperimentMode.MODE_B_INFORMED
        val weather = WeatherType.entries.firstOrNull { it.name == definition.weatherOverride } ?: WeatherType.CLEAR
        val ticks = definition.tickLimit.coerceIn(10, 40)

        // Baseline: Mode A / Clear
        val baselineValues = mutableListOf<Double>()
        labEngine.setExperimentMode(ExperimentMode.MODE_A_UNINFORMED)
        labEngine.setWeather(WeatherType.CLEAR)
        for (i in 1..5) {
            labEngine.stepBatchTicks(ticks / 5)
            val tel = labEngine.telemetry.value
            val score = (tel.awarenessLevel * 0.5 + tel.energy * 0.3 + (1.0 - tel.uncertaintyEstimate) * 0.2).coerceIn(0.0, 1.0)
            baselineValues.add(score)
            advancedDao.insertExperimentMetric(
                ExperimentMetricEntity(
                    id = "met_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    ownerUid = ownerUid,
                    experimentDefId = definition.id,
                    runId = runId,
                    variantLabel = "BASELINE",
                    metricName = "composite_research_index",
                    metricValue = score,
                    tickNumber = tel.tickCount,
                    createdAtMs = now + i
                )
            )
        }

        // Candidate: Configured ExperimentDefinition parameters
        val candidateValues = mutableListOf<Double>()
        labEngine.setExperimentMode(mode)
        labEngine.setWeather(weather)
        labEngine.setSpeedMultiplier(definition.speedMultiplier.toFloat())
        for (i in 1..5) {
            labEngine.stepBatchTicks(ticks / 5)
            val tel = labEngine.telemetry.value
            val score = (tel.awarenessLevel * 0.5 + tel.energy * 0.3 + (1.0 - tel.uncertaintyEstimate) * 0.2).coerceIn(0.0, 1.0)
            candidateValues.add(score)
            advancedDao.insertExperimentMetric(
                ExperimentMetricEntity(
                    id = "met_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    ownerUid = ownerUid,
                    experimentDefId = definition.id,
                    runId = runId,
                    variantLabel = "CANDIDATE",
                    metricName = "composite_research_index",
                    metricValue = score,
                    tickNumber = tel.tickCount,
                    createdAtMs = now + 20 + i
                )
            )
        }

        // Restore world settings cleanly
        labEngine.setExperimentMode(prevMode)
        labEngine.setWeather(prevWeather)
        labEngine.setSpeedMultiplier(prevSpeed)

        val baseStats = computeStats(baselineValues)
        val candStats = computeStats(candidateValues)
        return VariantComparisonReport(
            experimentName = definition.name,
            baselineStats = baseStats,
            candidateStats = candStats,
            deltaMean = candStats.mean - baseStats.mean,
            improved = candStats.mean >= baseStats.mean
        )
    }

    fun computeStats(samples: List<Double>): StatisticalSummary {
        if (samples.isEmpty()) return StatisticalSummary(0, 0.0, 0.0, 0.0, 0.0)
        val mean = samples.average()
        if (samples.size == 1) return StatisticalSummary(1, mean, 0.0, mean, mean)
        val variance = samples.sumOf { (it - mean) * (it - mean) } / (samples.size - 1)
        val stdDev = sqrt(variance)
        val halfWidth = 1.96 * (stdDev / sqrt(samples.size.toDouble()))
        return StatisticalSummary(
            sampleCount = samples.size,
            mean = mean,
            stdDev = stdDev,
            ci95Low = (mean - halfWidth).coerceIn(0.0, 1.0),
            ci95High = (mean + halfWidth).coerceIn(0.0, 1.0)
        )
    }
}
