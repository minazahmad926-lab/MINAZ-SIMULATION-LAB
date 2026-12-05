package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AdvancedLabDao {

    // NPC Profiles (Multi-Agent)
    @Query("SELECT * FROM npc_profiles WHERE ownerUid = :uid ORDER BY isPrimary DESC, spawnedAtMs ASC")
    fun observeNpcProfiles(uid: String): Flow<List<NpcProfileEntity>>

    @Query("SELECT * FROM npc_profiles WHERE ownerUid = :uid ORDER BY isPrimary DESC, spawnedAtMs ASC")
    suspend fun getNpcProfilesOnce(uid: String): List<NpcProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNpcProfile(profile: NpcProfileEntity)

    @Query("DELETE FROM npc_profiles WHERE id = :npcId AND ownerUid = :uid")
    suspend fun deleteNpcProfile(npcId: String, uid: String)

    // Goals
    @Query("SELECT * FROM npc_goals WHERE ownerUid = :uid ORDER BY priorityScore DESC, updatedAtMs DESC")
    fun observeGoals(uid: String): Flow<List<NpcGoalEntity>>

    @Query("SELECT * FROM npc_goals WHERE ownerUid = :uid AND npcId = :npcId ORDER BY priorityScore DESC, updatedAtMs DESC")
    suspend fun getGoalsForNpcOnce(uid: String, npcId: String): List<NpcGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: NpcGoalEntity)

    @Query("DELETE FROM npc_goals WHERE ownerUid = :uid AND npcId = :npcId")
    suspend fun deleteGoalsForNpc(uid: String, npcId: String)

    // Plans & Steps
    @Query("SELECT * FROM npc_plans WHERE ownerUid = :uid ORDER BY updatedAtMs DESC LIMIT 100")
    fun observePlans(uid: String): Flow<List<NpcPlanEntity>>

    @Query("SELECT * FROM npc_plans WHERE ownerUid = :uid AND npcId = :npcId ORDER BY updatedAtMs DESC")
    suspend fun getPlansForNpcOnce(uid: String, npcId: String): List<NpcPlanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: NpcPlanEntity)

    @Query("SELECT * FROM npc_plan_steps WHERE ownerUid = :uid ORDER BY stepIndex ASC")
    fun observeAllPlanSteps(uid: String): Flow<List<NpcPlanStepEntity>>

    @Query("SELECT * FROM npc_plan_steps WHERE ownerUid = :uid AND planId = :planId ORDER BY stepIndex ASC")
    suspend fun getPlanStepsOnce(uid: String, planId: String): List<NpcPlanStepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlanSteps(steps: List<NpcPlanStepEntity>)

    // Intentions
    @Query("SELECT * FROM npc_intentions WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 120")
    fun observeIntentions(uid: String): Flow<List<NpcIntentionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIntention(intention: NpcIntentionEntity)

    @Query("UPDATE npc_intentions SET status = :status WHERE ownerUid = :uid AND npcId = :npcId AND status = 'ACTIVE'")
    suspend fun closeActiveIntentions(uid: String, npcId: String, status: String)

    // Perceptions
    @Query("SELECT * FROM npc_perceptions WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 80")
    fun observePerceptions(uid: String): Flow<List<NpcPerceptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerception(perception: NpcPerceptionEntity)

    // Learning Records
    @Query("SELECT * FROM npc_learning_records WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 160")
    fun observeLearningRecords(uid: String): Flow<List<NpcLearningRecordEntity>>

    @Query("SELECT * FROM npc_learning_records WHERE ownerUid = :uid AND npcId = :npcId ORDER BY createdAtMs DESC")
    suspend fun getLearningRecordsForNpcOnce(uid: String, npcId: String): List<NpcLearningRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLearningRecord(record: NpcLearningRecordEntity)

    @Query("UPDATE npc_learning_records SET ownerApproved = 1 WHERE ownerUid = :uid AND npcId = :npcId AND ownerApproved = 0")
    suspend fun approvePendingLearningForNpc(uid: String, npcId: String)

    // Multi-agent Relationships
    @Query("SELECT * FROM npc_relationships WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    fun observeRelationships(uid: String): Flow<List<NpcRelationshipEntity>>

    @Query("SELECT * FROM npc_relationships WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    suspend fun getRelationshipsOnce(uid: String): List<NpcRelationshipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRelationship(relationship: NpcRelationshipEntity)

    // Action Results
    @Query("SELECT * FROM npc_action_results WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 180")
    fun observeActionResults(uid: String): Flow<List<NpcActionResultEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActionResult(result: NpcActionResultEntity)

    // Admin Interventions Audit
    @Query("SELECT * FROM admin_interventions WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 150")
    fun observeAdminInterventions(uid: String): Flow<List<AdminInterventionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdminIntervention(intervention: AdminInterventionEntity)

    // Custom Experiment Definitions & Metrics
    @Query("SELECT * FROM experiment_definitions WHERE ownerUid = :uid ORDER BY updatedAtMs DESC")
    fun observeExperimentDefinitions(uid: String): Flow<List<ExperimentDefinitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExperimentDefinition(definition: ExperimentDefinitionEntity)

    @Query("DELETE FROM experiment_definitions WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteExperimentDefinition(id: String, uid: String)

    @Query("SELECT * FROM experiment_metrics WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 300")
    fun observeExperimentMetrics(uid: String): Flow<List<ExperimentMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExperimentMetric(metric: ExperimentMetricEntity)

    // Candidate Evaluations (Decision Explainability)
    @Query("SELECT * FROM candidate_evaluations WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 300")
    fun observeCandidateEvaluations(uid: String): Flow<List<CandidateEvaluationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCandidateEvaluations(evaluations: List<CandidateEvaluationEntity>)

    // Memory Graph Relations & Retrieval Logs
    @Query("SELECT * FROM memory_relations WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 200")
    fun observeMemoryRelations(uid: String): Flow<List<MemoryRelationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemoryRelation(relation: MemoryRelationEntity)

    @Query("SELECT * FROM memory_retrieval_logs WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 120")
    fun observeMemoryRetrievalLogs(uid: String): Flow<List<MemoryRetrievalLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemoryRetrievalLog(log: MemoryRetrievalLogEntity)

    // World Save/Load Snapshots
    @Query("SELECT * FROM world_snapshots WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 40")
    fun observeWorldSnapshots(uid: String): Flow<List<WorldSnapshotEntity>>

    @Query("SELECT * FROM world_snapshots WHERE ownerUid = :uid ORDER BY createdAtMs DESC LIMIT 1")
    suspend fun getLatestWorldSnapshotOnce(uid: String): WorldSnapshotEntity?

    @Query("SELECT * FROM world_snapshots WHERE id = :id AND ownerUid = :uid LIMIT 1")
    suspend fun getWorldSnapshotById(id: String, uid: String): WorldSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorldSnapshot(snapshot: WorldSnapshotEntity)

    @Query("DELETE FROM world_snapshots WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteWorldSnapshot(id: String, uid: String)
}
