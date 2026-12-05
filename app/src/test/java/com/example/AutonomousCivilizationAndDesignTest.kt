package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.creation.AssetCategory
import com.example.creation.CivilizationEngine
import com.example.creation.CreativeDesignEngine
import com.example.creation.DiffLineKind
import com.example.creation.DiffUtility
import com.example.creation.SelfDevelopmentEngine
import com.example.creation.WorldCreationAndPhysicsEngine
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDatabase
import com.example.data.remote.FirestoreSyncRepository
import com.example.intelligence.GoalPlanningEngine
import com.example.intelligence.NpcPersonalityEngine
import com.example.security.OwnerSecurityController
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.Lab3DEngine
import com.example.simulation.NpcActionState
import com.example.simulation.SimulationConfig
import com.example.simulation.Vector3f
import com.example.simulation.WorldZoneType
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutonomousCivilizationAndDesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var db: MinazLabDatabase
    private lateinit var securityController: OwnerSecurityController
    private lateinit var labEngine: Lab3DEngine
    private lateinit var firestoreSync: FirestoreSyncRepository
    private val uid = "owner_civ_test"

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
        securityController.bindOwner(uid, "owner@minazlab.dev", "Minaz Owner")
        labEngine = Lab3DEngine(securityController)
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "primary_modules").deleteRecursively()
        File(context.filesDir, "primary_modules_backup").deleteRecursively()
        File(context.filesDir, "sandboxes").deleteRecursively()
    }

    @Test
    fun npcPersonalityAndRetentionCap_generateDistinctProfiles_synthesizeGoals_andCapMemories() = runTest {
        val goalPlanner = GoalPlanningEngine(db.advancedDao())
        val personalityEngine = NpcPersonalityEngine(db.civilizationDao(), db.advancedDao(), goalPlanner)
        val civEngine = CivilizationEngine(db.civilizationDao(), db.advancedDao())
        val memoryRepo = FiveMemoryRepository(db.labDao(), firestoreSync, db.advancedDao())

        val p1 = personalityEngine.ensurePersonalityProfile(uid, "npc_01")
        val p2 = personalityEngine.ensurePersonalityProfile(uid, "npc_02")
        assertTrue(p1.archetype != p2.archetype)
        assertTrue(p1.curiosity > p2.curiosity)

        val inv1 = civEngine.ensureNpcInventory(uid, "npc_01")
        val autoGoal = personalityEngine.synthesizeAndEnqueueGoalIfNeeded(
            ownerUid = uid,
            npcId = "npc_01",
            inventory = inv1,
            npcAssets = emptyList(),
            allAssets = emptyList(),
            energy = 0.85f,
            experimentMode = com.example.simulation.ExperimentMode.MODE_C_SOURCE_AWARE,
            peerCount = 2,
            allowCodeGeneration = true,
            maxAssetsPerNpc = 6
        )
        assertNotNull(autoGoal)
        assertTrue(autoGoal!!.title.startsWith("[Autonomous]"))

        // Verify anti-stagnation loop breaker triggers after 5 static ticks (call 1 seeds prevPos, calls 2..6 reach streak 5)
        var triggered = false
        repeat(6) {
            if (personalityEngine.evaluateStagnationAndReplan(uid, "npc_01", Vector3f(1f, 0.9f, 1f), NpcActionState.PATROL_CHAMBER)) {
                triggered = true
            }
        }
        assertTrue(triggered)

        // Verify retention cap keeps at most maxMemories while preserving REFLECTIVE entries
        memoryRepo.recordMemory(uid, MemoryTier.REFLECTIVE, "Core Reflection", "Always keep reflective milestone", 0.95, Vector3f(), "test", false, "npc_01")
        val topics = listOf("Solar", "Bridge", "Beacon", "Alloy", "Crystal", "Timber", "Rover", "Radar", "Habitat", "Relay", "Nexus", "Orbit", "Matrix", "Fusion", "Helix")
        topics.forEachIndexed { idx, topic ->
            val tier = if (idx % 2 == 0) MemoryTier.EPISODIC else MemoryTier.SEMANTIC
            memoryRepo.recordMemory(
                uid, tier, "Discovery $topic",
                "$topic calibration measurement variant $idx recorded cleanly.",
                0.35 + idx * 0.02, Vector3f(idx.toFloat(), 0.9f, 0f), "sensor_$topic", false, "npc_01"
            )
        }
        val beforeCap = db.labDao().getMemoriesForNpcOnce(uid, "npc_01").size
        assertTrue(beforeCap > 8)
        val evicted = memoryRepo.enforceRetentionCap(uid, "npc_01", maxMemories = 8)
        assertEquals(beforeCap - 8, evicted)
        val remaining = db.labDao().getMemoriesForNpcOnce(uid, "npc_01")
        assertEquals(8, remaining.size)
        assertTrue(remaining.any { it.tier == MemoryTier.REFLECTIVE.name })
    }

    @Test
    fun creativeDesignAndPhysicsEngine_buildsHouse_drivesAndRedesignsVehicle() = runTest {
        val goalPlanner = GoalPlanningEngine(db.advancedDao())
        val personalityEngine = NpcPersonalityEngine(db.civilizationDao(), db.advancedDao(), goalPlanner)
        val civEngine = CivilizationEngine(db.civilizationDao(), db.advancedDao())
        val designEngine = CreativeDesignEngine()
        val worldEngine = WorldCreationAndPhysicsEngine(db.civilizationDao(), designEngine, securityController)

        val profile = personalityEngine.ensurePersonalityProfile(uid, "npc_01")
        val inv = civEngine.ensureNpcInventory(uid, "npc_01")
        val restricted = labEngine.worldZones.filter { it.type == WorldZoneType.RESTRICTED }

        // Build House in staged construction & advance until ACTIVE
        val houseRes = worldEngine.designAndBuildAsset(
            ownerUid = uid,
            creatorNpcId = "npc_01",
            category = AssetCategory.HOUSE,
            objective = "Solar Shelter",
            personality = profile,
            inventory = inv,
            buildings = labEngine.cityBuildings,
            pillars = labEngine.pillarPositions,
            restrictedZones = restricted,
            preferredX = 2.0f,
            preferredZ = 2.5f
        )
        assertTrue(houseRes.isSuccess)
        val house = houseRes.getOrThrow()
        assertTrue(house.structuralValid && house.collisionValid)
        assertTrue(house.massKg > 50.0)
        assertTrue(house.noveltyScore > 0.0)
        assertEquals("BUILDING", house.status)

        repeat(25) {
            worldEngine.advanceConstructionTasks(
                ownerUid = uid,
                activeNpcPositions = mapOf("npc_01" to Vector3f(house.posX.toFloat(), 0.9f, house.posZ.toFloat())),
                workPerStep = 0.6
            )
        }
        val activeHouse = db.civilizationDao().getGeneratedAssetById(house.id, uid)!!
        assertEquals("ACTIVE", activeHouse.status)
        assertEquals(1.0, activeHouse.constructionProgress, 0.01)

        // Harvest sector resources before building Vehicle (conserving non-negative alloy/energy)
        repeat(2) {
            civEngine.harvestNearbyResources(uid, "npc_01", Vector3f(2f, 0.9f, 2f), labEngine.cityTrees, labEngine.beacons.value, 50L + it)
        }
        val invAfterHouse = civEngine.ensureNpcInventory(uid, "npc_01")
        val vehicleRes = worldEngine.designAndBuildAsset(
            ownerUid = uid,
            creatorNpcId = "npc_01",
            category = AssetCategory.VEHICLE,
            objective = "Exploration Rover",
            personality = profile,
            inventory = invAfterHouse,
            buildings = labEngine.cityBuildings,
            pillars = labEngine.pillarPositions,
            restrictedZones = restricted,
            preferredX = -2.0f,
            preferredZ = -2.0f,
            instantComplete = true
        )
        assertTrue(vehicleRes.isSuccess)
        val rover = vehicleRes.getOrThrow()
        assertTrue(rover.isVehicle && rover.driverNpcId == "npc_01")
        assertTrue(rover.noveltyScore in 0.1..1.0)

        // Step kinematics & verify displacement, fuel consumption, wear accumulation
        val startX = rover.posX
        val startZ = rover.posZ
        repeat(10) {
            worldEngine.stepVehiclesAndWorldEffects(
                ownerUid = uid,
                deltaSec = 0.25f,
                npcTargets = mapOf("npc_01" to Vector3f(6.5f, 0.9f, -2.5f)),
                buildings = labEngine.cityBuildings,
                pillars = labEngine.pillarPositions,
                restrictedZones = restricted,
                allowAutonomousRedesign = false
            )
        }
        val movedRover = db.civilizationDao().getGeneratedAssetById(rover.id, uid)!!
        val movedDist = kotlin.math.hypot(movedRover.posX - startX, movedRover.posZ - startZ)
        assertTrue("Expected rover to move via kinematics, dist=$movedDist", movedDist > 0.4)
        assertTrue(movedRover.vehicleFuel < 1.0)
        assertTrue(movedRover.vehicleWear > 0.0)

        // Harvest repair materials & repair & trigger v2 redesign
        civEngine.harvestNearbyResources(uid, "npc_01", Vector3f(movedRover.posX.toFloat(), 0.9f, movedRover.posZ.toFloat()), labEngine.cityTrees, labEngine.beacons.value, 65L)
        val repaired = worldEngine.repairAndRefuelAsset(uid, rover.id, "npc_01").getOrThrow()
        assertEquals(1.0, repaired.vehicleFuel, 0.001)
        assertEquals(0.0, repaired.vehicleWear, 0.001)

        val v2 = worldEngine.redesignAsset(uid, rover.id, labEngine.cityBuildings, labEngine.pillarPositions, restricted).getOrThrow()
        assertEquals(2, v2.version)
    }

    @Test
    fun civilizationEngine_preservesConservation_andSelfDevDiffPromotesAndRollsBack() = runTest {
        val civEngine = CivilizationEngine(db.civilizationDao(), db.advancedDao())
        val sellerBefore = civEngine.ensureNpcInventory(uid, "npc_01")
        val buyerBefore = civEngine.ensureNpcInventory(uid, "npc_02")

        // Reject invalid excessive trade cleanly without altering balances
        val invalidTrade = civEngine.executeNpcTrade(uid, "npc_01", "npc_02", "ALLOY", 999.0, 2.0)
        assertTrue(invalidTrade.isFailure)

        // Execute valid trade & verify strict material + credit conservation
        val okTrade = civEngine.executeNpcTrade(uid, "npc_01", "npc_02", "ALLOY", 5.0, 3.0)
        assertTrue(okTrade.isSuccess)
        val sellerAfter = civEngine.ensureNpcInventory(uid, "npc_01")
        val buyerAfter = civEngine.ensureNpcInventory(uid, "npc_02")
        assertEquals(sellerBefore.alloyUnits + buyerBefore.alloyUnits, sellerAfter.alloyUnits + buyerAfter.alloyUnits, 0.001)
        assertEquals(sellerBefore.credits + buyerBefore.credits, sellerAfter.credits + buyerAfter.credits, 0.001)

        val settlement = civEngine.foundOrUpdateSettlement(uid, "npc_01", "Alpha Haven", 2.0f, 2.0f, 100L)
        assertEquals("Alpha Haven", settlement.name)

        // Test LCS DiffUtility
        val oldSrc = "line1\nvar speed = 1.0\nline3"
        val newSrc = "line1\nvar speed = 2.4\nvar boost = 0.5\nline3"
        val unified = DiffUtility.unifiedDiff(oldSrc, newSrc, "scripts/npc_agent.gd")
        assertTrue(unified.contains("-var speed = 1.0"))
        assertTrue(unified.contains("+var speed = 2.4"))
        assertTrue(unified.contains("+var boost = 0.5"))
        val sideRows = DiffUtility.sideBySideDiff(oldSrc, newSrc)
        assertTrue(sideRows.any { it.kind == DiffLineKind.MODIFIED })
        assertTrue(sideRows.any { it.kind == DiffLineKind.ADDED })

        // Test Sandboxed Self-Development -> 4/4 tests -> HMAC Promotion -> Regression Auto-Rollback
        val selfDev = SelfDevelopmentEngine(context, db.civilizationDao(), securityController)
        val prop = selfDev.generateAndTestInSandbox(
            ownerUid = uid,
            authorNpcId = "npc_01",
            telemetry = labEngine.telemetry.value.copy(energy = 0.55f),
            config = SimulationConfig(),
            assets = emptyList(),
            stagnationCounter = 2,
        ).getOrThrow()

        assertTrue(prop.staticAnalysisPassed)
        assertEquals(4, prop.testPassedCount)
        assertEquals("PENDING_OWNER", prop.status)
        assertTrue(File(context.filesDir, "sandboxes/selfdev_${prop.id}").exists())

        val promoted = selfDev.approveAndPromoteArtifact(uid, prop.id).getOrThrow()
        assertEquals("APPROVED", promoted.status)
        assertNotNull(promoted.ownerSignature)
        val fileName = promoted.targetFilePath.substringAfterLast('/')
        assertTrue(File(context.filesDir, "primary_modules/$fileName").exists())

        // Simulate severe post-deploy regression -> automatic rollback restores safe state
        val rolledBack = selfDev.monitorPostDeployRegression(uid, liveFitnessScore = 0.15)
        assertEquals(1, rolledBack.size)
        assertEquals("ROLLED_BACK", rolledBack.first().status)
        assertFalse(File(context.filesDir, "primary_modules/$fileName").exists())
    }

    @Test
    fun expandedAdminTabsAndSecurityToggles_renderCleanlyInComposeUi() {
        val vm = LabViewModel(
            application = app,
            ownerUid = uid,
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

        // Open Admin Center & inspect the 3 new tabs
        composeRule.onNodeWithTag("open_modules_drawer_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_admin_center").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_tab_creative_design").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("build_house_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("build_vehicle_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("admin_tab_self_dev_code").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("run_self_dev_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("diff_mode_side_by_side").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("admin_tab_civilization").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("harvest_resources_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("found_settlement_button").performScrollTo().assertIsDisplayed()

        // Navigate to Security Monitor & verify new capability toggles
        composeRule.onNodeWithTag("open_modules_drawer_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_security_center").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("toggle_autonomous_world_mods").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_asset_creation").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_code_generation").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_code_promotion").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_autonomous_learning").performScrollTo().assertIsDisplayed()
    }
}
