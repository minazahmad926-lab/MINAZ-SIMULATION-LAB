package com.example.simulation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.NpcProfileEntity
import com.example.data.local.SettlementEntity
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight 2D Architectural Tactical Map synchronizing with Lab3DEngine coordinates (-10m..+10m).
 * Renders zoned regions, roads, city buildings, bio-dome trees, pillars, beacons, interactive objects,
 * A* navigation paths, multi-NPC positions/headings, weather haze, and day/night ambient tint.
 */
@Composable
fun World2DMapCanvas(
    telemetry: NpcTelemetry,
    config: SimulationConfig,
    buildings: List<CityBuilding>,
    roads: List<CityRoad>,
    trees: List<CityTree>,
    pillars: List<Vector3f>,
    beacons: List<WorldBeacon>,
    objects: List<InteractiveObject>,
    isHalted: Boolean,
    modifier: Modifier = Modifier,
    zones: List<WorldZone> = emptyList(),
    secondaryAgents: List<NpcProfileEntity> = emptyList(),
    activePath: List<Vector3f> = emptyList(),
    agentPaths: Map<String, List<Vector3f>> = emptyMap(),
    generatedAssets: List<GeneratedAssetEntity> = emptyList(),
    settlements: List<SettlementEntity> = emptyList(),
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        val halfSpan = 10.5f
        fun mapX(worldX: Float): Float = ((worldX + halfSpan) / (halfSpan * 2f)) * size.width
        fun mapZ(worldZ: Float): Float = ((worldZ + halfSpan) / (halfSpan * 2f)) * size.height
        val pxPerMeter = size.width / (halfSpan * 2f)

        // Zoned Regions (excluding full-map navigation fallback)
        zones.filter { it.type != WorldZoneType.NAVIGATION }.forEach { zone ->
            val left = mapX(zone.minX)
            val top = mapZ(zone.minZ)
            val w = (zone.maxX - zone.minX) * pxPerMeter
            val h = (zone.maxZ - zone.minZ) * pxPerMeter
            val zColor = when (zone.type) {
                WorldZoneType.RESTRICTED -> AlertCrimson
                WorldZoneType.ANOMALY -> ElectricAmber
                WorldZoneType.SAFE -> NeonEmerald
                WorldZoneType.RESEARCH -> CyberCyan
                else -> Color(0xFF38BDF8)
            }
            drawRect(
                color = zColor.copy(alpha = 0.08f),
                topLeft = Offset(left, top),
                size = Size(w, h)
            )
            if (zone.type == WorldZoneType.RESTRICTED) {
                drawRect(
                    color = AlertCrimson.copy(alpha = 0.45f),
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = Stroke(width = 1.5f)
                )
            }
        }

        // Grid lines every 2 meters
        for (m in -10..10 step 2) {
            val gx = mapX(m.toFloat())
            val gz = mapZ(m.toFloat())
            drawLine(Color(0xFF14243A), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
            drawLine(Color(0xFF14243A), Offset(0f, gz), Offset(size.width, gz), strokeWidth = 1f)
        }

        // Roads
        roads.forEach { road ->
            drawLine(
                color = Color(0xFF22364F),
                start = Offset(mapX(road.startX), mapZ(road.startZ)),
                end = Offset(mapX(road.endX), mapZ(road.endZ)),
                strokeWidth = 2.0f * pxPerMeter
            )
            drawLine(
                color = Color(0xFF3E5C7E),
                start = Offset(mapX(road.startX), mapZ(road.startZ)),
                end = Offset(mapX(road.endX), mapZ(road.endZ)),
                strokeWidth = 2f
            )
        }

        // City Buildings
        buildings.forEach { b ->
            val w = b.width * pxPerMeter
            val d = b.depth * pxPerMeter
            val left = mapX(b.x) - w / 2f
            val top = mapZ(b.z) - d / 2f
            drawRect(
                color = Color(0xFF1A2F49),
                topLeft = Offset(left, top),
                size = Size(w, d)
            )
            drawRect(
                color = CyberCyan.copy(alpha = 0.5f),
                topLeft = Offset(left, top),
                size = Size(w, d),
                style = Stroke(width = 2f)
            )
        }

        // Bio-Dome Trees
        trees.forEach { t ->
            drawCircle(
                color = NeonEmerald.copy(alpha = 0.45f),
                radius = 0.48f * pxPerMeter,
                center = Offset(mapX(t.x), mapZ(t.z))
            )
            drawCircle(
                color = NeonEmerald,
                radius = 0.2f * pxPerMeter,
                center = Offset(mapX(t.x), mapZ(t.z))
            )
        }

        // Chamber Pillars
        pillars.forEach { p ->
            val r = 0.55f * pxPerMeter
            drawRect(
                color = Color(0xFF475B73),
                topLeft = Offset(mapX(p.x) - r, mapZ(p.z) - r),
                size = Size(r * 2f, r * 2f)
            )
        }

        // Settlements
        settlements.forEach { stl ->
            val sx = mapX(stl.centerX.toFloat())
            val sz = mapZ(stl.centerZ.toFloat())
            val rPx = stl.radius.toFloat() * pxPerMeter
            drawCircle(
                color = NeonEmerald.copy(alpha = 0.07f),
                radius = rPx,
                center = Offset(sx, sz)
            )
            drawCircle(
                color = NeonEmerald.copy(alpha = 0.45f),
                radius = rPx,
                center = Offset(sx, sz),
                style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f))
            )
        }

        // NPC-Created Houses, Vehicles, Tools, Machines & Infrastructure
        generatedAssets.filter { it.status != "RETIRED" }.forEach { asset ->
            val ax = mapX(asset.posX.toFloat())
            val az = mapZ(asset.posZ.toFloat())
            val wPx = (asset.width.toFloat() * pxPerMeter).coerceAtLeast(10f)
            val dPx = (asset.depth.toFloat() * pxPerMeter).coerceAtLeast(10f)
            val isBuilding = asset.status == "BUILDING"
            val assetColor = when {
                asset.status == "DAMAGED" -> AlertCrimson
                isBuilding -> ElectricAmber
                asset.assetType == "HOUSE" -> NeonEmerald
                asset.assetType == "VEHICLE" -> Color(0xFF38BDF8)
                asset.assetType == "MACHINE" || asset.assetType == "INFRASTRUCTURE" -> Color(0xFFC084FC)
                else -> CyberCyan
            }
            if (asset.isVehicle) {
                drawCircle(color = assetColor.copy(alpha = 0.25f), radius = 14f, center = Offset(ax, az))
                drawCircle(color = assetColor, radius = 8f, center = Offset(ax, az))
                val ayaw = asset.yawRadians.toFloat()
                drawLine(
                    color = Color.White,
                    start = Offset(ax, az),
                    end = Offset(ax - sin(ayaw) * 16f, az - cos(ayaw) * 16f),
                    strokeWidth = 2.5f
                )
            } else {
                drawRect(
                    color = assetColor.copy(alpha = if (isBuilding) 0.22f else 0.45f),
                    topLeft = Offset(ax - wPx / 2f, az - dPx / 2f),
                    size = Size(wPx, dPx)
                )
                drawRect(
                    color = assetColor,
                    topLeft = Offset(ax - wPx / 2f, az - dPx / 2f),
                    size = Size(wPx, dPx),
                    style = Stroke(width = 2f)
                )
            }
        }

        // Interactive Objects
        objects.forEach { obj ->
            val cx = mapX(obj.position.x)
            val cy = mapZ(obj.position.z)
            drawCircle(
                color = if (obj.interactionCount > 0) NeonEmerald else Color(0xFFA78BFA),
                radius = 7f,
                center = Offset(cx, cy)
            )
        }

        // Beacons
        beacons.forEach { b ->
            val bx = mapX(b.position.x)
            val by = mapZ(b.position.z)
            drawCircle(
                color = (if (b.discovered) NeonEmerald else ElectricAmber).copy(alpha = 0.25f),
                radius = 16f,
                center = Offset(bx, by)
            )
            drawCircle(
                color = if (b.discovered) NeonEmerald else ElectricAmber,
                radius = 7f,
                center = Offset(bx, by)
            )
        }

        // A* Path Overlays (Primary + Peers)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        for (i in 0 until activePath.size - 1) {
            val a = activePath[i]
            val b = activePath[i + 1]
            drawLine(
                color = CyberCyan.copy(alpha = 0.7f),
                start = Offset(mapX(a.x), mapZ(a.z)),
                end = Offset(mapX(b.x), mapZ(b.z)),
                strokeWidth = 2.5f,
                pathEffect = dashEffect
            )
        }
        agentPaths.values.forEach { peerPath ->
            for (i in 0 until peerPath.size - 1) {
                val a = peerPath[i]
                val b = peerPath[i + 1]
                drawLine(
                    color = NeonEmerald.copy(alpha = 0.45f),
                    start = Offset(mapX(a.x), mapZ(a.z)),
                    end = Offset(mapX(b.x), mapZ(b.z)),
                    strokeWidth = 2f,
                    pathEffect = dashEffect
                )
            }
        }

        // Secondary NPC Agents
        secondaryAgents.filter { !it.isPrimary }.forEach { peer ->
            val px = mapX(peer.posX.toFloat())
            val pz = mapZ(peer.posZ.toFloat())
            val peerColor = if (peer.frozen) AlertCrimson else Color(0xFFA78BFA)
            drawCircle(color = peerColor.copy(alpha = 0.25f), radius = 15f, center = Offset(px, pz))
            drawCircle(color = peerColor, radius = 8.5f, center = Offset(px, pz))
            val yaw = peer.yawRadians.toFloat()
            drawLine(
                color = Color.White,
                start = Offset(px, pz),
                end = Offset(px - sin(yaw) * 14f, pz - cos(yaw) * 14f),
                strokeWidth = 2.2f
            )
        }

        // Primary NPC Sensor Range (modulated by weather & day/night) & Position
        val npcX = mapX(telemetry.position.x)
        val npcZ = mapZ(telemetry.position.z)
        val effectiveVisRadius = telemetry.visibilityRangeMeters.coerceIn(1.5f, config.sensorRange) * pxPerMeter
        drawCircle(
            color = CyberCyan.copy(alpha = 0.12f),
            radius = effectiveVisRadius,
            center = Offset(npcX, npcZ)
        )
        drawCircle(
            color = CyberCyan.copy(alpha = 0.45f),
            radius = effectiveVisRadius,
            center = Offset(npcX, npcZ),
            style = Stroke(width = 1.5f)
        )

        val morph = telemetry.morphology
        val tintColor = runCatching {
            Color(android.graphics.Color.parseColor(morph.chassisTintHex))
        }.getOrDefault(CyberCyan)

        val npcColor = when {
            isHalted -> AlertCrimson
            telemetry.observerAttentionDetected -> ElectricAmber
            else -> tintColor
        }
        val bodyRadius = (11f * morph.torsoWidthScale).coerceIn(7f, 17f)
        val stridePulse = (sin(telemetry.gaitPhase) * 2.5f).coerceIn(-3f, 3f)

        // Locomotion gait cadence ring
        drawCircle(
            color = npcColor.copy(alpha = 0.28f),
            radius = bodyRadius + 6f + abs(stridePulse),
            center = Offset(npcX, npcZ),
            style = Stroke(width = if (morph.chassis == NpcBodyChassis.ARMORED_SENTINEL) 3.5f else 1.8f)
        )
        // Chassis shape silhouette
        when (morph.chassis) {
            NpcBodyChassis.QUADRUPED_ROVER -> {
                drawRect(
                    color = npcColor,
                    topLeft = Offset(npcX - bodyRadius, npcZ - bodyRadius * 0.85f),
                    size = Size(bodyRadius * 2f, bodyRadius * 1.7f)
                )
            }
            NpcBodyChassis.AERODYNAMIC_GLIDER -> {
                val wingSpan = bodyRadius * 1.55f
                drawLine(
                    color = npcColor,
                    start = Offset(npcX - cos(telemetry.yawRadians) * wingSpan, npcZ + sin(telemetry.yawRadians) * wingSpan),
                    end = Offset(npcX + cos(telemetry.yawRadians) * wingSpan, npcZ - sin(telemetry.yawRadians) * wingSpan),
                    strokeWidth = 5f
                )
                drawCircle(color = npcColor, radius = bodyRadius * 0.85f, center = Offset(npcX, npcZ))
            }
            else -> {
                drawCircle(color = npcColor, radius = bodyRadius, center = Offset(npcX, npcZ))
            }
        }

        val lookX = npcX - sin(telemetry.yawRadians) * (18f + bodyRadius * 0.4f)
        val lookZ = npcZ - cos(telemetry.yawRadians) * (18f + bodyRadius * 0.4f)
        drawLine(
            color = Color.White,
            start = Offset(npcX, npcZ),
            end = Offset(lookX, lookZ),
            strokeWidth = 3f
        )

        // Subtle Night / Weather Atmospheric Tint
        val nightAlpha = (abs(telemetry.simTimeHours - 12f) / 12f * 0.22f).coerceIn(0f, 0.22f)
        val weatherTint = when (telemetry.weatherType) {
            WeatherType.CLEAR -> Color.Black.copy(alpha = nightAlpha)
            WeatherType.FOG -> Color(0xFF94A3B8).copy(alpha = 0.14f + nightAlpha * 0.5f)
            WeatherType.MAGNETIC_STORM -> Color(0xFF7C3AED).copy(alpha = 0.12f + nightAlpha * 0.5f)
            WeatherType.ACID_DRIZZLE -> Color(0xFF10B981).copy(alpha = 0.10f + nightAlpha * 0.5f)
        }
        if (weatherTint.alpha > 0.01f) {
            drawRect(color = weatherTint, topLeft = Offset.Zero, size = size)
        }
    }
}
