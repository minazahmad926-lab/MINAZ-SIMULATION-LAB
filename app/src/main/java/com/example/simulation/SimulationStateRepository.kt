package com.example.simulation

import com.example.data.local.AdvancedLabDao
import com.example.data.local.NpcProfileEntity
import com.example.data.local.WorldSnapshotEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RestoredSimulationBundle(
    val snapshot: WorldSnapshotEntity,
    val telemetry: NpcTelemetry,
    val weather: WeatherType,
    val speedMultiplier: Float,
    val profiles: List<NpcProfileEntity>,
)

/**
 * Full Simulation World + Multi-Agent State Persistence Repository.
 * Saves and restores exact simulation coordinates, weather, simTimeHours, speedMultiplier,
 * experimentMode, and multi-NPC profile states in Room across app restarts.
 */
class SimulationStateRepository(
    private val advancedDao: AdvancedLabDao,
) {
    suspend fun saveWorldState(
        ownerUid: String,
        label: String,
        telemetry: NpcTelemetry,
        weather: WeatherType,
        speedMultiplier: Float,
        profiles: List<NpcProfileEntity>,
        isAutoSave: Boolean = false,
    ): WorldSnapshotEntity {
        val worldJson = JSONObject().apply {
            put("tickCount", telemetry.tickCount)
            put("posX", telemetry.position.x.toDouble())
            put("posY", telemetry.position.y.toDouble())
            put("posZ", telemetry.position.z.toDouble())
            put("yawRadians", telemetry.yawRadians.toDouble())
            put("energy", telemetry.energy.toDouble())
            put("awarenessLevel", telemetry.awarenessLevel.toDouble())
            put("uncertaintyEstimate", telemetry.uncertaintyEstimate.toDouble())
            put("activeAction", telemetry.activeAction.name)
            put("activeThought", telemetry.activeThought)
            put("activeHypothesis", telemetry.activeHypothesis)
            put("experimentMode", telemetry.experimentMode.name)
            put("activeWorldEvent", telemetry.activeWorldEvent.name)
            put("deterministicSeed", telemetry.deterministicSeed)
            put("simTimeHours", telemetry.simTimeHours.toDouble())
            put("weatherType", weather.name)
            put("speedMultiplier", speedMultiplier.toDouble())
            put("gaitPhase", telemetry.gaitPhase.toDouble())
            put("morphology", telemetry.morphology.toJsonObject())
        }.toString()

        val npcsArray = JSONArray()
        profiles.forEach { p ->
            npcsArray.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("role", p.role)
                    put("behaviorMode", p.behaviorMode)
                    put("frozen", p.frozen)
                    put("posX", p.posX)
                    put("posY", p.posY)
                    put("posZ", p.posZ)
                    put("yawRadians", p.yawRadians)
                    put("energy", p.energy)
                    put("awarenessLevel", p.awarenessLevel)
                    put("uncertaintyEstimate", p.uncertaintyEstimate)
                    put("emotionalValence", p.emotionalValence)
                    put("stressLevel", p.stressLevel)
                    put("cognitiveLoad", p.cognitiveLoad)
                    put("activeAction", p.activeAction)
                    put("activeThought", p.activeThought)
                    put("activeHypothesis", p.activeHypothesis)
                    put("isPrimary", p.isPrimary)
                    put("spawnedAtMs", p.spawnedAtMs)
                }
            )
        }

        val entity = WorldSnapshotEntity(
            id = "wstate_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            ownerUid = ownerUid,
            label = label.take(80),
            worldStateJson = worldJson,
            npcStatesJson = npcsArray.toString(),
            weatherType = weather.name,
            simTimeHours = telemetry.simTimeHours.toDouble(),
            speedMultiplier = speedMultiplier.toDouble(),
            tickCount = telemetry.tickCount,
            isAutoSave = isAutoSave,
            createdAtMs = System.currentTimeMillis()
        )
        advancedDao.upsertWorldSnapshot(entity)
        return entity
    }

    suspend fun loadLatestWorldState(ownerUid: String): RestoredSimulationBundle? {
        val snap = advancedDao.getLatestWorldSnapshotOnce(ownerUid) ?: return null
        return parseSnapshot(ownerUid, snap)
    }

    suspend fun loadWorldStateById(ownerUid: String, snapshotId: String): RestoredSimulationBundle? {
        val snap = advancedDao.getWorldSnapshotById(snapshotId, ownerUid) ?: return null
        return parseSnapshot(ownerUid, snap)
    }

    private fun parseSnapshot(ownerUid: String, snap: WorldSnapshotEntity): RestoredSimulationBundle {
        val w = JSONObject(snap.worldStateJson)
        val weather = WeatherType.entries.firstOrNull { it.name == w.optString("weatherType", snap.weatherType) }
            ?: WeatherType.CLEAR
        val mode = ExperimentMode.entries.firstOrNull { it.name == w.optString("experimentMode") }
            ?: ExperimentMode.MODE_B_INFORMED
        val event = WorldEventType.entries.firstOrNull { it.name == w.optString("activeWorldEvent") }
            ?: WorldEventType.NOMINAL_CYCLE
        val action = NpcActionState.entries.firstOrNull { it.name == w.optString("activeAction") }
            ?: NpcActionState.PATROL_CHAMBER
        val speed = w.optDouble("speedMultiplier", snap.speedMultiplier).toFloat().coerceIn(0.5f, 4.0f)
        val morphology = NpcMorphologyConfig.fromJsonObject(w.optJSONObject("morphology"))
        val gaitPhase = w.optDouble("gaitPhase", 0.0).toFloat()

        val telemetry = NpcTelemetry(
            tickCount = w.optLong("tickCount", snap.tickCount),
            position = Vector3f(
                w.optDouble("posX", 0.0).toFloat(),
                w.optDouble("posY", 0.9).toFloat(),
                w.optDouble("posZ", 0.0).toFloat()
            ),
            yawRadians = w.optDouble("yawRadians", 0.0).toFloat(),
            energy = w.optDouble("energy", 1.0).toFloat().coerceIn(0.15f, 1.0f),
            awarenessLevel = w.optDouble("awarenessLevel", 0.35).toFloat().coerceIn(0.05f, 1.0f),
            uncertaintyEstimate = w.optDouble("uncertaintyEstimate", 0.35).toFloat().coerceIn(0.02f, 0.98f),
            activeAction = action,
            activeThought = w.optString("activeThought", "Restored saved simulation state."),
            activeHypothesis = w.optString("activeHypothesis", "Simulation state restored deterministically."),
            experimentMode = mode,
            activeWorldEvent = event,
            deterministicSeed = w.optLong("deterministicSeed", 42019L),
            simTimeHours = w.optDouble("simTimeHours", snap.simTimeHours).toFloat(),
            weatherType = weather,
            ambientTempC = weather.ambientTempC,
            speedMultiplier = speed,
            morphology = morphology,
            gaitPhase = gaitPhase,
        )

        val npcsJson = JSONArray(snap.npcStatesJson)
        val now = System.currentTimeMillis()
        val profiles = buildList {
            for (i in 0 until npcsJson.length()) {
                val obj = npcsJson.optJSONObject(i) ?: continue
                add(
                    NpcProfileEntity(
                        id = obj.optString("id", "npc_01"),
                        ownerUid = ownerUid,
                        name = obj.optString("name", "MINAZ-NPC-01"),
                        role = obj.optString("role", "Researcher"),
                        behaviorMode = obj.optString("behaviorMode", NpcBehaviorMode.AUTONOMOUS_RESEARCH.name),
                        frozen = obj.optBoolean("frozen", false),
                        posX = obj.optDouble("posX", 0.0),
                        posY = obj.optDouble("posY", 0.9),
                        posZ = obj.optDouble("posZ", 0.0),
                        yawRadians = obj.optDouble("yawRadians", 0.0),
                        energy = obj.optDouble("energy", 1.0),
                        awarenessLevel = obj.optDouble("awarenessLevel", 0.35),
                        uncertaintyEstimate = obj.optDouble("uncertaintyEstimate", 0.35),
                        emotionalValence = obj.optDouble("emotionalValence", 0.4),
                        stressLevel = obj.optDouble("stressLevel", 0.2),
                        cognitiveLoad = obj.optDouble("cognitiveLoad", 0.3),
                        activeAction = obj.optString("activeAction", NpcActionState.PATROL_CHAMBER.name),
                        activeGoalId = null,
                        activePlanId = null,
                        activeThought = obj.optString("activeThought", "Restored."),
                        activeHypothesis = obj.optString("activeHypothesis", "Restored."),
                        isPrimary = obj.optBoolean("isPrimary", i == 0),
                        spawnedAtMs = obj.optLong("spawnedAtMs", now),
                        updatedAtMs = now
                    )
                )
            }
        }
        return RestoredSimulationBundle(snap, telemetry, weather, speed, profiles)
    }
}
