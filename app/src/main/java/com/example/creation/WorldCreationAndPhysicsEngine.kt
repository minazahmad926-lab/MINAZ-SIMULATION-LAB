package com.example.creation

import com.example.data.local.CivilizationDao
import com.example.data.local.ConstructionTaskEntity
import com.example.data.local.EconomicTransactionEntity
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.NpcPersonalityProfileEntity
import com.example.data.local.ResourceInventoryEntity
import com.example.security.OwnerSecurityController
import com.example.simulation.CityBuilding
import com.example.simulation.Vector3f
import com.example.simulation.WorldZone
import com.example.simulation.WorldZoneType
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class VehicleTickSummary(
    val vehiclesMoved: Int,
    val redesignedIds: List<String>,
    val energyRestoredForNpcIds: Set<String>,
)

/**
 * Runtime World Creation, Construction Staging, Vehicle Kinematics Physics,
 * Energy/Production Machine Effects, and Autonomous Redesign Engine.
 */
class WorldCreationAndPhysicsEngine(
    private val civilizationDao: CivilizationDao,
    private val designEngine: CreativeDesignEngine,
    private val securityController: OwnerSecurityController,
) {

    suspend fun designAndBuildAsset(
        ownerUid: String,
        creatorNpcId: String,
        category: AssetCategory,
        objective: String,
        personality: NpcPersonalityProfileEntity,
        inventory: ResourceInventoryEntity,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
        preferredX: Float = 0f,
        preferredZ: Float = 0f,
        instantComplete: Boolean = false,
    ): Result<GeneratedAssetEntity> {
        val allAssets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
        val npcActiveAssets = allAssets.filter { it.creatorNpcId == creatorNpcId && it.status != "RETIRED" }
        val auth = securityController.authorizeWorldCreation(
            npcId = creatorNpcId,
            currentAssetCount = npcActiveAssets.size
        )
        if (auth.isFailure) {
            return Result.failure(auth.exceptionOrNull() ?: SecurityException("World creation blocked by Owner policy."))
        }

        if (inventory.alloyUnits < category.alloyCost ||
            inventory.timberUnits < category.timberCost ||
            inventory.crystalUnits < category.crystalCost ||
            inventory.energyCells < category.energyCost
        ) {
            return Result.failure(
                IllegalStateException(
                    "Insufficient resources for ${category.label}: need ${category.alloyCost.toInt()} alloy, " +
                        "${category.timberCost.toInt()} timber, ${category.crystalCost.toInt()} crystal, ${category.energyCost.toInt()} energy."
                )
            )
        }

        val candidate = designEngine.generateBestDesign(
            category = category,
            objective = objective,
            personality = personality,
            existingAssets = allAssets,
            buildings = buildings,
            pillars = pillars,
            restrictedZones = restrictedZones,
            preferredX = preferredX,
            preferredZ = preferredZ,
            version = 1,
        )

        if (!candidate.validation.structuralValid || !candidate.validation.collisionValid) {
            return Result.failure(IllegalStateException("Design validation failed: ${candidate.validation.notes}"))
        }

        val now = System.currentTimeMillis()
        val updatedInv = inventory.copy(
            alloyUnits = (inventory.alloyUnits - category.alloyCost).coerceAtLeast(0.0),
            timberUnits = (inventory.timberUnits - category.timberCost).coerceAtLeast(0.0),
            crystalUnits = (inventory.crystalUnits - category.crystalCost).coerceAtLeast(0.0),
            energyCells = (inventory.energyCells - category.energyCost).coerceAtLeast(0.0),
            updatedAtMs = now
        )
        civilizationDao.upsertInventory(updatedInv)

        val assetId = "asset_${category.code.lowercase()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val startProgress = if (instantComplete || category == AssetCategory.TOOL) 1.0 else 0.25
        val status = if (startProgress >= 1.0) "ACTIVE" else "BUILDING"
        val isVehicle = category == AssetCategory.VEHICLE

        val entity = GeneratedAssetEntity(
            id = assetId,
            ownerUid = ownerUid,
            creatorNpcId = creatorNpcId,
            settlementId = personality.settlementId,
            assetType = category.code,
            title = candidate.title,
            objective = candidate.objective,
            designConcept = candidate.designConcept,
            componentsJson = designEngine.encodeComponentsJson(candidate.components),
            materialsJson = designEngine.encodeMaterialsJson(candidate.components),
            featureVectorJson = designEngine.encodeFeatureVectorJson(candidate.featureVector),
            posX = candidate.posX.toDouble(),
            posY = 0.0,
            posZ = candidate.posZ.toDouble(),
            yawRadians = 0.0,
            width = candidate.width.toDouble(),
            height = candidate.height.toDouble(),
            depth = candidate.depth.toDouble(),
            massKg = candidate.massKg,
            integrityScore = candidate.validation.integrityScore,
            structuralValid = candidate.validation.structuralValid,
            collisionValid = candidate.validation.collisionValid,
            noveltyScore = candidate.validation.noveltyScore,
            efficiencyScore = candidate.validation.efficiencyScore,
            constructionProgress = startProgress,
            status = status,
            isVehicle = isVehicle,
            vehicleSpeed = 0.0,
            vehicleMaxSpeed = candidate.maxSpeed,
            vehicleSteeringRate = candidate.steeringRate,
            vehicleFuel = if (isVehicle) 1.0 else 0.0,
            vehicleWear = 0.0,
            vehicleCargoCapacity = candidate.cargoCapacity,
            driverNpcId = if (isVehicle && startProgress >= 1.0) creatorNpcId else null,
            version = 1,
            createdAtMs = now,
            updatedAtMs = now,
        )
        civilizationDao.upsertGeneratedAsset(entity)

        civilizationDao.insertTransaction(
            EconomicTransactionEntity(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                ownerUid = ownerUid,
                fromHolderId = creatorNpcId,
                toHolderId = assetId,
                txType = "BUILD_COST",
                resourceType = "MIXED_MATERIALS",
                amount = category.alloyCost + category.timberCost + category.crystalCost + category.energyCost,
                unitValue = 1.0,
                relatedAssetId = assetId,
                summary = "Fabricated ${candidate.title} (${category.label})",
                createdAtMs = now
            )
        )

        if (status == "BUILDING") {
            civilizationDao.upsertConstructionTask(
                ConstructionTaskEntity(
                    id = "task_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    ownerUid = ownerUid,
                    assetId = assetId,
                    leadNpcId = creatorNpcId,
                    helperNpcIdsJson = "[]",
                    stageLabel = "FOUNDATION",
                    workCompleted = category.workRequired * startProgress,
                    workRequired = category.workRequired,
                    resourceCostSummary = "Alloy:${category.alloyCost.toInt()} Timber:${category.timberCost.toInt()} Crystal:${category.crystalCost.toInt()}",
                    status = "IN_PROGRESS",
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        } else {
            bindFinishedAssetToProfile(ownerUid, entity)
        }
        return Result.success(entity)
    }

    suspend fun advanceConstructionTasks(
        ownerUid: String,
        activeNpcPositions: Map<String, Vector3f>,
        workPerStep: Double = 0.9,
    ): List<GeneratedAssetEntity> {
        val now = System.currentTimeMillis()
        val tasks = civilizationDao.getConstructionTasksOnce(ownerUid)
            .filter { it.status == "IN_PROGRESS" }
        val completedAssets = mutableListOf<GeneratedAssetEntity>()

        for (task in tasks) {
            val asset = civilizationDao.getGeneratedAssetById(task.assetId, ownerUid) ?: continue
            val leadPos = activeNpcPositions[task.leadNpcId]
            val proximityFactor = if (leadPos != null) {
                val dx = leadPos.x - asset.posX.toFloat()
                val dz = leadPos.z - asset.posZ.toFloat()
                if (sqrt(dx * dx + dz * dz) < 5.5f) 1.25 else 0.75
            } else 0.85

            val helperBonus = if (task.helperNpcIdsJson.length > 4) 1.35 else 1.0
            val nextWork = (task.workCompleted + workPerStep * proximityFactor * helperBonus).coerceAtMost(task.workRequired)
            val progress = (nextWork / task.workRequired.coerceAtLeast(0.5)).coerceIn(0.0, 1.0)
            val stage = when {
                progress >= 1.0 -> "COMPLETED"
                progress >= 0.75 -> "POWER_AND_SYSTEMS"
                progress >= 0.45 -> "FRAME_AND_WALLS"
                else -> "FOUNDATION"
            }
            val nextStatus = if (progress >= 1.0) "COMPLETED" else "IN_PROGRESS"
            civilizationDao.upsertConstructionTask(
                task.copy(
                    workCompleted = nextWork,
                    stageLabel = stage,
                    status = nextStatus,
                    updatedAtMs = now
                )
            )

            val updatedAsset = asset.copy(
                constructionProgress = progress,
                status = if (progress >= 1.0) "ACTIVE" else "BUILDING",
                driverNpcId = if (progress >= 1.0 && asset.isVehicle) task.leadNpcId else asset.driverNpcId,
                updatedAtMs = now
            )
            civilizationDao.upsertGeneratedAsset(updatedAsset)
            if (progress >= 1.0) {
                bindFinishedAssetToProfile(ownerUid, updatedAsset)
                completedAssets += updatedAsset
            }
        }
        return completedAssets
    }

    suspend fun addConstructionHelper(ownerUid: String, assetId: String, helperNpcId: String) {
        val task = civilizationDao.getConstructionTasksOnce(ownerUid)
            .firstOrNull { it.assetId == assetId && it.status == "IN_PROGRESS" } ?: return
        if (helperNpcId in task.helperNpcIdsJson || helperNpcId == task.leadNpcId) return
        val existingIds = task.helperNpcIdsJson.removeSurrounding("[", "]")
            .split(",")
            .map { it.trim().removeSurrounding("\"") }
            .filter { it.isNotBlank() }
        val nextJson = (existingIds + helperNpcId).joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        civilizationDao.upsertConstructionTask(
            task.copy(helperNpcIdsJson = nextJson, updatedAtMs = System.currentTimeMillis())
        )
    }

    /**
     * Real deterministic vehicle physics tick: acceleration, steering yaw interpolation,
     * quadratic drag, fuel consumption, boundary/building collision check, wear,
     * and autonomous redesign when efficiency falls below 0.60.
     */
    suspend fun stepVehiclesAndWorldEffects(
        ownerUid: String,
        deltaSec: Float,
        npcTargets: Map<String, Vector3f>,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
        allowAutonomousRedesign: Boolean,
    ): VehicleTickSummary {
        val now = System.currentTimeMillis()
        val assets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
        var moved = 0
        val redesigned = mutableListOf<String>()
        val energyRestored = mutableSetOf<String>()

        for (asset in assets) {
            if (asset.status != "ACTIVE") continue

            // Stationary house & machine effects
            if (asset.assetType == AssetCategory.HOUSE.code || asset.assetType == AssetCategory.MACHINE.code) {
                for ((npcId, npcPos) in npcTargets) {
                    val dist = sqrt(
                        (npcPos.x - asset.posX.toFloat()) * (npcPos.x - asset.posX.toFloat()) +
                            (npcPos.z - asset.posZ.toFloat()) * (npcPos.z - asset.posZ.toFloat())
                    )
                    if (dist < 2.6f) {
                        energyRestored += npcId
                    }
                }
            }

            if (!asset.isVehicle) continue
            val driverId = asset.driverNpcId ?: continue
            val target = npcTargets[driverId] ?: Vector3f(4.2f, 0.9f, -4.2f)

            val dx = target.x - asset.posX.toFloat()
            val dz = target.z - asset.posZ.toFloat()
            val dist = sqrt(dx * dx + dz * dz)

            var speed = asset.vehicleSpeed.toFloat()
            var yaw = asset.yawRadians.toFloat()
            var fuel = asset.vehicleFuel
            var wear = asset.vehicleWear
            var posX = asset.posX.toFloat()
            var posZ = asset.posZ.toFloat()

            if (fuel > 0.02 && dist > 0.45f) {
                val targetYaw = atan2(-dx, -dz)
                val twoPi = (2.0 * kotlin.math.PI).toFloat()
                var yawErr = (targetYaw - yaw) % twoPi
                if (yawErr > kotlin.math.PI.toFloat()) yawErr -= twoPi
                if (yawErr < -kotlin.math.PI.toFloat()) yawErr += twoPi
                val maxTurn = asset.vehicleSteeringRate.toFloat() * deltaSec
                yaw += yawErr.coerceIn(-maxTurn, maxTurn)

                val accel = 2.4f
                val drag = 0.14f * speed * abs(speed)
                val effPenalty = (1.0 - wear * 0.45).toFloat().coerceIn(0.45f, 1.0f)
                speed = (speed + (accel - drag) * deltaSec).coerceIn(0f, asset.vehicleMaxSpeed.toFloat() * effPenalty)

                val vx = -sin(yaw) * speed
                val vz = -cos(yaw) * speed
                val candX = (posX + vx * deltaSec).coerceIn(-8.6f, 8.6f)
                val candZ = (posZ + vz * deltaSec).coerceIn(-8.6f, 8.6f)

                val clear = isVehiclePositionClear(candX, candZ, max(asset.width, asset.depth).toFloat() * 0.5f, buildings, pillars, restrictedZones)
                if (clear) {
                    posX = candX
                    posZ = candZ
                    moved++
                } else {
                    speed *= 0.25f
                    yaw += 0.95f
                    wear = (wear + 0.015).coerceIn(0.0, 0.98)
                }

                fuel = (fuel - (0.004 * speed * deltaSec)).coerceIn(0.0, 1.0)
                wear = (wear + (0.0012 * speed * deltaSec)).coerceIn(0.0, 0.98)
            } else {
                speed = max(0f, speed - 3.2f * deltaSec)
                // Auto-recharge docked near solar/house
                if (energyRestored.contains(driverId)) {
                    fuel = (fuel + 0.06).coerceIn(0.0, 1.0)
                }
            }

            val eff = ((1.0 - wear * 0.55) * (0.4 + 0.6 * fuel)).coerceIn(0.15, 0.99)
            val updated = asset.copy(
                posX = posX.toDouble(),
                posZ = posZ.toDouble(),
                yawRadians = yaw.toDouble(),
                vehicleSpeed = speed.toDouble(),
                vehicleFuel = fuel,
                vehicleWear = wear,
                efficiencyScore = eff,
                status = if (wear >= 0.88) "DAMAGED" else "ACTIVE",
                updatedAtMs = now
            )
            civilizationDao.upsertGeneratedAsset(updated)

            if (allowAutonomousRedesign && eff < 0.58 && asset.version < 4) {
                val redesignRes = redesignAsset(ownerUid, asset.id, buildings, pillars, restrictedZones)
                if (redesignRes.isSuccess) {
                    redesigned += asset.id
                }
            }
        }

        return VehicleTickSummary(
            vehiclesMoved = moved,
            redesignedIds = redesigned,
            energyRestoredForNpcIds = energyRestored,
        )
    }

    suspend fun toggleVehicleDriver(ownerUid: String, assetId: String, npcId: String): GeneratedAssetEntity? {
        val asset = civilizationDao.getGeneratedAssetById(assetId, ownerUid) ?: return null
        if (!asset.isVehicle) return null
        val newDriver = if (asset.driverNpcId == npcId) null else npcId
        val updated = asset.copy(
            driverNpcId = newDriver,
            vehicleSpeed = if (newDriver == null) 0.0 else asset.vehicleSpeed,
            updatedAtMs = System.currentTimeMillis()
        )
        civilizationDao.upsertGeneratedAsset(updated)
        civilizationDao.getPersonalityOnce(ownerUid, npcId)?.let { prof ->
            civilizationDao.upsertPersonality(
                prof.copy(drivingVehicleId = newDriver?.let { assetId }, updatedAtMs = System.currentTimeMillis())
            )
        }
        return updated
    }

    suspend fun repairAndRefuelAsset(ownerUid: String, assetId: String, actorId: String): Result<GeneratedAssetEntity> {
        val asset = civilizationDao.getGeneratedAssetById(assetId, ownerUid)
            ?: return Result.failure(IllegalArgumentException("Asset not found."))
        val inv = civilizationDao.getInventoryByHolderOnce(ownerUid, actorId)
            ?: return Result.failure(IllegalStateException("Inventory not found for $actorId."))
        if (inv.alloyUnits < 3.0 || inv.energyCells < 4.0) {
            return Result.failure(IllegalStateException("Need 3 Alloy & 4 Energy Cells to repair/refuel."))
        }
        val now = System.currentTimeMillis()
        civilizationDao.upsertInventory(
            inv.copy(
                alloyUnits = inv.alloyUnits - 3.0,
                energyCells = inv.energyCells - 4.0,
                updatedAtMs = now
            )
        )
        val repaired = asset.copy(
            vehicleWear = 0.0,
            vehicleFuel = if (asset.isVehicle) 1.0 else asset.vehicleFuel,
            integrityScore = (asset.integrityScore + 0.12).coerceIn(0.6, 0.99),
            efficiencyScore = (asset.efficiencyScore + 0.28).coerceIn(0.65, 0.98),
            status = "ACTIVE",
            updatedAtMs = now
        )
        civilizationDao.upsertGeneratedAsset(repaired)
        civilizationDao.insertTransaction(
            EconomicTransactionEntity(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                ownerUid = ownerUid,
                fromHolderId = actorId,
                toHolderId = assetId,
                txType = "REPAIR_COST",
                resourceType = "ALLOY_AND_CELLS",
                amount = 7.0,
                unitValue = 1.0,
                relatedAssetId = assetId,
                summary = "Repaired & refueled ${asset.title}",
                createdAtMs = now
            )
        )
        return Result.success(repaired)
    }

    suspend fun redesignAsset(
        ownerUid: String,
        assetId: String,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
    ): Result<GeneratedAssetEntity> {
        val old = civilizationDao.getGeneratedAssetById(assetId, ownerUid)
            ?: return Result.failure(IllegalArgumentException("Asset not found."))
        val auth = securityController.authorizeWorldCreation(old.creatorNpcId, 0)
        if (auth.isFailure) return Result.failure(auth.exceptionOrNull() ?: SecurityException("Redesign blocked by Owner policy."))
        val personality = civilizationDao.getPersonalityOnce(ownerUid, old.creatorNpcId)
            ?: NpcPersonalityProfileEntity(
                npcId = old.creatorNpcId, ownerUid = ownerUid, archetype = "Engineer",
                curiosity = 0.75, creativity = 0.85, caution = 0.6, cooperativeness = 0.7,
                analyticalBias = 0.8, thriftiness = 0.6, settlementId = old.settlementId,
                homeAssetId = null, drivingVehicleId = null, completedGoalCount = 0, failedGoalCount = 0,
                stagnationCounter = 0, updatedAtMs = System.currentTimeMillis()
            )
        val cat = AssetCategory.entries.firstOrNull { it.code == old.assetType } ?: AssetCategory.MACHINE
        val allAssets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
        val nextVer = old.version + 1
        val candidate = designEngine.generateBestDesign(
            category = cat,
            objective = "${old.objective} (Iterated v$nextVer)",
            personality = personality,
            existingAssets = allAssets,
            buildings = buildings,
            pillars = pillars,
            restrictedZones = restrictedZones,
            preferredX = old.posX.toFloat(),
            preferredZ = old.posZ.toFloat(),
            version = nextVer,
        )
        val upgraded = old.copy(
            title = candidate.title,
            designConcept = candidate.designConcept,
            componentsJson = designEngine.encodeComponentsJson(candidate.components),
            materialsJson = designEngine.encodeMaterialsJson(candidate.components),
            featureVectorJson = designEngine.encodeFeatureVectorJson(candidate.featureVector),
            width = candidate.width.toDouble(),
            height = candidate.height.toDouble(),
            depth = candidate.depth.toDouble(),
            massKg = candidate.massKg,
            integrityScore = candidate.validation.integrityScore,
            structuralValid = candidate.validation.structuralValid,
            collisionValid = candidate.validation.collisionValid,
            noveltyScore = candidate.validation.noveltyScore,
            efficiencyScore = candidate.validation.efficiencyScore.coerceAtLeast(0.78),
            vehicleMaxSpeed = max(old.vehicleMaxSpeed, candidate.maxSpeed),
            vehicleSteeringRate = max(old.vehicleSteeringRate, candidate.steeringRate),
            vehicleWear = 0.0,
            vehicleFuel = if (old.isVehicle) 1.0 else old.vehicleFuel,
            status = "ACTIVE",
            version = nextVer,
            updatedAtMs = System.currentTimeMillis()
        )
        civilizationDao.upsertGeneratedAsset(upgraded)
        return Result.success(upgraded)
    }

    private suspend fun bindFinishedAssetToProfile(ownerUid: String, asset: GeneratedAssetEntity) {
        val profile = civilizationDao.getPersonalityOnce(ownerUid, asset.creatorNpcId) ?: return
        val updated = when (asset.assetType) {
            AssetCategory.HOUSE.code -> profile.copy(homeAssetId = asset.id, updatedAtMs = System.currentTimeMillis())
            AssetCategory.VEHICLE.code -> profile.copy(drivingVehicleId = asset.id, updatedAtMs = System.currentTimeMillis())
            else -> profile
        }
        civilizationDao.upsertPersonality(updated)
    }

    private fun isVehiclePositionClear(
        x: Float,
        z: Float,
        radius: Float,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone>,
    ): Boolean {
        if (x !in -8.5f..8.5f || z !in -8.5f..8.5f) return false
        for (zone in restrictedZones) {
            if (zone.type == WorldZoneType.RESTRICTED &&
                x in zone.minX..zone.maxX && z in zone.minZ..zone.maxZ
            ) return false
        }
        for (b in buildings) {
            if (abs(x - b.x) < b.width * 0.5f + radius && abs(z - b.z) < b.depth * 0.5f + radius) return false
        }
        for (p in pillars) {
            val dx = x - p.x
            val dz = z - p.z
            if (sqrt(dx * dx + dz * dz) < radius + 0.65f) return false
        }
        return true
    }
}
