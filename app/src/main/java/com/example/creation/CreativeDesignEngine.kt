package com.example.creation

import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.NpcPersonalityProfileEntity
import com.example.simulation.CityBuilding
import com.example.simulation.Vector3f
import com.example.simulation.WorldZone
import com.example.simulation.WorldZoneType
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Genuine Procedural Creative 3D Design Engine.
 *
 * Pipeline:
 *  Objective + Personality -> 3 Candidate 3D Architectures -> Material & Mass Calculation ->
 *  Structural Stability + Obstacle Collision Verification -> Multi-Dimensional Feature-Vector
 *  Novelty Scoring -> Candidate Selection.
 */
class CreativeDesignEngine {

    fun generateBestDesign(
        category: AssetCategory,
        objective: String,
        personality: NpcPersonalityProfileEntity,
        existingAssets: List<GeneratedAssetEntity>,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
        preferredX: Float = 0f,
        preferredZ: Float = 0f,
        version: Int = 1,
    ): DesignCandidateSpec {
        val (siteX, siteZ) = findClearBuildSite(
            category = category,
            preferredX = preferredX,
            preferredZ = preferredZ,
            existingAssets = existingAssets,
            buildings = buildings,
            pillars = pillars,
            restrictedZones = restrictedZones,
        )

        val candidates = (0..2).map { variantIdx ->
            buildCandidate(
                category = category,
                objective = objective,
                personality = personality,
                variantIdx = variantIdx,
                siteX = siteX,
                siteZ = siteZ,
                existingAssets = existingAssets,
                buildings = buildings,
                pillars = pillars,
                restrictedZones = restrictedZones,
                version = version,
            )
        }
        return candidates.maxByOrNull { it.compositeUtility } ?: candidates.first()
    }

    fun buildCandidate(
        category: AssetCategory,
        objective: String,
        personality: NpcPersonalityProfileEntity,
        variantIdx: Int,
        siteX: Float,
        siteZ: Float,
        existingAssets: List<GeneratedAssetEntity>,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
        version: Int = 1,
    ): DesignCandidateSpec {
        val creativity = personality.creativity.toFloat().coerceIn(0.1f, 1.0f)
        val caution = personality.caution.toFloat().coerceIn(0.1f, 1.0f)
        val analytical = personality.analyticalBias.toFloat().coerceIn(0.1f, 1.0f)
        val thrift = personality.thriftiness.toFloat().coerceIn(0.1f, 1.0f)

        val scaleVar = 0.85f + (variantIdx * 0.14f) + (creativity * 0.18f) - (thrift * 0.10f)
        val primaryMat = when ((variantIdx + if (thrift > 0.72f) 1 else 0) % 3) {
            0 -> DesignMaterial.COMPOSITE
            1 -> if (category == AssetCategory.HOUSE) DesignMaterial.BIO_TIMBER else DesignMaterial.TITANIUM_ALLOY
            else -> DesignMaterial.TITANIUM_ALLOY
        }
        val trimMat = if (analytical > 0.72f || variantIdx == 2) DesignMaterial.CRYSTAL_CORE else DesignMaterial.GLASS

        val components = mutableListOf<ProceduralComponent3D>()
        val conceptName: String
        val title: String
        var maxSpeed = 0.0
        var steeringRate = 0.0
        var cargoCap = 0

        when (category) {
            AssetCategory.HOUSE -> {
                val w = (1.55f + caution * 0.35f) * scaleVar.coerceIn(0.85f, 1.25f)
                val d = (1.45f + variantIdx * 0.22f) * scaleVar.coerceIn(0.85f, 1.25f)
                val h = (1.10f + creativity * 0.30f).coerceIn(0.95f, 1.55f)
                conceptName = listOf("Solar Geodesic Habitat", "Timber-Alloy Pavilion", "Elevated Research Cabin")[variantIdx % 3]
                title = "${personality.npcId.uppercase()} $conceptName v$version"
                components += ProceduralComponent3D("foundation_pad", ComponentShape.BOX, DesignMaterial.TITANIUM_ALLOY, 0f, 0.10f, 0f, w * 1.06f, 0.20f, d * 1.06f)
                components += ProceduralComponent3D("main_hull", ComponentShape.BOX, primaryMat, 0f, 0.20f + h * 0.45f, 0f, w, h * 0.9f, d)
                components += ProceduralComponent3D("entry_door", ComponentShape.DOOR, DesignMaterial.GLASS, 0f, 0.48f, d * 0.51f, 0.42f, 0.68f, 0.08f)
                components += ProceduralComponent3D("roof_canopy", ComponentShape.ROOF_PRISM, DesignMaterial.COMPOSITE, 0f, 0.20f + h * 1.05f, 0f, w * 1.08f, 0.38f, d * 1.08f)
                components += ProceduralComponent3D("roof_solar", ComponentShape.SOLAR_ARRAY, trimMat, 0.2f, 0.20f + h * 1.24f, 0f, w * 0.65f, 0.06f, d * 0.55f)
                if (variantIdx >= 1) {
                    components += ProceduralComponent3D("telemetry_mast", ComponentShape.ANTENNA, DesignMaterial.TITANIUM_ALLOY, -w * 0.35f, 0.20f + h * 1.25f, -d * 0.3f, 0.10f, 0.50f, 0.10f)
                }
            }

            AssetCategory.VEHICLE -> {
                val w = (0.72f + variantIdx * 0.10f).coerceIn(0.65f, 1.05f)
                val d = (1.15f + creativity * 0.28f).coerceIn(1.05f, 1.55f)
                val h = (0.42f + caution * 0.10f)
                conceptName = listOf("4WD Autonomous Rover", "Dual-Core Cargo Hauler", "Aero-Scout Cruiser")[variantIdx % 3]
                title = "${personality.npcId.uppercase()} $conceptName v$version"
                components += ProceduralComponent3D("chassis_deck", ComponentShape.BOX, primaryMat, 0f, 0.32f, 0f, w, h * 0.55f, d)
                components += ProceduralComponent3D("sensor_canopy", ComponentShape.BOX, trimMat, 0f, 0.52f, d * 0.15f, w * 0.72f, 0.24f, d * 0.42f)
                val wx = w * 0.52f
                val wz = d * 0.34f
                components += ProceduralComponent3D("wheel_fl", ComponentShape.WHEEL, DesignMaterial.COMPOSITE, -wx, 0.18f, wz, 0.16f, 0.34f, 0.34f)
                components += ProceduralComponent3D("wheel_fr", ComponentShape.WHEEL, DesignMaterial.COMPOSITE, wx, 0.18f, wz, 0.16f, 0.34f, 0.34f)
                components += ProceduralComponent3D("wheel_rl", ComponentShape.WHEEL, DesignMaterial.COMPOSITE, -wx, 0.18f, -wz, 0.16f, 0.34f, 0.34f)
                components += ProceduralComponent3D("wheel_rr", ComponentShape.WHEEL, DesignMaterial.COMPOSITE, wx, 0.18f, -wz, 0.16f, 0.34f, 0.34f)
                components += ProceduralComponent3D("power_cell_bay", ComponentShape.CYLINDER, DesignMaterial.CRYSTAL_CORE, 0f, 0.44f, -d * 0.26f, w * 0.45f, 0.22f, d * 0.25f)
                if (variantIdx == 2) {
                    components += ProceduralComponent3D("aero_wing", ComponentShape.WING, DesignMaterial.TITANIUM_ALLOY, 0f, 0.56f, -d * 0.42f, w * 1.15f, 0.06f, 0.24f)
                }
                maxSpeed = (3.4 + (2 - variantIdx) * 0.35 + creativity * 0.65 + version * 0.2).coerceIn(2.8, 5.4)
                steeringRate = (2.6 + analytical * 0.9 + (if (variantIdx == 2) 0.5 else 0.0)).coerceIn(2.0, 4.5)
                cargoCap = 20 + variantIdx * 12
            }

            AssetCategory.MACHINE, AssetCategory.INFRASTRUCTURE -> {
                val w = (0.95f + variantIdx * 0.15f).coerceIn(0.85f, 1.45f)
                val d = w
                val h = (1.05f + analytical * 0.35f).coerceIn(0.9f, 1.6f)
                conceptName = if (category == AssetCategory.INFRASTRUCTURE) {
                    listOf("Settlement Relay Hub", "Civic Workshop Gantry", "Microgrid Pylon")[variantIdx % 3]
                } else {
                    listOf("Solar Energy Node", "Alloy Refinery Bench", "Spectral Synthesis Core")[variantIdx % 3]
                }
                title = "${personality.npcId.uppercase()} $conceptName v$version"
                components += ProceduralComponent3D("base_pedestal", ComponentShape.CYLINDER, DesignMaterial.TITANIUM_ALLOY, 0f, 0.18f, 0f, w, 0.36f, d)
                components += ProceduralComponent3D("reactor_column", ComponentShape.CYLINDER, trimMat, 0f, 0.62f, 0f, w * 0.46f, h * 0.58f, d * 0.46f)
                components += ProceduralComponent3D("collector_array", ComponentShape.SOLAR_ARRAY, DesignMaterial.GLASS, 0f, h * 0.92f, 0f, w * 1.25f, 0.08f, d * 0.72f)
                components += ProceduralComponent3D("comm_antenna", ComponentShape.ANTENNA, DesignMaterial.COMPOSITE, 0f, h * 1.12f, 0f, 0.08f, 0.45f, 0.08f)
            }

            AssetCategory.TOOL -> {
                conceptName = listOf("Resonance Tri-Scanner", "Precision Laser Calibrator", "Field Sampler Rig")[variantIdx % 3]
                title = "${personality.npcId.uppercase()} $conceptName v$version"
                components += ProceduralComponent3D("tripod_base", ComponentShape.CYLINDER, DesignMaterial.TITANIUM_ALLOY, 0f, 0.14f, 0f, 0.42f, 0.28f, 0.42f)
                components += ProceduralComponent3D("emitter_head", ComponentShape.BOX, DesignMaterial.CRYSTAL_CORE, 0f, 0.42f, 0f, 0.34f + variantIdx * 0.06f, 0.24f, 0.44f)
                components += ProceduralComponent3D("sensor_dish", ComponentShape.ANTENNA, DesignMaterial.GLASS, 0f, 0.64f, 0f, 0.20f, 0.24f, 0.20f)
            }
        }

        val minX = components.minOf { it.offsetX - it.sizeX * 0.5f }
        val maxX = components.maxOf { it.offsetX + it.sizeX * 0.5f }
        val minY = components.minOf { it.offsetY - it.sizeY * 0.5f }.coerceAtLeast(0f)
        val maxY = components.maxOf { it.offsetY + it.sizeY * 0.5f }
        val minZ = components.minOf { it.offsetZ - it.sizeZ * 0.5f }
        val maxZ = components.maxOf { it.offsetZ + it.sizeZ * 0.5f }

        val width = (maxX - minX).coerceAtLeast(0.4f)
        val height = (maxY - minY).coerceAtLeast(0.4f)
        val depth = (maxZ - minZ).coerceAtLeast(0.4f)

        var totalMass = 0.0
        var weightedY = 0.0
        var strengthSum = 0.0
        for (c in components) {
            val vol = (c.sizeX * c.sizeY * c.sizeZ).toDouble()
            val m = vol * c.material.densityKgPerM3
            totalMass += m
            weightedY += m * c.offsetY
            strengthSum += c.material.strengthFactor
        }
        val comY = if (totalMass > 0.0) weightedY / totalMass else height * 0.5
        val lowestBottom = components.minOf { it.offsetY - it.sizeY * 0.5f }
        val supportParts = components.filter { (it.offsetY - it.sizeY * 0.5f) <= lowestBottom + 0.08f }
        val baseArea = if (supportParts.size >= 2) {
            val supW = (supportParts.maxOf { it.offsetX + it.sizeX * 0.5f } - supportParts.minOf { it.offsetX - it.sizeX * 0.5f }).coerceAtLeast(0.1f)
            val supD = (supportParts.maxOf { it.offsetZ + it.sizeZ * 0.5f } - supportParts.minOf { it.offsetZ - it.sizeZ * 0.5f }).coerceAtLeast(0.1f)
            (supW * supD).toDouble()
        } else {
            val basePart = supportParts.firstOrNull() ?: components.first()
            (basePart.sizeX * basePart.sizeZ).toDouble()
        }
        val boundingFootprint = (width * depth).toDouble()
        val baseSupportRatio = if (boundingFootprint > 0.0) baseArea / boundingFootprint else 1.0
        val comRatio = comY / height.toDouble()

        val structuralValid = baseSupportRatio >= 0.32 && comRatio <= 0.66 && totalMass <= 2600.0 && components.size >= 3
        val collisionValid = validatePlacement(
            x = siteX,
            z = siteZ,
            radius = max(width, depth) * 0.55f,
            existingAssets = existingAssets,
            buildings = buildings,
            pillars = pillars,
            restrictedZones = restrictedZones,
            enforceRoadClearance = category != AssetCategory.VEHICLE
        )

        val avgStrength = strengthSum / components.size.coerceAtLeast(1)
        val integrity = (0.48 * min(1.0, avgStrength / 1.15) +
            0.32 * min(1.0, baseSupportRatio / 0.75) +
            0.20 * (1.0 - comRatio).coerceIn(0.2, 1.0)).coerceIn(0.25, 0.99)

        val featureVector = extractFeatureVector(category, components, width, height, depth)
        val novelty = computeNoveltyScore(featureVector, existingAssets)
        val efficiency = when (category) {
            AssetCategory.VEHICLE -> ((maxSpeed / 4.8) * 0.45 + (steeringRate / 4.0) * 0.30 + (1.0 - (totalMass / 1400.0).coerceIn(0.0, 0.7)) * 0.25).coerceIn(0.40, 0.98)
            else -> (integrity * 0.55 + (if (collisionValid) 0.25 else 0.0) + min(0.20, novelty * 0.22)).coerceIn(0.35, 0.98)
        }

        val notes = buildString {
            append(if (structuralValid) "Structural PASS" else "Structural WARN")
            append(" (CoM=${"%.2f".format(comRatio)}, baseRatio=${"%.2f".format(baseSupportRatio)}, mass=${totalMass.toInt()}kg) | ")
            append(if (collisionValid) "Collision CLEAR" else "Collision OVERLAP")
            append(" at (${"%.1f".format(siteX)}, ${"%.1f".format(siteZ)}) | Novelty=${"%.2f".format(novelty)}")
        }

        return DesignCandidateSpec(
            category = category,
            title = title.take(96),
            objective = objective.take(200),
            designConcept = "$conceptName using ${primaryMat.label} & ${trimMat.label} (${components.size} parts).",
            components = components,
            featureVector = featureVector,
            posX = siteX,
            posZ = siteZ,
            width = width,
            height = height,
            depth = depth,
            massKg = totalMass,
            maxSpeed = maxSpeed,
            steeringRate = steeringRate,
            cargoCapacity = cargoCap,
            validation = DesignValidationResult(
                structuralValid = structuralValid,
                collisionValid = collisionValid,
                integrityScore = integrity,
                noveltyScore = novelty,
                efficiencyScore = efficiency,
                massKg = totalMass,
                notes = notes,
            ),
        )
    }

    /**
     * Extracts a 10-dimensional structural/morphological/material feature vector so Novelty Score
     * reflects genuine geometric & structural diversity rather than filename/color labels.
     */
    fun extractFeatureVector(
        category: AssetCategory,
        components: List<ProceduralComponent3D>,
        width: Float,
        height: Float,
        depth: Float,
    ): List<Double> {
        val count = components.size.coerceAtLeast(1).toDouble()
        val volume = (width * height * depth).coerceAtLeast(0.05f).toDouble()
        val wheelFrac = components.count { it.shape == ComponentShape.WHEEL } / count
        val roofFrac = components.count { it.shape == ComponentShape.ROOF_PRISM || it.shape == ComponentShape.WING } / count
        val solarFrac = components.count { it.shape == ComponentShape.SOLAR_ARRAY || it.shape == ComponentShape.ANTENNA } / count
        val alloyFrac = components.count { it.material == DesignMaterial.TITANIUM_ALLOY } / count
        val timberFrac = components.count { it.material == DesignMaterial.BIO_TIMBER } / count
        val crystalFrac = components.count { it.material == DesignMaterial.CRYSTAL_CORE || it.material == DesignMaterial.GLASS } / count
        val categoryOrdinalNorm = (category.ordinal + 1) / AssetCategory.entries.size.toDouble()

        return listOf(
            (width / depth.coerceAtLeast(0.1f)).toDouble().coerceIn(0.2, 3.0) / 3.0,
            (height / max(width, depth).coerceAtLeast(0.1f)).toDouble().coerceIn(0.2, 3.0) / 3.0,
            (ln(1.0 + volume) / 3.0).coerceIn(0.0, 1.0),
            (count / 10.0).coerceIn(0.0, 1.0),
            wheelFrac,
            roofFrac,
            solarFrac,
            alloyFrac,
            timberFrac,
            (crystalFrac + categoryOrdinalNorm) * 0.5,
        )
    }

    fun computeNoveltyScore(featureVector: List<Double>, existingAssets: List<GeneratedAssetEntity>): Double {
        if (existingAssets.isEmpty()) return 0.88
        var minDist = Double.MAX_VALUE
        for (asset in existingAssets) {
            val otherVec = parseFeatureVector(asset.featureVectorJson)
            if (otherVec.size == featureVector.size) {
                var sumSq = 0.0
                for (i in featureVector.indices) {
                    val d = featureVector[i] - otherVec[i]
                    sumSq += d * d
                }
                val dist = sqrt(sumSq / featureVector.size)
                if (dist < minDist) minDist = dist
            }
        }
        if (minDist == Double.MAX_VALUE) return 0.85
        // Scale normalized distance cleanly into [0.15, 0.99]
        return (minDist * 2.15 + 0.12).coerceIn(0.15, 0.99)
    }

    fun findClearBuildSite(
        category: AssetCategory,
        preferredX: Float,
        preferredZ: Float,
        existingAssets: List<GeneratedAssetEntity>,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
    ): Pair<Float, Float> {
        val radius = if (category == AssetCategory.HOUSE) 1.35f else 0.95f
        val enforceRoadClearance = category != AssetCategory.VEHICLE
        if (validatePlacement(preferredX, preferredZ, radius, existingAssets, buildings, pillars, restrictedZones, enforceRoadClearance)) {
            return preferredX.coerceIn(-8.0f, 8.0f) to preferredZ.coerceIn(-8.0f, 8.0f)
        }
        // Spiral ring grid search over safe world bounds
        val candidateGrid = listOf(-6.8f, -4.6f, -2.8f, 2.8f, 4.6f, 6.8f, -1.6f, 1.6f)
        for (gx in candidateGrid) {
            for (gz in candidateGrid) {
                if (validatePlacement(gx, gz, radius, existingAssets, buildings, pillars, restrictedZones, enforceRoadClearance)) {
                    return gx to gz
                }
            }
        }
        return -3.2f to 4.2f
    }

    fun validatePlacement(
        x: Float,
        z: Float,
        radius: Float,
        existingAssets: List<GeneratedAssetEntity>,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
        enforceRoadClearance: Boolean = true,
    ): Boolean {
        if (x !in -8.3f..8.3f || z !in -8.3f..8.3f) return false
        if (enforceRoadClearance && (abs(x) < 1.15f || abs(z) < 1.15f)) return false

        for (zone in restrictedZones) {
            if (zone.type == WorldZoneType.RESTRICTED &&
                x in (zone.minX - radius)..(zone.maxX + radius) &&
                z in (zone.minZ - radius)..(zone.maxZ + radius)
            ) {
                return false
            }
        }
        for (b in buildings) {
            val halfW = b.width * 0.5f + radius + 0.35f
            val halfD = b.depth * 0.5f + radius + 0.35f
            if (abs(x - b.x) < halfW && abs(z - b.z) < halfD) return false
        }
        for (p in pillars) {
            val dx = x - p.x
            val dz = z - p.z
            if (sqrt(dx * dx + dz * dz) < radius + 0.85f) return false
        }
        for (asset in existingAssets) {
            if (asset.status == "RETIRED" || asset.isVehicle) continue
            val otherR = max(asset.width, asset.depth).toFloat() * 0.55f
            val dx = x - asset.posX.toFloat()
            val dz = z - asset.posZ.toFloat()
            if (sqrt(dx * dx + dz * dz) < radius + otherR + 0.45f) return false
        }
        return true
    }

    fun encodeComponentsJson(components: List<ProceduralComponent3D>): String =
        JSONArray().apply { components.forEach { put(it.toJson()) } }.toString()

    fun encodeMaterialsJson(components: List<ProceduralComponent3D>): String =
        components.groupingBy { it.material.name }.eachCount().entries
            .joinToString(prefix = "{", postfix = "}") { "\"${it.key}\":${it.value}" }

    fun encodeFeatureVectorJson(vec: List<Double>): String =
        vec.joinToString(prefix = "[", postfix = "]") { "%.4f".format(it) }

    fun parseFeatureVector(json: String): List<Double> = runCatching {
        val arr = JSONArray(json)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) add(arr.getDouble(i))
        }
    }.getOrDefault(emptyList())
}
