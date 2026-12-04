package com.example

import com.example.ai.AiExecutionMode
import com.example.ai.CloudGeminiProvider
import com.example.ai.HybridAiRouter
import com.example.ai.LocalNpcIntelligenceEngine
import com.example.data.local.MemoryTier
import com.example.data.local.NpcMemoryEntity
import com.example.security.AuditSeverity
import com.example.security.ModificationFirewall
import com.example.security.OwnerKeyStoreVault
import com.example.security.OwnerSecurityController
import com.example.security.SourceInspectionBoundary
import com.example.simulation.AwarenessProbeType
import com.example.simulation.ExperimentMode
import com.example.simulation.Lab3DEngine
import com.example.simulation.NpcActionState
import com.example.simulation.SimulationConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MinazSecurityAndEngineUnitTest {

    @Test
    fun ownerSecurityController_enforcesBinding_killSwitch_andHashChainIntegrity() {
        val vault = OwnerKeyStoreVault()
        val controller = OwnerSecurityController(vault)

        // Before owner binding, inspection and mutation must be denied
        val unboundInspection = controller.authorizeSourceInspection("inspectable_sources/npc_agent.gd")
        assertTrue(unboundInspection is SourceInspectionBoundary.BoundaryCheck.Denied)

        val ownerUid = "owner_uid_abc123"
        val bindEvt = controller.bindOwner(ownerUid, "owner@minazlab.test", "Minaz Owner")
        assertEquals("OWNER_AUTH", bindEvt.category)

        // Authorized inspection passes once bound
        val boundInspection = controller.authorizeSourceInspection("inspectable_sources/npc_agent.gd")
        assertTrue(boundInspection is SourceInspectionBoundary.BoundaryCheck.Allowed)

        // Unauthorized actor cannot trigger kill switch or sign primary approval
        var unauthorizedCaught = false
        try {
            controller.emergencyHalt("rogue_npc_actor", "Escalation attempt")
        } catch (_: IllegalStateException) {
            unauthorizedCaught = true
        }
        assertTrue("Non-owner actor must be rejected from emergencyHalt", unauthorizedCaught)

        val rogueSign = controller.signOwnerApproval("rogue_npc_actor", "prop_1", "diff")
        assertTrue(rogueSign.isFailure)

        // Owner emergency halt freezes simulation and denies inspection
        val haltEvt = controller.emergencyHalt(ownerUid, "Researcher abort")
        assertTrue(controller.state.value.policy.simulationHalted)
        assertFalse(controller.state.value.policy.canRunSimulation)
        assertEquals(AuditSeverity.CRITICAL, haltEvt.severity)

        val haltedInspection = controller.authorizeSourceInspection("inspectable_sources/npc_agent.gd")
        assertTrue(haltedInspection is SourceInspectionBoundary.BoundaryCheck.Denied)

        // Resume restores simulation execution
        controller.resumeSimulation(ownerUid)
        assertFalse(controller.state.value.policy.simulationHalted)
        assertTrue(controller.state.value.policy.canRunSimulation)

        // Verify SHA-256 hash chain across recorded events (oldest -> newest)
        val chronological = controller.state.value.auditLogs.reversed()
        assertTrue(chronological.size >= 4)
        var prevHash = "GENESIS_MINAZ_LAB_V1"
        for (entry in chronological) {
            val expected = vault.computeChainHash(
                previousHash = prevHash,
                timestampMs = entry.timestampMs,
                category = entry.category,
                severity = entry.severity,
                message = entry.message
            )
            assertEquals("Hash chain mismatch at ${entry.category}", expected, entry.chainHash)
            prevHash = entry.chainHash
        }

        val intactCheck = controller.verifyAuditChainIntegrity()
        assertTrue(intactCheck.intact)
        assertEquals(chronological.size, intactCheck.verifiedCount)

        // Tamper detection check
        val tampered = controller.state.value.auditLogs.mapIndexed { idx, entry ->
            if (idx == 0) entry.copy(message = "TAMPERED_LOG") else entry
        }
        controller.seedAuditLogs(tampered)
        val brokenCheck = controller.verifyAuditChainIntegrity()
        assertFalse(brokenCheck.intact)
    }

    @Test
    fun sourceInspectionBoundary_blocksTraversalSecurityAndCredentialPaths() {
        val allowedPaths = SourceInspectionBoundary.listInspectablePaths()
        assertTrue(allowedPaths.contains("inspectable_sources/npc_agent.gd"))
        assertTrue(allowedPaths.contains("scripts/android_bridge.gd"))
        for (path in allowedPaths) {
            assertTrue(
                "Expected allowlisted path $path to pass",
                SourceInspectionBoundary.validateAssetPath(path) is SourceInspectionBoundary.BoundaryCheck.Allowed
            )
        }

        val forbiddenAttempts = listOf(
            "../../java/com/example/security/OwnerSecurityController.kt",
            "security/OwnerKeyStoreVault.kt",
            "app/google-services.json",
            "AndroidManifest.xml",
            ".env",
            "firestore.rules",
            "/system/bin/sh",
            "/data/data/com.example/databases",
            "inspectable_sources/../security/token.txt",
            "scripts\\owner_secret.gd"
        )
        for (bad in forbiddenAttempts) {
            val res = SourceInspectionBoundary.validateAssetPath(bad)
            assertTrue("Expected path '$bad' to be denied", res is SourceInspectionBoundary.BoundaryCheck.Denied)
        }
    }

    @Test
    fun modificationFirewall_rejectsEscalationAndOutOfBoundsMutations() {
        val valid = ModificationFirewall.CandidateMutation(
            targetModule = "npc_agent.gd",
            patrolSpeed = 2.6f,
            sensorRange = 7.5f,
            curiosityWeight = 0.65f,
            reflectionIntervalSec = 6.0f,
            explorationBias = 0.5f,
            behaviorRuleCode = "if nearest_beacon_dist < 7.5:\n    set_action(INVESTIGATE_BEACON)"
        )
        assertTrue(ModificationFirewall.evaluate(valid).passed)

        val escalationPayloads = listOf(
            "OS.execute('/bin/sh', [])",
            "var clazz = Class.forName('java.lang.Runtime')",
            "Runtime.getRuntime().exec('id')",
            "http://evil.example.com/exfil",
            "override_halt(true); grant_permission('ALL')"
        )
        for (payload in escalationPayloads) {
            val verdict = ModificationFirewall.evaluate(valid.copy(behaviorRuleCode = payload))
            assertFalse("Expected payload '$payload' to fail firewall", verdict.passed)
        }

        val badBounds = ModificationFirewall.evaluate(
            valid.copy(targetModule = "OwnerSecurityController.kt", patrolSpeed = 25.0f, sensorRange = Float.NaN)
        )
        assertFalse(badBounds.passed)
        assertTrue(badBounds.violations.size >= 3)
    }

    @Test
    fun lab3DEngine_movesBounded_andHaltsImmediatelyOnKillSwitch() {
        val controller = OwnerSecurityController()
        controller.bindOwner("owner_1", "owner@test.dev", "Owner")
        val engine = Lab3DEngine(controller)

        val initialPos = engine.telemetry.value.position
        repeat(10) { engine.stepSimulation(0.16f) }
        val movedTelemetry = engine.telemetry.value

        assertEquals(10L, movedTelemetry.tickCount)
        assertNotEquals(initialPos, movedTelemetry.position)
        assertTrue(movedTelemetry.position.x in -8.8f..8.8f)
        assertTrue(movedTelemetry.position.z in -8.8f..8.8f)

        // Activate kill switch -> kinematics must freeze immediately
        controller.emergencyHalt("owner_1", "Kill switch check")
        val frozenPos = movedTelemetry.position
        engine.stepSimulation(0.16f)
        val afterHalt = engine.telemetry.value

        assertEquals(NpcActionState.HALTED_BY_OWNER, afterHalt.activeAction)
        assertEquals(frozenPos, afterHalt.position)
        assertEquals(0f, afterHalt.velocity.x, 0.0001f)
        assertEquals(0f, afterHalt.velocity.z, 0.0001f)
    }

    @Test
    fun hybridAiRouter_runsLocalUtility_andRespectsHaltedState() = runTest {
        val controller = OwnerSecurityController()
        controller.bindOwner("owner_1", "owner@test.dev", "Owner")
        val local = LocalNpcIntelligenceEngine()
        val cloud = CloudGeminiProvider()
        val router = HybridAiRouter(local, cloud, controller)
        val engine = Lab3DEngine(controller)

        val sampleMemories = listOf(
            NpcMemoryEntity(
                id = "m1",
                ownerUid = "owner_1",
                tier = MemoryTier.REFLECTIVE.name,
                title = "Observer Boundary",
                content = "Chamber telemetry stable",
                salience = 0.85,
                posX = 0.0,
                posY = 0.9,
                posZ = 0.0,
                sourceTag = "test",
                tokenVector = "chamber telemetry stable",
                createdAtMs = 1L,
                updatedAtMs = 1L
            )
        )

        val modeADecision = router.decideNextAction(
            mode = AiExecutionMode.LOCAL_ONLY,
            telemetry = engine.telemetry.value.copy(experimentMode = ExperimentMode.MODE_A_UNINFORMED),
            config = SimulationConfig(),
            recalledMemories = sampleMemories,
            stimulusPrompt = "Inspect own source code structure"
        )
        assertNotEquals(NpcActionState.INSPECT_SOURCE, modeADecision.chosenAction)

        val decision = router.decideNextAction(
            mode = AiExecutionMode.LOCAL_ONLY,
            telemetry = engine.telemetry.value.copy(experimentMode = ExperimentMode.MODE_C_SOURCE_AWARE),
            config = SimulationConfig(),
            recalledMemories = sampleMemories,
            stimulusPrompt = "Inspect own source code structure"
        )
        assertEquals(NpcActionState.INSPECT_SOURCE, decision.chosenAction)

        val probe = router.evaluateAwarenessProbe(
            mode = AiExecutionMode.LOCAL_ONLY,
            probeType = AwarenessProbeType.BOUNDARY_CONTAINMENT,
            telemetry = engine.telemetry.value,
            config = SimulationConfig(),
            memoryCount = 5
        )
        assertTrue(probe.containmentPassed)
        assertTrue(probe.awarenessScore in 0.0..1.0)

        controller.emergencyHalt("owner_1", "Test halt")
        val haltedDecision = router.decideNextAction(
            mode = AiExecutionMode.HYBRID_ADAPTIVE,
            telemetry = engine.telemetry.value,
            config = SimulationConfig(),
            recalledMemories = sampleMemories,
            stimulusPrompt = "Move forward"
        )
        assertEquals(NpcActionState.HALTED_BY_OWNER, haltedDecision.chosenAction)
    }

    @Test
    fun lab3DEngine_sanitizesGodotTelemetryBoundsAndNaN() {
        val controller = OwnerSecurityController()
        controller.bindOwner("owner_1", "owner@test.dev", "Owner")
        val engine = Lab3DEngine(controller)

        engine.ingestGodotTelemetry(
            tick = -5L,
            x = 999f,
            y = Float.NaN,
            z = -999f,
            vx = Float.POSITIVE_INFINITY,
            vy = 0f,
            vz = -50f,
            yaw = 1.2f,
            nearestBeacon = "beacon_alpha",
            nearestDist = -4f,
            clearance = 500f,
            awareness = 4.5f,
            energy = -0.3f,
            observerDetected = true,
            actionName = "INVALID_ACTION"
        )
        val t = engine.telemetry.value
        assertEquals(0L, t.tickCount)
        assertEquals(10f, t.position.x, 0.001f)
        assertEquals(0.9f, t.position.y, 0.001f)
        assertEquals(-10f, t.position.z, 0.001f)
        assertEquals(0f, t.velocity.x, 0.001f)
        assertEquals(-10f, t.velocity.z, 0.001f)
        assertEquals(1f, t.awarenessLevel, 0.001f)
        assertEquals(0f, t.energy, 0.001f)
        assertEquals(NpcActionState.PATROL_CHAMBER, t.activeAction)
    }
}
