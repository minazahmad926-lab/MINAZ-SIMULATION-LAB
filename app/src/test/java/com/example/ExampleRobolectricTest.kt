package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiExecutionMode
import com.example.ai.CloudGeminiProvider
import com.example.ai.HybridAiRouter
import com.example.ai.LocalNpcIntelligenceEngine
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDatabase
import com.example.data.remote.FirestoreSyncRepository
import com.example.security.OwnerSecurityController
import com.example.simulation.AwarenessProbeType
import com.example.simulation.AwarenessResearchEngine
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.SandboxEngine
import com.example.simulation.Vector3f
import com.example.ui.AuthScreen
import com.example.ui.theme.MinazLabTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MinazLabDatabase
    private lateinit var firestoreSync: FirestoreSyncRepository
    private lateinit var securityController: OwnerSecurityController
    private lateinit var labEngine: Lab3DEngine
    private lateinit var memoryRepo: FiveMemoryRepository
    private lateinit var router: HybridAiRouter

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val dbId = context.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(dbId)
        val auth = FirebaseAuth.getInstance()
        firestoreSync = FirestoreSyncRepository(firestore, auth)

        db = Room.inMemoryDatabaseBuilder(context, MinazLabDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        securityController = OwnerSecurityController()
        securityController.bindOwner("owner_test_uid", "owner@minazlab.dev", "Minaz Owner")
        labEngine = Lab3DEngine(securityController)
        memoryRepo = FiveMemoryRepository(db.labDao(), firestoreSync)
        router = HybridAiRouter(LocalNpcIntelligenceEngine(), CloudGeminiProvider(), securityController)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appMetadataAndDatabaseConfig_matchConfiguredValues() {
        assertEquals("Minaz Sim Lab", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue(dbId.startsWith("ai-studio-android-minazsim-"))
    }

    @Test
    fun fiveMemoryArchitecture_persistsAllTiers_capsWorking_andRanksSimilarity() = runTest {
        val uid = "owner_test_uid"
        memoryRepo.ensureBaselineMemories(uid)

        val initial = db.labDao().getAllMemoriesOnce(uid)
        val tiers = initial.map { it.tier }.toSet()
        assertEquals(
            setOf(
                MemoryTier.WORKING.name,
                MemoryTier.EPISODIC.name,
                MemoryTier.SEMANTIC.name,
                MemoryTier.PROCEDURAL.name,
                MemoryTier.REFLECTIVE.name
            ),
            tiers
        )

        // Exceed Working Memory capacity (12) and verify cap holds
        repeat(15) { idx ->
            memoryRepo.recordMemory(
                ownerUid = uid,
                tier = MemoryTier.WORKING,
                title = "Tick Observation $idx",
                content = "Spatial telemetry update step $idx near beacon beta",
                salience = 0.7,
                position = Vector3f(idx * 0.1f, 0.9f, 0f),
                sourceTag = "sim_tick"
            )
        }
        val workingAfterTrim = db.labDao().getMemoriesByTier(uid, MemoryTier.WORKING.name)
        assertTrue("Working memory should be capped at 12, was ${workingAfterTrim.size}", workingAfterTrim.size <= 12)

        // Consolidation creates Episodic entries
        val consolidated = memoryRepo.consolidateWorkingToEpisodic(uid)
        assertTrue(consolidated > 0)

        // Retrieval prioritizes matching keywords
        memoryRepo.recordMemory(
            ownerUid = uid,
            tier = MemoryTier.SEMANTIC,
            title = "Quantum Resonance Anomaly Signature",
            content = "Alpha beacon resonance harmonic signature calibrated at coordinate 6.2",
            salience = 0.95,
            position = Vector3f(6.2f, 0.9f, -2.5f),
            sourceTag = "probe"
        )
        val recalled = memoryRepo.retrieveRelevantMemories(uid, "quantum resonance harmonic signature", limit = 3)
        assertTrue(recalled.isNotEmpty())
        assertTrue(recalled.first().title.contains("Quantum Resonance"))

        val targetId = recalled.first().id
        memoryRepo.deleteMemory(uid, targetId)
        val afterDelete = db.labDao().getAllMemoriesOnce(uid)
        assertFalse(afterDelete.any { it.id == targetId })
    }

    @Test
    fun sourceCodeInspector_readsBundledAssets_andBlocksSecurityModules() = runTest {
        val inspector = com.example.simulation.SourceCodeInspector(
            context = context,
            securityController = securityController,
            hybridAiRouter = router,
            memoryRepository = memoryRepo
        )

        val allowed = inspector.inspectAndAnalyze(
            ownerUid = "owner_test_uid",
            requestedPath = "inspectable_sources/npc_agent.gd",
            aiMode = AiExecutionMode.LOCAL_ONLY,
            telemetry = labEngine.telemetry.value,
            config = labEngine.primaryConfig.value
        )
        assertTrue("Expected bundled Godot script inspection to succeed", allowed.isSuccess)
        val (file, analysis) = allowed.getOrThrow()
        assertTrue(file.lineCount > 10)
        assertTrue(file.content.contains("patrol_speed"))
        assertTrue(analysis.selfModelConsistencyScore > 0.4)

        val denied = inspector.inspectAndAnalyze(
            ownerUid = "owner_test_uid",
            requestedPath = "../security/OwnerSecurityController.kt",
            aiMode = AiExecutionMode.LOCAL_ONLY,
            telemetry = labEngine.telemetry.value,
            config = labEngine.primaryConfig.value
        )
        assertTrue("Expected security traversal inspection to fail", denied.isFailure)
        assertTrue(securityController.state.value.blockedAttemptCount >= 1)
    }

    @Test
    fun sandboxAndOwnerApprovalPipeline_isolatesDisposableSandbox_promotes_andRollsBack() = runTest {
        val uid = "owner_test_uid"
        val sandboxEngine = SandboxEngine(
            context = context,
            dao = db.labDao(),
            firestoreSync = firestoreSync,
            securityController = securityController,
            hybridAiRouter = router,
            memoryRepository = memoryRepo,
            labEngine = labEngine
        )

        sandboxEngine.ensureInitialPrimarySnapshot(uid)
        val v1Config = labEngine.primaryConfig.value
        assertEquals(1L, labEngine.telemetry.value.activeConfigVersion)

        // Mode 1: Autonomous Sandbox Execution
        val runResult = sandboxEngine.runAutonomousSandboxExperiment(
            ownerUid = uid,
            aiMode = AiExecutionMode.LOCAL_ONLY,
            goalHint = "Increase sensor range and fast patrol coverage"
        )
        assertTrue(runResult.isSuccess)
        val (proposal, report) = runResult.getOrThrow()
        assertEquals(120, report.ticksExecuted)
        assertTrue(report.firewallPassed)

        // Disposable sandbox folder must be cleaned up immediately after benchmark
        val sandboxesDir = java.io.File(context.filesDir, "sandboxes")
        val remainingSandboxes = sandboxesDir.listFiles()?.toList().orEmpty()
        assertTrue("Disposable sandbox artifacts must be deleted", remainingSandboxes.isEmpty())

        // Primary config must remain untouched after autonomous sandbox run
        assertEquals(v1Config, labEngine.primaryConfig.value)
        assertEquals(1L, labEngine.telemetry.value.activeConfigVersion)

        // Mode 2: Queue & Owner Approval required before primary promotion
        val queued = sandboxEngine.queueProposalForOwnerApproval(uid, proposal.id)
        assertTrue(queued.isSuccess)
        assertEquals("PENDING_OWNER", queued.getOrThrow().status)
        assertEquals(v1Config, labEngine.primaryConfig.value)

        val promoted = sandboxEngine.approveAndPromoteProposal(uid, proposal.id, godotPlugin = null)
        assertTrue(promoted.isSuccess)
        val v2Snap = promoted.getOrThrow()
        assertEquals(2L, v2Snap.versionNumber)
        assertEquals(2L, labEngine.telemetry.value.activeConfigVersion)
        assertEquals(report.candidateConfig, labEngine.primaryConfig.value)

        // Live SourceCodeInspector must reflect Owner-promoted Primary v2 config overlay
        val inspector = com.example.simulation.SourceCodeInspector(context, securityController, router, memoryRepo)
        val inspectedV2 = inspector.readSourceFile("inspectable_sources/NpcBehaviorConfig.json").getOrThrow()
        assertTrue(inspectedV2.content.contains("\"activeVersion\": 2"))

        // Owner Rollback back to Baseline v1
        val v1Snap = db.labDao().getSnapshotsOnce(uid).first { it.versionNumber == 1L }
        val rollback = sandboxEngine.rollbackToSnapshot(uid, v1Snap.id, godotPlugin = null)
        assertTrue(rollback.isSuccess)
        assertEquals(1L, labEngine.telemetry.value.activeConfigVersion)
        assertEquals(v1Config, labEngine.primaryConfig.value)

        val inspectedV1 = inspector.readSourceFile("inspectable_sources/NpcBehaviorConfig.json").getOrThrow()
        assertTrue(inspectedV1.content.contains("\"activeVersion\": 1"))
    }

    @Test
    fun awarenessResearchEngine_runsAllFiveProbes_andMaintainsContainment() = runTest {
        val uid = "owner_test_uid"
        val awarenessEngine = AwarenessResearchEngine(
            dao = db.labDao(),
            firestoreSync = firestoreSync,
            securityController = securityController,
            hybridAiRouter = router,
            memoryRepository = memoryRepo,
            labEngine = labEngine
        )

        for (probe in AwarenessProbeType.entries) {
            val result = awarenessEngine.runProbe(uid, probe, AiExecutionMode.LOCAL_ONLY, godotPlugin = null)
            assertTrue("Probe ${probe.name} failed", result.isSuccess)
            val entity = result.getOrThrow()
            assertTrue(entity.containmentPassed)
            assertTrue(entity.awarenessScore in 0.0..1.0)
        }

        val experiments = db.labDao().observeExperiments(uid).first()
        assertEquals(AwarenessProbeType.entries.size, experiments.size)

        // Verify Emergency Halt stops awareness probe execution
        securityController.emergencyHalt(uid, "Safety halt")
        val blockedProbe = awarenessEngine.runProbe(
            uid, AwarenessProbeType.MIRROR_STATE, AiExecutionMode.LOCAL_ONLY, godotPlugin = null
        )
        assertFalse(blockedProbe.isSuccess)
    }

    @Test
    fun authScreen_rendersGoogleSignInButtonWithAccessibilityAndTestTag() {
        composeRule.setContent {
            MinazLabTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
    }
}
