package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CivilizationDao {

    // Personality Profiles
    @Query("SELECT * FROM npc_personality_profiles WHERE ownerUid = :uid ORDER BY npcId ASC")
    fun observePersonalities(uid: String): Flow<List<NpcPersonalityProfileEntity>>

    @Query("SELECT * FROM npc_personality_profiles WHERE ownerUid = :uid AND npcId = :npcId LIMIT 1")
    suspend fun getPersonalityOnce(uid: String, npcId: String): NpcPersonalityProfileEntity?

    @Query("SELECT * FROM npc_personality_profiles WHERE ownerUid = :uid ORDER BY npcId ASC")
    suspend fun getAllPersonalitiesOnce(uid: String): List<NpcPersonalityProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonality(profile: NpcPersonalityProfileEntity)

    // Generated Assets (Houses, Vehicles, Tools, Machines, Infrastructure)
    @Query("SELECT * FROM generated_assets WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    fun observeGeneratedAssets(uid: String): Flow<List<GeneratedAssetEntity>>

    @Query("SELECT * FROM generated_assets WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    suspend fun getGeneratedAssetsOnce(uid: String): List<GeneratedAssetEntity>

    @Query("SELECT * FROM generated_assets WHERE id = :id AND ownerUid = :uid LIMIT 1")
    suspend fun getGeneratedAssetById(id: String, uid: String): GeneratedAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeneratedAsset(asset: GeneratedAssetEntity)

    @Query("DELETE FROM generated_assets WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteGeneratedAsset(id: String, uid: String)

    // Resource Inventories
    @Query("SELECT * FROM resource_inventories WHERE ownerUid = :uid ORDER BY holderType ASC, holderId ASC")
    fun observeInventories(uid: String): Flow<List<ResourceInventoryEntity>>

    @Query("SELECT * FROM resource_inventories WHERE ownerUid = :uid AND holderId = :holderId LIMIT 1")
    suspend fun getInventoryByHolderOnce(uid: String, holderId: String): ResourceInventoryEntity?

    @Query("SELECT * FROM resource_inventories WHERE ownerUid = :uid")
    suspend fun getAllInventoriesOnce(uid: String): List<ResourceInventoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInventory(inventory: ResourceInventoryEntity)

    // Economic Transactions
    @Query("SELECT * FROM economic_transactions WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 200")
    fun observeTransactions(uid: String): Flow<List<EconomicTransactionEntity>>

    @Query("SELECT * FROM economic_transactions WHERE ownerUid = :uid ORDER BY createdAtMs DESC")
    suspend fun getTransactionsOnce(uid: String): List<EconomicTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: EconomicTransactionEntity)

    // Settlements
    @Query("SELECT * FROM settlements WHERE ownerUid = :uid ORDER BY prosperityScore DESC, createdAtMs ASC")
    fun observeSettlements(uid: String): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlements WHERE ownerUid = :uid ORDER BY createdAtMs ASC")
    suspend fun getSettlementsOnce(uid: String): List<SettlementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettlement(settlement: SettlementEntity)

    // Construction Tasks
    @Query("SELECT * FROM construction_tasks WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    fun observeConstructionTasks(uid: String): Flow<List<ConstructionTaskEntity>>

    @Query("SELECT * FROM construction_tasks WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    suspend fun getConstructionTasksOnce(uid: String): List<ConstructionTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConstructionTask(task: ConstructionTaskEntity)

    // Self-Developed Code Artifact Proposals
    @Query("SELECT * FROM code_artifact_proposals WHERE ownerUid = :uid ORDER BY updatedAtMs DESC LIMIT 120")
    fun observeCodeProposals(uid: String): Flow<List<CodeArtifactProposalEntity>>

    @Query("SELECT * FROM code_artifact_proposals WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    suspend fun getCodeProposalsOnce(uid: String): List<CodeArtifactProposalEntity>

    @Query("SELECT * FROM code_artifact_proposals WHERE id = :id AND ownerUid = :uid LIMIT 1")
    suspend fun getCodeProposalById(id: String, uid: String): CodeArtifactProposalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCodeProposal(proposal: CodeArtifactProposalEntity)
}
