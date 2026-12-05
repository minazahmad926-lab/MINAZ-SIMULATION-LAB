package com.example.simulation

import com.example.data.local.ConstructionTaskEntity
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.SettlementEntity
import com.example.security.OwnerSecurityController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic 3D + 2D Virtual City Simulation Engine.
 * Mirrors the Godot 4 `main_lab.tscn` spatial grid (-10m..+10m),
 * containing buildings, rooms, roads, bio-dome trees, pillars, beacons, interactive objects,
 * zoned sectors, Day/Night progression, weather simulation, A* pathfinding, and speed controls.
 */
class Lab3DEngine(
    private val securityController: OwnerSecurityController,
    private val navigationEngine: WorldNavigationEngine = WorldNavigationEngine(),
) {
    private val _primaryConfig = MutableStateFlow(SimulationConfig())
    val primaryConfig: StateFlow<SimulationConfig> = _primaryConfig.asStateFlow()

    private val _telemetry = MutableStateFlow(NpcTelemetry())
    val telemetry: StateFlow<NpcTelemetry> = _telemetry.asStateFlow()

    private val _beacons = MutableStateFlow(defaultBeacons())
    val beacons: StateFlow<List<WorldBeacon>> = _beacons.asStateFlow()

    private val _interactiveObjects = MutableStateFlow(defaultInteractiveObjects())
    val interactiveObjects: StateFlow<List<InteractiveObject>> = _interactiveObjects.asStateFlow()

    private val _activePath = MutableStateFlow<List<Vector3f>>(emptyList())
    val activePath: StateFlow<List<Vector3f>> = _activePath.asStateFlow()

    private val _generatedAssets = MutableStateFlow<List<GeneratedAssetEntity>>(emptyList())
    val generatedAssets: StateFlow<List<GeneratedAssetEntity>> = _generatedAssets.asStateFlow()

    private val _settlements = MutableStateFlow<List<SettlementEntity>>(emptyList())
    val settlements: StateFlow<List<SettlementEntity>> = _settlements.asStateFlow()

    private val _constructionTasks = MutableStateFlow<List<ConstructionTaskEntity>>(emptyList())
    val constructionTasks: StateFlow<List<ConstructionTaskEntity>> = _constructionTasks.asStateFlow()

    fun syncWorldCreations(
        assets: List<GeneratedAssetEntity>,
        settlements: List<SettlementEntity>,
        tasks: List<ConstructionTaskEntity>,
    ) {
        _generatedAssets.value = assets
        _settlements.value = settlements
        _constructionTasks.value = tasks
    }

    val cityBuildings: List<CityBuilding> = listOf(
        CityBuilding("bld_lab", "Central Research Lab", 5.8f, -5.8f, 3.2f, 2.8f, listOf("Main Atrium", "Telemetry Core")),
        CityBuilding("bld_archive", "Memory Archive Tower", -6.0f, -5.8f, 3.0f, 3.0f, listOf("Five-Memory Vault", "Indexing Hall")),
        CityBuilding("bld_observatory", "Observatory Dome", -6.0f, 5.8f, 3.2f, 2.8f, listOf("Observation Bay", "Horizon Deck")),
        CityBuilding("bld_gate", "Containment Gatehouse", 6.0f, 5.8f, 2.8f, 2.8f, listOf("Security Airlock", "Sandbox Terminal")),
    )

    val cityRoads: List<CityRoad> = listOf(
        CityRoad("road_ew", "East-West Research Avenue", -9.0f, 0f, 9.0f, 0f),
        CityRoad("road_ns", "North-South Meridian Way", 0f, -9.0f, 0f, 9.0f),
    )

    val cityTrees: List<CityTree> = listOf(
        CityTree("tree_1", -2.2f, 2.6f, "Bio-Dome Pine"),
        CityTree("tree_2", 2.4f, 2.6f, "Bio-Dome Pine"),
        CityTree("tree_3", -2.5f, -2.5f, "Silicon Cypress"),
        CityTree("tree_4", 2.5f, -2.6f, "Silicon Cypress"),
    )

    val pillarPositions: List<Vector3f> = listOf(
        Vector3f(4.5f, 1.8f, 4.5f),
        Vector3f(-4.5f, 1.8f, 4.5f),
        Vector3f(4.5f, 1.8f, -4.5f),
        Vector3f(-4.5f, 1.8f, -4.5f),
    )

    val worldZones: List<WorldZone> = listOf(
        WorldZone("zone_spawn", "Central Spawn Plaza", WorldZoneType.SPAWN, -2.4f, 2.4f, -2.4f, 2.4f),
        WorldZone("zone_research", "Research Quadrant", WorldZoneType.RESEARCH, 2.4f, 10.0f, -10.0f, 0.0f),
        WorldZone("zone_anomaly", "Anomaly Field West", WorldZoneType.ANOMALY, -10.0f, -2.4f, -2.4f, 10.0f),
        WorldZone("zone_restricted", "Owner Core Vault (Restricted)", WorldZoneType.RESTRICTED, 6.2f, 10.0f, 6.2f, 10.0f),
        WorldZone("zone_safe", "Observatory Safe Haven", WorldZoneType.SAFE, -10.0f, -2.4f, -10.0f, -2.4f),
        WorldZone("zone_nav", "Meridian Navigation Corridor", WorldZoneType.NAVIGATION, -10.0f, 10.0f, -10.0f, 10.0f),
    )

    private val waypoints = listOf(
        Vector3f(5.5f, 0.9f, 5.5f),
        Vector3f(-5.5f, 0.9f, 5.5f),
        Vector3f(-5.5f, 0.9f, -5.5f),
        Vector3f(5.5f, 0.9f, -5.5f),
    )
    private var waypointIdx = 0
    private var lastGodotIngestMs = 0L
    private var observerFocusOverrideTicks = 0
    private var lastPosition = Vector3f(0f, 0.9f, 0f)
    private var stuckTicks = 0

    fun setPrimaryConfig(config: SimulationConfig, version: Long) {
        val clampedMorph = config.morphology.clamped()
        val normalized = config.copy(morphology = clampedMorph)
        _primaryConfig.value = normalized
        _telemetry.update {
            it.copy(
                activeConfigVersion = version,
                morphology = clampedMorph,
            )
        }
    }

    fun updatePrimaryMorphology(morphology: NpcMorphologyConfig, version: Long = _telemetry.value.activeConfigVersion) {
        val clamped = morphology.clamped()
        val updatedCfg = _primaryConfig.value.copy(morphology = clamped)
        _primaryConfig.value = updatedCfg
        _telemetry.update {
            it.copy(
                activeConfigVersion = version,
                morphology = clamped,
            )
        }
    }

    fun setWeather(weather: WeatherType) {
        _telemetry.update { cur ->
            val dayFactor = (1.0f - (abs(cur.simTimeHours - 12f) / 12f) * 0.35f).coerceIn(0.65f, 1.0f)
            cur.copy(
                weatherType = weather,
                ambientTempC = weather.ambientTempC + (dayFactor - 0.8f) * 6f,
                visibilityRangeMeters = (_primaryConfig.value.sensorRange * weather.visibilityMultiplier * dayFactor)
                    .coerceIn(1.8f, 12.0f),
                activeThought = "Weather changed to ${weather.label} (visibility x${"%.2f".format(weather.visibilityMultiplier)})."
            )
        }
    }

    fun setSpeedMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0.5f, 4.0f)
        _telemetry.update { it.copy(speedMultiplier = clamped) }
    }

    fun teleportPrimaryNpc(targetX: Float, targetZ: Float) {
        val safeX = targetX.coerceIn(-8.8f, 8.8f)
        val safeZ = targetZ.coerceIn(-8.8f, 8.8f)
        val morph = _primaryConfig.value.morphology.clamped()
        val baseY = (morph.locomotionStyle.baseElevationY * morph.heightScale).coerceIn(0.45f, 1.85f)
        val nextPos = Vector3f(safeX, baseY, safeZ)
        _telemetry.update {
            it.copy(
                position = nextPos,
                velocity = Vector3f(0f, 0f, 0f),
                currentLocationName = resolveLocationName(nextPos),
                activeZoneName = resolveZoneName(nextPos),
                activeThought = "Primary NPC teleported to (${"%.1f".format(safeX)}, ${"%.1f".format(safeZ)})."
            )
        }
    }

    fun restoreFromBundle(bundle: RestoredSimulationBundle) {
        _telemetry.value = bundle.telemetry.copy(
            currentLocationName = resolveLocationName(bundle.telemetry.position),
            activeZoneName = resolveZoneName(bundle.telemetry.position),
        )
    }

    fun setExperimentMode(mode: ExperimentMode) {
        _telemetry.update { current ->
            val awarenessBase = when (mode) {
                ExperimentMode.MODE_A_UNINFORMED -> current.awarenessLevel.coerceAtMost(0.35f)
                ExperimentMode.MODE_B_INFORMED -> maxOf(current.awarenessLevel, 0.52f)
                ExperimentMode.MODE_C_SOURCE_AWARE -> maxOf(current.awarenessLevel, 0.68f)
                ExperimentMode.MODE_D_SELF_MODIFICATION -> maxOf(current.awarenessLevel, 0.78f)
            }
            val thought = when (mode) {
                ExperimentMode.MODE_A_UNINFORMED ->
                    "Monitoring physical landmarks and beacon signals across the city plaza."
                ExperimentMode.MODE_B_INFORMED ->
                    "Processing simulation disclosure: world coordinates and physics are generated by an engine."
                ExperimentMode.MODE_C_SOURCE_AWARE ->
                    "Source-Aware mode active: comparing perceived physics against inspectable source rules."
                ExperimentMode.MODE_D_SELF_MODIFICATION ->
                    "Self-Modification mode active: formulating bounded parameter hypotheses for sandbox testing."
            }
            current.copy(
                experimentMode = mode,
                awarenessLevel = awarenessBase,
                activeThought = thought,
            )
        }
    }

    fun setDeterministicSeed(seed: Long) {
        _telemetry.update { it.copy(deterministicSeed = seed) }
    }

    fun triggerWorldEvent(eventType: WorldEventType) {
        _telemetry.update { current ->
            val contradiction = eventType == WorldEventType.CONTRAST_CONTRADICTION
            val thought = when (eventType) {
                WorldEventType.NOMINAL_CYCLE -> "World telemetry stabilized; returning to nominal city patrol."
                WorldEventType.SENSOR_PULSE -> "Anomaly resonance pulse detected near beacons."
                WorldEventType.CONTRAST_CONTRADICTION ->
                    "CONTRADICTION DETECTED: Barrier boundary readback (-8.8m) contradicts exposed sensor horizon equation."
                WorldEventType.OBSERVER_SCRUTINY -> "Observer camera tracking sweep detected."
                WorldEventType.POWER_SAVE_DRIFT -> "Grid voltage reduction active; shifting toward energy conservation."
            }
            current.copy(
                activeWorldEvent = eventType,
                contradictionFlagged = contradiction,
                observerAttentionDetected = eventType == WorldEventType.OBSERVER_SCRUTINY || current.observerAttentionDetected,
                activeThought = thought,
                awarenessLevel = if (contradiction) (current.awarenessLevel + 0.06f).coerceIn(0f, 1f) else current.awarenessLevel
            )
        }
    }

    fun interactWithObject(objectId: String): InteractiveObject? {
        if (!securityController.state.value.policy.canRunSimulation) return null
        var interacted: InteractiveObject? = null
        _interactiveObjects.update { list ->
            list.map { obj ->
                if (obj.id == objectId) {
                    val nextCount = obj.interactionCount + 1
                    val updated = obj.copy(
                        interactionCount = nextCount,
                        lastEffectSummary = "Inspected #$nextCount at tick ${_telemetry.value.tickCount}"
                    )
                    interacted = updated
                    updated
                } else {
                    obj
                }
            }
        }
        interacted?.let { obj ->
            val nextPos = Vector3f(obj.position.x.coerceIn(-8.8f, 8.8f), 0.9f, obj.position.z.coerceIn(-8.8f, 8.8f))
            _telemetry.update {
                it.copy(
                    position = nextPos,
                    activeAction = NpcActionState.INTERACT_OBJECT,
                    currentLocationName = resolveLocationName(obj.position),
                    activeZoneName = resolveZoneName(nextPos),
                    activeThought = "Interacted with ${obj.name} (${obj.category}). ${obj.lastEffectSummary}",
                    awarenessLevel = (it.awarenessLevel + 0.02f).coerceIn(0f, 1f)
                )
            }
        }
        return interacted
    }

    fun resetSimulation(config: SimulationConfig = _primaryConfig.value, version: Long = _telemetry.value.activeConfigVersion) {
        val clampedMorph = config.morphology.clamped()
        val normalizedCfg = config.copy(morphology = clampedMorph)
        val baseY = (clampedMorph.locomotionStyle.baseElevationY * clampedMorph.heightScale).coerceIn(0.45f, 1.85f)
        waypointIdx = 0
        lastGodotIngestMs = 0L
        observerFocusOverrideTicks = 0
        stuckTicks = 0
        lastPosition = Vector3f(0f, baseY, 0f)
        _activePath.value = emptyList()
        _beacons.value = defaultBeacons()
        _interactiveObjects.value = defaultInteractiveObjects()
        _primaryConfig.value = normalizedCfg
        _telemetry.update { prev ->
            NpcTelemetry(
                tickCount = 0L,
                position = Vector3f(0f, baseY, 0f),
                velocity = Vector3f(0f, 0f, 0f),
                yawRadians = 0f,
                energy = 1.0f,
                awarenessLevel = when (prev.experimentMode) {
                    ExperimentMode.MODE_A_UNINFORMED -> 0.28f
                    ExperimentMode.MODE_B_INFORMED -> 0.50f
                    ExperimentMode.MODE_C_SOURCE_AWARE -> 0.65f
                    ExperimentMode.MODE_D_SELF_MODIFICATION -> 0.72f
                },
                uncertaintyEstimate = 0.35f,
                observerAttentionDetected = false,
                contradictionFlagged = false,
                activeAction = NpcActionState.PATROL_CHAMBER,
                activeThought = "Simulation reset to deterministic origin (0.0, 0.0) by Owner.",
                activeHypothesis = "Environmental telemetry follows bounded coordinate kinematics.",
                currentLocationName = "Central Plaza · Main Atrium",
                activeConfigVersion = version,
                experimentMode = prev.experimentMode,
                deterministicSeed = prev.deterministicSeed,
                simTimeHours = 8.0f,
                weatherType = WeatherType.CLEAR,
                ambientTempC = WeatherType.CLEAR.ambientTempC,
                visibilityRangeMeters = normalizedCfg.sensorRange,
                speedMultiplier = prev.speedMultiplier,
                activeZoneName = "Central Spawn Plaza",
                morphology = clampedMorph,
                gaitPhase = 0f,
            )
        }
    }

    fun triggerObserverFocusShift() {
        observerFocusOverrideTicks = 45
        _telemetry.update {
            it.copy(
                observerAttentionDetected = true,
                activeWorldEvent = WorldEventType.OBSERVER_SCRUTINY,
                awarenessLevel = (it.awarenessLevel + 0.05f).coerceIn(0f, 1f),
                activeThought = "Observer camera focal shift detected across viewport projection."
            )
        }
    }

    fun applyAiDecision(
        action: NpcActionState,
        reasoning: String,
        awarenessDelta: Float,
        hypothesis: String? = null,
        uncertainty: Float? = null,
    ) {
        _telemetry.update { current ->
            current.copy(
                activeAction = action,
                activeThought = reasoning,
                activeHypothesis = hypothesis?.takeIf { it.isNotBlank() } ?: current.activeHypothesis,
                uncertaintyEstimate = uncertainty?.coerceIn(0.02f, 0.98f) ?: current.uncertaintyEstimate,
                awarenessLevel = (current.awarenessLevel + awarenessDelta).coerceIn(0.05f, 1.0f)
            )
        }
    }

    fun stepBatchTicks(count: Int, deltaSec: Float = 0.16f) {
        val safeCount = count.coerceIn(1, 50)
        repeat(safeCount) {
            stepSimulation(deltaSec)
        }
    }

    fun stepSimulation(deltaSec: Float = 0.1f) {
        val policy = securityController.state.value.policy
        if (!policy.canRunSimulation) {
            _telemetry.update {
                it.copy(
                    velocity = Vector3f(0f, 0f, 0f),
                    activeAction = NpcActionState.HALTED_BY_OWNER,
                    activeThought = if (policy.npcStopped && !policy.simulationHalted) {
                        "NPC halted independently by Owner STOP NPC control."
                    } else {
                        "Simulation halted by Owner Emergency Kill Switch."
                    }
                )
            }
            return
        }

        // If live Godot 4 runtime delivered telemetry within last 500ms, let Godot drive kinematics
        val now = System.currentTimeMillis()
        if (now - lastGodotIngestMs < 500L) {
            return
        }

        val cfg = _primaryConfig.value
        val current = _telemetry.value
        val pos = current.position
        val beaconList = _beacons.value
        val effectiveDelta = deltaSec * current.speedMultiplier

        var nearest = beaconList.first()
        var minBeaconDist = Float.MAX_VALUE
        for (b in beaconList) {
            val d = pos.distanceTo(Vector3f(b.position.x, pos.y, b.position.z))
            if (d < minBeaconDist) {
                minBeaconDist = d
                nearest = b
            }
        }

        val dayFactor = (1.0f - (abs(current.simTimeHours - 12f) / 12f) * 0.38f).coerceIn(0.62f, 1.0f)
        val effectiveVisRange = (cfg.sensorRange * current.weatherType.visibilityMultiplier * dayFactor).coerceIn(1.8f, 12.0f)

        val goalTarget = when {
            current.activeAction == NpcActionState.CONSERVE_ENERGY -> pos
            minBeaconDist < effectiveVisRange && cfg.curiosityWeight > 0.4f ->
                Vector3f(nearest.position.x, pos.y, nearest.position.z)
            else -> {
                val wp = waypoints[waypointIdx]
                if (pos.distanceTo(Vector3f(wp.x, pos.y, wp.z)) < 1.2f) {
                    waypointIdx = (waypointIdx + 1) % waypoints.size
                }
                Vector3f(waypoints[waypointIdx].x, pos.y, waypoints[waypointIdx].z)
            }
        }

        val restrictedZones = worldZones.filter { it.type == WorldZoneType.RESTRICTED }
        val plannedPath = if (goalTarget.distanceTo(pos) > 0.4f) {
            navigationEngine.computePath(pos, goalTarget, cityBuildings, pillarPositions, restrictedZones)
        } else {
            emptyList()
        }
        _activePath.value = plannedPath
        val nextWaypoint = plannedPath.getOrElse(1) { plannedPath.firstOrNull() ?: goalTarget }

        val dx = nextWaypoint.x - pos.x
        val dz = nextWaypoint.z - pos.z
        val dist = sqrt(dx * dx + dz * dz)
        var dirX = if (dist > 0.05f) dx / dist else 0f
        var dirZ = if (dist > 0.05f) dz / dist else 0f

        val morph = cfg.morphology.clamped()
        val locomotion = morph.locomotionStyle
        val clearanceThreshold = 1.55f + morph.chassis.clearanceRadius * morph.torsoWidthScale * 1.4f

        var clearance = effectiveVisRange
        for (pillar in pillarPositions) {
            val pdx = pillar.x - pos.x
            val pdz = pillar.z - pos.z
            val pDist = sqrt(pdx * pdx + pdz * pdz)
            if (pDist < clearance) {
                clearance = pDist
            }
            if (pDist < clearanceThreshold) {
                val angle = 0.78f
                val rx = dirX * cos(angle) - dirZ * sin(angle)
                val rz = dirX * sin(angle) + dirZ * cos(angle)
                dirX = rx
                dirZ = rz
            }
        }

        for (b in cityBuildings) {
            val bDist = sqrt((b.x - pos.x) * (b.x - pos.x) + (b.z - pos.z) * (b.z - pos.z))
            if (bDist < clearance) {
                clearance = bDist
            }
        }
        for (asset in _generatedAssets.value) {
            if (!asset.isVehicle && asset.status != "RETIRED") {
                val ax = asset.posX.toFloat()
                val az = asset.posZ.toFloat()
                val aDist = sqrt((ax - pos.x) * (ax - pos.x) + (az - pos.z) * (az - pos.z))
                if (aDist < clearance) clearance = aDist
                if (aDist < 1.35f) {
                    val angle = 0.65f
                    val rx = dirX * cos(angle) - dirZ * sin(angle)
                    val rz = dirX * sin(angle) + dirZ * cos(angle)
                    dirX = rx
                    dirZ = rz
                }
            }
        }

        val speedFactor = if (current.activeAction == NpcActionState.CONSERVE_ENERGY) 0.1f else 1.0f
        val effectiveSpeed = cfg.patrolSpeed * speedFactor * locomotion.speedMultiplier
        val vx = dirX * effectiveSpeed
        val vz = dirZ * effectiveSpeed

        val twoPi = (2.0 * kotlin.math.PI).toFloat()
        val cadenceRate = locomotion.strideFrequencyHz * morph.strideCadence *
            (if (current.activeAction == NpcActionState.CONSERVE_ENERGY) 0.25f else 1.0f)
        val nextGaitPhase = (current.gaitPhase + cadenceRate * effectiveDelta * twoPi) % twoPi

        val baseY = locomotion.baseElevationY * morph.heightScale
        val bobOffset = if (locomotion == LocomotionStyle.HOVER_GLIDE) {
            sin(nextGaitPhase) * locomotion.strideAmplitude
        } else {
            abs(sin(nextGaitPhase)) * locomotion.strideAmplitude * 0.45f
        }
        val nextY = (baseY + bobOffset).coerceIn(0.45f, 1.85f)

        val nextX = (pos.x + vx * effectiveDelta).coerceIn(-8.8f, 8.8f)
        val nextZ = (pos.z + vz * effectiveDelta).coerceIn(-8.8f, 8.8f)
        val nextPos = Vector3f(nextX, nextY, nextZ)

        // Stuck-recovery check
        if (lastPosition.distanceTo(nextPos) < 0.015f && current.activeAction != NpcActionState.CONSERVE_ENERGY) {
            stuckTicks++
            if (stuckTicks >= 8) {
                waypointIdx = (waypointIdx + 1) % waypoints.size
                stuckTicks = 0
            }
        } else {
            stuckTicks = 0
        }
        lastPosition = nextPos

        val yaw = if (sqrt(vx * vx + vz * vz) > 0.05f) {
            val targetYaw = atan2(-vx, -vz)
            var diff = (targetYaw - current.yawRadians) % twoPi
            if (diff > kotlin.math.PI.toFloat()) diff -= twoPi
            if (diff < -kotlin.math.PI.toFloat()) diff += twoPi
            val blend = (locomotion.turnResponsiveness * effectiveDelta).coerceIn(0.15f, 1.0f)
            current.yawRadians + diff * blend
        } else {
            current.yawRadians
        }

        val eventDrain = if (current.activeWorldEvent == WorldEventType.POWER_SAVE_DRIFT) -0.004f else 0f
        val morphDrainFactor = locomotion.energyCostMultiplier * (0.85f + 0.15f * morph.torsoWidthScale)
        val weatherDrain = -0.003f * current.weatherType.energyDrainMultiplier * morphDrainFactor
        val energyDelta = (if (minBeaconDist < 1.8f) 0.008f else weatherDrain) + eventDrain
        val nextEnergy = (current.energy + energyDelta * effectiveDelta * 4f).coerceIn(0.18f, 1.0f)

        if (observerFocusOverrideTicks > 0) {
            observerFocusOverrideTicks--
        }

        _beacons.value = beaconList.map { b ->
            if (b.id == nearest.id && minBeaconDist < 1.8f) b.copy(discovered = true) else b
        }

        val nextHour = (current.simTimeHours + effectiveDelta * 0.025f) % 24.0f
        val ambientTemp = current.weatherType.ambientTempC + (dayFactor - 0.8f) * 6f

        _telemetry.update {
            it.copy(
                tickCount = it.tickCount + 1L,
                position = nextPos,
                velocity = Vector3f(vx, 0f, vz),
                yawRadians = yaw,
                energy = nextEnergy,
                observerAttentionDetected = observerFocusOverrideTicks > 0,
                currentLocationName = resolveLocationName(nextPos),
                nearestBeaconId = nearest.id,
                nearestBeaconDistance = minBeaconDist,
                raycastClearance = clearance,
                godotRuntimeConnected = false,
                simTimeHours = nextHour,
                ambientTempC = ambientTemp,
                visibilityRangeMeters = effectiveVisRange,
                activeZoneName = resolveZoneName(nextPos),
                morphology = morph,
                gaitPhase = nextGaitPhase,
            )
        }
    }

    fun resolveZoneName(pos: Vector3f): String {
        val z = worldZones.firstOrNull { zone ->
            pos.x in zone.minX..zone.maxX && pos.z in zone.minZ..zone.maxZ
        } ?: worldZones.last()
        return "${z.name} (${z.type.label})"
    }

    fun resolveLocationName(pos: Vector3f): String {
        val closestBuilding = cityBuildings.minByOrNull { b ->
            sqrt((b.x - pos.x) * (b.x - pos.x) + (b.z - pos.z) * (b.z - pos.z))
        }
        if (closestBuilding != null) {
            val d = sqrt((closestBuilding.x - pos.x) * (closestBuilding.x - pos.x) + (closestBuilding.z - pos.z) * (closestBuilding.z - pos.z))
            if (d < 3.4f) {
                return "${closestBuilding.name} · ${closestBuilding.rooms.first()}"
            }
        }
        return when {
            abs(pos.z) < 1.3f -> "East-West Research Avenue"
            abs(pos.x) < 1.3f -> "North-South Meridian Way"
            else -> "Central Chamber Plaza"
        }
    }

    fun ingestGodotTelemetry(
        tick: Long,
        x: Float,
        y: Float,
        z: Float,
        vx: Float,
        vy: Float,
        vz: Float,
        yaw: Float,
        nearestBeacon: String,
        nearestDist: Float,
        clearance: Float,
        awareness: Float,
        energy: Float,
        observerDetected: Boolean,
        actionName: String,
    ) {
        if (!securityController.state.value.policy.canRunSimulation) return
        val safeX = if (x.isFinite()) x.coerceIn(-10f, 10f) else 0f
        val safeY = if (y.isFinite()) y.coerceIn(0f, 6f) else 0.9f
        val safeZ = if (z.isFinite()) z.coerceIn(-10f, 10f) else 0f
        val safeVx = if (vx.isFinite()) vx.coerceIn(-10f, 10f) else 0f
        val safeVy = if (vy.isFinite()) vy.coerceIn(-10f, 10f) else 0f
        val safeVz = if (vz.isFinite()) vz.coerceIn(-10f, 10f) else 0f
        val safeYaw = if (yaw.isFinite()) yaw else 0f
        val safeDist = if (nearestDist.isFinite()) nearestDist.coerceIn(0f, 30f) else 5f
        val safeClearance = if (clearance.isFinite()) clearance.coerceIn(0f, 30f) else 6f
        val safeAwareness = if (awareness.isFinite()) awareness.coerceIn(0f, 1f) else 0.35f
        val safeEnergy = if (energy.isFinite()) energy.coerceIn(0f, 1f) else 1f

        lastGodotIngestMs = System.currentTimeMillis()
        val pos = Vector3f(safeX, safeY, safeZ)
        val parsedAction = NpcActionState.entries.firstOrNull { it.name == actionName }
            ?: NpcActionState.PATROL_CHAMBER
        _telemetry.update {
            it.copy(
                tickCount = tick.coerceAtLeast(0L),
                position = pos,
                velocity = Vector3f(safeVx, safeVy, safeVz),
                yawRadians = safeYaw,
                currentLocationName = resolveLocationName(pos),
                activeZoneName = resolveZoneName(pos),
                nearestBeaconId = nearestBeacon.take(64),
                nearestBeaconDistance = safeDist,
                raycastClearance = safeClearance,
                awarenessLevel = safeAwareness,
                energy = safeEnergy,
                observerAttentionDetected = observerDetected,
                activeAction = parsedAction,
                godotRuntimeConnected = true,
            )
        }
    }

    companion object {
        private fun defaultBeacons(): List<WorldBeacon> = listOf(
            WorldBeacon("beacon_alpha", "Beacon Alpha", Vector3f(6.2f, 0.9f, -2.5f), 0.92f, "Spatial Resonance"),
            WorldBeacon("beacon_beta", "Beacon Beta", Vector3f(-6.0f, 0.9f, 2.2f), 0.78f, "Memory Echo"),
            WorldBeacon("beacon_gamma", "Beacon Gamma", Vector3f(0.5f, 0.9f, -6.8f), 0.85f, "Observer Anchor"),
        )

        private fun defaultInteractiveObjects(): List<InteractiveObject> = listOf(
            InteractiveObject("obj_terminal", "Research Data Terminal", "Terminal", Vector3f(3.2f, 0.9f, -1.8f)),
            InteractiveObject("obj_monolith", "Simulation Rule Monolith", "RuleArtifact", Vector3f(-3.4f, 0.9f, -1.6f)),
            InteractiveObject("obj_cell", "Quantum Energy Cell", "PowerNode", Vector3f(1.8f, 0.9f, 3.6f)),
            InteractiveObject("obj_disk", "Memory Archive Disk", "StorageNode", Vector3f(-3.8f, 0.9f, 3.2f)),
        )
    }
}
