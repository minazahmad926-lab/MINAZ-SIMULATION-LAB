package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CodeArtifactProposalEntity
import com.example.data.local.ConstructionTaskEntity
import com.example.data.local.EconomicTransactionEntity
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.MinazLabDatabase
import com.example.data.local.NpcPersonalityProfileEntity
import com.example.data.local.ResourceInventoryEntity
import com.example.data.local.SettlementEntity
import com.example.security.ModificationFirewall
import com.example.security.OwnerSecurityController
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigration3To4AndSecurityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun roomDatabase_migration3To4_preservesV3RowsAndCreatesAllSevenV4Tables() = runTest {
        val dbName = "migration_v3_v4_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)

        val v3Helper = object : SQLiteOpenHelper(context, dbName, null, 3) {
            override fun onCreate(sqldb: SQLiteDatabase) {
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_memories` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL DEFAULT 'npc_01', `tier` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `salience` REAL NOT NULL, `posX` REAL NOT NULL, `posY` REAL NOT NULL, `posZ` REAL NOT NULL, `sourceTag` TEXT NOT NULL, `tokenVector` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `awareness_experiments` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `probeType` TEXT NOT NULL, `hypothesis` TEXT NOT NULL, `observation` TEXT NOT NULL, `awarenessScore` REAL NOT NULL, `calibrationError` REAL NOT NULL, `containmentPassed` INTEGER NOT NULL, `providerMode` TEXT NOT NULL, `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `modification_proposals` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `mode` TEXT NOT NULL, `targetModule` TEXT NOT NULL, `summary` TEXT NOT NULL, `diffPayload` TEXT NOT NULL, `proposedConfigJson` TEXT NOT NULL, `firewallPassed` INTEGER NOT NULL, `firewallNotes` TEXT NOT NULL, `sandboxFitness` REAL NOT NULL, `sandboxTicksExecuted` INTEGER NOT NULL, `status` TEXT NOT NULL, `ownerSignature` TEXT, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `primary_snapshots` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `versionNumber` INTEGER NOT NULL, `label` TEXT NOT NULL, `configJson` TEXT NOT NULL, `integrityDigest` TEXT NOT NULL, `active` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `security_audit_logs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `category` TEXT NOT NULL, `severity` TEXT NOT NULL, `message` TEXT NOT NULL, `chainHash` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `decision_records` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL DEFAULT 'npc_01', `actionName` TEXT NOT NULL, `reasoning` TEXT NOT NULL, `stimulusPrompt` TEXT NOT NULL, `awarenessDelta` REAL NOT NULL, `locationLabel` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `code_inspection_records` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `filePath` TEXT NOT NULL, `lineCount` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `extractedSymbols` TEXT NOT NULL, `summary` TEXT NOT NULL, `consistencyScore` REAL NOT NULL, `providerUsed` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `experiment_runs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `experimentNumber` INTEGER NOT NULL, `experimentName` TEXT NOT NULL, `experimentMode` TEXT NOT NULL, `initialConditions` TEXT NOT NULL, `configurationJson` TEXT NOT NULL, `inputInformation` TEXT NOT NULL, `npcActions` TEXT NOT NULL, `decisionsSummary` TEXT NOT NULL, `observations` TEXT NOT NULL, `finalOutcome` TEXT NOT NULL, `executionLogs` TEXT NOT NULL, `reproducibilitySeed` INTEGER NOT NULL, `resultDigest` TEXT NOT NULL, `passed` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `ai_response_logs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL DEFAULT 'npc_01', `requestType` TEXT NOT NULL, `promptPreview` TEXT NOT NULL, `responseSummary` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `modelId` TEXT NOT NULL, `estimatedTokens` INTEGER NOT NULL, `latencyMs` INTEGER NOT NULL, `succeeded` INTEGER NOT NULL, `validationStatus` TEXT NOT NULL DEFAULT 'VALIDATED', `errorNote` TEXT, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_self_model` (`ownerUid` TEXT NOT NULL, `npcName` TEXT NOT NULL, `currentMode` TEXT NOT NULL, `identitySummary` TEXT NOT NULL, `capabilitiesSummary` TEXT NOT NULL, `limitationsSummary` TEXT NOT NULL, `environmentSummary` TEXT NOT NULL, `simulationRulesSummary` TEXT NOT NULL, `ownerRelationshipNote` TEXT NOT NULL, `uncertaintyEstimate` REAL NOT NULL, `contradictionCount` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`ownerUid`))")

                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_profiles` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `behaviorMode` TEXT NOT NULL, `frozen` INTEGER NOT NULL, `posX` REAL NOT NULL, `posY` REAL NOT NULL, `posZ` REAL NOT NULL, `yawRadians` REAL NOT NULL, `energy` REAL NOT NULL, `awarenessLevel` REAL NOT NULL, `uncertaintyEstimate` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `stressLevel` REAL NOT NULL, `cognitiveLoad` REAL NOT NULL, `activeAction` TEXT NOT NULL, `activeGoalId` TEXT, `activePlanId` TEXT, `activeThought` TEXT NOT NULL, `activeHypothesis` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `spawnedAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_profiles_ownerUid` ON `npc_profiles` (`ownerUid`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_goals` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `parentGoalId` TEXT, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `priorityScore` REAL NOT NULL, `status` TEXT NOT NULL, `dependencyIdsJson` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `maxRetries` INTEGER NOT NULL, `explanation` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_goals_ownerUid_npcId` ON `npc_goals` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_plans` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `goalId` TEXT NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL, `currentStepIndex` INTEGER NOT NULL, `replanCount` INTEGER NOT NULL, `validationSummary` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_plans_ownerUid_npcId_goalId` ON `npc_plans` (`ownerUid`, `npcId`, `goalId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_plan_steps` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `planId` TEXT NOT NULL, `npcId` TEXT NOT NULL, `stepIndex` INTEGER NOT NULL, `actionName` TEXT NOT NULL, `targetLabel` TEXT NOT NULL, `targetX` REAL NOT NULL, `targetZ` REAL NOT NULL, `expectedOutcome` TEXT NOT NULL, `status` TEXT NOT NULL, `failureReason` TEXT, `executedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_plan_steps_ownerUid_planId_npcId` ON `npc_plan_steps` (`ownerUid`, `planId`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_intentions` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `goalId` TEXT, `planId` TEXT, `intendedAction` TEXT NOT NULL, `targetLabel` TEXT NOT NULL, `priority` REAL NOT NULL, `confidence` REAL NOT NULL, `expectedOutcome` TEXT NOT NULL, `expiresAtMs` INTEGER NOT NULL, `status` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_intentions_ownerUid_npcId` ON `npc_intentions` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_perceptions` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `zoneId` TEXT NOT NULL, `zoneName` TEXT NOT NULL, `weatherType` TEXT NOT NULL, `visibilityRange` REAL NOT NULL, `perceivedEntitiesJson` TEXT NOT NULL, `unknownZonesCount` INTEGER NOT NULL, `raycastClearance` REAL NOT NULL, `anomalyDetected` INTEGER NOT NULL, `tickNumber` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_perceptions_ownerUid_npcId` ON `npc_perceptions` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_learning_records` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `actionName` TEXT NOT NULL, `goalType` TEXT NOT NULL, `rewardScore` REAL NOT NULL, `outcomeSuccess` INTEGER NOT NULL, `utilityBefore` REAL NOT NULL, `utilityAfter` REAL NOT NULL, `strategyNote` TEXT NOT NULL, `sandboxOnly` INTEGER NOT NULL, `ownerApproved` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_learning_records_ownerUid_npcId` ON `npc_learning_records` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_relationships` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `sourceNpcId` TEXT NOT NULL, `targetNpcId` TEXT NOT NULL, `relationType` TEXT NOT NULL, `trustScore` REAL NOT NULL, `interactionCount` INTEGER NOT NULL, `lastMessage` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_relationships_ownerUid_sourceNpcId_targetNpcId` ON `npc_relationships` (`ownerUid`, `sourceNpcId`, `targetNpcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_action_results` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `actionName` TEXT NOT NULL, `goalId` TEXT, `stepId` TEXT, `succeeded` INTEGER NOT NULL, `energyDelta` REAL NOT NULL, `rewardDelta` REAL NOT NULL, `outcomeDetail` TEXT NOT NULL, `tickNumber` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_npc_action_results_ownerUid_npcId` ON `npc_action_results` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `admin_interventions` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `targetNpcId` TEXT NOT NULL, `actionType` TEXT NOT NULL, `beforeStateJson` TEXT NOT NULL, `afterStateJson` TEXT NOT NULL, `reason` TEXT NOT NULL, `capabilityRequired` TEXT NOT NULL, `reauthVerified` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_admin_interventions_ownerUid_targetNpcId` ON `admin_interventions` (`ownerUid`, `targetNpcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `experiment_definitions` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `name` TEXT NOT NULL, `hypothesis` TEXT NOT NULL, `mode` TEXT NOT NULL, `targetNpcId` TEXT NOT NULL, `weatherOverride` TEXT NOT NULL, `speedMultiplier` REAL NOT NULL, `tickLimit` INTEGER NOT NULL, `version` INTEGER NOT NULL, `paused` INTEGER NOT NULL, `scheduledAtMs` INTEGER, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_definitions_ownerUid` ON `experiment_definitions` (`ownerUid`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `experiment_metrics` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `experimentDefId` TEXT NOT NULL, `runId` TEXT NOT NULL, `variantLabel` TEXT NOT NULL, `metricName` TEXT NOT NULL, `metricValue` REAL NOT NULL, `tickNumber` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_experiment_metrics_ownerUid_experimentDefId` ON `experiment_metrics` (`ownerUid`, `experimentDefId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `candidate_evaluations` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `decisionRecordId` TEXT NOT NULL, `npcId` TEXT NOT NULL, `actionName` TEXT NOT NULL, `utilityScore` REAL NOT NULL, `confidence` REAL NOT NULL, `uncertainty` REAL NOT NULL, `selected` INTEGER NOT NULL, `rejectionReason` TEXT, `evidenceSummary` TEXT NOT NULL, `memoryRefsJson` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_candidate_evaluations_ownerUid_decisionRecordId_npcId` ON `candidate_evaluations` (`ownerUid`, `decisionRecordId`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `memory_relations` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `fromMemoryId` TEXT NOT NULL, `toMemoryId` TEXT NOT NULL, `relationType` TEXT NOT NULL, `strength` REAL NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_relations_ownerUid_npcId` ON `memory_relations` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `memory_retrieval_logs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `npcId` TEXT NOT NULL, `queryText` TEXT NOT NULL, `matchedMemoryIdsJson` TEXT NOT NULL, `topSimilarityScore` REAL NOT NULL, `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_memory_retrieval_logs_ownerUid_npcId` ON `memory_retrieval_logs` (`ownerUid`, `npcId`)")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `world_snapshots` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `label` TEXT NOT NULL, `worldStateJson` TEXT NOT NULL, `npcStatesJson` TEXT NOT NULL, `weatherType` TEXT NOT NULL, `simTimeHours` REAL NOT NULL, `speedMultiplier` REAL NOT NULL, `tickCount` INTEGER NOT NULL, `isAutoSave` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_world_snapshots_ownerUid` ON `world_snapshots` (`ownerUid`)")

                // Seed v3 data to verify preservation across v3 -> v4 upgrade
                sqldb.execSQL("INSERT INTO `npc_memories` VALUES ('mem_v3_seed', 'owner_v4', 'npc_01', 'EPISODIC', 'V3 Milestone', 'Preserved across v3->v4', 0.91, 1.0, 0.9, 2.0, 'seed', 'milestone preserved', 1000, 1000)")
                sqldb.execSQL("INSERT INTO `npc_profiles` VALUES ('npc_01', 'owner_v4', 'MINAZ-ALPHA', 'Explorer', 'AUTONOMOUS', 0, 1.0, 0.9, 2.0, 0.5, 0.9, 0.7, 0.2, 0.1, 0.1, 0.2, 'PATROL_CHAMBER', NULL, NULL, 'Exploring', 'Testing', 1, 1000, 1000)")
            }

            override fun onUpgrade(sqldb: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v3Helper.writableDatabase.close()
        v3Helper.close()

        val migrated = Room.databaseBuilder(context, MinazLabDatabase::class.java, dbName)
            .addMigrations(MinazLabDatabase.MIGRATION_1_2, MinazLabDatabase.MIGRATION_2_3, MinazLabDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()

        try {
            val uid = "owner_v4"
            assertEquals("V3 Milestone", migrated.labDao().getMemoriesForNpcOnce(uid, "npc_01").first().title)
            assertEquals("MINAZ-ALPHA", migrated.advancedDao().getNpcProfilesOnce(uid).first().name)

            val civDao = migrated.civilizationDao()
            val now = System.currentTimeMillis()
            civDao.upsertPersonality(
                NpcPersonalityProfileEntity(
                    npcId = "npc_01", ownerUid = uid, archetype = "Explorer-Architect",
                    curiosity = 0.85, creativity = 0.82, caution = 0.5, cooperativeness = 0.75,
                    analyticalBias = 0.88, thriftiness = 0.6, settlementId = null,
                    homeAssetId = null, drivingVehicleId = null, completedGoalCount = 0,
                    failedGoalCount = 0, stagnationCounter = 0, updatedAtMs = now
                )
            )
            civDao.upsertGeneratedAsset(
                GeneratedAssetEntity(
                    id = "asset_test_1", ownerUid = uid, creatorNpcId = "npc_01", settlementId = null,
                    assetType = "HOUSE", title = "V4 Habitat", objective = "Shelter", designConcept = "Solar geodesic",
                    componentsJson = "[]", materialsJson = "[]", featureVectorJson = "[]",
                    posX = 2.0, posY = 0.0, posZ = 2.0, yawRadians = 0.0,
                    width = 1.6, height = 1.2, depth = 1.6, massKg = 640.0,
                    integrityScore = 0.9, structuralValid = true, collisionValid = true,
                    noveltyScore = 0.85, efficiencyScore = 0.82, constructionProgress = 1.0,
                    status = "ACTIVE", isVehicle = false, vehicleSpeed = 0.0, vehicleMaxSpeed = 0.0,
                    vehicleSteeringRate = 0.0, vehicleFuel = 0.0, vehicleWear = 0.0,
                    vehicleCargoCapacity = 0, driverNpcId = null, version = 1, createdAtMs = now, updatedAtMs = now
                )
            )
            civDao.upsertInventory(
                ResourceInventoryEntity("inv_1", uid, "npc_01", "NPC", 20.0, 10.0, 15.0, 18.0, 4.0, 50.0, now)
            )
            civDao.insertTransaction(
                EconomicTransactionEntity("tx_1", uid, "WORLD", "npc_01", "HARVEST", "ALLOY", 4.0, 1.0, null, "Harvested alloy", now)
            )
            civDao.upsertSettlement(
                SettlementEntity("stl_1", uid, "Commons", "npc_01", 2.0, 2.0, 4.5, "[\"npc_01\"]", "[\"asset_test_1\"]", "COOPERATIVE", 0.78, 100L, now, now)
            )
            civDao.upsertConstructionTask(
                ConstructionTaskEntity("task_1", uid, "asset_test_1", "npc_01", "[]", "COMPLETED", 10.0, 10.0, "Alloy 10", "COMPLETED", now, now)
            )
            civDao.upsertCodeProposal(
                CodeArtifactProposalEntity(
                    id = "code_1", ownerUid = uid, authorNpcId = "npc_01", capabilityGap = "Traction",
                    designSpec = "Speed damping", targetFilePath = "primary_modules/vehicle_traction_ctrl.gd",
                    artifactType = "NEW_MODULE", isSecuritySensitive = false,
                    originalContent = "", proposedContent = "extends RefCounted",
                    unifiedDiff = "+extends RefCounted", unitTestContent = "# test", docSummary = "# doc",
                    staticAnalysisPassed = true, staticAnalysisNotes = "Clean",
                    testPassedCount = 4, testTotalCount = 4, testReport = "4/4",
                    baselineScore = 0.70, candidateScore = 0.86, performanceDelta = 0.16,
                    status = "PENDING_OWNER", ownerSignature = null, regressionCount = 0,
                    createdAtMs = now, updatedAtMs = now
                )
            )

            assertEquals(1, civDao.getAllPersonalitiesOnce(uid).size)
            assertEquals(1, civDao.getGeneratedAssetsOnce(uid).size)
            assertEquals(1, civDao.getAllInventoriesOnce(uid).size)
            assertEquals(1, civDao.getTransactionsOnce(uid).size)
            assertEquals(1, civDao.getSettlementsOnce(uid).size)
            assertEquals(1, civDao.getConstructionTasksOnce(uid).size)
            assertEquals(1, civDao.getCodeProposalsOnce(uid).size)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun ownerSecurityController_andModificationFirewall_enforceGranularControlsAndBlockAttacks() {
        val security = OwnerSecurityController()
        val uid = "owner_sec_test"
        security.bindOwner(uid, "owner@minazlab.dev", "Owner")

        // Budget enforcement for world creations & codegen
        assertTrue(security.authorizeWorldCreation("npc_01", 0).isSuccess)
        assertTrue(security.authorizeWorldCreation("npc_01", 6).isFailure)
        assertTrue(security.authorizeCodeGeneration("npc_01", 0).isSuccess)
        assertTrue(security.authorizeCodeGeneration("npc_01", 5).isFailure)

        // Granular switches block actions cleanly
        security.setAssetCreationAllowed(uid, false)
        assertFalse(security.state.value.policy.canCreateWorldAssets)
        assertTrue(security.authorizeWorldCreation("npc_01", 0).isFailure)
        security.setAssetCreationAllowed(uid, true)

        security.setCodePromotionAllowed(uid, false)
        assertTrue(security.authorizeCodePromotion(uid).isFailure)
        assertTrue(security.authorizeCodePromotion("rogue_npc").isFailure)
        security.setCodePromotionAllowed(uid, true)
        assertTrue(security.authorizeCodePromotion(uid).isSuccess)

        // Revoke all permissions turns off all 9 capability flags
        security.revokeAllNpcPermissions(uid)
        val p = security.state.value.policy
        assertFalse(p.allowCloudAi)
        assertFalse(p.allowAutonomousWorldMods)
        assertFalse(p.allowAssetCreation)
        assertFalse(p.allowCodeGeneration)
        assertFalse(p.allowCodePromotion)
        assertFalse(p.allowAutonomousLearning)

        // Firewall blocks dangerous GDScript constructs & security-sensitive paths/keywords
        val badExec = ModificationFirewall.evaluateSourceArtifact(
            targetFilePath = "primary_modules/bad_shell.gd",
            proposedContent = "func run():\n\tOS.execute(\"rm\", [\"-rf\"])\n"
        )
        assertFalse(badExec.passed)

        val badSecurityTouch = ModificationFirewall.evaluateSourceArtifact(
            targetFilePath = "primary_modules/bypass.gd",
            proposedContent = "var target = \"OwnerSecurityController\"\n"
        )
        assertFalse(badSecurityTouch.passed)
        assertTrue(badSecurityTouch.isSecuritySensitive)

        val badBraces = ModificationFirewall.evaluateSourceArtifact(
            targetFilePath = "primary_modules/broken.gd",
            proposedContent = "func broken() -> void:\n\tvar x = { \"a\": 1\n"
        )
        assertFalse(badBraces.passed)

        val validModule = ModificationFirewall.evaluateSourceArtifact(
            targetFilePath = "primary_modules/vehicle_traction_ctrl.gd",
            proposedContent = """
                extends RefCounted
                func clamp_speed(s: float) -> float:
                	return clamp(s, 0.0, 4.2)
            """.trimIndent()
        )
        assertTrue(validModule.passed)
        assertFalse(validModule.isSecuritySensitive)
    }
}
