package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MinazLabDao {
    @Query("SELECT * FROM npc_memories WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    fun observeMemories(uid: String): Flow<List<NpcMemoryEntity>>

    @Query("SELECT * FROM npc_memories WHERE ownerUid = :uid AND npcId = :npcId ORDER BY updatedAtMs DESC")
    suspend fun getMemoriesForNpcOnce(uid: String, npcId: String): List<NpcMemoryEntity>

    @Query("SELECT * FROM npc_memories WHERE ownerUid = :uid AND tier = :tier ORDER BY updatedAtMs DESC")
    suspend fun getMemoriesByTier(uid: String, tier: String): List<NpcMemoryEntity>

    @Query("SELECT * FROM npc_memories WHERE ownerUid = :uid AND npcId = :npcId AND tier = :tier ORDER BY updatedAtMs DESC")
    suspend fun getMemoriesForNpcByTier(uid: String, npcId: String, tier: String): List<NpcMemoryEntity>

    @Query("SELECT * FROM npc_memories WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    suspend fun getAllMemoriesOnce(uid: String): List<NpcMemoryEntity>

    @Query("SELECT * FROM npc_memories WHERE id = :id AND ownerUid = :uid LIMIT 1")
    suspend fun getMemoryById(id: String, uid: String): NpcMemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: NpcMemoryEntity)

    @Query("DELETE FROM npc_memories WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteMemory(id: String, uid: String)

    @Query("DELETE FROM npc_memories WHERE ownerUid = :uid")
    suspend fun deleteAllMemoriesForOwner(uid: String)

    @Query("DELETE FROM npc_memories WHERE ownerUid = :uid AND npcId = :npcId")
    suspend fun deleteAllMemoriesForNpc(uid: String, npcId: String)

    @Query("DELETE FROM npc_memories WHERE ownerUid = :uid AND tier = 'WORKING' AND id NOT IN (SELECT id FROM npc_memories WHERE ownerUid = :uid AND tier = 'WORKING' ORDER BY updatedAtMs DESC LIMIT :maxKeep)")
    suspend fun trimWorkingMemory(uid: String, maxKeep: Int)

    @Query("DELETE FROM npc_memories WHERE ownerUid = :uid AND npcId = :npcId AND tier = 'WORKING' AND id NOT IN (SELECT id FROM npc_memories WHERE ownerUid = :uid AND npcId = :npcId AND tier = 'WORKING' ORDER BY updatedAtMs DESC LIMIT :maxKeep)")
    suspend fun trimWorkingMemoryForNpc(uid: String, npcId: String, maxKeep: Int)

    @Query("SELECT * FROM awareness_experiments WHERE ownerUid = :uid ORDER BY createdAtMs DESC")
    fun observeExperiments(uid: String): Flow<List<AwarenessExperimentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExperiment(experiment: AwarenessExperimentEntity)

    @Query("SELECT * FROM modification_proposals WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    fun observeProposals(uid: String): Flow<List<ModificationProposalEntity>>

    @Query("SELECT * FROM modification_proposals WHERE id = :id AND ownerUid = :uid LIMIT 1")
    suspend fun getProposal(id: String, uid: String): ModificationProposalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProposal(proposal: ModificationProposalEntity)

    @Query("SELECT * FROM primary_snapshots WHERE ownerUid = :uid ORDER BY versionNumber DESC")
    fun observeSnapshots(uid: String): Flow<List<PrimarySnapshotEntity>>

    @Query("SELECT * FROM primary_snapshots WHERE ownerUid = :uid ORDER BY versionNumber DESC")
    suspend fun getSnapshotsOnce(uid: String): List<PrimarySnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: PrimarySnapshotEntity)

    @Query("UPDATE primary_snapshots SET active = 0, updatedAtMs = :updatedAtMs WHERE ownerUid = :uid")
    suspend fun deactivateAllSnapshots(uid: String, updatedAtMs: Long)

    @Query("UPDATE primary_snapshots SET active = 1, updatedAtMs = :updatedAtMs WHERE id = :snapshotId AND ownerUid = :uid")
    suspend fun activateSnapshot(snapshotId: String, uid: String, updatedAtMs: Long)

    @Query("SELECT * FROM security_audit_logs WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 200")
    fun observeAuditLogs(uid: String): Flow<List<SecurityAuditEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditLog(event: SecurityAuditEntity)

    @Query("SELECT * FROM decision_records WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 200")
    fun observeDecisionRecords(uid: String): Flow<List<DecisionRecordEntity>>

    @Query("SELECT * FROM decision_records WHERE ownerUid = :uid ORDER BY createdAtMs DESC")
    suspend fun getDecisionRecordsOnce(uid: String): List<DecisionRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecisionRecord(record: DecisionRecordEntity)

    @Query("SELECT * FROM code_inspection_records WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 100")
    fun observeCodeInspections(uid: String): Flow<List<CodeInspectionRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCodeInspection(record: CodeInspectionRecordEntity)

    @Query("SELECT * FROM ai_response_logs WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 150")
    fun observeAiResponseLogs(uid: String): Flow<List<AiResponseLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAiResponseLog(log: AiResponseLogEntity)

    @Query("SELECT * FROM experiment_runs WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 100")
    fun observeExperimentRuns(uid: String): Flow<List<ExperimentRunEntity>>

    @Query("SELECT * FROM experiment_runs WHERE ownerUid = :uid ORDER BY createdAtMs DESC")
    suspend fun getExperimentRunsOnce(uid: String): List<ExperimentRunEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExperimentRun(run: ExperimentRunEntity)

    @Query("SELECT * FROM npc_self_model WHERE ownerUid = :uid LIMIT 1")
    fun observeSelfModel(uid: String): Flow<NpcSelfModelEntity?>

    @Query("SELECT * FROM npc_self_model WHERE ownerUid = :uid LIMIT 1")
    suspend fun getSelfModelOnce(uid: String): NpcSelfModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSelfModel(model: NpcSelfModelEntity)
}
