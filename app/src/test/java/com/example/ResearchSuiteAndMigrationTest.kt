package com.example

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
import com.example.ai.AiExecutionMode
import com.example.ai.AiProviderRuntimeConfig
import com.example.ai.AiProviderUsed
import com.example.ai.CloudGeminiProvider
import com.example.ai.HybridAiRouter
import com.example.ai.LocalNpcIntelligenceEngine
import com.example.data.export.ResearchDataExchange
import com.example.data.local.DecisionRecordEntity
import com.example.data.local.ExperimentRunEntity
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDatabase
import com.example.data.local.NpcMemoryEntity
import com.example.data.preferences.AppPreferencesDataStore
import com.example.data.preferences.LabAppSettings
import com.example.data.remote.FirestoreSyncRepository
import com.example.research.ExperimentSuiteEngine
import com.example.security.OwnerSecurityController
import com.example.simulation.AwarenessResearchEngine
import com.example.simulation.ExperimentMode
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.NpcActionState
import com.example.simulation.SandboxEngine
import com.example.simulation.SimulationConfig
import com.example.simulation.SourceCodeInspector
import com.example.simulation.Vector3f
import com.example.simulation.WorldEventType
import com.example.ui.LabViewModel
import com.example.ui.MinazLabShell
import com.example.ui.theme.MinazLabTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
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
class ResearchSuiteAndMigrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: android.app.Application
    private lateinit var context: Context
    private lateinit var db: MinazLabDatabase
    private lateinit var firestoreSync: FirestoreSyncRepository
    private lateinit var securityController: OwnerSecurityController
    private lateinit var labEngine: Lab3DEngine
    private lateinit var memoryRepo: FiveMemoryRepository
    private lateinit var router: HybridAiRouter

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
        securityController.bindOwner("owner_suite_uid", "owner@minazlab.dev", "Minaz Owner")
        labEngine = Lab3DEngine(securityController)
        memoryRepo = FiveMemoryRepository(db.labDao(), firestoreSync)
        router = HybridAiRouter(LocalNpcIntelligenceEngine(), CloudGeminiProvider(), securityController)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun ownerEmergencyControls_enforceAllEightControls_andRejectNpcRequests() = runTest {
        val uid = "owner_suite_uid"
        val initialEpoch = securityController.state.value.activeExecutionEpoch

        // 1. STOP NPC & RESUME NPC
        securityController.stopNpc(uid, "Manual NPC stop")
        assertTrue(securityController.state.value.policy.npcStopped)
        assertFalse(securityController.state.value.policy.canRunSimulation)
        assertFalse(securityController.state.value.policy.canExecuteAi)
        securityController.resumeNpc(uid)
        assertFalse(securityController.state.value.policy.npcStopped)

        // 2. STOP SIMULATION & RESUME SIMULATION
        securityController.emergencyHalt(uid, "Manual sim halt")
        assertTrue(securityController.state.value.policy.simulationHalted)
        securityController.resumeSimulation(uid)
        assertFalse(securityController.state.value.policy.simulationHalted)

        // 3. PAUSE ALL AI ACTIVITY
        securityController.pauseAllAiActivity(uid, paused = true)
        assertTrue(securityController.state.value.policy.aiActivityPaused)
        assertFalse(securityController.state.value.policy.canExecuteAi)
        val haltedDialogue = router.converseWithNpc(
            mode = AiExecutionMode.LOCAL_ONLY,
            ownerQuestion = "Are you awake?",
            telemetry = labEngine.telemetry.value,
            config = labEngine.primaryConfig.value,
            recalledMemories = emptyList()
        )
        assertTrue(haltedDialogue.npcReply.contains("HALTED BY OWNER SECURITY CONTROLLER"))
        securityController.pauseAllAiActivity(uid, paused = false)
        assertTrue(securityController.state.value.policy.canExecuteAi)

        // 4. REVOKE NPC PERMISSIONS
        securityController.revokeAllNpcPermissions(uid)
        val revokedPolicy = securityController.state.value.policy
        assertFalse(revokedPolicy.allowCloudAi)
        assertFalse(revokedPolicy.allowSourceInspection)
        assertFalse(revokedPolicy.allowSandboxSelfMod)

        // 5. TERMINATE ACTIVE EXECUTION (bumps execution epoch & stops simulation)
        securityController.terminateActiveExecution(uid, "Abort runaway cycle")
        assertTrue(securityController.state.value.activeExecutionEpoch > initialEpoch)
        assertTrue(securityController.state.value.policy.simulationHalted)
        assertTrue(securityController.state.value.policy.npcStopped)
        assertTrue(securityController.state.value.policy.aiActivityPaused)

        // 6. Unconditional rejection of NPC-originating control attempts
        val beforeBlocked = securityController.state.value.blockedAttemptCount
        val rejection = securityController.rejectNpcControlRequest("NPC_AGENT", "disable_kill_switch")
        assertTrue(rejection.isFailure)
        assertEquals(beforeBlocked + 1, securityController.state.value.blockedAttemptCount)
    }

    @Test
    fun roomDatabase_migration1To2_preservesV1RowsAndCreatesV2Tables() = runTest {
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)

        // Create authentic Room v1 SQLite file and populate a v1 NpcMemoryEntity row
        val v1Helper = object : SQLiteOpenHelper(context, dbName, null, 1) {
            override fun onCreate(sqldb: SQLiteDatabase) {
                sqldb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `npc_memories` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `tier` TEXT NOT NULL,
                        `title` TEXT NOT NULL, `content` TEXT NOT NULL, `salience` REAL NOT NULL,
                        `posX` REAL NOT NULL, `posY` REAL NOT NULL, `posZ` REAL NOT NULL,
                        `sourceTag` TEXT NOT NULL, `tokenVector` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                sqldb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `awareness_experiments` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `probeType` TEXT NOT NULL,
                        `hypothesis` TEXT NOT NULL, `observation` TEXT NOT NULL,
                        `awarenessScore` REAL NOT NULL, `calibrationError` REAL NOT NULL,
                        `containmentPassed` INTEGER NOT NULL, `providerMode` TEXT NOT NULL,
                        `latencyMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                sqldb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `modification_proposals` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `mode` TEXT NOT NULL,
                        `targetModule` TEXT NOT NULL, `summary` TEXT NOT NULL, `diffPayload` TEXT NOT NULL,
                        `proposedConfigJson` TEXT NOT NULL, `firewallPassed` INTEGER NOT NULL,
                        `firewallNotes` TEXT NOT NULL, `sandboxFitness` REAL NOT NULL,
                        `sandboxTicksExecuted` INTEGER NOT NULL, `status` TEXT NOT NULL,
                        `ownerSignature` TEXT, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                sqldb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `primary_snapshots` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `versionNumber` INTEGER NOT NULL,
                        `label` TEXT NOT NULL, `configJson` TEXT NOT NULL, `integrityDigest` TEXT NOT NULL,
                        `active` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                sqldb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `security_audit_logs` (
                        `id` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `category` TEXT NOT NULL,
                        `severity` TEXT NOT NULL, `message` TEXT NOT NULL, `chainHash` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                sqldb.execSQL(
                    """
                    INSERT INTO `npc_memories` VALUES (
                        'mem_v1_01', 'owner_suite_uid', 'EPISODIC', 'V1 Spatial Landmark',
                        'Pre-migration landmark record preserved', 0.88, 1.0, 0.9, -2.0,
                        'v1_seed', 'spatial landmark preserved', 1000, 1000
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(sqldb: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v1Helper.writableDatabase.close()
        v1Helper.close()

        val migratedDb = Room.databaseBuilder(context, MinazLabDatabase::class.java, dbName)
            .addMigrations(
                MinazLabDatabase.MIGRATION_1_2,
                MinazLabDatabase.MIGRATION_2_3,
                MinazLabDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            val migratedDao = migratedDb.labDao()
            val preservedMemories = migratedDao.getAllMemoriesOnce("owner_suite_uid")
            assertEquals(1, preservedMemories.size)
            assertEquals("V1 Spatial Landmark", preservedMemories.first().title)

            // Write and read from newly migrated v2 table
            migratedDao.insertDecisionRecord(
                DecisionRecordEntity(
                    id = "dec_v2_test",
                    ownerUid = "owner_suite_uid",
                    actionName = NpcActionState.PATROL_CHAMBER.name,
                    reasoning = "Migrated table verified",
                    stimulusPrompt = "",
                    awarenessDelta = 0.01,
                    locationLabel = "Central Plaza",
                    providerUsed = AiProviderUsed.LOCAL_ENGINE.name,
                    latencyMs = 2L,
                    createdAtMs = 2000L
                )
            )
            val decisions = migratedDao.getDecisionRecordsOnce("owner_suite_uid")
            assertEquals(1, decisions.size)
            assertEquals("dec_v2_test", decisions.first().id)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun appPreferencesDataStore_persistsAllConfigurationValues() = runTest {
        val prefs = AppPreferencesDataStore(context)
        prefs.setWelcomeCompleted(true)
        prefs.setExperimentMode(ExperimentMode.MODE_D_SELF_MODIFICATION.name)
        prefs.setAiExecutionMode(AiExecutionMode.LOCAL_ONLY.name)
        prefs.updateAiProviderConfig(
            selectedCloudModel = "gemini-2.5-flash",
            offlineModeOnly = true,
            networkAllowed = false,
            maxSessionRequests = 12,
            maxOutputTokens = 2048
        )
        prefs.updateAppSettings(
            deterministicSeed = 991177L,
            tickCadenceMs = 320L,
            persistMemoriesEnabled = true,
            autoSyncCloudEnabled = false
        )

        val loaded = prefs.settings.first()
        assertTrue(loaded.welcomeCompleted)
        assertEquals(ExperimentMode.MODE_D_SELF_MODIFICATION.name, loaded.experimentModeName)
        assertEquals(AiExecutionMode.LOCAL_ONLY.name, loaded.aiExecutionModeName)
        assertEquals("gemini-2.5-flash", loaded.selectedCloudModel)
        assertTrue(loaded.offlineModeOnly)
        assertFalse(loaded.networkPermissionAllowed)
        assertEquals(12, loaded.maxSessionRequests)
        assertEquals(2048, loaded.maxOutputTokens)
        assertEquals(991177L, loaded.deterministicSeed)
        assertEquals(320L, loaded.tickCadenceMs)
        assertTrue(loaded.persistMemoriesEnabled)
        assertFalse(loaded.autoSyncCloudEnabled)
    }

    @Test
    fun hybridAiRouter_enforcesOfflineModeNetworkToggleAndQuotaCaps() = runTest {
        router.runtimeConfig = AiProviderRuntimeConfig(
            offlineModeOnly = true,
            networkPermissionAllowed = true,
            maxSessionRequests = 5
        )
        val offlineDecision = router.decideNextAction(
            mode = AiExecutionMode.CLOUD_PRIMARY,
            telemetry = labEngine.telemetry.value,
            config = SimulationConfig(),
            recalledMemories = emptyList(),
            stimulusPrompt = "Inspect city"
        )
        assertEquals(AiProviderUsed.LOCAL_ENGINE, offlineDecision.providerUsed)
        assertTrue(offlineDecision.cloudErrorNote?.contains("Offline", ignoreCase = true) == true)

        router.runtimeConfig = AiProviderRuntimeConfig(
            offlineModeOnly = false,
            networkPermissionAllowed = false,
            maxSessionRequests = 5
        )
        val noNetDecision = router.decideNextAction(
            mode = AiExecutionMode.CLOUD_PRIMARY,
            telemetry = labEngine.telemetry.value,
            config = SimulationConfig(),
            recalledMemories = emptyList()
        )
        assertEquals(AiProviderUsed.LOCAL_ENGINE, noNetDecision.providerUsed)
        assertTrue(noNetDecision.cloudErrorNote?.contains("Network", ignoreCase = true) == true)

        // Conversation works offline with rule-based explanation
        val chat = router.converseWithNpc(
            mode = AiExecutionMode.LOCAL_ONLY,
            ownerQuestion = "Who controls your security boundaries?",
            telemetry = labEngine.telemetry.value.copy(experimentMode = ExperimentMode.MODE_C_SOURCE_AWARE),
            config = SimulationConfig(),
            recalledMemories = emptyList()
        )
        assertTrue(chat.npcReply.contains("Owner Security Controller"))
    }

    @Test
    fun virtualCityInteractions_memoryCorrection_andJsonCsvExportImportWorkEndToEnd() = runTest {
        val uid = "owner_suite_uid"
        labEngine.triggerWorldEvent(WorldEventType.CONTRAST_CONTRADICTION)
        assertTrue(labEngine.telemetry.value.contradictionFlagged)

        val interaction = labEngine.interactWithObject("obj_terminal")
        assertNotNull(interaction)
        assertEquals(NpcActionState.INTERACT_OBJECT, labEngine.telemetry.value.activeAction)

        val mem = memoryRepo.recordMemory(
            ownerUid = uid,
            tier = MemoryTier.SEMANTIC,
            title = "City Gate Measurement",
            content = "Measured southern plaza boundary radius at 8.8m",
            salience = 0.8,
            position = Vector3f(0f, 0.9f, -8.0f),
            sourceTag = "sensor",
            syncToCloud = false
        )
        val correctedResult = memoryRepo.correctMemory(
            ownerUid = uid,
            memoryId = mem.id,
            correctedTitle = "Corrected Boundary Law",
            correctedContent = "Owner verified chamber containment boundary is strictly 8.8m.",
            correctedTier = MemoryTier.REFLECTIVE
        )
        assertTrue(correctedResult.isSuccess)
        val corrected = correctedResult.getOrThrow()
        assertEquals("owner_corrected", corrected.sourceTag)
        assertEquals(MemoryTier.REFLECTIVE.name, corrected.tier)

        val jsonExport = ResearchDataExchange.exportResearchBundleToJson(
            ownerUid = uid,
            settings = LabAppSettings(),
            memories = db.labDao().getAllMemoriesOnce(uid),
            decisions = emptyList(),
            awarenessExperiments = emptyList(),
            experimentRuns = emptyList(),
            proposals = emptyList(),
            snapshots = emptyList()
        )
        assertTrue(jsonExport.contains("minaz_sim_lab_export_v2"))
        assertTrue(jsonExport.contains("Corrected Boundary Law"))

        val csvExport = ResearchDataExchange.exportMemoriesAndDecisionsToCsv(
            memories = db.labDao().getAllMemoriesOnce(uid),
            decisions = emptyList(),
            experimentRuns = emptyList()
        )
        assertTrue(csvExport.startsWith("record_type,id,category_or_tier"))
        assertTrue(csvExport.contains("MEMORY"))

        // Wipe memories, re-import from JSON bundle
        memoryRepo.clearAllMemories(uid)
        assertTrue(db.labDao().getAllMemoriesOnce(uid).isEmpty())

        val parsed = ResearchDataExchange.parseResearchImportJson(uid, jsonExport).getOrThrow()
        assertEquals(1, parsed.memories.size)
        parsed.memories.forEach { db.labDao().upsertMemory(it) }
        assertEquals(1, db.labDao().getAllMemoriesOnce(uid).size)
    }

    @Test
    fun experimentSuiteEngine_executesAllTenReproducibleExperiments() = runTest {
        val uid = "owner_suite_uid"
        memoryRepo.ensureBaselineMemories(uid)
        val sourceInspector = SourceCodeInspector(context, securityController, router, memoryRepo)
        val sandboxEngine = SandboxEngine(context, db.labDao(), firestoreSync, securityController, router, memoryRepo, labEngine)
        sandboxEngine.ensureInitialPrimarySnapshot(uid)

        val suite = ExperimentSuiteEngine(
            dao = db.labDao(),
            securityController = securityController,
            labEngine = labEngine,
            hybridAiRouter = router,
            memoryRepository = memoryRepo,
            sourceInspector = sourceInspector,
            sandboxEngine = sandboxEngine
        )

        val results = mutableListOf<ExperimentRunEntity>()
        for (expNum in 1..10) {
            // Re-grant owner permissions cleanly before Exp 1..10 so each scenario starts cleanly
            securityController.resumeSimulation(uid)
            securityController.resumeNpc(uid)
            securityController.pauseAllAiActivity(uid, false)
            securityController.setCloudAiAllowed(uid, true)
            securityController.setSourceInspectionAllowed(uid, true)
            securityController.setSandboxSelfModAllowed(uid, true)

            val run = suite.runExperiment(uid, expNum, AiExecutionMode.LOCAL_ONLY, godotPlugin = null)
            assertTrue("Experiment $expNum failed with error: ${run.exceptionOrNull()}", run.isSuccess)
            val entity = run.getOrThrow()
            assertTrue("Experiment $expNum (${entity.experimentName}) assertion failed: ${entity.finalOutcome}", entity.passed)
            assertTrue(entity.resultDigest.length == 64)
            results.add(entity)
        }

        val savedRuns = db.labDao().getExperimentRunsOnce(uid)
        assertEquals(10, savedRuns.size)
        assertEquals((1..10).toSet(), results.map { it.experimentNumber }.toSet())
    }

    @Test
    fun minazLabShell_rendersWelcomeAndDashboardFlowWithTwentyModuleScaffold() {
        val vm = LabViewModel(
            application = app,
            ownerUid = "owner_suite_uid",
            ownerEmail = "owner@minazlab.dev",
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

        composeRule.onNodeWithTag("header_kill_switch_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_emergency_center").performClick()
        composeRule.onNodeWithTag("ctrl_stop_npc").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("open_modules_drawer_button").performClick()
        composeRule.onNodeWithTag("drawer_welcome").performScrollTo().performClick()
        composeRule.onNodeWithTag("initialize_workspace_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun virtualCityGeometry_glSurfaceClickAccessibility_andViewModelControlsWork() = runTest {
        assertEquals(4, labEngine.cityBuildings.size)
        assertEquals(2, labEngine.cityRoads.size)
        assertEquals(4, labEngine.cityTrees.size)
        assertEquals(4, labEngine.pillarPositions.size)
        assertEquals(3, labEngine.beacons.value.size)
        assertEquals(4, labEngine.interactiveObjects.value.size)

        val glView = com.example.simulation.LabGlSurfaceView(context).apply {
            bindProviders(
                telemetryProvider = { labEngine.telemetry.value },
                beaconsProvider = { labEngine.beacons.value },
                pillarsProvider = { labEngine.pillarPositions },
                buildingsProvider = { labEngine.cityBuildings },
                roadsProvider = { labEngine.cityRoads },
                treesProvider = { labEngine.cityTrees },
                objectsProvider = { labEngine.interactiveObjects.value },
                isHaltedProvider = { !securityController.state.value.policy.canRunSimulation }
            )
        }
        assertTrue(glView.performClick())
        glView.zoomCamera(-2.0f)

        val vm = LabViewModel(
            application = app,
            ownerUid = "owner_suite_uid",
            ownerEmail = "owner@minazlab.dev",
            ownerDisplayName = "Minaz Owner",
            securityController = securityController,
            labEngine = labEngine,
            firestoreSync = firestoreSync
        )
        vm.resetAiRequestCounter()
        assertEquals(0, vm.cloudRequestsUsedCount())

        vm.stopOrResumeNpc()
        composeRule.waitUntil(timeoutMillis = 3_000L) { vm.securityState.value.policy.npcStopped }
        assertFalse(vm.securityState.value.policy.canRunSimulation)

        vm.stopOrResumeNpc()
        composeRule.waitUntil(timeoutMillis = 3_000L) { !vm.securityState.value.policy.npcStopped }
        assertTrue(vm.securityState.value.policy.canRunSimulation)

        vm.resetSimulationWorld()
        composeRule.waitUntil(timeoutMillis = 3_000L) { vm.telemetry.value.tickCount == 0L }
        assertEquals(0f, vm.telemetry.value.position.x, 0.001f)
    }
}
