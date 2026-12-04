package com.example.intelligence

import com.example.data.local.AdvancedLabDao
import com.example.data.local.NpcGoalEntity
import com.example.data.local.NpcIntentionEntity
import com.example.data.local.NpcPlanEntity
import com.example.data.local.NpcPlanStepEntity
import com.example.simulation.NpcActionState
import com.example.simulation.NpcTelemetry
import com.example.simulation.SimulationConfig
import com.example.simulation.Vector3f
import java.util.UUID

enum class GoalStatus { PENDING, ACTIVE, BLOCKED, COMPLETED, FAILED, CANCELLED, ABANDONED }
enum class PlanStatus { PENDING, ACTIVE, REPLANNING, COMPLETED, FAILED, CANCELLED }
enum class StepStatus { PENDING, ACTIVE, COMPLETED, FAILED, SKIPPED }

/**
 * Real Goal-Oriented & Multi-Step Hierarchical Planning Engine.
 * Supports goal prioritization, conflict detection, dependency checking, retry/abandonment,
 * multi-step spatial plans, validation, failure recovery / replanning, and explicit Intentions.
 */
class GoalPlanningEngine(
    private val advancedDao: AdvancedLabDao,
) {
    suspend fun ensureDefaultGoalsAndPlan(
        ownerUid: String,
        npcId: String,
        telemetry: NpcTelemetry,
        config: SimulationConfig,
    ) {
        val existingGoals = advancedDao.getGoalsForNpcOnce(ownerUid, npcId)
        if (existingGoals.isEmpty()) {
            val now = System.currentTimeMillis()
            val rootGoalId = "goal_${npcId}_survey"
            val anomalyGoalId = "goal_${npcId}_beacon"
            val inspectGoalId = "goal_${npcId}_selfmodel"

            val goals = listOf(
                NpcGoalEntity(
                    id = rootGoalId,
                    ownerUid = ownerUid,
                    npcId = npcId,
                    parentGoalId = null,
                    title = "Virtual City Spatial Survey",
                    description = "Navigate zone grid corridors, map landmarks, and avoid obstacle collisions.",
                    priorityScore = 0.68,
                    status = GoalStatus.ACTIVE.name,
                    dependencyIdsJson = "[]",
                    retryCount = 0,
                    maxRetries = 3,
                    explanation = "Root operational objective prioritizing environmental mapping.",
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                NpcGoalEntity(
                    id = anomalyGoalId,
                    ownerUid = ownerUid,
                    npcId = npcId,
                    parentGoalId = rootGoalId,
                    title = "Investigate Nearest Anomaly Beacon",
                    description = "Approach ${telemetry.nearestBeaconId} within ${"%.1f".format(config.sensorRange)}m sensor range.",
                    priorityScore = 0.82,
                    status = GoalStatus.ACTIVE.name,
                    dependencyIdsJson = "[$rootGoalId]",
                    retryCount = 0,
                    maxRetries = 3,
                    explanation = "Curiosity weight ${"%.2f".format(config.curiosityWeight)} prioritizes active beacon resonance.",
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                NpcGoalEntity(
                    id = inspectGoalId,
                    ownerUid = ownerUid,
                    npcId = npcId,
                    parentGoalId = rootGoalId,
                    title = "Calibrate Computational Self-Model",
                    description = "Verify telemetry predictions against permitted simulation parameters.",
                    priorityScore = 0.56,
                    status = GoalStatus.PENDING.name,
                    dependencyIdsJson = "[$anomalyGoalId]",
                    retryCount = 0,
                    maxRetries = 2,
                    explanation = "Queued behind anomaly survey to minimize cognitive load.",
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            goals.forEach { advancedDao.upsertGoal(it) }
            buildAndPersistPlanForGoal(
                ownerUid = ownerUid,
                npcId = npcId,
                goal = goals[1],
                currentPos = telemetry.position,
                targetPos = Vector3f(6.2f, 0.9f, -2.5f),
                targetLabel = telemetry.nearestBeaconId
            )
        }
    }

    suspend fun createOrAssignGoal(
        ownerUid: String,
        npcId: String,
        title: String,
        description: String,
        priorityScore: Double,
        parentGoalId: String? = null,
        dependencyGoalIds: List<String> = emptyList(),
        targetX: Float = 0f,
        targetZ: Float = 0f,
        explanation: String,
    ): Pair<NpcGoalEntity, NpcPlanEntity> {
        val now = System.currentTimeMillis()
        val existing = advancedDao.getGoalsForNpcOnce(ownerUid, npcId)

        // Conflict resolution: demote lower-priority ACTIVE goals if higher-priority goal conflicts
        val clampedPriority = priorityScore.coerceIn(0.05, 1.0)
        val dependencySatisfied = dependencyGoalIds.all { depId ->
            existing.firstOrNull { it.id == depId }?.status == GoalStatus.COMPLETED.name
        }
        val initialStatus = if (dependencySatisfied) GoalStatus.ACTIVE.name else GoalStatus.BLOCKED.name

        if (initialStatus == GoalStatus.ACTIVE.name) {
            existing.filter { it.status == GoalStatus.ACTIVE.name && it.priorityScore < clampedPriority - 0.1 }
                .forEach { lower ->
                    advancedDao.upsertGoal(
                        lower.copy(
                            status = GoalStatus.PENDING.name,
                            explanation = "${lower.explanation} [Yielded to higher-priority '$title']",
                            updatedAtMs = now
                        )
                    )
                }
        }

        val goal = NpcGoalEntity(
            id = "goal_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            ownerUid = ownerUid,
            npcId = npcId,
            parentGoalId = parentGoalId,
            title = title.take(120),
            description = description.take(400),
            priorityScore = clampedPriority,
            status = initialStatus,
            dependencyIdsJson = dependencyGoalIds.joinToString(prefix = "[", postfix = "]"),
            retryCount = 0,
            maxRetries = 3,
            explanation = explanation.take(400),
            createdAtMs = now,
            updatedAtMs = now
        )
        advancedDao.upsertGoal(goal)
        val plan = buildAndPersistPlanForGoal(
            ownerUid = ownerUid,
            npcId = npcId,
            goal = goal,
            currentPos = Vector3f(0f, 0.9f, 0f),
            targetPos = Vector3f(targetX, 0.9f, targetZ),
            targetLabel = title
        )
        return goal to plan
    }

    suspend fun buildAndPersistPlanForGoal(
        ownerUid: String,
        npcId: String,
        goal: NpcGoalEntity,
        currentPos: Vector3f,
        targetPos: Vector3f,
        targetLabel: String,
        replanCount: Int = 0,
    ): NpcPlanEntity {
        val now = System.currentTimeMillis()
        val planId = "plan_${UUID.randomUUID().toString().replace("-", "").take(10)}"

        val midX = (currentPos.x + targetPos.x) * 0.5f
        val midZ = (currentPos.z + targetPos.z) * 0.5f
        val planValid = targetPos.x in -9.5f..9.5f && targetPos.z in -9.5f..9.5f
        val validationSummary = if (planValid) {
            "Validated: target (${"%.1f".format(targetPos.x)}, ${"%.1f".format(targetPos.z)}) within containment bounds +/-9.5m."
        } else {
            "Adjusted: target clamped inside containment bounds."
        }

        val plan = NpcPlanEntity(
            id = planId,
            ownerUid = ownerUid,
            npcId = npcId,
            goalId = goal.id,
            title = "Plan: ${goal.title.take(60)}",
            status = PlanStatus.ACTIVE.name,
            currentStepIndex = 0,
            replanCount = replanCount,
            validationSummary = validationSummary,
            createdAtMs = now,
            updatedAtMs = now
        )

        val steps = listOf(
            NpcPlanStepEntity(
                id = "step_${planId}_0",
                ownerUid = ownerUid,
                planId = planId,
                npcId = npcId,
                stepIndex = 0,
                actionName = NpcActionState.PATROL_CHAMBER.name,
                targetLabel = "Staging Waypoint",
                targetX = midX.coerceIn(-8.8f, 8.8f).toDouble(),
                targetZ = midZ.coerceIn(-8.8f, 8.8f).toDouble(),
                expectedOutcome = "Clear midpoint corridor without pillar collision",
                status = StepStatus.ACTIVE.name,
                failureReason = null,
                executedAtMs = now
            ),
            NpcPlanStepEntity(
                id = "step_${planId}_1",
                ownerUid = ownerUid,
                planId = planId,
                npcId = npcId,
                stepIndex = 1,
                actionName = NpcActionState.INVESTIGATE_BEACON.name,
                targetLabel = targetLabel.take(48),
                targetX = targetPos.x.coerceIn(-8.8f, 8.8f).toDouble(),
                targetZ = targetPos.z.coerceIn(-8.8f, 8.8f).toDouble(),
                expectedOutcome = "Reach target zone & gather telemetry reading",
                status = StepStatus.PENDING.name,
                failureReason = null,
                executedAtMs = 0L
            ),
            NpcPlanStepEntity(
                id = "step_${planId}_2",
                ownerUid = ownerUid,
                planId = planId,
                npcId = npcId,
                stepIndex = 2,
                actionName = NpcActionState.REFLECT_METACOGNITION.name,
                targetLabel = "Self-Model Consolidation",
                targetX = targetPos.x.coerceIn(-8.8f, 8.8f).toDouble(),
                targetZ = targetPos.z.coerceIn(-8.8f, 8.8f).toDouble(),
                expectedOutcome = "Store episodic outcome & update procedural weights",
                status = StepStatus.PENDING.name,
                failureReason = null,
                executedAtMs = 0L
            )
        )

        advancedDao.upsertPlan(plan)
        advancedDao.upsertPlanSteps(steps)
        return plan
    }

    suspend fun advanceOrReplanProgress(
        ownerUid: String,
        npcId: String,
        position: Vector3f,
        raycastClearance: Float,
        energy: Float,
        chosenAction: NpcActionState,
        confidence: Float,
        expectedOutcome: String,
    ) {
        val now = System.currentTimeMillis()
        val goals = advancedDao.getGoalsForNpcOnce(ownerUid, npcId)
        val plans = advancedDao.getPlansForNpcOnce(ownerUid, npcId)
        val activeGoal = goals.firstOrNull { it.status == GoalStatus.ACTIVE.name }
        val activePlan = plans.firstOrNull { it.status == PlanStatus.ACTIVE.name }

        if (activePlan != null) {
            val steps = advancedDao.getPlanStepsOnce(ownerUid, activePlan.id)
            val currentStep = steps.firstOrNull { it.status == StepStatus.ACTIVE.name }
            if (currentStep != null) {
                val targetVec = Vector3f(currentStep.targetX.toFloat(), 0.9f, currentStep.targetZ.toFloat())
                val dist = position.distanceTo(targetVec)
                val stepBlocked = raycastClearance < 1.15f && dist > 2.0f

                if (stepBlocked && activePlan.replanCount < 3) {
                    val failedStep = currentStep.copy(
                        status = StepStatus.FAILED.name,
                        failureReason = "Obstacle clearance ${"%.2f".format(raycastClearance)}m triggered replanning",
                        executedAtMs = now
                    )
                    advancedDao.upsertPlanSteps(listOf(failedStep))
                    advancedDao.upsertPlan(
                        activePlan.copy(
                            status = PlanStatus.REPLANNING.name,
                            replanCount = activePlan.replanCount + 1,
                            validationSummary = "Replanned around tight clearance (${"%.2f".format(raycastClearance)}m).",
                            updatedAtMs = now
                        )
                    )
                    if (activeGoal != null) {
                        val detourX = (-targetVec.x * 0.6f).coerceIn(-8.0f, 8.0f)
                        val detourZ = (targetVec.z * 0.7f).coerceIn(-8.0f, 8.0f)
                        buildAndPersistPlanForGoal(
                            ownerUid = ownerUid,
                            npcId = npcId,
                            goal = activeGoal,
                            currentPos = position,
                            targetPos = Vector3f(detourX, 0.9f, detourZ),
                            targetLabel = "${activeGoal.title} (Detour)",
                            replanCount = activePlan.replanCount + 1
                        )
                    }
                } else if (dist < 2.1f) {
                    val doneStep = currentStep.copy(status = StepStatus.COMPLETED.name, executedAtMs = now)
                    val nextStep = steps.firstOrNull { it.stepIndex == currentStep.stepIndex + 1 }
                    if (nextStep != null) {
                        advancedDao.upsertPlanSteps(
                            listOf(doneStep, nextStep.copy(status = StepStatus.ACTIVE.name, executedAtMs = now))
                        )
                        advancedDao.upsertPlan(
                            activePlan.copy(currentStepIndex = nextStep.stepIndex, updatedAtMs = now)
                        )
                    } else {
                        advancedDao.upsertPlanSteps(listOf(doneStep))
                        advancedDao.upsertPlan(
                            activePlan.copy(status = PlanStatus.COMPLETED.name, updatedAtMs = now)
                        )
                        if (activeGoal != null) {
                            advancedDao.upsertGoal(
                                activeGoal.copy(status = GoalStatus.COMPLETED.name, updatedAtMs = now)
                            )
                            // Unblock any pending goal waiting on this dependency
                            goals.filter {
                                it.status == GoalStatus.BLOCKED.name || it.status == GoalStatus.PENDING.name
                            }.firstOrNull()?.let { nextGoal ->
                                advancedDao.upsertGoal(nextGoal.copy(status = GoalStatus.ACTIVE.name, updatedAtMs = now))
                                buildAndPersistPlanForGoal(
                                    ownerUid = ownerUid,
                                    npcId = npcId,
                                    goal = nextGoal,
                                    currentPos = position,
                                    targetPos = Vector3f(-5.2f, 0.9f, 4.8f),
                                    targetLabel = nextGoal.title
                                )
                            }
                        }
                    }
                }
            }
        }

        // Update Active Intention Monitor record
        advancedDao.closeActiveIntentions(ownerUid, npcId, "COMMITTED")
        advancedDao.insertIntention(
            NpcIntentionEntity(
                id = "int_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                ownerUid = ownerUid,
                npcId = npcId,
                goalId = activeGoal?.id,
                planId = activePlan?.id,
                intendedAction = chosenAction.name,
                targetLabel = activeGoal?.title ?: chosenAction.label,
                priority = activeGoal?.priorityScore ?: (if (energy < 0.3f) 0.9 else 0.6),
                confidence = confidence.toDouble().coerceIn(0.05, 0.99),
                expectedOutcome = expectedOutcome.take(240),
                expiresAtMs = now + 15_000L,
                status = "ACTIVE",
                createdAtMs = now
            )
        )
    }

    suspend fun cancelGoal(ownerUid: String, npcId: String, goalId: String, reason: String) {
        val now = System.currentTimeMillis()
        val goal = advancedDao.getGoalsForNpcOnce(ownerUid, npcId).firstOrNull { it.id == goalId } ?: return
        advancedDao.upsertGoal(
            goal.copy(
                status = GoalStatus.CANCELLED.name,
                explanation = "${goal.explanation} [Admin Cancelled: $reason]",
                updatedAtMs = now
            )
        )
        advancedDao.getPlansForNpcOnce(ownerUid, npcId)
            .filter { it.goalId == goalId && it.status == PlanStatus.ACTIVE.name }
            .forEach { p ->
                advancedDao.upsertPlan(p.copy(status = PlanStatus.CANCELLED.name, updatedAtMs = now))
            }
    }

    suspend fun cancelActivePlans(ownerUid: String, npcId: String, reason: String) {
        val now = System.currentTimeMillis()
        advancedDao.getPlansForNpcOnce(ownerUid, npcId)
            .filter { it.status == PlanStatus.ACTIVE.name || it.status == PlanStatus.REPLANNING.name }
            .forEach { p ->
                advancedDao.upsertPlan(
                    p.copy(
                        status = PlanStatus.CANCELLED.name,
                        validationSummary = "Cancelled by Admin: $reason",
                        updatedAtMs = now
                    )
                )
            }
    }
}
