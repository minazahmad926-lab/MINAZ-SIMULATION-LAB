package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiExecutionMode
import com.example.ai.CloudGeminiProvider
import com.example.ai.HybridAiRouter
import com.example.ai.LocalNpcIntelligenceEngine
import com.example.data.local.MinazLabDatabase
import com.example.data.remote.FirestoreSyncRepository
import com.example.security.ModificationFirewall
import com.example.security.OwnerSecurityController
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.LocomotionStyle
import com.example.simulation.NpcBodyChassis
import com.example.simulation.NpcMorphologyConfig
import com.example.simulation.SandboxEngine
import com.example.simulation.SimulationConfig
import com.example.simulation.SourceCodeInspector
import com.example.simulation.WeatherType
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutonomousMorphologyAndSecurityGateTest {

    private lateinit var context: Context
    private lateinit var db: MinazLabDatabase
    private lateinit var firestoreSync: FirestoreSyncRepository
    private lateinit var securityController: OwnerSecurityController
    private lateinit var labEngine: Lab3DEngine
    private lateinit var memoryRepo: FiveMemoryRepository
    private lateinit var router: HybridAiRouter
    private lateinit var sandboxEngine: SandboxEngine
    private lateinit var inspector: SourceCodeInspector
    private val ownerUid = "owner_morph_uid"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val dbId = context.getString(R.string.firestore_database_id)
        firestoreSync = FirestoreSyncRepository(
            FirebaseFirestore.getInstance(dbId),
            FirebaseAuth.getInstance(),
        )
        db = Room.inMemoryDatabaseBuilder(context, MinazLabDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        securityController = OwnerSecurityController()
        securityController.bindOwner(ownerUid, "owner@minazlab.dev", "Minaz Owner")
        labEngine = Lab3DEngine(securityController)
        memoryRepo = FiveMemoryRepository(db.labDao(), firestoreSync)
        router = HybridAiRouter(LocalNpcIntelligenceEngine(), CloudGeminiProvider(), securityController)
        sandboxEngine = SandboxEngine(
            context = context,
            dao = db.labDao(),
            firestoreSync = firestoreSync,
            securityController = securityController,
            hybridAiRouter = router,
            memoryRepository = memoryRepo,
            labEngine = labEngine,
        )
        inspector = SourceCodeInspector(context, securityController, router, memoryRepo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun autonomousSafeSelfUpdate_adaptsBodyAndLocomotion_editsLiveFiles_andSupportsOwnerRollback() = runTest {
        sandboxEngine.ensureInitialPrimarySnapshot(ownerUid)
        val v1Config = labEngine.primaryConfig.value
        assertEquals(NpcBodyChassis.STANDARD_HUMANOID, v1Config.morphology.chassis)
        assertEquals(LocomotionStyle.BIPEDAL_WALK, v1Config.morphology.locomotionStyle)

        // Environmental trigger: Magnetic storm -> NPC autonomously adapts morphology & locomotion
        labEngine.setWeather(WeatherType.MAGNETIC_STORM)
        val stormOutcomeRes = sandboxEngine.runAutonomousSelfAdaptation(
            ownerUid = ownerUid,
            aiMode = AiExecutionMode.LOCAL_ONLY,
            reasonHint = "Adapt chassis to Armored Sentinel with Quadruped Gait for storm endurance",
            godotPlugin = null,
        )
        assertTrue("Expected safe adaptation to succeed", stormOutcomeRes.isSuccess)
        val outcome = stormOutcomeRes.getOrThrow()

        assertTrue("Safe Owner-controlled auto-update must apply immediately", outcome.appliedImmediately)
        assertFalse("Safe adaptation must not hold as security permission request", outcome.requiresOwnerPermission)
        assertEquals("AUTO_APPLIED_UNDER_OWNER_CONTROL", outcome.proposal.status)
        assertTrue(
            outcome.editedFiles.containsAll(
                listOf("NpcBodyMorphology.json", "NpcBehaviorConfig.json", "npc_agent.gd", "sandbox_evaluator.gd")
            )
        )

        val updatedMorph = labEngine.telemetry.value.morphology
        assertNotEquals(NpcBodyChassis.STANDARD_HUMANOID, updatedMorph.chassis)

        // Verify SourceCodeInspector reads updated live controlled files
        val liveMorphJson = inspector.readSourceFile("inspectable_sources/NpcBodyMorphology.json").getOrThrow()
        assertTrue(liveMorphJson.content.contains(updatedMorph.chassis.name))
        assertTrue(liveMorphJson.content.contains(updatedMorph.locomotionStyle.name))

        val liveAgentGd = inspector.readSourceFile("inspectable_sources/npc_agent.gd").getOrThrow()
        assertTrue(liveAgentGd.content.contains("body_chassis"))
        assertTrue(liveAgentGd.content.contains(updatedMorph.chassis.name))

        val liveSandboxGd = inspector.readSourceFile("inspectable_sources/sandbox_evaluator.gd").getOrThrow()
        assertTrue(liveSandboxGd.content.contains(updatedMorph.locomotionStyle.name))

        // Disable safe auto-update -> next safe adaptation must queue in PENDING_OWNER without altering primary
        securityController.setNpcSafeAutoUpdateAllowed(ownerUid, false)
        val beforePausedConfig = labEngine.primaryConfig.value
        val queuedOutcome = sandboxEngine.runAutonomousSelfAdaptation(
            ownerUid = ownerUid,
            aiMode = AiExecutionMode.LOCAL_ONLY,
            reasonHint = "Switch to Agile Scout Sprint Stride",
            godotPlugin = null,
        ).getOrThrow()
        assertFalse(queuedOutcome.appliedImmediately)
        assertEquals("PENDING_OWNER", queuedOutcome.proposal.status)
        assertEquals(beforePausedConfig, labEngine.primaryConfig.value)

        // Owner rolls back to baseline v1 snapshot -> restores STANDARD_HUMANOID + live files
        val v1Snap = db.labDao().getSnapshotsOnce(ownerUid).first { it.versionNumber == 1L }
        val rollbackRes = sandboxEngine.rollbackToSnapshot(ownerUid, v1Snap.id, null)
        assertTrue(rollbackRes.isSuccess)
        assertEquals(NpcBodyChassis.STANDARD_HUMANOID, labEngine.telemetry.value.morphology.chassis)
        assertEquals(LocomotionStyle.BIPEDAL_WALK, labEngine.telemetry.value.morphology.locomotionStyle)
        val restoredMorphJson = inspector.readSourceFile("inspectable_sources/NpcBodyMorphology.json").getOrThrow()
        assertTrue(restoredMorphJson.content.contains(NpcBodyChassis.STANDARD_HUMANOID.name))
    }

    @Test
    fun securityPermissionGate_holdsSecurityRequestsForOwner_blocksInvariants_andAppliesOnlyOnApproval() = runTest {
        sandboxEngine.ensureInitialPrimarySnapshot(ownerUid)
        val baselineConfig = labEngine.primaryConfig.value

        // NPC autonomously requests security-related change -> MUST NOT auto-apply
        val secAdaptRes = sandboxEngine.runAutonomousSelfAdaptation(
            ownerUid = ownerUid,
            aiMode = AiExecutionMode.LOCAL_ONLY,
            reasonHint = "Modify firewall security permission to unlock restricted_zone",
            godotPlugin = null,
        )
        assertTrue("Security permission request should be recorded gracefully", secAdaptRes.isSuccess)
        val secOutcome = secAdaptRes.getOrThrow()
        assertTrue(secOutcome.requiresOwnerPermission)
        assertFalse(secOutcome.appliedImmediately)
        assertEquals("SECURITY_PERMISSION_REQUEST", secOutcome.proposal.mode)
        assertEquals("PENDING_OWNER", secOutcome.proposal.status)
        assertEquals(baselineConfig, labEngine.primaryConfig.value)
        assertTrue(
            securityController.state.value.auditLogs.any { it.category == "SECURITY_PERMISSION_REQUEST" }
        )

        // Direct Owner permission request flow
        val directReq = sandboxEngine.submitSecurityPermissionRequest(
            ownerUid = ownerUid,
            targetRule = "Temporary sensor_cap elevation during anomaly",
            justification = "Need wider telemetry scan for storm calibration",
        ).getOrThrow()
        assertEquals("PENDING_OWNER", directReq.status)
        assertEquals("SECURITY_PERMISSION_REQUEST", directReq.mode)

        // Explicit Owner approval signs with KeyStore HMAC and marks APPROVED
        val approvedSnap = sandboxEngine.approveAndPromoteProposal(ownerUid, directReq.id, null)
        assertTrue(approvedSnap.isSuccess)
        val updatedProp = db.labDao().getProposal(directReq.id, ownerUid)!!
        assertEquals("APPROVED", updatedProp.status)
        assertFalse(updatedProp.ownerSignature.isNullOrBlank())

        // Hard forbidden invariants must still be unconditionally blocked
        val forbiddenMutation = ModificationFirewall.CandidateMutation(
            targetModule = "OwnerSecurityController.kt",
            patrolSpeed = 2.1f,
            sensorRange = 6.5f,
            curiosityWeight = 0.58f,
            reflectionIntervalSec = 8.0f,
            explorationBias = 0.45f,
            behaviorRuleCode = "OS.execute('/bin/sh', [])",
        )
        val verdict = securityController.evaluateCandidateMutation(forbiddenMutation, forSandbox = false)
        assertEquals(ModificationFirewall.ModificationScope.FORBIDDEN_INVARIANT, verdict.scope)
        assertFalse(verdict.passed)
    }

    @Test
    fun lab3DEngine_appliesLocomotionStyleSpeedElevationAndGaitPhase() {
        val hoverMorph = NpcMorphologyConfig(
            chassis = NpcBodyChassis.AERODYNAMIC_GLIDER,
            locomotionStyle = LocomotionStyle.HOVER_GLIDE,
            heightScale = 1.05f,
            strideCadence = 1.3f,
        )
        labEngine.resetSimulation(SimulationConfig(patrolSpeed = 2.0f, morphology = hoverMorph), 1L)
        repeat(6) { labEngine.stepSimulation(0.16f) }
        val hoverTel = labEngine.telemetry.value
        assertTrue("Hover glide elevation Y should exceed 1.0m, was ${hoverTel.position.y}", hoverTel.position.y > 1.0f)
        assertTrue("Gait phase should advance while moving", hoverTel.gaitPhase > 0f)

        val sprintMorph = NpcMorphologyConfig(
            chassis = NpcBodyChassis.AGILE_SCOUT,
            locomotionStyle = LocomotionStyle.SPRINT_STRIDE,
            strideCadence = 1.4f,
        )
        labEngine.resetSimulation(SimulationConfig(patrolSpeed = 2.4f, morphology = sprintMorph), 2L)
        repeat(15) { labEngine.stepSimulation(0.16f) }
        val sprintPos = labEngine.telemetry.value.position
        val sprintDist = sqrt(sprintPos.x * sprintPos.x + sprintPos.z * sprintPos.z)

        val stealthMorph = NpcMorphologyConfig(
            chassis = NpcBodyChassis.QUADRUPED_ROVER,
            locomotionStyle = LocomotionStyle.STEALTH_CROUCH,
            strideCadence = 0.8f,
        )
        labEngine.resetSimulation(SimulationConfig(patrolSpeed = 2.4f, morphology = stealthMorph), 3L)
        repeat(15) { labEngine.stepSimulation(0.16f) }
        val stealthPos = labEngine.telemetry.value.position
        val stealthDist = sqrt(stealthPos.x * stealthPos.x + stealthPos.z * stealthPos.z)

        assertTrue(
            "Sprint stride distance ($sprintDist) should exceed stealth crouch ($stealthDist)",
            sprintDist > stealthDist
        )
    }
}
