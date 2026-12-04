package com.example.simulation

import com.example.data.local.AdvancedLabDao
import com.example.data.local.NpcProfileEntity
import com.example.data.local.NpcRelationshipEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class MultiAgentMessage(
    val id: String,
    val fromNpcId: String,
    val toNpcId: String,
    val topic: String,
    val body: String,
    val relationType: String,
    val timestampMs: Long,
)

/**
 * Multi-Agent Simulation Manager & Heatmap Telemetry Accumulator.
 * Tracks independent NPC agents (primary + spawned agents), coordinates step movement via A*,
 * prevents memory cross-contamination, handles freeze/teleport/behavior overrides,
 * and emits audited NPC-to-NPC messages & relationship updates.
 */
class MultiAgentWorldManager(
    private val advancedDao: AdvancedLabDao,
    private val navigationEngine: WorldNavigationEngine = WorldNavigationEngine(),
) {
    private val _agentProfiles = MutableStateFlow<List<NpcProfileEntity>>(emptyList())
    val agentProfiles: StateFlow<List<NpcProfileEntity>> = _agentProfiles.asStateFlow()

    private val _selectedNpcId = MutableStateFlow("npc_01")
    val selectedNpcId: StateFlow<String> = _selectedNpcId.asStateFlow()

    private val _agentPaths = MutableStateFlow<Map<String, List<Vector3f>>>(emptyMap())
    val agentPaths: StateFlow<Map<String, List<Vector3f>>> = _agentPaths.asStateFlow()

    private val _heatmapSamples = MutableStateFlow<List<HeatmapVisitSample>>(emptyList())
    val heatmapSamples: StateFlow<List<HeatmapVisitSample>> = _heatmapSamples.asStateFlow()

    private val _agentMessages = MutableStateFlow<List<MultiAgentMessage>>(emptyList())
    val agentMessages: StateFlow<List<MultiAgentMessage>> = _agentMessages.asStateFlow()

    private var waypointCursorByNpc = mutableMapOf<String, Int>()
    private var lastPosByNpc = mutableMapOf<String, Vector3f>()
    private var stuckTicksByNpc = mutableMapOf<String, Int>()

    fun selectNpc(npcId: String) {
        _selectedNpcId.value = npcId
    }

    suspend fun ensureDefaultAgents(ownerUid: String, primaryTelemetry: NpcTelemetry) {
        val existing = advancedDao.getNpcProfilesOnce(ownerUid)
        if (existing.isEmpty()) {
            val now = System.currentTimeMillis()
            val primary = NpcProfileEntity(
                id = "npc_01",
                ownerUid = ownerUid,
                name = "MINAZ-NPC-01 (Alpha)",
                role = "Lead Autonomous Researcher",
                behaviorMode = NpcBehaviorMode.AUTONOMOUS_RESEARCH.name,
                frozen = false,
                posX = primaryTelemetry.position.x.toDouble(),
                posY = 0.9,
                posZ = primaryTelemetry.position.z.toDouble(),
                yawRadians = primaryTelemetry.yawRadians.toDouble(),
                energy = primaryTelemetry.energy.toDouble(),
                awarenessLevel = primaryTelemetry.awarenessLevel.toDouble(),
                uncertaintyEstimate = primaryTelemetry.uncertaintyEstimate.toDouble(),
                emotionalValence = 0.42,
                stressLevel = 0.18,
                cognitiveLoad = 0.36,
                activeAction = primaryTelemetry.activeAction.name,
                activeGoalId = "goal_npc_01_beacon",
                activePlanId = null,
                activeThought = primaryTelemetry.activeThought,
                activeHypothesis = primaryTelemetry.activeHypothesis,
                isPrimary = true,
                spawnedAtMs = now,
                updatedAtMs = now
            )
            val peer = NpcProfileEntity(
                id = "npc_02",
                ownerUid = ownerUid,
                name = "MINAZ-NPC-02 (Sentinel)",
                role = "Perimeter Verification Peer",
                behaviorMode = NpcBehaviorMode.COOPERATIVE_SYNC.name,
                frozen = false,
                posX = -3.6,
                posY = 0.9,
                posZ = 3.2,
                yawRadians = 0.7f.toDouble(),
                energy = 0.94,
                awarenessLevel = 0.44,
                uncertaintyEstimate = 0.31,
                emotionalValence = 0.50,
                stressLevel = 0.15,
                cognitiveLoad = 0.28,
                activeAction = NpcActionState.PATROL_CHAMBER.name,
                activeGoalId = null,
                activePlanId = null,
                activeThought = "Calibrating perimeter beacon synchronization with MINAZ-NPC-01.",
                activeHypothesis = "Multi-agent beacon triangulation improves world map coverage.",
                isPrimary = false,
                spawnedAtMs = now + 1L,
                updatedAtMs = now + 1L
            )
            advancedDao.upsertNpcProfile(primary)
            advancedDao.upsertNpcProfile(peer)
            advancedDao.upsertRelationship(
                NpcRelationshipEntity(
                    id = "rel_npc_01_npc_02",
                    ownerUid = ownerUid,
                    sourceNpcId = "npc_01",
                    targetNpcId = "npc_02",
                    relationType = "COOPERATIVE",
                    trustScore = 0.82,
                    interactionCount = 1,
                    lastMessage = "Initial handshake across Research Avenue.",
                    updatedAtMs = now
                )
            )
            _agentProfiles.value = listOf(primary, peer)
        } else {
            _agentProfiles.value = existing
        }
    }

    suspend fun spawnAgent(
        ownerUid: String,
        name: String,
        role: String,
        behaviorMode: NpcBehaviorMode,
        posX: Float,
        posZ: Float,
    ): NpcProfileEntity {
        val now = System.currentTimeMillis()
        val id = "npc_${UUID.randomUUID().toString().replace("-", "").take(6)}"
        val agent = NpcProfileEntity(
            id = id,
            ownerUid = ownerUid,
            name = name.take(48).ifBlank { "Agent-$id" },
            role = role.take(64).ifBlank { "Field Observer" },
            behaviorMode = behaviorMode.name,
            frozen = false,
            posX = posX.coerceIn(-8.8f, 8.8f).toDouble(),
            posY = 0.9,
            posZ = posZ.coerceIn(-8.8f, 8.8f).toDouble(),
            yawRadians = 0.0,
            energy = 1.0,
            awarenessLevel = 0.35,
            uncertaintyEstimate = 0.38,
            emotionalValence = 0.40,
            stressLevel = 0.15,
            cognitiveLoad = 0.25,
            activeAction = NpcActionState.PATROL_CHAMBER.name,
            activeGoalId = null,
            activePlanId = null,
            activeThought = "Spawned by Owner at (${"%.1f".format(posX)}, ${"%.1f".format(posZ)}).",
            activeHypothesis = "Operating within bounded multi-agent simulation.",
            isPrimary = false,
            spawnedAtMs = now,
            updatedAtMs = now
        )
        advancedDao.upsertNpcProfile(agent)
        _agentProfiles.update { it + agent }
        return agent
    }

    suspend fun despawnAgent(ownerUid: String, npcId: String): Boolean {
        val target = _agentProfiles.value.firstOrNull { it.id == npcId } ?: return false
        if (target.isPrimary) return false
        advancedDao.deleteNpcProfile(npcId, ownerUid)
        _agentProfiles.update { list -> list.filterNot { it.id == npcId } }
        if (_selectedNpcId.value == npcId) {
            _selectedNpcId.value = _agentProfiles.value.firstOrNull()?.id ?: "npc_01"
        }
        return true
    }

    suspend fun setAgentFrozen(ownerUid: String, npcId: String, frozen: Boolean): NpcProfileEntity? {
        val target = _agentProfiles.value.firstOrNull { it.id == npcId } ?: return null
        val updated = target.copy(
            frozen = frozen,
            activeAction = if (frozen) NpcActionState.HALTED_BY_OWNER.name else NpcActionState.PATROL_CHAMBER.name,
            activeThought = if (frozen) "Individual NPC frozen by Admin Intervention." else "Individual NPC resumed by Admin.",
            updatedAtMs = System.currentTimeMillis()
        )
        advancedDao.upsertNpcProfile(updated)
        _agentProfiles.update { list -> list.map { if (it.id == npcId) updated else it } }
        return updated
    }

    suspend fun teleportAgent(ownerUid: String, npcId: String, targetX: Float, targetZ: Float): NpcProfileEntity? {
        val target = _agentProfiles.value.firstOrNull { it.id == npcId } ?: return null
        val safeX = targetX.coerceIn(-8.8f, 8.8f).toDouble()
        val safeZ = targetZ.coerceIn(-8.8f, 8.8f).toDouble()
        val updated = target.copy(
            posX = safeX,
            posZ = safeZ,
            activeThought = "Teleported by Admin to (${"%.1f".format(safeX)}, ${"%.1f".format(safeZ)}).",
            updatedAtMs = System.currentTimeMillis()
        )
        advancedDao.upsertNpcProfile(updated)
        _agentProfiles.update { list -> list.map { if (it.id == npcId) updated else it } }
        return updated
    }

    suspend fun setAgentBehaviorMode(ownerUid: String, npcId: String, mode: NpcBehaviorMode): NpcProfileEntity? {
        val target = _agentProfiles.value.firstOrNull { it.id == npcId } ?: return null
        val updated = target.copy(
            behaviorMode = mode.name,
            activeThought = "Behavior mode switched to ${mode.label} by Admin.",
            updatedAtMs = System.currentTimeMillis()
        )
        advancedDao.upsertNpcProfile(updated)
        _agentProfiles.update { list -> list.map { if (it.id == npcId) updated else it } }
        return updated
    }

    suspend fun syncPrimaryTelemetryToProfile(ownerUid: String, telemetry: NpcTelemetry) {
        val now = System.currentTimeMillis()
        recordHeatmapSample("npc_01", telemetry.position, telemetry.activeAction, now)
        _agentProfiles.update { list ->
            list.map { p ->
                if (p.id == "npc_01") {
                    p.copy(
                        posX = telemetry.position.x.toDouble(),
                        posZ = telemetry.position.z.toDouble(),
                        yawRadians = telemetry.yawRadians.toDouble(),
                        energy = telemetry.energy.toDouble(),
                        awarenessLevel = telemetry.awarenessLevel.toDouble(),
                        uncertaintyEstimate = telemetry.uncertaintyEstimate.toDouble(),
                        activeAction = telemetry.activeAction.name,
                        activeThought = telemetry.activeThought,
                        activeHypothesis = telemetry.activeHypothesis,
                        updatedAtMs = now
                    )
                } else p
            }
        }
    }

    suspend fun stepSecondaryAgents(
        ownerUid: String,
        deltaSec: Float,
        config: SimulationConfig,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        beacons: List<WorldBeacon>,
        restrictedZones: List<WorldZone>,
        weather: WeatherType,
    ) {
        val now = System.currentTimeMillis()
        val secondaryWaypoints = listOf(
            Vector3f(-5.5f, 0.9f, 5.0f),
            Vector3f(5.0f, 0.9f, -5.0f),
            Vector3f(-5.0f, 0.9f, -5.0f),
            Vector3f(5.0f, 0.9f, 5.0f),
        )
        val currentList = _agentProfiles.value
        val updatedList = currentList.map { agent ->
            if (agent.isPrimary || agent.frozen) {
                agent
            } else {
                val pos = Vector3f(agent.posX.toFloat(), 0.9f, agent.posZ.toFloat())
                val wpIdx = waypointCursorByNpc[agent.id] ?: 0
                val goalPos = when (agent.behaviorMode) {
                    NpcBehaviorMode.ENERGY_CONSERVATION.name -> pos
                    NpcBehaviorMode.COOPERATIVE_SYNC.name -> beacons.lastOrNull()?.position ?: secondaryWaypoints[wpIdx]
                    else -> {
                        val candidate = secondaryWaypoints[wpIdx % secondaryWaypoints.size]
                        if (pos.distanceTo(candidate) < 1.3f) {
                            waypointCursorByNpc[agent.id] = (wpIdx + 1) % secondaryWaypoints.size
                        }
                        secondaryWaypoints[(waypointCursorByNpc[agent.id] ?: 0) % secondaryWaypoints.size]
                    }
                }
                val path = navigationEngine.computePath(pos, goalPos, buildings, pillars, restrictedZones)
                _agentPaths.update { it + (agent.id to path) }

                val nextTarget = path.getOrElse(1) { path.firstOrNull() ?: goalPos }
                val dx = nextTarget.x - pos.x
                val dz = nextTarget.z - pos.z
                val dist = sqrt(dx * dx + dz * dz)
                val speed = (config.patrolSpeed * 0.85f * weather.visibilityMultiplier).coerceIn(0.6f, 3.6f)
                val vx = if (dist > 0.05f) (dx / dist) * speed else 0f
                val vz = if (dist > 0.05f) (dz / dist) * speed else 0f
                val nextX = (pos.x + vx * deltaSec).coerceIn(-8.8f, 8.8f)
                val nextZ = (pos.z + vz * deltaSec).coerceIn(-8.8f, 8.8f)
                val nextPos = Vector3f(nextX, 0.9f, nextZ)

                // Stuck detection & automatic waypoint shift
                val prev = lastPosByNpc[agent.id]
                if (prev != null && prev.distanceTo(nextPos) < 0.02f && agent.behaviorMode != NpcBehaviorMode.ENERGY_CONSERVATION.name) {
                    val stuck = (stuckTicksByNpc[agent.id] ?: 0) + 1
                    stuckTicksByNpc[agent.id] = stuck
                    if (stuck >= 6) {
                        waypointCursorByNpc[agent.id] = ((waypointCursorByNpc[agent.id] ?: 0) + 1) % secondaryWaypoints.size
                        stuckTicksByNpc[agent.id] = 0
                    }
                } else {
                    stuckTicksByNpc[agent.id] = 0
                }
                lastPosByNpc[agent.id] = nextPos

                val yaw = if (sqrt(vx * vx + vz * vz) > 0.05f) atan2(-vx, -vz) else agent.yawRadians.toFloat()
                val nextEnergy = (agent.energy - 0.002 * weather.energyDrainMultiplier * deltaSec).coerceIn(0.2, 1.0)
                val action = if (agent.behaviorMode == NpcBehaviorMode.ENERGY_CONSERVATION.name) {
                    NpcActionState.CONSERVE_ENERGY
                } else {
                    NpcActionState.PATROL_CHAMBER
                }
                recordHeatmapSample(agent.id, nextPos, action, now)
                agent.copy(
                    posX = nextX.toDouble(),
                    posZ = nextZ.toDouble(),
                    yawRadians = yaw.toDouble(),
                    energy = nextEnergy,
                    activeAction = action.name,
                    updatedAtMs = now
                )
            }
        }
        _agentProfiles.value = updatedList

        // Multi-agent proximity communication (audited, no cross-memory leakage)
        if (updatedList.size >= 2) {
            val primary = updatedList.first()
            val peer = updatedList[1]
            val pPos = Vector3f(primary.posX.toFloat(), 0.9f, primary.posZ.toFloat())
            val qPos = Vector3f(peer.posX.toFloat(), 0.9f, peer.posZ.toFloat())
            if (pPos.distanceTo(qPos) < 4.5f && (_agentMessages.value.isEmpty() || now - _agentMessages.value.first().timestampMs > 8_000L)) {
                val relationType = if (peer.behaviorMode == NpcBehaviorMode.COOPERATIVE_SYNC.name) "COOPERATIVE" else "OBSERVATIONAL"
                val msg = MultiAgentMessage(
                    id = "msg_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    fromNpcId = primary.id,
                    toNpcId = peer.id,
                    topic = "Spatial Coordinate Ping",
                    body = "Reporting zone clearance=${"%.1f".format(pPos.distanceTo(qPos))}m under ${weather.label}.",
                    relationType = relationType,
                    timestampMs = now
                )
                _agentMessages.update { (listOf(msg) + it).take(30) }
                advancedDao.upsertRelationship(
                    NpcRelationshipEntity(
                        id = "rel_${primary.id}_${peer.id}",
                        ownerUid = ownerUid,
                        sourceNpcId = primary.id,
                        targetNpcId = peer.id,
                        relationType = relationType,
                        trustScore = if (relationType == "COOPERATIVE") 0.86 else 0.62,
                        interactionCount = _agentMessages.value.size,
                        lastMessage = msg.body,
                        updatedAtMs = now
                    )
                )
            }
        }
    }

    fun recordHeatmapSample(npcId: String, pos: Vector3f, action: NpcActionState, timestampMs: Long) {
        val gx = pos.x.roundToInt().coerceIn(-10, 10)
        val gz = pos.z.roundToInt().coerceIn(-10, 10)
        _heatmapSamples.update { existing ->
            (existing + HeatmapVisitSample(npcId, gx, gz, action, timestampMs)).takeLast(800)
        }
    }

    suspend fun restoreAgentsFromList(ownerUid: String, profiles: List<NpcProfileEntity>) {
        profiles.forEach { advancedDao.upsertNpcProfile(it.copy(ownerUid = ownerUid)) }
        _agentProfiles.value = profiles
    }
}
