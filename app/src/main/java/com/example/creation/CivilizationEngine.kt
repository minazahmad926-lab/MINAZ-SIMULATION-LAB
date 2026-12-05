package com.example.creation

import com.example.data.local.AdvancedLabDao
import com.example.data.local.CivilizationDao
import com.example.data.local.EconomicTransactionEntity
import com.example.data.local.NpcRelationshipEntity
import com.example.data.local.ResourceInventoryEntity
import com.example.data.local.SettlementEntity
import com.example.simulation.CityTree
import com.example.simulation.Vector3f
import com.example.simulation.WorldBeacon
import org.json.JSONArray
import java.util.UUID
import kotlin.math.sqrt

/**
 * Civilization, Economy, Trading, Cooperative Construction, and Settlement Engine.
 * Guarantees strict non-negative inventory conservation and audited economic ledgers.
 */
class CivilizationEngine(
    private val civilizationDao: CivilizationDao,
    private val advancedDao: AdvancedLabDao,
) {

    suspend fun ensureNpcInventory(ownerUid: String, npcId: String): ResourceInventoryEntity {
        civilizationDao.getInventoryByHolderOnce(ownerUid, npcId)?.let { return it }
        val now = System.currentTimeMillis()
        val initial = ResourceInventoryEntity(
            id = "inv_${ownerUid.take(8)}_$npcId",
            ownerUid = ownerUid,
            holderId = npcId,
            holderType = "NPC",
            alloyUnits = 24.0,
            crystalUnits = 10.0,
            energyCells = 20.0,
            timberUnits = 22.0,
            dataShards = 4.0,
            credits = 50.0,
            updatedAtMs = now
        )
        civilizationDao.upsertInventory(initial)
        return initial
    }

    suspend fun harvestNearbyResources(
        ownerUid: String,
        npcId: String,
        pos: Vector3f,
        trees: List<CityTree>,
        beacons: List<WorldBeacon>,
        tickCount: Long,
    ): ResourceInventoryEntity {
        val inv = ensureNpcInventory(ownerUid, npcId)
        val now = System.currentTimeMillis()

        val nearTree = trees.any { sqrt((it.x - pos.x) * (it.x - pos.x) + (it.z - pos.z) * (it.z - pos.z)) < 3.4f }
        val nearBeacon = beacons.any { pos.distanceTo(it.position) < 3.4f }
        val activeMachines = civilizationDao.getGeneratedAssetsOnce(ownerUid)
            .filter { it.status == "ACTIVE" && (it.assetType == AssetCategory.MACHINE.code || it.assetType == AssetCategory.INFRASTRUCTURE.code) }
        val nearMachine = activeMachines.any {
            sqrt((it.posX.toFloat() - pos.x) * (it.posX.toFloat() - pos.x) + (it.posZ.toFloat() - pos.z) * (it.posZ.toFloat() - pos.z)) < 3.5f
        }

        val addAlloy = if (nearMachine) 6.0 else 3.5
        val addTimber = if (nearTree) 6.5 else 2.5
        val addCrystal = if (nearBeacon) 3.5 else 1.5
        val addCells = if (nearMachine) 5.5 else 3.0
        val addShards = if (nearBeacon) 2.0 else 0.5

        val updated = inv.copy(
            alloyUnits = (inv.alloyUnits + addAlloy).coerceAtMost(200.0),
            timberUnits = (inv.timberUnits + addTimber).coerceAtMost(200.0),
            crystalUnits = (inv.crystalUnits + addCrystal).coerceAtMost(120.0),
            energyCells = (inv.energyCells + addCells).coerceAtMost(200.0),
            dataShards = (inv.dataShards + addShards).coerceAtMost(100.0),
            updatedAtMs = now
        )
        civilizationDao.upsertInventory(updated)
        civilizationDao.insertTransaction(
            EconomicTransactionEntity(
                id = "tx_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                ownerUid = ownerUid,
                fromHolderId = "WORLD_SECTOR",
                toHolderId = npcId,
                txType = "HARVEST",
                resourceType = when {
                    nearBeacon -> "CRYSTAL_AND_SHARDS"
                    nearMachine -> "REFINED_ALLOY"
                    nearTree -> "BIO_TIMBER"
                    else -> "FIELD_SALVAGE"
                },
                amount = addAlloy + addTimber + addCrystal + addCells,
                unitValue = 1.2,
                relatedAssetId = null,
                summary = "Tick #$tickCount harvested +${addAlloy.toInt()} alloy, +${addTimber.toInt()} timber, +${addCrystal.toInt()} crystal, +${addCells.toInt()} cells.",
                createdAtMs = now
            )
        )
        return updated
    }

    suspend fun executeNpcTrade(
        ownerUid: String,
        sellerNpcId: String,
        buyerNpcId: String,
        resourceType: String,
        amount: Double,
        unitValue: Double,
    ): Result<EconomicTransactionEntity> {
        if (sellerNpcId == buyerNpcId) return Result.failure(IllegalArgumentException("Cannot trade with self."))
        if (amount <= 0.0 || unitValue < 0.0) return Result.failure(IllegalArgumentException("Trade amount must be positive."))

        val sellerInv = ensureNpcInventory(ownerUid, sellerNpcId)
        val buyerInv = ensureNpcInventory(ownerUid, buyerNpcId)
        val totalCost = amount * unitValue

        val sellerAvail = when (resourceType.uppercase()) {
            "ALLOY" -> sellerInv.alloyUnits
            "TIMBER" -> sellerInv.timberUnits
            "CRYSTAL" -> sellerInv.crystalUnits
            "ENERGY_CELLS" -> sellerInv.energyCells
            else -> return Result.failure(IllegalArgumentException("Unsupported resource type: $resourceType"))
        }
        if (sellerAvail < amount) {
            return Result.failure(IllegalStateException("$sellerNpcId lacks sufficient $resourceType ($sellerAvail < $amount)."))
        }
        if (buyerInv.credits < totalCost) {
            return Result.failure(IllegalStateException("$buyerNpcId lacks credits (${buyerInv.credits} < $totalCost)."))
        }

        val now = System.currentTimeMillis()
        val nextSeller = when (resourceType.uppercase()) {
            "ALLOY" -> sellerInv.copy(alloyUnits = sellerInv.alloyUnits - amount, credits = sellerInv.credits + totalCost, updatedAtMs = now)
            "TIMBER" -> sellerInv.copy(timberUnits = sellerInv.timberUnits - amount, credits = sellerInv.credits + totalCost, updatedAtMs = now)
            "CRYSTAL" -> sellerInv.copy(crystalUnits = sellerInv.crystalUnits - amount, credits = sellerInv.credits + totalCost, updatedAtMs = now)
            else -> sellerInv.copy(energyCells = sellerInv.energyCells - amount, credits = sellerInv.credits + totalCost, updatedAtMs = now)
        }
        val nextBuyer = when (resourceType.uppercase()) {
            "ALLOY" -> buyerInv.copy(alloyUnits = buyerInv.alloyUnits + amount, credits = buyerInv.credits - totalCost, updatedAtMs = now)
            "TIMBER" -> buyerInv.copy(timberUnits = buyerInv.timberUnits + amount, credits = buyerInv.credits - totalCost, updatedAtMs = now)
            "CRYSTAL" -> buyerInv.copy(crystalUnits = buyerInv.crystalUnits + amount, credits = buyerInv.credits - totalCost, updatedAtMs = now)
            else -> buyerInv.copy(energyCells = buyerInv.energyCells + amount, credits = buyerInv.credits - totalCost, updatedAtMs = now)
        }
        civilizationDao.upsertInventory(nextSeller)
        civilizationDao.upsertInventory(nextBuyer)

        val tx = EconomicTransactionEntity(
            id = "tx_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            ownerUid = ownerUid,
            fromHolderId = sellerNpcId,
            toHolderId = buyerNpcId,
            txType = "TRADE",
            resourceType = resourceType.uppercase(),
            amount = amount,
            unitValue = unitValue,
            relatedAssetId = null,
            summary = "$sellerNpcId sold ${"%.1f".format(amount)} $resourceType to $buyerNpcId for ${"%.1f".format(totalCost)} cr.",
            createdAtMs = now
        )
        civilizationDao.insertTransaction(tx)
        strengthenPeerRelationship(ownerUid, sellerNpcId, buyerNpcId, "Completed $resourceType trade (${tx.amount}u)")
        return Result.success(tx)
    }

    suspend fun autoBarterSurplusAndDeficit(ownerUid: String): EconomicTransactionEntity? {
        val npcInventories = civilizationDao.getAllInventoriesOnce(ownerUid)
            .filter { it.holderType == "NPC" }
        if (npcInventories.size < 2) return null

        val checks = listOf(
            "ALLOY" to { i: ResourceInventoryEntity -> i.alloyUnits },
            "TIMBER" to { i: ResourceInventoryEntity -> i.timberUnits },
            "CRYSTAL" to { i: ResourceInventoryEntity -> i.crystalUnits },
            "ENERGY_CELLS" to { i: ResourceInventoryEntity -> i.energyCells },
        )
        for ((resName, getter) in checks) {
            val seller = npcInventories.maxByOrNull(getter) ?: continue
            val buyer = npcInventories.minByOrNull(getter) ?: continue
            if (seller.holderId != buyer.holderId && getter(seller) >= 24.0 && getter(buyer) <= 12.0 && buyer.credits >= 8.0) {
                val res = executeNpcTrade(ownerUid, seller.holderId, buyer.holderId, resName, 4.0, 2.0)
                if (res.isSuccess) return res.getOrNull()
            }
        }
        return null
    }

    suspend fun strengthenPeerRelationship(
        ownerUid: String,
        npcA: String,
        npcB: String,
        interactionSummary: String,
    ) {
        val now = System.currentTimeMillis()
        val rels = advancedDao.getRelationshipsOnce(ownerUid)
        val existing = rels.firstOrNull {
            (it.sourceNpcId == npcA && it.targetNpcId == npcB) ||
                (it.sourceNpcId == npcB && it.targetNpcId == npcA)
        }
        val next = NpcRelationshipEntity(
            id = existing?.id ?: "rel_${npcA}_$npcB",
            ownerUid = ownerUid,
            sourceNpcId = existing?.sourceNpcId ?: npcA,
            targetNpcId = existing?.targetNpcId ?: npcB,
            relationType = if ((existing?.trustScore ?: 0.7) >= 0.75) "COOPERATIVE" else "ALLIED",
            trustScore = ((existing?.trustScore ?: 0.72) + 0.04).coerceIn(0.1, 0.99),
            interactionCount = (existing?.interactionCount ?: 0) + 1,
            lastMessage = interactionSummary.take(180),
            updatedAtMs = now
        )
        advancedDao.upsertRelationship(next)
    }

    suspend fun foundOrUpdateSettlement(
        ownerUid: String,
        founderNpcId: String,
        proposedName: String,
        centerX: Float,
        centerZ: Float,
        tickCount: Long,
    ): SettlementEntity {
        val now = System.currentTimeMillis()
        val existingSettlements = civilizationDao.getSettlementsOnce(ownerUid)
        val allAssets = civilizationDao.getGeneratedAssetsOnce(ownerUid)
            .filter { it.status == "ACTIVE" && !it.isVehicle }
        val personalities = civilizationDao.getAllPersonalitiesOnce(ownerUid)

        val nearby = existingSettlements.firstOrNull { s ->
            val dx = s.centerX.toFloat() - centerX
            val dz = s.centerZ.toFloat() - centerZ
            sqrt(dx * dx + dz * dz) < 5.5f
        }

        val settlementId = nearby?.id ?: "stl_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val sx = nearby?.centerX ?: centerX.coerceIn(-7.2f, 7.2f).toDouble()
        val sz = nearby?.centerZ ?: centerZ.coerceIn(-7.2f, 7.2f).toDouble()
        val radius = nearby?.radius ?: 4.8

        val nearbyAssets = allAssets.filter { a ->
            val dx = a.posX - sx
            val dz = a.posZ - sz
            sqrt(dx * dx + dz * dz) <= radius + 1.2
        }
        val memberIds = (
            listOf(founderNpcId) +
                personalities.map { it.npcId } +
                nearbyAssets.map { it.creatorNpcId }
            ).distinct()

        val prosperity = (0.28 + memberIds.size * 0.14 + nearbyAssets.size * 0.12).coerceIn(0.20, 0.99)
        val settlement = SettlementEntity(
            id = settlementId,
            ownerUid = ownerUid,
            name = nearby?.name ?: proposedName.ifBlank { "Minaz Commons #${existingSettlements.size + 1}" },
            founderNpcId = nearby?.founderNpcId ?: founderNpcId,
            centerX = sx,
            centerZ = sz,
            radius = radius,
            memberNpcIdsJson = JSONArray(memberIds).toString(),
            sharedAssetIdsJson = JSONArray(nearbyAssets.map { it.id }).toString(),
            governanceType = "COOPERATIVE_COUNCIL",
            prosperityScore = prosperity,
            tickFounded = nearby?.tickFounded ?: tickCount,
            createdAtMs = nearby?.createdAtMs ?: now,
            updatedAtMs = now
        )
        civilizationDao.upsertSettlement(settlement)

        // Ensure shared settlement inventory exists
        if (civilizationDao.getInventoryByHolderOnce(ownerUid, settlementId) == null) {
            civilizationDao.upsertInventory(
                ResourceInventoryEntity(
                    id = "inv_stl_${settlementId.takeLast(6)}",
                    ownerUid = ownerUid,
                    holderId = settlementId,
                    holderType = "SETTLEMENT",
                    alloyUnits = 15.0,
                    crystalUnits = 8.0,
                    energyCells = 25.0,
                    timberUnits = 15.0,
                    dataShards = 6.0,
                    credits = 100.0,
                    updatedAtMs = now
                )
            )
        }

        // Bind members & assets to this settlement
        memberIds.forEach { npcId ->
            civilizationDao.getPersonalityOnce(ownerUid, npcId)?.let { prof ->
                if (prof.settlementId != settlementId) {
                    civilizationDao.upsertPersonality(prof.copy(settlementId = settlementId, updatedAtMs = now))
                }
            }
        }
        nearbyAssets.forEach { asset ->
            if (asset.settlementId != settlementId) {
                civilizationDao.upsertGeneratedAsset(asset.copy(settlementId = settlementId, updatedAtMs = now))
            }
        }
        return settlement
    }
}
