package com.example.intelligence

import com.example.data.local.AdvancedLabDao
import com.example.data.local.NpcPerceptionEntity
import com.example.simulation.InteractiveObject
import com.example.simulation.NpcTelemetry
import com.example.simulation.Vector3f
import com.example.simulation.WeatherType
import com.example.simulation.WorldBeacon
import com.example.simulation.WorldZone
import java.util.UUID

data class InternalStateSnapshot(
    val emotionalValence: Double,
    val stressLevel: Double,
    val cognitiveLoad: Double,
    val zone: WorldZone,
    val visibilityRange: Float,
    val unknownZonesCount: Int,
)

/**
 * Tracks NPC sensory perception (known vs unknown zones, visibility range under weather & day/night)
 * and computes bounded computational internal state metrics (valence, stress, cognitive load).
 */
class NpcPerceptionAndStateEngine(
    private val advancedDao: AdvancedLabDao,
) {
    private val visitedZonesByNpc = mutableMapOf<String, MutableSet<String>>()

    fun resetVisitedZones(npcId: String? = null) {
        if (npcId == null) visitedZonesByNpc.clear() else visitedZonesByNpc.remove(npcId)
    }

    suspend fun evaluateAndPersistPerception(
        ownerUid: String,
        npcId: String,
        telemetry: NpcTelemetry,
        zones: List<WorldZone>,
        beacons: List<WorldBeacon>,
        objects: List<InteractiveObject>,
        weather: WeatherType,
        sensorRange: Float,
        activeGoalCount: Int,
        persistRecord: Boolean = true,
    ): InternalStateSnapshot {
        val zone = resolveZone(telemetry.position, zones)
        val visited = visitedZonesByNpc.getOrPut(npcId) { mutableSetOf() }
        visited.add(zone.id)
        val unknownZonesCount = (zones.size - visited.size).coerceAtLeast(0)

        val dayFactor = computeDaylightFactor(telemetry.simTimeHours)
        val visibilityRange = (sensorRange * weather.visibilityMultiplier * dayFactor).coerceIn(1.8f, 12.0f)

        val visibleBeacons = beacons.filter {
            it.position.distanceTo(telemetry.position) <= visibilityRange
        }.map { it.label }
        val visibleObjects = objects.filter {
            it.position.distanceTo(telemetry.position) <= visibilityRange
        }.map { it.name }

        val perceivedSummary = (visibleBeacons + visibleObjects).joinToString(", ")
            .ifBlank { "No landmarks inside ${"%.1f".format(visibilityRange)}m cone" }

        val stressLevel = (
            (1f - telemetry.energy) * 0.45f +
                (if (telemetry.contradictionFlagged) 0.30f else 0f) +
                (if (telemetry.raycastClearance < 2.0f) 0.20f else 0f) +
                (if (weather == WeatherType.MAGNETIC_STORM) 0.15f else 0f)
            ).toDouble().coerceIn(0.05, 0.98)

        val emotionalValence = (
            0.55 +
                (telemetry.energy - 0.5) * 0.4 -
                stressLevel * 0.45 +
                telemetry.awarenessLevel * 0.15
            ).coerceIn(-1.0, 1.0)

        val cognitiveLoad = (
            0.25 +
                (activeGoalCount.coerceAtMost(5) * 0.11) +
                telemetry.uncertaintyEstimate * 0.32 +
                (if (telemetry.observerAttentionDetected) 0.12 else 0.0)
            ).coerceIn(0.10, 0.98)

        if (persistRecord) {
            advancedDao.insertPerception(
                NpcPerceptionEntity(
                    id = "perc_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    ownerUid = ownerUid,
                    npcId = npcId,
                    zoneId = zone.id,
                    zoneName = zone.name,
                    weatherType = weather.name,
                    visibilityRange = visibilityRange.toDouble(),
                    perceivedEntitiesJson = perceivedSummary.take(400),
                    unknownZonesCount = unknownZonesCount,
                    raycastClearance = telemetry.raycastClearance.toDouble(),
                    anomalyDetected = telemetry.contradictionFlagged || visibleBeacons.isNotEmpty(),
                    tickNumber = telemetry.tickCount,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }

        return InternalStateSnapshot(
            emotionalValence = emotionalValence,
            stressLevel = stressLevel,
            cognitiveLoad = cognitiveLoad,
            zone = zone,
            visibilityRange = visibilityRange,
            unknownZonesCount = unknownZonesCount,
        )
    }

    fun resolveZone(pos: Vector3f, zones: List<WorldZone>): WorldZone {
        return zones.firstOrNull { z ->
            pos.x in z.minX..z.maxX && pos.z in z.minZ..z.maxZ
        } ?: zones.first()
    }

    fun computeDaylightFactor(simTimeHours: Float): Float {
        // Peak visibility 08:00–17:00 = 1.0, twilight/night drops smoothly to 0.62
        val distFromNoon = kotlin.math.abs(simTimeHours - 12f).coerceIn(0f, 12f)
        return (1.0f - (distFromNoon / 12f) * 0.38f).coerceIn(0.62f, 1.0f)
    }
}
