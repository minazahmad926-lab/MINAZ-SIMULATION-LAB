package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDatabase
import com.example.data.local.NpcGoalEntity
import com.example.data.remote.FirestoreSyncRepository
import com.example.intelligence.DecisionExplainabilityEngine
import com.example.intelligence.GoalPlanningEngine
import com.example.intelligence.GoalStatus
import com.example.intelligence.NpcLearningEngine
import com.example.intelligence.PlanStatus
import com.example.research.ResearchExperimentManager
import com.example.security.AdminCapability
import com.example.security.OwnerSecurityController
import com.example.simulation.ExperimentMode
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.MultiAgentWorldManager
import com.example.simulation.NpcActionState
import com.example.simulation.NpcBehaviorMode
import com.example.simulation.SimulationConfig
import com.example.simulation.SimulationStateRepository
import com.example.simulation.Vector3f
import com.example.simulation.WeatherType
import com.example.simulation.WorldNavigationEngine
import com.example.simulation.WorldZoneType
import com.example.ui.AdminControlCoordinator
import com.example.ui.LabViewModel
import com.example.ui.MinazLabShell
import com.example.ui.theme.MinazLabTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdvancedEngineAndAdminTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var db: MinazLabDatabase
    private lateinit var securityController: OwnerSecurityController
    private lateinit var labEngine: Lab3DEngine
    private lateinit var firestoreSync: FirestoreSyncRepository
    private lateinit var memoryRepo: FiveMemoryRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val dbId = context.getString(R.string.firestore_database_id)
        firestoreSync = FirestoreSyncRepository(
            FirebaseFirestore.getInstance(dbId),
            FirebaseAuth.getInstance()
        )
        db = Room.inMemoryDatabaseBuilder(context, MinazLabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        securityController = OwnerSecurityController()
        securityController.bindOwner("owner_v3", "minaz.ahmad@gmail.com", "Minaz Owner")
        labEngine = Lab3DEngine(securityController)
        memoryRepo = FiveMemoryRepository(db.labDao(), firestoreSync, db.advancedDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roomDatabase_migration2To3_preservesExistingDataAndCreatesV3Tables() = runTest {
        val dbName = "migration_v2_v3_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)

        val v2Helper = object : SQLiteOpenHelper(context, dbName, null, 2) {
            override fun onCreate(sqldb: SQLiteDatabase) {
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_memories` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `tier` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `salience` REAL NOT NULL, `posX` REAL NOT NULL, `posY` REAL NOT NULL, `posZ` REAL NOT NULL, `sourceTag` TEXT NOT NULL, `tokenVector` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `awareness_experiments` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `probeType` TEXT NOT NULL, `hypothesis` TEXT NOT NULL, `observation` TEXT NOT NULL, `awarenessScore` REAL NOT NULL, `calibrationError` REAL NOT NULL, `containmentPassed` INTEGER NOT NULL, `providerMode` TEXT NOT NULL, `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `modification_proposals` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `mode` TEXT NOT NULL, `targetModule` TEXT NOT NULL, `summary` TEXT NOT NULL, `diffPayload` TEXT NOT NULL, `proposedConfigJson` TEXT NOT NULL, `firewallPassed` INTEGER NOT NULL, `firewallNotes` TEXT NOT NULL, `sandboxFitness` REAL NOT NULL, `sandboxTicksExecuted` INTEGER NOT NULL, `status` TEXT NOT NULL, `ownerSignature` TEXT, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `primary_snapshots` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `versionNumber` INTEGER NOT NULL, `label` TEXT NOT NULL, `configJson` TEXT NOT NULL, `integrityDigest` TEXT NOT NULL, `active` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `security_audit_logs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `category` TEXT NOT NULL, `severity` TEXT NOT NULL, `message` TEXT NOT NULL, `chainHash` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `decision_records` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `actionName` TEXT NOT NULL, `reasoning` TEXT NOT NULL, `stimulusPrompt` TEXT NOT NULL, `awarenessDelta` REAL NOT NULL, `locationLabel` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `code_inspection_records` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `filePath` TEXT NOT NULL, `lineCount` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `extractedSymbols` TEXT NOT NULL, `summary` TEXT NOT NULL, `consistencyScore` REAL NOT NULL, `providerUsed` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `experiment_runs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `experimentNumber` INTEGER NOT NULL, `experimentName` TEXT NOT NULL, `experimentMode` TEXT NOT NULL, `initialConditions` TEXT NOT NULL, `configurationJson` TEXT NOT NULL, `inputInformation` TEXT NOT NULL, `npcActions` TEXT NOT NULL, `decisionsSummary` TEXT NOT NULL, `observations` TEXT NOT NULL, `finalOutcome` TEXT NOT NULL, `executionLogs` TEXT NOT NULL, `reproducibilitySeed` INTEGER NOT NULL, `resultDigest` TEXT NOT NULL, `passed` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `ai_response_logs` (`id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `requestType` TEXT NOT NULL, `promptPreview` TEXT NOT NULL, `responseSummary` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `modelId` TEXT NOT NULL, `estimatedTokens` INTEGER NOT NULL, `latencyMs` INTEGER NOT NULL, `succeeded` INTEGER NOT NULL, `errorNote` TEXT, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sqldb.execSQL("CREATE TABLE IF NOT EXISTS `npc_self_model` (`ownerUid` TEXT NOT NULL, `npcName` TEXT NOT NULL, `currentMode` TEXT NOT NULL, `identitySummary` TEXT NOT NULL, `capabilitiesSummary` TEXT NOT NULL, `limitationsSummary` TEXT NOT NULL, `environmentSummary` TEXT NOT NULL, `simulationRulesSummary` TEXT NOT NULL, `ownerRelationshipNote` TEXT NOT NULL, `uncertaintyEstimate` REAL NOT NULL, `contradictionCount` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`ownerUid`))")
                sqldb.execSQL("INSERT INTO `npc_memories` VALUES ('mem_v2_row', 'owner_v3', 'SEMANTIC', 'V2 Semantic Fact', 'Preserved across v2->v3', 0.9, 0.0, 0.9, 0.0, 'v2_seed', 'semantic fact', 5000, 5000)")
                sqldb.execSQL("INSERT INTO `decision_records` VALUES ('dec_v2_row', 'owner_v3', 'PATROL_CHAMBER', 'V2 reason', '', 0.02, 'Plaza', 'LOCAL', 3, 5000)")
            }

            override fun onUpgrade(sqldb: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v2Helper.writableDatabase.close()
        v2Helper.close()

        val migrated = Room.databaseBuilder(context, MinazLabDatabase::class.java, dbName)
            .addMigrations(
                MinazLabDatabase.MIGRATION_1_2,
                MinazLabDatabase.MIGRATION_2_3,
                MinazLabDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            val memories = migrated.labDao().getMemoriesForNpcOnce("owner_v3", "npc_01")
            assertEquals(1, memories.size)
            assertEquals("npc_01", memories.first().npcId)

            val goal = NpcGoalEntity(
                id = "goal_mig_1",
                ownerUid = "owner_v3",
                npcId = "npc_01",
                parentGoalId = null,
                title = "Post-Migration Goal",
                description = "Verify v3 table writes",
                priorityScore = 0.85,
                status = GoalStatus.ACTIVE.name,
                dependencyIdsJson = "[]",
                retryCount = 0,
                maxRetries = 3,
                explanation = "Migration verification",
                createdAtMs = 6000L,
                updatedAtMs = 6000L
            )
            migrated.advancedDao().upsertGoal(goal)
            val savedGoals = migrated.advancedDao().getGoalsForNpcOnce("owner_v3", "npc_01")
            assertEquals(1, savedGoals.size)
            assertEquals("Post-Migration Goal", savedGoals.first().title)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun goalPlanningEngine_supportsPrioritizationDependencyBlockingAndReplanning() = runTest {
        val planner = GoalPlanningEngine(db.advancedDao())
        val (firstGoal, _) = planner.createOrAssignGoal(
            ownerUid = "owner_v3",
            npcId = "npc_01",
            title = "Primary Sweep",
            description = "Sweep corridor",
            priorityScore = 0.60,
            targetX = 5.0f,
            targetZ = -4.0f,
            explanation = "Baseline sweep"
        )
        val (blockedGoal, _) = planner.createOrAssignGoal(
            ownerUid = "owner_v3",
            npcId = "npc_01",
            title = "Dependent Audit",
            description = "Waits for Primary Sweep",
            priorityScore = 0.90,
            dependencyGoalIds = listOf(firstGoal.id),
            targetX = -3.0f,
            targetZ = 3.0f,
            explanation = "Depends on firstGoal"
        )
        assertEquals(GoalStatus.BLOCKED.name, blockedGoal.status)

        // Simulate tight obstacle blockage triggering automatic replanning
        planner.advanceOrReplanProgress(
            ownerUid = "owner_v3",
            npcId = "npc_01",
            position = Vector3f(0f, 0.9f, 0f),
            raycastClearance = 0.8f,
            energy = 0.9f,
            chosenAction = NpcActionState.PATROL_CHAMBER,
            confidence = 0.72f,
            expectedOutcome = "Detour around pillar"
        )
        val plans = db.advancedDao().getPlansForNpcOnce("owner_v3", "npc_01")
        assertTrue(plans.any { it.status == PlanStatus.REPLANNING.name || it.replanCount >= 1 })
    }

    @Test
    fun explainabilityAndLearning_computeCalibratedMetricsAndEnforceSandboxGate() = runTest {
        memoryRepo.ensureBaselineMemories("owner_v3", "npc_01")
        val memories = db.labDao().getMemoriesForNpcOnce("owner_v3", "npc_01")
        val learning = NpcLearningEngine(db.advancedDao())

        val r1 = learning.recordOutcomeAndAdapt("owner_v3", "npc_01", NpcActionState.PATROL_CHAMBER, null, null, false, -0.05f, 0.9f, 10L)
        val r2 = learning.recordOutcomeAndAdapt("owner_v3", "npc_01", NpcActionState.PATROL_CHAMBER, null, null, false, -0.05f, 0.8f, 11L)
        val r3 = learning.recordOutcomeAndAdapt("owner_v3", "npc_01", NpcActionState.PATROL_CHAMBER, null, null, false, -0.05f, 0.8f, 12L)
        assertTrue(r1.sandboxOnly && !r1.ownerApproved)
        assertTrue(r2.sandboxOnly)
        assertTrue(r3.strategyNote.contains("Repeated failure", ignoreCase = true))

        learning.approveLearningAdaptations("owner_v3", "npc_01")
        val approved = db.advancedDao().getLearningRecordsForNpcOnce("owner_v3", "npc_01")
        assertTrue(approved.all { it.ownerApproved })

        val explainability = DecisionExplainabilityEngine().evaluateCandidates(
            ownerUid = "owner_v3",
            npcId = "npc_01",
            decisionRecordId = "dec_x",
            telemetry = labEngine.telemetry.value.copy(contradictionFlagged = true),
            config = SimulationConfig(),
            recalledMemories = memories,
            learningRecords = approved,
            visibilityFactor = 0.65f,
            stimulusPrompt = "Inspect source rules"
        )
        assertTrue(explainability.candidateEvaluations.size == 6)
        assertEquals(1, explainability.candidateEvaluations.count { it.selected })
        assertTrue(explainability.candidateEvaluations.filter { !it.selected }.all { !it.rejectionReason.isNullOrBlank() })
        assertTrue(explainability.calibratedConfidence in 0.12f..0.96f)
    }

    @Test
    fun navigationMultiAgentPersistenceAndAdminGovernanceWorkEndToEnd() = runTest {
        val nav = WorldNavigationEngine()
        val path = nav.computePath(
            start = Vector3f(0f, 0.9f, 0f),
            goal = Vector3f(6.5f, 0.9f, -2.0f),
            buildings = labEngine.cityBuildings,
            pillars = labEngine.pillarPositions,
            restrictedZones = labEngine.worldZones.filter { it.type == WorldZoneType.RESTRICTED }
        )
        assertTrue(path.size >= 2)

        val multiAgent = MultiAgentWorldManager(db.advancedDao(), nav)
        val goalPlanner = GoalPlanningEngine(db.advancedDao())
        val learning = NpcLearningEngine(db.advancedDao())
        val simStateRepo = SimulationStateRepository(db.advancedDao())
        val expMgr = ResearchExperimentManager(db.advancedDao(), labEngine)

        multiAgent.ensureDefaultAgents("owner_v3", labEngine.telemetry.value)
        memoryRepo.ensureBaselineMemories("owner_v3", "npc_01")
        memoryRepo.ensureBaselineMemories("owner_v3", "npc_02")

        // Memory isolation: npc_01 vs npc_02
        memoryRepo.recordMemory("owner_v3", MemoryTier.EPISODIC, "Alpha Only Event", "Unique to Alpha", 0.9, Vector3f(), "test", syncToCloud = false, npcId = "npc_01")
        val npc2Mems = db.labDao().getMemoriesForNpcOnce("owner_v3", "npc_02")
        assertFalse(npc2Mems.any { it.title == "Alpha Only Event" })

        val admin = AdminControlCoordinator(
            ownerUid = "owner_v3",
            advancedDao = db.advancedDao(),
            securityController = securityController,
            labEngine = labEngine,
            multiAgentManager = multiAgent,
            goalPlanningEngine = goalPlanner,
            learningEngine = learning,
            memoryRepository = memoryRepo,
            simStateRepository = simStateRepo,
            experimentManager = expMgr
        )

        // Test Capability Matrix Gate
        securityController.setAdminCapability("owner_v3", AdminCapability.TELEPORT_NPC, false)
        val blockedTeleport = admin.teleportNpc("npc_01", 3.0f, 3.0f)
        assertTrue(blockedTeleport.isFailure)
        securityController.setAdminCapability("owner_v3", AdminCapability.TELEPORT_NPC, true)

        val okTeleport = admin.teleportNpc("npc_01", 3.2f, -1.8f)
        assertTrue(okTeleport.isSuccess)
        assertEquals(3.2f, labEngine.telemetry.value.position.x, 0.05f)

        // Save & Load World State
        labEngine.setWeather(WeatherType.MAGNETIC_STORM)
        labEngine.setSpeedMultiplier(2.5f)
        val snap = admin.saveWorldSnapshot("Storm Snapshot")
        labEngine.setWeather(WeatherType.CLEAR)
        labEngine.teleportPrimaryNpc(-4.0f, 4.0f)
        val loaded = admin.loadWorldSnapshot(snap.id)
        assertTrue(loaded.isSuccess)
        assertEquals(WeatherType.MAGNETIC_STORM, labEngine.telemetry.value.weatherType)
        assertEquals(2.5f, labEngine.telemetry.value.speedMultiplier, 0.01f)
        assertEquals(3.2f, labEngine.telemetry.value.position.x, 0.05f)

        // Custom Experiment Statistical Trial
        val expDef = admin.createCustomExperiment(
            name = "Storm CI Trial",
            hypothesis = "Storm impacts composite index",
            mode = ExperimentMode.MODE_C_SOURCE_AWARE,
            targetNpcId = "npc_01",
            weather = WeatherType.MAGNETIC_STORM,
            speedMultiplier = 2.0f,
            tickLimit = 20
        ).getOrThrow()
        val report = admin.runCustomExperimentTrial(expDef).getOrThrow()
        assertEquals(5, report.baselineStats.sampleCount)
        assertEquals(5, report.candidateStats.sampleCount)
        assertNotNull(db.advancedDao().observeAdminInterventions("owner_v3"))
    }

    @Test
    fun adminIntelligenceCenter_andCustomExperiments_renderCleanlyInShell() {
        val vm = LabViewModel(
            application = app,
            ownerUid = "owner_v3",
            ownerEmail = "minaz.ahmad@gmail.com",
            ownerDisplayName = "Minaz Owner",
            securityController = securityController,
            labEngine = labEngine,
            firestoreSync = firestoreSync
        )

        composeRule.setContent {
            MinazLabTheme {
                MinazLabShell(viewModel = vm)
            }
        }

        composeRule.onNodeWithTag("open_modules_drawer_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_admin_center").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_tab_heatmap").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("behavioral_heatmap_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_tab_memory_graph").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("memory_graph_canvas").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("open_modules_drawer_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_custom_experiments").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_custom_exp_button").performScrollTo().assertIsDisplayed()
    }
}
