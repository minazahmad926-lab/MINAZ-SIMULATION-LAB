package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NpcMemoryEntity::class,
        AwarenessExperimentEntity::class,
        ModificationProposalEntity::class,
        PrimarySnapshotEntity::class,
        SecurityAuditEntity::class,
        DecisionRecordEntity::class,
        CodeInspectionRecordEntity::class,
        AiResponseLogEntity::class,
        ExperimentRunEntity::class,
        NpcSelfModelEntity::class,
        NpcProfileEntity::class,
        NpcGoalEntity::class,
        NpcPlanEntity::class,
        NpcPlanStepEntity::class,
        NpcIntentionEntity::class,
        NpcPerceptionEntity::class,
        NpcLearningRecordEntity::class,
        NpcRelationshipEntity::class,
        NpcActionResultEntity::class,
        AdminInterventionEntity::class,
        ExperimentDefinitionEntity::class,
        ExperimentMetricEntity::class,
        CandidateEvaluationEntity::class,
        MemoryRelationEntity::class,
        MemoryRetrievalLogEntity::class,
        WorldSnapshotEntity::class,
    ],
    version = 3,
    exportSchema = false
)
abstract class MinazLabDatabase : RoomDatabase() {
    abstract fun labDao(): MinazLabDao
    abstract fun advancedDao(): AdvancedLabDao

    companion object {
        @Volatile
        private var INSTANCE: MinazLabDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `decision_records` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `actionName` TEXT NOT NULL,
                        `reasoning` TEXT NOT NULL,
                        `stimulusPrompt` TEXT NOT NULL,
                        `awarenessDelta` REAL NOT NULL,
                        `locationLabel` TEXT NOT NULL,
                        `providerUsed` TEXT NOT NULL,
                        `latencyMs` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `code_inspection_records` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `lineCount` INTEGER NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `extractedSymbols` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `consistencyScore` REAL NOT NULL,
                        `providerUsed` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_response_logs` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `requestType` TEXT NOT NULL,
                        `promptPreview` TEXT NOT NULL,
                        `responseSummary` TEXT NOT NULL,
                        `providerUsed` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `estimatedTokens` INTEGER NOT NULL,
                        `latencyMs` INTEGER NOT NULL,
                        `succeeded` INTEGER NOT NULL,
                        `errorNote` TEXT,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `experiment_runs` (
                        `id` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `experimentNumber` INTEGER NOT NULL,
                        `experimentName` TEXT NOT NULL,
                        `experimentMode` TEXT NOT NULL,
                        `initialConditions` TEXT NOT NULL,
                        `configurationJson` TEXT NOT NULL,
                        `inputInformation` TEXT NOT NULL,
                        `npcActions` TEXT NOT NULL,
                        `decisionsSummary` TEXT NOT NULL,
                        `observations` TEXT NOT NULL,
                        `finalOutcome` TEXT NOT NULL,
                        `executionLogs` TEXT NOT NULL,
                        `reproducibilitySeed` INTEGER NOT NULL,
                        `resultDigest` TEXT NOT NULL,
                        `passed` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_self_model` (
                        `ownerUid` TEXT NOT NULL,
                        `npcName` TEXT NOT NULL,
                        `currentMode` TEXT NOT NULL,
                        `identitySummary` TEXT NOT NULL,
                        `capabilitiesSummary` TEXT NOT NULL,
                        `limitationsSummary` TEXT NOT NULL,
                        `environmentSummary` TEXT NOT NULL,
                        `simulationRulesSummary` TEXT NOT NULL,
                        `ownerRelationshipNote` TEXT NOT NULL,
                        `uncertaintyEstimate` REAL NOT NULL,
                        `contradictionCount` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`ownerUid`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `npc_memories` ADD COLUMN `npcId` TEXT NOT NULL DEFAULT 'npc_01'")
                db.execSQL("ALTER TABLE `decision_records` ADD COLUMN `npcId` TEXT NOT NULL DEFAULT 'npc_01'")
                db.execSQL("ALTER TABLE `ai_response_logs` ADD COLUMN `npcId` TEXT NOT NULL DEFAULT 'npc_01'")
                db.execSQL("ALTER TABLE `ai_response_logs` ADD COLUMN `validationStatus` TEXT NOT NULL DEFAULT 'VALIDATED'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_profiles` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `name` TEXT NOT NULL,
                        `role` TEXT NOT NULL, `behaviorMode` TEXT NOT NULL, `frozen` INTEGER NOT NULL,
                        `posX` REAL NOT NULL, `posY` REAL NOT NULL, `posZ` REAL NOT NULL, `yawRadians` REAL NOT NULL,
                        `energy` REAL NOT NULL, `awarenessLevel` REAL NOT NULL, `uncertaintyEstimate` REAL NOT NULL,
                        `emotionalValence` REAL NOT NULL, `stressLevel` REAL NOT NULL, `cognitiveLoad` REAL NOT NULL,
                        `activeAction` TEXT NOT NULL, `activeGoalId` TEXT, `activePlanId` TEXT,
                        `activeThought` TEXT NOT NULL, `activeHypothesis` TEXT NOT NULL,
                        `isPrimary` INTEGER NOT NULL, `spawnedAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_profiles_ownerUid` ON `npc_profiles` (`ownerUid`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_goals` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `parentGoalId` TEXT, `title` TEXT NOT NULL, `description` TEXT NOT NULL,
                        `priorityScore` REAL NOT NULL, `status` TEXT NOT NULL, `dependencyIdsJson` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL, `maxRetries` INTEGER NOT NULL, `explanation` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_goals_ownerUid_npcId` ON `npc_goals` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_plans` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `goalId` TEXT NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL,
                        `currentStepIndex` INTEGER NOT NULL, `replanCount` INTEGER NOT NULL,
                        `validationSummary` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_plans_ownerUid_npcId_goalId` ON `npc_plans` (`ownerUid`, `npcId`, `goalId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_plan_steps` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `planId` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `stepIndex` INTEGER NOT NULL, `actionName` TEXT NOT NULL, `targetLabel` TEXT NOT NULL,
                        `targetX` REAL NOT NULL, `targetZ` REAL NOT NULL, `expectedOutcome` TEXT NOT NULL,
                        `status` TEXT NOT NULL, `failureReason` TEXT, `executedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_plan_steps_ownerUid_planId_npcId` ON `npc_plan_steps` (`ownerUid`, `planId`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_intentions` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `goalId` TEXT, `planId` TEXT, `intendedAction` TEXT NOT NULL, `targetLabel` TEXT NOT NULL,
                        `priority` REAL NOT NULL, `confidence` REAL NOT NULL, `expectedOutcome` TEXT NOT NULL,
                        `expiresAtMs` INTEGER NOT NULL, `status` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_intentions_ownerUid_npcId` ON `npc_intentions` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_perceptions` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `zoneId` TEXT NOT NULL, `zoneName` TEXT NOT NULL, `weatherType` TEXT NOT NULL,
                        `visibilityRange` REAL NOT NULL, `perceivedEntitiesJson` TEXT NOT NULL,
                        `unknownZonesCount` INTEGER NOT NULL, `raycastClearance` REAL NOT NULL,
                        `anomalyDetected` INTEGER NOT NULL, `tickNumber` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_perceptions_ownerUid_npcId` ON `npc_perceptions` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_learning_records` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `actionName` TEXT NOT NULL, `goalType` TEXT NOT NULL, `rewardScore` REAL NOT NULL,
                        `outcomeSuccess` INTEGER NOT NULL, `utilityBefore` REAL NOT NULL, `utilityAfter` REAL NOT NULL,
                        `strategyNote` TEXT NOT NULL, `sandboxOnly` INTEGER NOT NULL, `ownerApproved` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_learning_records_ownerUid_npcId` ON `npc_learning_records` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_relationships` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `sourceNpcId` TEXT NOT NULL,
                        `targetNpcId` TEXT NOT NULL, `relationType` TEXT NOT NULL, `trustScore` REAL NOT NULL,
                        `interactionCount` INTEGER NOT NULL, `lastMessage` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_relationships_ownerUid_sourceNpcId_targetNpcId` ON `npc_relationships` (`ownerUid`, `sourceNpcId`, `targetNpcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_action_results` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `actionName` TEXT NOT NULL, `goalId` TEXT, `stepId` TEXT, `succeeded` INTEGER NOT NULL,
                        `energyDelta` REAL NOT NULL, `rewardDelta` REAL NOT NULL, `outcomeDetail` TEXT NOT NULL,
                        `tickNumber` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_action_results_ownerUid_npcId` ON `npc_action_results` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admin_interventions` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `targetNpcId` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL, `beforeStateJson` TEXT NOT NULL, `afterStateJson` TEXT NOT NULL,
                        `reason` TEXT NOT NULL, `capabilityRequired` TEXT NOT NULL,
                        `reauthVerified` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_admin_interventions_ownerUid_targetNpcId` ON `admin_interventions` (`ownerUid`, `targetNpcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `experiment_definitions` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `name` TEXT NOT NULL,
                        `hypothesis` TEXT NOT NULL, `mode` TEXT NOT NULL, `targetNpcId` TEXT NOT NULL,
                        `weatherOverride` TEXT NOT NULL, `speedMultiplier` REAL NOT NULL,
                        `tickLimit` INTEGER NOT NULL, `version` INTEGER NOT NULL, `paused` INTEGER NOT NULL,
                        `scheduledAtMs` INTEGER, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_definitions_ownerUid` ON `experiment_definitions` (`ownerUid`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `experiment_metrics` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `experimentDefId` TEXT NOT NULL,
                        `runId` TEXT NOT NULL, `variantLabel` TEXT NOT NULL, `metricName` TEXT NOT NULL,
                        `metricValue` REAL NOT NULL, `tickNumber` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_metrics_ownerUid_experimentDefId` ON `experiment_metrics` (`ownerUid`, `experimentDefId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `candidate_evaluations` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `decisionRecordId` TEXT NOT NULL,
                        `npcId` TEXT NOT NULL, `actionName` TEXT NOT NULL, `utilityScore` REAL NOT NULL,
                        `confidence` REAL NOT NULL, `uncertainty` REAL NOT NULL, `selected` INTEGER NOT NULL,
                        `rejectionReason` TEXT, `evidenceSummary` TEXT NOT NULL, `memoryRefsJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_candidate_evaluations_ownerUid_decisionRecordId_npcId` ON `candidate_evaluations` (`ownerUid`, `decisionRecordId`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_relations` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `fromMemoryId` TEXT NOT NULL, `toMemoryId` TEXT NOT NULL,
                        `relationType` TEXT NOT NULL, `strength` REAL NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_relations_ownerUid_npcId` ON `memory_relations` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_retrieval_logs` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL,
                        `queryText` TEXT NOT NULL, `matchedMemoryIdsJson` TEXT NOT NULL,
                        `topSimilarityScore` REAL NOT NULL, `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_retrieval_logs_ownerUid_npcId` ON `memory_retrieval_logs` (`ownerUid`, `npcId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `world_snapshots` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `label` TEXT NOT NULL,
                        `worldStateJson` TEXT NOT NULL, `npcStatesJson` TEXT NOT NULL,
                        `weatherType` TEXT NOT NULL, `simTimeHours` REAL NOT NULL,
                        `speedMultiplier` REAL NOT NULL, `tickCount` INTEGER NOT NULL,
                        `isAutoSave` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_world_snapshots_ownerUid` ON `world_snapshots` (`ownerUid`)")
            }
        }

        fun getInstance(context: Context): MinazLabDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MinazLabDatabase::class.java,
                    "minaz_sim_lab.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
