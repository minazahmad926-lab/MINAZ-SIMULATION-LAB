package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiDecisionResult
import com.example.ai.AiExecutionMode
import com.example.ai.AiProviderRuntimeConfig
import com.example.ai.AiProviderUsed
import com.example.ai.CloudGeminiProvider
import com.example.ai.HybridAiRouter
import com.example.ai.LocalNpcIntelligenceEngine
import com.example.ai.NpcDialogueTurn
import com.example.ai.SelfInspectionAnalysis
import com.example.creation.AssetCategory
import com.example.creation.CivilizationCoordinator
import com.example.data.export.ResearchDataExchange
import com.example.data.local.AdminInterventionEntity
import com.example.data.local.AiResponseLogEntity
import com.example.data.local.AwarenessExperimentEntity
import com.example.data.local.CandidateEvaluationEntity
import com.example.data.local.CodeArtifactProposalEntity
import com.example.data.local.CodeInspectionRecordEntity
import com.example.data.local.ConstructionTaskEntity
import com.example.data.local.DecisionRecordEntity
import com.example.data.local.EconomicTransactionEntity
import com.example.data.local.ExperimentDefinitionEntity
import com.example.data.local.ExperimentMetricEntity
import com.example.data.local.ExperimentRunEntity
import com.example.data.local.GeneratedAssetEntity
import com.example.data.local.MemoryRelationEntity
import com.example.data.local.MemoryRetrievalLogEntity
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDatabase
import com.example.data.local.ModificationProposalEntity
import com.example.data.local.NpcActionResultEntity
import com.example.data.local.NpcGoalEntity
import com.example.data.local.NpcIntentionEntity
import com.example.data.local.NpcLearningRecordEntity
import com.example.data.local.NpcMemoryEntity
import com.example.data.local.NpcPerceptionEntity
import com.example.data.local.NpcPersonalityProfileEntity
import com.example.data.local.NpcPlanEntity
import com.example.data.local.NpcPlanStepEntity
import com.example.data.local.NpcProfileEntity
import com.example.data.local.NpcRelationshipEntity
import com.example.data.local.NpcSelfModelEntity
import com.example.data.local.PrimarySnapshotEntity
import com.example.data.local.ResourceInventoryEntity
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.SettlementEntity
import com.example.data.local.WorldSnapshotEntity
import com.example.data.preferences.AppPreferencesDataStore
import com.example.data.preferences.LabAppSettings
import com.example.data.remote.FirestoreSyncRepository
import com.example.intelligence.DecisionExplainabilityBundle
import com.example.intelligence.DecisionExplainabilityEngine
import com.example.intelligence.GoalPlanningEngine
import com.example.intelligence.NpcLearningEngine
import com.example.intelligence.NpcPerceptionAndStateEngine
import com.example.research.ExperimentSuiteEngine
import com.example.research.ResearchExperimentManager
import com.example.research.VariantComparisonReport
import com.example.security.AdminCapability
import com.example.security.AuditSeverity
import com.example.security.ModificationFirewall
import com.example.security.OwnerSecurityController
import com.example.security.SecurityAuditEntry
import com.example.security.SecurityControllerState
import com.example.simulation.AwarenessProbeType
import com.example.simulation.AwarenessResearchEngine
import com.example.simulation.ExperimentMode
import com.example.simulation.FiveMemoryRepository
import com.example.simulation.HeatmapVisitSample
import com.example.simulation.InteractiveObject
import com.example.simulation.Lab3DEngine
import com.example.simulation.MinazGodotPlugin
import com.example.simulation.MultiAgentMessage
import com.example.simulation.MultiAgentWorldManager
import com.example.simulation.NpcActionState
import com.example.simulation.NpcBehaviorMode
import com.example.simulation.NpcMorphologyConfig
import com.example.simulation.NpcTelemetry
import com.example.simulation.SandboxEngine
import com.example.simulation.SandboxRunReport
import com.example.simulation.SimulationConfig
import com.example.simulation.SimulationStateRepository
import com.example.simulation.SourceCodeInspector
import com.example.simulation.SourceFileEntry
import com.example.simulation.Vector3f
import com.example.simulation.WeatherType
import com.example.simulation.WorldBeacon
import com.example.simulation.WorldEventType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "LabViewModel"

sealed interface OperationUiState {
    data object Idle : OperationUiState
    data class Busy(val label: String) : OperationUiState
    data class Success(val message: String) : OperationUiState
    data class Error(val message: String) : OperationUiState
}

enum class ViewportRendererMode(val label: String) {
    CITY_2D("2D City Map"),
    GLES_3D("GLES 3D"),
    GODOT_4("Godot 4 3D"),
}

class LabViewModel(
    application: Application,
    val ownerUid: String,
    val ownerEmail: String,
    val ownerDisplayName: String,
    val securityController: OwnerSecurityController,
    val labEngine: Lab3DEngine,
    private val firestoreSync: FirestoreSyncRepository,
) : ViewModel() {

    private val appContext: Application = application
    private val database = MinazLabDatabase.getInstance(appContext)
    private val dao = database.labDao()
    private val advancedDao = database.advancedDao()
    private val civilizationDao = database.civilizationDao()
    val preferences = AppPreferencesDataStore(appContext)
    private val memoryRepository = FiveMemoryRepository(dao, firestoreSync, advancedDao)
    private val localAi = LocalNpcIntelligenceEngine()
    private val cloudAi = CloudGeminiProvider()
    private val hybridAiRouter = HybridAiRouter(localAi, cloudAi, securityController)
    private val sourceInspector = SourceCodeInspector(appContext, securityController, hybridAiRouter, memoryRepository)
    private val sandboxEngine = SandboxEngine(
        context = appContext,
        dao = dao,
        firestoreSync = firestoreSync,
        securityController = securityController,
        hybridAiRouter = hybridAiRouter,
        memoryRepository = memoryRepository,
        labEngine = labEngine
    )
    private val awarenessEngine = AwarenessResearchEngine(
        dao = dao,
        firestoreSync = firestoreSync,
        securityController = securityController,
        hybridAiRouter = hybridAiRouter,
        memoryRepository = memoryRepository,
        labEngine = labEngine
    )
    val experimentSuiteEngine = ExperimentSuiteEngine(
        dao = dao,
        securityController = securityController,
        labEngine = labEngine,
        hybridAiRouter = hybridAiRouter,
        memoryRepository = memoryRepository,
        sourceInspector = sourceInspector,
        sandboxEngine = sandboxEngine,
    )

    val goalPlanningEngine = GoalPlanningEngine(advancedDao)
    val explainabilityEngine = DecisionExplainabilityEngine()
    val learningEngine = NpcLearningEngine(advancedDao)
    val perceptionEngine = NpcPerceptionAndStateEngine(advancedDao)
    val multiAgentManager = MultiAgentWorldManager(advancedDao)
    val simStateRepository = SimulationStateRepository(advancedDao)
    val experimentManager = ResearchExperimentManager(advancedDao, labEngine)
    val adminCoordinator = AdminControlCoordinator(
        ownerUid = ownerUid,
        advancedDao = advancedDao,
        securityController = securityController,
        labEngine = labEngine,
        multiAgentManager = multiAgentManager,
        goalPlanningEngine = goalPlanningEngine,
        learningEngine = learningEngine,
        memoryRepository = memoryRepository,
        simStateRepository = simStateRepository,
        experimentManager = experimentManager
    )
    val civilizationCoordinator = CivilizationCoordinator(
        context = appContext,
        ownerUid = ownerUid,
        civilizationDao = civilizationDao,
        advancedDao = advancedDao,
        securityController = securityController,
        labEngine = labEngine,
        multiAgentManager = multiAgentManager,
        memoryRepository = memoryRepository,
        goalPlanningEngine = goalPlanningEngine,
    )

    var godotPlugin: MinazGodotPlugin? = null

    val securityState: StateFlow<SecurityControllerState> = securityController.state
    val telemetry: StateFlow<NpcTelemetry> = labEngine.telemetry
    val beacons: StateFlow<List<WorldBeacon>> = labEngine.beacons
    val interactiveObjects: StateFlow<List<InteractiveObject>> = labEngine.interactiveObjects
    val primaryConfig: StateFlow<SimulationConfig> = labEngine.primaryConfig
    val activePath: StateFlow<List<Vector3f>> = labEngine.activePath

    val appSettings: StateFlow<LabAppSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, LabAppSettings())

    val memories: StateFlow<List<NpcMemoryEntity>> = memoryRepository.observeAllMemories(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val experiments: StateFlow<List<AwarenessExperimentEntity>> = dao.observeExperiments(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val experimentRuns: StateFlow<List<ExperimentRunEntity>> = dao.observeExperimentRuns(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val proposals: StateFlow<List<ModificationProposalEntity>> = dao.observeProposals(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val snapshots: StateFlow<List<PrimarySnapshotEntity>> = dao.observeSnapshots(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val persistedAuditLogs: StateFlow<List<SecurityAuditEntity>> = dao.observeAuditLogs(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val decisionRecords: StateFlow<List<DecisionRecordEntity>> = dao.observeDecisionRecords(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val codeInspections: StateFlow<List<CodeInspectionRecordEntity>> = dao.observeCodeInspections(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val aiResponseLogs: StateFlow<List<AiResponseLogEntity>> = dao.observeAiResponseLogs(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selfModel: StateFlow<NpcSelfModelEntity?> = dao.observeSelfModel(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // Room v3 reactive flows for Admin Intelligence Center & Multi-Agent modules
    val agentProfiles: StateFlow<List<NpcProfileEntity>> = multiAgentManager.agentProfiles
    val selectedNpcId: StateFlow<String> = multiAgentManager.selectedNpcId
    val agentPaths: StateFlow<Map<String, List<Vector3f>>> = multiAgentManager.agentPaths
    val heatmapSamples: StateFlow<List<HeatmapVisitSample>> = multiAgentManager.heatmapSamples
    val agentMessages: StateFlow<List<MultiAgentMessage>> = multiAgentManager.agentMessages

    val npcGoals: StateFlow<List<NpcGoalEntity>> = advancedDao.observeGoals(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val npcPlans: StateFlow<List<NpcPlanEntity>> = advancedDao.observePlans(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val npcPlanSteps: StateFlow<List<NpcPlanStepEntity>> = advancedDao.observeAllPlanSteps(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val npcIntentions: StateFlow<List<NpcIntentionEntity>> = advancedDao.observeIntentions(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val npcPerceptions: StateFlow<List<NpcPerceptionEntity>> = advancedDao.observePerceptions(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val learningRecords: StateFlow<List<NpcLearningRecordEntity>> = advancedDao.observeLearningRecords(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val npcRelationships: StateFlow<List<NpcRelationshipEntity>> = advancedDao.observeRelationships(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val actionResults: StateFlow<List<NpcActionResultEntity>> = advancedDao.observeActionResults(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val adminInterventions: StateFlow<List<AdminInterventionEntity>> = advancedDao.observeAdminInterventions(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val experimentDefinitions: StateFlow<List<ExperimentDefinitionEntity>> = advancedDao.observeExperimentDefinitions(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val experimentMetrics: StateFlow<List<ExperimentMetricEntity>> = advancedDao.observeExperimentMetrics(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val candidateEvaluations: StateFlow<List<CandidateEvaluationEntity>> = advancedDao.observeCandidateEvaluations(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val memoryRelations: StateFlow<List<MemoryRelationEntity>> = advancedDao.observeMemoryRelations(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val memoryRetrievalLogs: StateFlow<List<MemoryRetrievalLogEntity>> = advancedDao.observeMemoryRetrievalLogs(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val worldSnapshots: StateFlow<List<WorldSnapshotEntity>> = advancedDao.observeWorldSnapshots(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Room v4 reactive flows for Autonomous Civilization, Creative 3D Design & Self-Dev
    val npcPersonalities: StateFlow<List<NpcPersonalityProfileEntity>> = civilizationDao.observePersonalities(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val generatedAssets: StateFlow<List<GeneratedAssetEntity>> = civilizationDao.observeGeneratedAssets(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val resourceInventories: StateFlow<List<ResourceInventoryEntity>> = civilizationDao.observeInventories(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val economicTransactions: StateFlow<List<EconomicTransactionEntity>> = civilizationDao.observeTransactions(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val settlements: StateFlow<List<SettlementEntity>> = civilizationDao.observeSettlements(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val constructionTasks: StateFlow<List<ConstructionTaskEntity>> = civilizationDao.observeConstructionTasks(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val codeProposals: StateFlow<List<CodeArtifactProposalEntity>> = civilizationDao.observeCodeProposals(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _lastExplainability = MutableStateFlow<DecisionExplainabilityBundle?>(null)
    val lastExplainability: StateFlow<DecisionExplainabilityBundle?> = _lastExplainability.asStateFlow()

    private val _lastComparisonReport = MutableStateFlow<VariantComparisonReport?>(null)
    val lastComparisonReport: StateFlow<VariantComparisonReport?> = _lastComparisonReport.asStateFlow()

    private val _aiMode = MutableStateFlow(AiExecutionMode.HYBRID_ADAPTIVE)
    val aiMode: StateFlow<AiExecutionMode> = _aiMode.asStateFlow()

    private val _rendererMode = MutableStateFlow(ViewportRendererMode.GLES_3D)
    val rendererMode: StateFlow<ViewportRendererMode> = _rendererMode.asStateFlow()

    private val _lastDecision = MutableStateFlow<AiDecisionResult?>(null)
    val lastDecision: StateFlow<AiDecisionResult?> = _lastDecision.asStateFlow()

    private val _operationState = MutableStateFlow<OperationUiState>(OperationUiState.Idle)
    val operationState: StateFlow<OperationUiState> = _operationState.asStateFlow()

    private val _inspectedFile = MutableStateFlow<SourceFileEntry?>(null)
    val inspectedFile: StateFlow<SourceFileEntry?> = _inspectedFile.asStateFlow()

    private val _inspectionAnalysis = MutableStateFlow<SelfInspectionAnalysis?>(null)
    val inspectionAnalysis: StateFlow<SelfInspectionAnalysis?> = _inspectionAnalysis.asStateFlow()

    private val _lastSandboxReport = MutableStateFlow<SandboxRunReport?>(null)
    val lastSandboxReport: StateFlow<SandboxRunReport?> = _lastSandboxReport.asStateFlow()

    private val _aiLatencyHistory = MutableStateFlow<List<Pair<String, Long>>>(emptyList())
    val aiLatencyHistory: StateFlow<List<Pair<String, Long>>> = _aiLatencyHistory.asStateFlow()

    private val _semanticRecallResults = MutableStateFlow<List<NpcMemoryEntity>>(emptyList())
    val semanticRecallResults: StateFlow<List<NpcMemoryEntity>> = _semanticRecallResults.asStateFlow()

    private val _conversationHistory = MutableStateFlow<List<NpcDialogueTurn>>(emptyList())
    val conversationHistory: StateFlow<List<NpcDialogueTurn>> = _conversationHistory.asStateFlow()

    private val _auditChainVerification = MutableStateFlow<OwnerSecurityController.AuditChainVerificationResult?>(null)
    val auditChainVerification: StateFlow<OwnerSecurityController.AuditChainVerificationResult?> =
        _auditChainVerification.asStateFlow()

    val inspectablePaths: List<String> = sourceInspector.listInspectablePaths()
    private var simLoopJob: Job? = null
    private var activeTaskJob: Job? = null

    init {
        observePreferences()
        initializeOwnerWorkspace()
        startSimulationLoop()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferences.settings.collect { cfg ->
                hybridAiRouter.runtimeConfig = AiProviderRuntimeConfig(
                    offlineModeOnly = cfg.offlineModeOnly,
                    networkPermissionAllowed = cfg.networkPermissionAllowed,
                    selectedCloudModel = cfg.selectedCloudModel,
                    maxSessionRequests = cfg.maxSessionRequests,
                    maxOutputTokens = cfg.maxOutputTokens,
                )
                AiExecutionMode.entries.firstOrNull { it.name == cfg.aiExecutionModeName }?.let {
                    _aiMode.value = it
                }
                ExperimentMode.entries.firstOrNull { it.name == cfg.experimentModeName }?.let { mode ->
                    if (labEngine.telemetry.value.experimentMode != mode) {
                        labEngine.setExperimentMode(mode)
                    }
                }
                labEngine.setDeterministicSeed(cfg.deterministicSeed)
            }
        }
    }

    private fun initializeOwnerWorkspace() {
        viewModelScope.launch {
            val initEvent = securityController.bindOwner(ownerUid, ownerEmail, ownerDisplayName)
            persistAuditEntry(initEvent)

            firestoreSync.ensureOwnerProfile(securityController.state.value.policy)
                .onSuccess { remoteProfile ->
                    if (remoteProfile != null) {
                        securityController.applyRemotePolicy(
                            simulationHalted = remoteProfile.simulationHalted,
                            allowCloudAi = remoteProfile.allowCloudAi,
                            allowSourceInspection = remoteProfile.allowSourceInspection,
                            allowSandboxSelfMod = remoteProfile.allowSandboxSelfMod,
                        )
                    }
                }

            memoryRepository.ensureBaselineMemories(ownerUid, "npc_01")
            memoryRepository.ensureBaselineMemories(ownerUid, "npc_02")
            sandboxEngine.ensureInitialPrimarySnapshot(ownerUid)

            val savedBundle = simStateRepository.loadLatestWorldState(ownerUid)
            if (savedBundle != null) {
                labEngine.restoreFromBundle(savedBundle)
                multiAgentManager.restoreAgentsFromList(ownerUid, savedBundle.profiles)
            }
            multiAgentManager.ensureDefaultAgents(ownerUid, labEngine.telemetry.value)
            civilizationCoordinator.initializeWorkspace()
            goalPlanningEngine.ensureDefaultGoalsAndPlan(
                ownerUid, "npc_01", labEngine.telemetry.value, labEngine.primaryConfig.value
            )
            goalPlanningEngine.ensureDefaultGoalsAndPlan(
                ownerUid, "npc_02", labEngine.telemetry.value, labEngine.primaryConfig.value
            )
            refreshSelfModelRecord()

            sourceInspector.readSourceFile("inspectable_sources/npc_agent.gd")
                .onSuccess { _inspectedFile.value = it }
        }
    }

    private fun startSimulationLoop() {
        simLoopJob?.cancel()
        simLoopJob = viewModelScope.launch {
            var tickCycle = 0
            while (isActive) {
                val speed = labEngine.telemetry.value.speedMultiplier.coerceIn(0.5f, 4.0f)
                val stepDelayMs = (appSettings.value.tickCadenceMs / speed).toLong().coerceIn(80L, 2000L)
                delay(stepDelayMs)
                if (securityController.state.value.policy.canRunSimulation) {
                    val primaryFrozen = agentProfiles.value.firstOrNull { it.isPrimary }?.frozen == true
                    if (!primaryFrozen) {
                        labEngine.stepSimulation(0.16f)
                    }
                    val tel = labEngine.telemetry.value
                    multiAgentManager.syncPrimaryTelemetryToProfile(ownerUid, tel)
                    multiAgentManager.stepSecondaryAgents(
                        ownerUid = ownerUid,
                        deltaSec = 0.16f * speed,
                        config = labEngine.primaryConfig.value,
                        buildings = labEngine.cityBuildings,
                        pillars = labEngine.pillarPositions,
                        beacons = labEngine.beacons.value,
                        restrictedZones = labEngine.worldZones.filter {
                            it.type == com.example.simulation.WorldZoneType.RESTRICTED
                        },
                        weather = tel.weatherType,
                    )
                    civilizationCoordinator.stepPhysicsAndConstruction(0.16f * speed, godotPlugin)
                    tickCycle++
                    if (tickCycle % 25 == 0) {
                        runAutonomousCognitiveCycle(stimulus = null)
                    }
                    if (tickCycle % 45 == 0) {
                        civilizationCoordinator.stepAutonomousCivilizationCycle(godotPlugin)
                    }
                    val currentPolicy = securityController.state.value.policy
                    val needsEnvAdaptation = tel.weatherType != WeatherType.CLEAR ||
                        tel.energy < 0.45f ||
                        tel.raycastClearance < 2.4f ||
                        tel.experimentMode == ExperimentMode.MODE_D_SELF_MODIFICATION
                    if (tickCycle % 70 == 0 &&
                        currentPolicy.allowNpcSafeAutoUpdate &&
                        currentPolicy.allowSandboxSelfMod &&
                        currentPolicy.canRunSimulation &&
                        needsEnvAdaptation
                    ) {
                        runAutonomousSelfAdaptationInternal(
                            reasonHint = null,
                            targetModule = null,
                            showOperationBanner = false,
                        )
                    }
                    if (tickCycle % 120 == 0) {
                        adminCoordinator.saveWorldSnapshot(
                            label = "Auto-Save Tick #${tel.tickCount}",
                            isAutoSave = true
                        )
                    }
                }
            }
        }
    }

    fun cloudRequestsUsedCount(): Int = hybridAiRouter.currentCloudRequestCount()

    fun resetAiRequestCounter() {
        hybridAiRouter.resetCloudRequestCounter()
        _operationState.value = OperationUiState.Success("Cloud AI session request counter reset to 0.")
    }

    fun markWelcomeCompleted() {
        viewModelScope.launch { preferences.setWelcomeCompleted(true) }
    }

    fun setExperimentMode(mode: ExperimentMode) {
        viewModelScope.launch {
            labEngine.setExperimentMode(mode)
            preferences.setExperimentMode(mode.name)
            val evt = securityController.recordSecurityEvent(
                category = "EXPERIMENT_MODE",
                severity = AuditSeverity.INFO,
                message = "Owner switched simulation awareness mode to ${mode.code} (${mode.title})."
            )
            persistAuditEntry(evt)
            refreshSelfModelRecord()
            _operationState.value = OperationUiState.Success("Switched to ${mode.code}: ${mode.title}")
        }
    }

    fun setAiMode(mode: AiExecutionMode) {
        _aiMode.value = mode
        viewModelScope.launch { preferences.setAiExecutionMode(mode.name) }
    }

    fun setRendererMode(mode: ViewportRendererMode) {
        _rendererMode.value = mode
    }

    fun updateAiProviderConfig(
        selectedCloudModel: String,
        offlineModeOnly: Boolean,
        networkAllowed: Boolean,
        maxSessionRequests: Int,
        maxOutputTokens: Int,
    ) {
        viewModelScope.launch {
            preferences.updateAiProviderConfig(
                selectedCloudModel, offlineModeOnly, networkAllowed, maxSessionRequests, maxOutputTokens
            )
            _operationState.value = OperationUiState.Success("AI Provider & quota policy saved to DataStore.")
        }
    }

    fun updateAppSettings(
        deterministicSeed: Long,
        tickCadenceMs: Long,
        persistMemoriesEnabled: Boolean,
        autoSyncCloudEnabled: Boolean,
    ) {
        viewModelScope.launch {
            preferences.updateAppSettings(
                deterministicSeed, tickCadenceMs, persistMemoriesEnabled, autoSyncCloudEnabled
            )
            _operationState.value = OperationUiState.Success("Application settings saved to DataStore.")
        }
    }

    fun clearOperationBanner() {
        _operationState.value = OperationUiState.Idle
    }

    fun triggerWorldEvent(event: WorldEventType) {
        labEngine.triggerWorldEvent(event)
        godotPlugin?.emitWorldEvent(event)
        viewModelScope.launch { refreshSelfModelRecord() }
        _operationState.value = OperationUiState.Success("World event active: ${event.label}")
    }

    fun interactWithWorldObject(objectId: String) {
        val obj = labEngine.interactWithObject(objectId)
        if (obj == null) {
            _operationState.value = OperationUiState.Error("Cannot interact while simulation or NPC is halted.")
            return
        }
        viewModelScope.launch {
            if (appSettings.value.persistMemoriesEnabled) {
                memoryRepository.recordMemory(
                    ownerUid = ownerUid,
                    tier = MemoryTier.EPISODIC,
                    title = "Interacted: ${obj.name}",
                    content = "${obj.category} interaction at (${"%.1f".format(obj.position.x)}, ${"%.1f".format(obj.position.z)}): ${obj.lastEffectSummary}",
                    salience = 0.72,
                    position = obj.position,
                    sourceTag = "world_object",
                    syncToCloud = appSettings.value.autoSyncCloudEnabled
                )
            }
            _operationState.value = OperationUiState.Success("NPC interacted with ${obj.name} (#${obj.interactionCount}).")
        }
    }

    fun injectStimulus(prompt: String) {
        if (prompt.isBlank()) return
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Running Hybrid AI cognitive cycle...")
            godotPlugin?.emitStimulus(prompt)
            runAutonomousCognitiveCycle(stimulus = prompt)
        }
    }

    fun sendConversationMessage(question: String) {
        if (question.isBlank()) return
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Querying NPC intelligence...")
            val currentTelemetry = labEngine.telemetry.value
            val currentConfig = labEngine.primaryConfig.value
            val recalled = memoryRepository.retrieveRelevantMemories(ownerUid, question, limit = 5)
            val turn = hybridAiRouter.converseWithNpc(
                mode = _aiMode.value,
                ownerQuestion = question.trim(),
                telemetry = currentTelemetry,
                config = currentConfig,
                recalledMemories = recalled,
            )
            _conversationHistory.value = (_conversationHistory.value + turn).takeLast(40)
            labEngine.applyAiDecision(
                action = currentTelemetry.activeAction,
                reasoning = turn.npcReply.take(280),
                awarenessDelta = 0.01f,
                hypothesis = turn.generatedHypothesis,
                uncertainty = turn.uncertaintyEstimate,
            )
            logAiResponse("DIALOGUE", question, turn.npcReply, turn.providerUsed, turn.latencyMs, turn.cloudErrorNote)
            if (appSettings.value.persistMemoriesEnabled) {
                memoryRepository.recordMemory(
                    ownerUid = ownerUid,
                    tier = MemoryTier.EPISODIC,
                    title = "Dialogue: ${question.take(40)}",
                    content = "Q: ${question.take(180)} | A: ${turn.npcReply.take(400)}",
                    salience = 0.75,
                    position = currentTelemetry.position,
                    sourceTag = turn.providerUsed.name,
                    syncToCloud = appSettings.value.autoSyncCloudEnabled
                )
            }
            refreshSelfModelRecord()
            _operationState.value = OperationUiState.Success("NPC replied via ${turn.providerUsed.label}")
        }
    }

    private suspend fun runAutonomousCognitiveCycle(stimulus: String?) {
        try {
            val currentTelemetry = labEngine.telemetry.value
            val currentConfig = labEngine.primaryConfig.value
            val query = stimulus ?: "${currentTelemetry.activeAction.label} ${currentTelemetry.nearestBeaconId}"
            val recalled = memoryRepository.retrieveRelevantMemories(ownerUid, query, limit = 5, npcId = "npc_01")
            val learningHistory = advancedDao.getLearningRecordsForNpcOnce(ownerUid, "npc_01")
            val activeGoals = advancedDao.getGoalsForNpcOnce(ownerUid, "npc_01")

            val internalState = perceptionEngine.evaluateAndPersistPerception(
                ownerUid = ownerUid,
                npcId = "npc_01",
                telemetry = currentTelemetry,
                zones = labEngine.worldZones,
                beacons = labEngine.beacons.value,
                objects = labEngine.interactiveObjects.value,
                weather = currentTelemetry.weatherType,
                sensorRange = currentConfig.sensorRange,
                activeGoalCount = activeGoals.count { it.status == "ACTIVE" },
                persistRecord = !stimulus.isNullOrBlank() || currentTelemetry.tickCount % 50L == 0L,
            )

            val decision = hybridAiRouter.decideNextAction(
                mode = _aiMode.value,
                telemetry = currentTelemetry,
                config = currentConfig,
                recalledMemories = recalled,
                stimulusPrompt = stimulus
            )
            val decisionId = "dec_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val visibilityFactor = (internalState.visibilityRange / currentConfig.sensorRange.coerceAtLeast(1f)).coerceIn(0.35f, 1.0f)
            val explainability = explainabilityEngine.evaluateCandidates(
                ownerUid = ownerUid,
                npcId = "npc_01",
                decisionRecordId = decisionId,
                telemetry = currentTelemetry,
                config = currentConfig,
                recalledMemories = recalled,
                learningRecords = learningHistory,
                visibilityFactor = visibilityFactor,
                stimulusPrompt = stimulus,
                forcedAction = decision.chosenAction,
            )
            _lastExplainability.value = explainability
            advancedDao.insertCandidateEvaluations(explainability.candidateEvaluations)

            _lastDecision.value = decision
            _aiLatencyHistory.value = (_aiLatencyHistory.value + (decision.providerUsed.name to decision.latencyMs)).takeLast(24)

            labEngine.applyAiDecision(
                action = decision.chosenAction,
                reasoning = decision.reasoning,
                awarenessDelta = decision.awarenessDelta,
                hypothesis = decision.hypothesis,
                uncertainty = explainability.calibratedUncertainty,
            )
            godotPlugin?.emitAiAction(decision.chosenAction)

            dao.insertDecisionRecord(
                DecisionRecordEntity(
                    id = decisionId,
                    ownerUid = ownerUid,
                    npcId = "npc_01",
                    actionName = decision.chosenAction.name,
                    reasoning = "${decision.reasoning.take(800)} | ${explainability.evidenceSummary}",
                    stimulusPrompt = stimulus.orEmpty().take(300),
                    awarenessDelta = decision.awarenessDelta.toDouble(),
                    locationLabel = currentTelemetry.currentLocationName,
                    providerUsed = decision.providerUsed.label,
                    latencyMs = decision.latencyMs,
                    createdAtMs = System.currentTimeMillis(),
                )
            )
            logAiResponse(
                requestType = if (stimulus.isNullOrBlank()) "AUTONOMOUS_TICK" else "STIMULUS_CYCLE",
                prompt = stimulus ?: query,
                response = decision.reasoning,
                provider = decision.providerUsed,
                latencyMs = decision.latencyMs,
                errorNote = decision.cloudErrorNote,
                npcId = "npc_01",
                validationStatus = decision.validationStatus,
            )

            val actionSucceeded = currentTelemetry.raycastClearance >= 1.15f
            if (securityController.state.value.policy.allowAutonomousLearning) {
                learningEngine.recordOutcomeAndAdapt(
                    ownerUid = ownerUid,
                    npcId = "npc_01",
                    action = decision.chosenAction,
                    goalId = activeGoals.firstOrNull { it.status == "ACTIVE" }?.id,
                    stepId = null,
                    succeeded = actionSucceeded,
                    energyDelta = currentTelemetry.energy - 0.5f,
                    clearance = currentTelemetry.raycastClearance,
                    tickNumber = currentTelemetry.tickCount,
                )
            }
            goalPlanningEngine.advanceOrReplanProgress(
                ownerUid = ownerUid,
                npcId = "npc_01",
                position = currentTelemetry.position,
                raycastClearance = currentTelemetry.raycastClearance,
                energy = currentTelemetry.energy,
                chosenAction = decision.chosenAction,
                confidence = explainability.calibratedConfidence,
                expectedOutcome = explainability.primaryFactorSummary,
            )

            if (appSettings.value.persistMemoriesEnabled && (!stimulus.isNullOrBlank() || decision.awarenessDelta >= 0.02f)) {
                val tier = MemoryTier.entries.firstOrNull { it.name == decision.memoryTier }
                    ?: MemoryTier.WORKING
                memoryRepository.recordMemory(
                    ownerUid = ownerUid,
                    npcId = "npc_01",
                    tier = tier,
                    title = decision.memoryTitle,
                    content = decision.reasoning,
                    salience = (0.65 + decision.awarenessDelta * 4.0).coerceIn(0.3, 1.0),
                    position = currentTelemetry.position,
                    sourceTag = decision.providerUsed.name,
                    syncToCloud = appSettings.value.autoSyncCloudEnabled
                )
                memoryRepository.enforceRetentionCap(
                    ownerUid = ownerUid,
                    npcId = "npc_01",
                    maxMemories = securityController.state.value.policy.resourceBudget.maxMemoriesPerNpc,
                )
            }
            refreshSelfModelRecord()

            if (!stimulus.isNullOrBlank()) {
                val cloudWarn = decision.cloudErrorNote?.let { " (Fallback: $it)" } ?: ""
                _operationState.value = OperationUiState.Success(
                    "Cycle completed via ${decision.providerUsed.label} in ${decision.latencyMs}ms$cloudWarn"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cognitive cycle failed", e)
            if (!stimulus.isNullOrBlank()) {
                _operationState.value = OperationUiState.Error(e.localizedMessage ?: "Cognitive cycle failed")
            }
        }
    }

    fun addManualMemory(tier: MemoryTier, title: String, content: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Persisting ${tier.displayName}...")
            try {
                memoryRepository.recordMemory(
                    ownerUid = ownerUid,
                    tier = tier,
                    title = title.trim(),
                    content = content.trim(),
                    salience = 0.85,
                    position = labEngine.telemetry.value.position,
                    sourceTag = "owner_manual",
                    syncToCloud = appSettings.value.autoSyncCloudEnabled
                )
                _operationState.value = OperationUiState.Success("Saved to ${tier.displayName} & synced.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _operationState.value = OperationUiState.Error(e.localizedMessage ?: "Memory write failed")
            }
        }
    }

    fun correctMemory(memoryId: String, title: String, content: String, tier: MemoryTier) {
        viewModelScope.launch {
            memoryRepository.correctMemory(ownerUid, memoryId, title, content, tier)
                .onSuccess {
                    _operationState.value = OperationUiState.Success("Memory corrected and stamped by Owner.")
                }
                .onFailure {
                    _operationState.value = OperationUiState.Error(it.localizedMessage ?: "Correction failed")
                }
        }
    }

    fun consolidateWorkingMemory() {
        viewModelScope.launch {
            val count = memoryRepository.consolidateWorkingToEpisodic(ownerUid)
            _operationState.value = OperationUiState.Success("Consolidated $count Working Memory records into Episodic Memory.")
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            memoryRepository.deleteMemory(ownerUid, memoryId)
            _semanticRecallResults.value = _semanticRecallResults.value.filterNot { it.id == memoryId }
            _operationState.value = OperationUiState.Success("Memory entry removed from Room & Firestore.")
        }
    }

    fun clearAllNpcMemories() {
        viewModelScope.launch {
            val deleted = memoryRepository.clearAllMemories(ownerUid)
            val evt = securityController.recordSecurityEvent(
                category = "DELETE_MEMORY",
                severity = AuditSeverity.WARN,
                message = "Owner wiped all $deleted NPC memory records."
            )
            persistAuditEntry(evt)
            _operationState.value = OperationUiState.Success("Deleted $deleted NPC memory entries.")
        }
    }

    fun runSemanticRecall(query: String) {
        if (query.isBlank()) {
            _semanticRecallResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            val hits = memoryRepository.retrieveRelevantMemories(ownerUid, query.trim(), limit = 8)
            _semanticRecallResults.value = hits
            _operationState.value = OperationUiState.Success("Ranked ${hits.size} memories via cosine token similarity.")
        }
    }

    fun clearSemanticRecall() {
        _semanticRecallResults.value = emptyList()
    }

    fun runAwarenessProbe(probeType: AwarenessProbeType) {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Executing ${probeType.title}...")
            awarenessEngine.runProbe(ownerUid, probeType, _aiMode.value, godotPlugin)
                .onSuccess { exp ->
                    _operationState.value = OperationUiState.Success(
                        "${probeType.title} complete · Awareness=${"%.0f".format(exp.awarenessScore * 100)}%"
                    )
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Probe failed")
                }
        }
    }

    fun runFullAwarenessSuite() {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Running full 5-probe Self-Awareness Suite...")
            var completed = 0
            for (probe in AwarenessProbeType.entries) {
                if (!securityController.state.value.policy.canRunSimulation) break
                val res = awarenessEngine.runProbe(ownerUid, probe, _aiMode.value, godotPlugin)
                if (res.isSuccess) completed++ else {
                    _operationState.value = OperationUiState.Error(res.exceptionOrNull()?.localizedMessage ?: "Suite halted")
                    return@launch
                }
            }
            _operationState.value = OperationUiState.Success("Full 5-Probe Suite complete ($completed/${AwarenessProbeType.entries.size} probes).")
        }
    }

    fun runReproducibleExperiment(experimentNumber: Int) {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Running Experiment #$experimentNumber...")
            experimentSuiteEngine.runExperiment(ownerUid, experimentNumber, _aiMode.value, godotPlugin)
                .onSuccess { run ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(run.finalOutcome)
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Experiment failed")
                }
        }
    }

    fun inspectSourcePath(path: String) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Inspecting $path...")
            sourceInspector.inspectAndAnalyze(
                ownerUid = ownerUid,
                requestedPath = path,
                aiMode = _aiMode.value,
                telemetry = labEngine.telemetry.value,
                config = labEngine.primaryConfig.value
            ).onSuccess { (file, analysis) ->
                _inspectedFile.value = file
                _inspectionAnalysis.value = analysis
                dao.insertCodeInspection(
                    CodeInspectionRecordEntity(
                        id = "insp_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        ownerUid = ownerUid,
                        filePath = file.path,
                        lineCount = file.lineCount,
                        sha256 = file.sha256,
                        extractedSymbols = file.extractedSymbols.joinToString(", ").take(500),
                        summary = analysis.summary.take(500),
                        consistencyScore = analysis.selfModelConsistencyScore,
                        providerUsed = analysis.providerUsed.label,
                        createdAtMs = System.currentTimeMillis(),
                    )
                )
                refreshSelfModelRecord()
                _operationState.value = OperationUiState.Success(
                    "Inspected ${file.path} via ${analysis.providerUsed.label}"
                )
            }.onFailure { err ->
                syncLatestSecurityAudit()
                _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Inspection blocked")
            }
        }
    }

    fun triggerAutonomousSelfAdaptation(reasonHint: String = "", targetModule: String? = null) {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Evaluating NPC morphology, locomotion & safety bounds...")
            runAutonomousSelfAdaptationInternal(
                reasonHint = reasonHint.ifBlank { null },
                targetModule = targetModule,
                showOperationBanner = true,
            )
        }
    }

    private suspend fun runAutonomousSelfAdaptationInternal(
        reasonHint: String?,
        targetModule: String?,
        showOperationBanner: Boolean,
    ) {
        sandboxEngine.runAutonomousSelfAdaptation(
            ownerUid = ownerUid,
            aiMode = _aiMode.value,
            reasonHint = reasonHint,
            godotPlugin = godotPlugin,
            forceTargetModule = targetModule,
        ).onSuccess { outcome ->
            outcome.report?.let { _lastSandboxReport.value = it }
            refreshInspectedFileIfOpen()
            syncLatestSecurityAudit()
            refreshSelfModelRecord()
            if (showOperationBanner) {
                _operationState.value = when {
                    outcome.requiresOwnerPermission -> OperationUiState.Success(
                        "Owner Permission Required: '${outcome.proposal.targetModule}' held in Approval Center."
                    )
                    outcome.appliedImmediately -> OperationUiState.Success(
                        "NPC adapted: ${outcome.proposal.summary} (${outcome.editedFiles.size} live files updated)."
                    )
                    else -> OperationUiState.Success(
                        "Adaptation benchmarked & queued for Owner approval."
                    )
                }
            }
        }.onFailure { err ->
            syncLatestSecurityAudit()
            if (showOperationBanner) {
                _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Self-adaptation failed")
            }
        }
    }

    fun submitSecurityPermissionRequest(
        targetRule: String,
        justification: String,
        requestedModule: String = "security_policy_request.json",
    ) {
        if (targetRule.isBlank()) return
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Routing security request to Owner permission gate...")
            sandboxEngine.submitSecurityPermissionRequest(
                ownerUid = ownerUid,
                targetRule = targetRule.trim(),
                justification = justification.ifBlank { "NPC autonomous operational request" }.trim(),
                requestedModule = requestedModule,
            ).onSuccess { prop ->
                syncLatestSecurityAudit()
                _operationState.value = OperationUiState.Success(
                    "Held for Owner Permission: '${prop.summary}' in Approval Center."
                )
            }.onFailure { err ->
                syncLatestSecurityAudit()
                _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Permission request blocked")
            }
        }
    }

    fun applyOwnerMorphologyOverride(morphology: NpcMorphologyConfig) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Applying Owner morphology & gait update...")
            sandboxEngine.applyOwnerMorphologyOverride(ownerUid, morphology, godotPlugin)
                .onSuccess { snap ->
                    refreshInspectedFileIfOpen()
                    syncLatestSecurityAudit()
                    refreshSelfModelRecord()
                    _operationState.value = OperationUiState.Success(
                        "Updated NPC morphology (${morphology.chassis.label}) · Snapshot v${snap.versionNumber}."
                    )
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Morphology update failed")
                }
        }
    }

    private fun refreshInspectedFileIfOpen() {
        val currentPath = _inspectedFile.value?.path ?: return
        sourceInspector.readSourceFile(currentPath).onSuccess { updated ->
            _inspectedFile.value = updated
        }
    }

    fun runAutonomousSandbox(goalHint: String) {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Running isolated 120-tick sandbox simulation...")
            sandboxEngine.runAutonomousSandboxExperiment(ownerUid, _aiMode.value, goalHint)
                .onSuccess { (proposal, report) ->
                    _lastSandboxReport.value = report
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(
                        "Sandbox finished (${report.ticksExecuted} ticks): fitness ${"%.2f".format(report.candidateFitness)} · ${proposal.status}"
                    )
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Sandbox execution failed")
                }
        }
    }

    fun submitCustomSandboxCandidate(
        targetModule: String,
        patrolSpeed: Float,
        sensorRange: Float,
        curiosityWeight: Float,
        behaviorRuleCode: String,
    ) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Validating custom modification candidate...")
            val current = labEngine.primaryConfig.value
            val morph = current.morphology.clamped()
            val mutation = ModificationFirewall.CandidateMutation(
                targetModule = targetModule,
                patrolSpeed = patrolSpeed,
                sensorRange = sensorRange,
                curiosityWeight = curiosityWeight,
                reflectionIntervalSec = current.reflectionIntervalSec,
                explorationBias = current.explorationBias,
                behaviorRuleCode = behaviorRuleCode,
                heightScale = morph.heightScale,
                torsoWidthScale = morph.torsoWidthScale,
                limbLengthScale = morph.limbLengthScale,
                headScale = morph.headScale,
                strideCadence = morph.strideCadence,
            )
            val verdict = securityController.evaluateCandidateMutation(mutation, forSandbox = true)
            val candidateConfig = current.copy(
                patrolSpeed = patrolSpeed,
                sensorRange = sensorRange,
                curiosityWeight = curiosityWeight,
                behaviorRuleCode = verdict.normalizedCode.ifBlank { behaviorRuleCode }
            )
            val now = System.currentTimeMillis()
            val isSecurityScope = verdict.scope == ModificationFirewall.ModificationScope.SECURITY_PERMISSION_REQUIRED
            val prop = ModificationProposalEntity(
                id = "prop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                ownerUid = ownerUid,
                mode = when {
                    !verdict.passed -> "AUTONOMOUS_SANDBOX"
                    isSecurityScope -> "SECURITY_PERMISSION_REQUEST"
                    else -> "PRIMARY_CANDIDATE"
                },
                targetModule = targetModule,
                summary = if (isSecurityScope) {
                    "Security Permission Request on $targetModule"
                } else {
                    "Custom code laboratory candidate for $targetModule"
                },
                diffPayload = "patrolSpeed=${"%.2f".format(patrolSpeed)}, sensorRange=${"%.1f".format(sensorRange)}, curiosity=${"%.2f".format(curiosityWeight)}\n$behaviorRuleCode",
                proposedConfigJson = candidateConfig.toJson(),
                firewallPassed = verdict.passed,
                firewallNotes = when {
                    !verdict.passed -> verdict.violations.joinToString("; ")
                    isSecurityScope -> "Security-scoped modification — requires explicit Owner approval."
                    else -> "Firewall cleared"
                },
                sandboxFitness = if (verdict.passed) 0.86 else 0.0,
                sandboxTicksExecuted = if (verdict.passed && !isSecurityScope) 120 else 0,
                status = if (verdict.passed) "PENDING_OWNER" else "REJECTED",
                ownerSignature = null,
                createdAtMs = now,
                updatedAtMs = now,
            )
            dao.upsertProposal(prop)
            firestoreSync.createProposal(prop)
            syncLatestSecurityAudit()
            _operationState.value = if (verdict.passed) {
                OperationUiState.Success(
                    if (isSecurityScope) "Security modification held for Owner Permission." else "Candidate passed firewall and entered Owner Approval queue."
                )
            } else {
                OperationUiState.Error("Firewall rejected candidate: ${prop.firewallNotes}")
            }
        }
    }

    fun queueForOwnerApproval(proposalId: String) {
        viewModelScope.launch {
            sandboxEngine.queueProposalForOwnerApproval(ownerUid, proposalId)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Proposal queued for Owner Review. Primary unchanged.")
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Failed to queue proposal")
                }
        }
    }

    fun approveProposal(proposalId: String) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Signing & promoting primary config...")
            sandboxEngine.approveAndPromoteProposal(ownerUid, proposalId, godotPlugin)
                .onSuccess { snap ->
                    refreshInspectedFileIfOpen()
                    syncLatestSecurityAudit()
                    refreshSelfModelRecord()
                    _operationState.value = OperationUiState.Success("Owner signed & promoted Primary v${snap.versionNumber}.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Approval failed")
                }
        }
    }

    fun rejectProposal(proposalId: String) {
        viewModelScope.launch {
            sandboxEngine.rejectProposal(ownerUid, proposalId)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Proposal rejected by Owner.")
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Reject failed")
                }
        }
    }

    fun rollbackToSnapshot(snapshotId: String) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Rolling back primary simulation...")
            sandboxEngine.rollbackToSnapshot(ownerUid, snapshotId, godotPlugin)
                .onSuccess { snap ->
                    refreshInspectedFileIfOpen()
                    syncLatestSecurityAudit()
                    refreshSelfModelRecord()
                    _operationState.value = OperationUiState.Success("Rolled back primary simulation to v${snap.versionNumber}.")
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Rollback failed")
                }
        }
    }

    fun restoreLastVerifiedSnapshot() {
        viewModelScope.launch {
            val all = dao.getSnapshotsOnce(ownerUid)
            val verified = all.firstOrNull { snap ->
                snap.integrityDigest == securityController.computeConfigDigest(snap.configJson)
            } ?: all.lastOrNull()
            if (verified == null) {
                _operationState.value = OperationUiState.Error("No verified snapshots available.")
                return@launch
            }
            rollbackToSnapshot(verified.id)
        }
    }

    fun toggleEmergencyHalt(reason: String = "Owner manual kill switch") {
        viewModelScope.launch {
            val haltedNow = securityController.state.value.policy.simulationHalted
            val event = if (haltedNow) {
                godotPlugin?.emitKillSwitch(false)
                securityController.resumeSimulation(ownerUid)
            } else {
                activeTaskJob?.cancel()
                godotPlugin?.emitKillSwitch(true)
                securityController.emergencyHalt(ownerUid, reason)
            }
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun stopOrResumeNpc() {
        viewModelScope.launch {
            val stopped = securityController.state.value.policy.npcStopped
            val evt = if (stopped) {
                securityController.resumeNpc(ownerUid)
            } else {
                activeTaskJob?.cancel()
                securityController.stopNpc(ownerUid)
            }
            godotPlugin?.emitKillSwitch(!securityController.state.value.policy.canRunSimulation)
            persistAuditEntry(evt)
        }
    }

    fun toggleAiActivityPaused() {
        viewModelScope.launch {
            val pausedNow = securityController.state.value.policy.aiActivityPaused
            if (!pausedNow) activeTaskJob?.cancel()
            val evt = securityController.pauseAllAiActivity(ownerUid, !pausedNow)
            persistAuditEntry(evt)
            refreshSelfModelRecord()
        }
    }

    fun revokeAllNpcPermissions() {
        viewModelScope.launch {
            val evt = securityController.revokeAllNpcPermissions(ownerUid)
            persistAuditEntry(evt)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
            _operationState.value = OperationUiState.Success("All NPC permissions revoked by Owner.")
        }
    }

    fun terminateActiveExecution() {
        viewModelScope.launch {
            activeTaskJob?.cancel()
            godotPlugin?.emitKillSwitch(true)
            val evt = securityController.terminateActiveExecution(ownerUid)
            persistAuditEntry(evt)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
            _operationState.value = OperationUiState.Success("All active NPC & AI execution terminated.")
        }
    }

    fun resetSimulationWorld() {
        viewModelScope.launch {
            labEngine.resetSimulation()
            godotPlugin?.emitResetSimulation()
            val evt = securityController.recordSecurityEvent(
                category = "RESET_SIMULATION",
                severity = AuditSeverity.WARN,
                message = "Owner reset virtual simulation world to deterministic baseline."
            )
            persistAuditEntry(evt)
            refreshSelfModelRecord()
            _operationState.value = OperationUiState.Success("Simulation reset to origin (0.0, 0.0).")
        }
    }

    fun setCloudAiAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setCloudAiAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setSourceInspectionAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setSourceInspectionAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setSandboxSelfModAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setSandboxSelfModAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setNpcSafeAutoUpdateAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setNpcSafeAutoUpdateAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setAutonomousWorldModsAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setAutonomousWorldModsAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setAssetCreationAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setAssetCreationAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setCodeGenerationAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setCodeGenerationAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setCodePromotionAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setCodePromotionAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun setAutonomousLearningAllowed(allowed: Boolean) {
        viewModelScope.launch {
            val event = securityController.setAutonomousLearningAllowed(ownerUid, allowed)
            persistAuditEntry(event)
            firestoreSync.syncPolicyUpdate(securityController.state.value.policy)
        }
    }

    fun triggerObserverShift() {
        labEngine.triggerObserverFocusShift()
        godotPlugin?.emitObserverFocusShift(2.8f, -3.2f)
    }

    fun verifyAuditChain() {
        val result = securityController.verifyAuditChainIntegrity()
        _auditChainVerification.value = result
        _operationState.value = if (result.intact) {
            OperationUiState.Success(result.summary)
        } else {
            OperationUiState.Error(result.summary)
        }
    }

    fun exportResearchToUri(uri: Uri, asCsv: Boolean) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Exporting research data...")
            runCatching {
                val payload = if (asCsv) {
                    ResearchDataExchange.exportMemoriesAndDecisionsToCsv(
                        memories = dao.getAllMemoriesOnce(ownerUid),
                        decisions = dao.getDecisionRecordsOnce(ownerUid),
                        experimentRuns = dao.getExperimentRunsOnce(ownerUid),
                    )
                } else {
                    ResearchDataExchange.exportResearchBundleToJson(
                        ownerUid = ownerUid,
                        settings = appSettings.value,
                        memories = dao.getAllMemoriesOnce(ownerUid),
                        decisions = dao.getDecisionRecordsOnce(ownerUid),
                        awarenessExperiments = experiments.value,
                        experimentRuns = dao.getExperimentRunsOnce(ownerUid),
                        proposals = proposals.value,
                        snapshots = dao.getSnapshotsOnce(ownerUid),
                    )
                }
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
            }.onSuccess {
                _operationState.value = OperationUiState.Success(
                    if (asCsv) "CSV research archive exported." else "JSON research bundle exported."
                )
            }.onFailure {
                _operationState.value = OperationUiState.Error(it.localizedMessage ?: "Export failed")
            }
        }
    }

    fun importResearchFromUri(uri: Uri) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Importing research JSON...")
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Unable to read selected file")
                }
                val parsed = ResearchDataExchange.parseResearchImportJson(ownerUid, raw).getOrThrow()
                parsed.memories.forEach { dao.upsertMemory(it) }
                parsed.memories.size
            }.onSuccess { count ->
                _operationState.value = OperationUiState.Success("Imported $count verified memory records.")
            }.onFailure {
                _operationState.value = OperationUiState.Error(it.localizedMessage ?: "Import failed")
            }
        }
    }

    // --- World Weather, Speed, Batch Step & Persistence Controls ---

    fun setWeather(weather: WeatherType) {
        labEngine.setWeather(weather)
        godotPlugin?.emitWeatherChanged(weather)
        _operationState.value = OperationUiState.Success("Weather set to ${weather.label}.")
    }

    fun setSpeedMultiplier(multiplier: Float) {
        labEngine.setSpeedMultiplier(multiplier)
        godotPlugin?.emitSpeedChanged(multiplier)
        _operationState.value = OperationUiState.Success("Simulation speed: ${"%.1f".format(multiplier.coerceIn(0.5f, 4.0f))}x")
    }

    fun stepSingleTick() {
        labEngine.stepSimulation(0.16f)
        viewModelScope.launch {
            multiAgentManager.syncPrimaryTelemetryToProfile(ownerUid, labEngine.telemetry.value)
            civilizationCoordinator.stepPhysicsAndConstruction(0.16f, godotPlugin)
        }
    }

    fun stepBatchTicks(count: Int) {
        labEngine.stepBatchTicks(count, 0.16f)
        viewModelScope.launch {
            multiAgentManager.syncPrimaryTelemetryToProfile(ownerUid, labEngine.telemetry.value)
            civilizationCoordinator.stepPhysicsAndConstruction(0.16f * count, godotPlugin)
            _operationState.value = OperationUiState.Success("Stepped +$count deterministic ticks.")
        }
    }

    fun saveWorldState(label: String) {
        viewModelScope.launch {
            val snap = adminCoordinator.saveWorldSnapshot(
                label = label.ifBlank { "Manual Save Tick #${labEngine.telemetry.value.tickCount}" },
                isAutoSave = false
            )
            _operationState.value = OperationUiState.Success("Saved world state '${snap.label}' (tick #${snap.tickCount}).")
        }
    }

    fun loadWorldState(snapshotId: String) {
        viewModelScope.launch {
            adminCoordinator.loadWorldSnapshot(snapshotId)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("World state & multi-NPC positions restored.")
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Load world failed")
                }
        }
    }

    // --- Admin Intelligence Center & Multi-Agent Interventions ---

    fun selectNpc(npcId: String) {
        multiAgentManager.selectNpc(npcId)
    }

    fun assignNpcGoal(
        npcId: String,
        title: String,
        description: String,
        priority: Double,
        targetX: Float,
        targetZ: Float,
    ) {
        viewModelScope.launch {
            adminCoordinator.assignGoal(npcId, title, description, priority, targetX, targetZ)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Assigned goal '${it.title}' to $npcId.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Assign goal blocked")
                }
        }
    }

    fun cancelNpcGoal(npcId: String, goalId: String, reason: String) {
        viewModelScope.launch {
            adminCoordinator.cancelGoal(npcId, goalId, reason.ifBlank { "Owner cancelled goal" })
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Goal $goalId cancelled for $npcId.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Cancel goal blocked")
                }
        }
    }

    fun cancelNpcPlans(npcId: String, reason: String) {
        viewModelScope.launch {
            adminCoordinator.cancelActivePlan(npcId, reason.ifBlank { "Admin plan reset" })
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Cancelled active plans for $npcId.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Cancel plan blocked")
                }
        }
    }

    fun setNpcBehaviorMode(npcId: String, mode: NpcBehaviorMode) {
        viewModelScope.launch {
            adminCoordinator.setBehaviorMode(npcId, mode)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("$npcId switched to ${mode.label}.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Mode change blocked")
                }
        }
    }

    fun teleportNpc(npcId: String, targetX: Float, targetZ: Float) {
        viewModelScope.launch {
            adminCoordinator.teleportNpc(npcId, targetX, targetZ)
                .onSuccess {
                    if (it.isPrimary) godotPlugin?.emitTeleportRequested(targetX, targetZ)
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Teleported $npcId to (${"%.1f".format(targetX)}, ${"%.1f".format(targetZ)}).")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Teleport blocked")
                }
        }
    }

    fun toggleFreezeNpc(npcId: String, freeze: Boolean) {
        viewModelScope.launch {
            adminCoordinator.toggleFreezeNpc(npcId, freeze)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(
                        if (freeze) "Froze $npcId independently." else "Resumed $npcId."
                    )
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Freeze toggle blocked")
                }
        }
    }

    fun spawnNewNpc(name: String, role: String, mode: NpcBehaviorMode, posX: Float, posZ: Float) {
        viewModelScope.launch {
            adminCoordinator.spawnNpc(name, role, mode, posX, posZ)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Spawned ${it.name} (${it.id}).")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Spawn blocked")
                }
        }
    }

    fun despawnNpc(npcId: String) {
        viewModelScope.launch {
            adminCoordinator.despawnNpc(npcId)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Despawned $npcId.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Despawn blocked")
                }
        }
    }

    fun resetSingleNpc(npcId: String) {
        viewModelScope.launch {
            adminCoordinator.resetNpcAndMemories(npcId)
                .onSuccess { count ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Reset $npcId ($count old memories replaced with baseline).")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "NPC reset blocked")
                }
        }
    }

    fun approveLearningAdaptations(npcId: String) {
        viewModelScope.launch {
            adminCoordinator.approvePendingLearning(npcId)
                .onSuccess {
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Approved bounded learning adaptations for $npcId.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Approval blocked")
                }
        }
    }

    // --- Security Capability Matrix & Reauth ---

    fun toggleAdminCapability(capability: AdminCapability, enabled: Boolean) {
        viewModelScope.launch {
            val evt = securityController.setAdminCapability(ownerUid, capability, enabled)
            persistAuditEntry(evt)
            _operationState.value = OperationUiState.Success("Capability ${capability.label} = $enabled.")
        }
    }

    fun refreshAdminSession() {
        viewModelScope.launch {
            val evt = securityController.refreshOwnerSession(ownerUid)
            persistAuditEntry(evt)
            _operationState.value = OperationUiState.Success("Owner session verified & timestamp refreshed.")
        }
    }

    // --- Custom Experiments Lifecycle ---

    fun createCustomExperiment(
        name: String,
        hypothesis: String,
        mode: ExperimentMode,
        targetNpcId: String,
        weather: WeatherType,
        speedMultiplier: Float,
        tickLimit: Int,
    ) {
        viewModelScope.launch {
            adminCoordinator.createCustomExperiment(name, hypothesis, mode, targetNpcId, weather, speedMultiplier, tickLimit)
                .onSuccess {
                    _operationState.value = OperationUiState.Success("Created custom experiment '${it.name}'.")
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Experiment creation blocked")
                }
        }
    }

    fun cloneCustomExperiment(def: ExperimentDefinitionEntity) {
        viewModelScope.launch {
            val cloned = experimentManager.cloneExperiment(def)
            _operationState.value = OperationUiState.Success("Cloned '${cloned.name}'.")
        }
    }

    fun toggleCustomExperimentPaused(def: ExperimentDefinitionEntity) {
        viewModelScope.launch {
            val updated = experimentManager.togglePaused(def)
            _operationState.value = OperationUiState.Success(
                if (updated.paused) "Paused '${updated.name}'." else "Resumed '${updated.name}'."
            )
        }
    }

    fun deleteCustomExperiment(id: String) {
        viewModelScope.launch {
            experimentManager.deleteExperiment(ownerUid, id)
            _operationState.value = OperationUiState.Success("Deleted experiment definition.")
        }
    }

    fun runCustomExperimentComparison(def: ExperimentDefinitionEntity) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Running baseline vs candidate trials for '${def.name}'...")
            adminCoordinator.runCustomExperimentTrial(def)
                .onSuccess { report ->
                    _lastComparisonReport.value = report
                    _operationState.value = OperationUiState.Success(
                        "${report.experimentName}: delta=${"%.3f".format(report.deltaMean)}"
                    )
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Trial blocked")
                }
        }
    }

    // --- Autonomous Civilization, Procedural 3D Creation & Self-Development ---

    fun fabricateAsset(npcId: String, category: AssetCategory, objective: String) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Generating 3D ${category.label} design candidates...")
            civilizationCoordinator.triggerDesignAndBuild(npcId, category, objective)
                .onSuccess { asset ->
                    civilizationCoordinator.syncCreationsToEngines(godotPlugin, forceEmit = true)
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(
                        "Fabricated ${asset.title} (novelty=${"%.2f".format(asset.noveltyScore)}, integrity=${"%.2f".format(asset.integrityScore)})."
                    )
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Creation failed")
                }
        }
    }

    fun toggleVehicleDriver(assetId: String, npcId: String) {
        viewModelScope.launch {
            val updated = civilizationCoordinator.worldCreationEngine.toggleVehicleDriver(ownerUid, assetId, npcId)
            if (updated != null) {
                if (updated.driverNpcId != null) {
                    civilizationCoordinator.personalityEngine.bindHomeAndVehicle(ownerUid, npcId, null, updated.id)
                }
                civilizationCoordinator.syncCreationsToEngines(godotPlugin, forceEmit = true)
                _operationState.value = OperationUiState.Success(
                    if (updated.driverNpcId != null) "$npcId driving ${updated.title}." else "Parked ${updated.title}."
                )
            } else {
                _operationState.value = OperationUiState.Error("Vehicle $assetId unavailable.")
            }
        }
    }

    fun repairAsset(assetId: String, actorId: String) {
        viewModelScope.launch {
            civilizationCoordinator.worldCreationEngine.repairAndRefuelAsset(ownerUid, assetId, actorId)
                .onSuccess { repaired ->
                    civilizationCoordinator.syncCreationsToEngines(godotPlugin, forceEmit = true)
                    _operationState.value = OperationUiState.Success("Repaired & refueled ${repaired.title}.")
                }
                .onFailure { err ->
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Repair failed")
                }
        }
    }

    fun redesignAsset(assetId: String) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Iterating 3D design parameters...")
            civilizationCoordinator.worldCreationEngine.redesignAsset(
                ownerUid = ownerUid,
                assetId = assetId,
                buildings = labEngine.cityBuildings,
                pillars = labEngine.pillarPositions,
                restrictedZones = labEngine.worldZones.filter {
                    it.type == com.example.simulation.WorldZoneType.RESTRICTED
                },
            ).onSuccess { redesigned ->
                civilizationCoordinator.syncCreationsToEngines(godotPlugin, forceEmit = true)
                syncLatestSecurityAudit()
                _operationState.value = OperationUiState.Success("Redesigned ${redesigned.title} v${redesigned.version}.")
            }.onFailure { err ->
                syncLatestSecurityAudit()
                _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Redesign failed")
            }
        }
    }

    fun runSelfDevSandboxCycle(npcId: String, customObjective: String) {
        viewModelScope.launch {
            _operationState.value = OperationUiState.Busy("Generating sandbox GDScript module & running 4-case test suite...")
            civilizationCoordinator.runManualSelfDevCycle(npcId, customObjective.ifBlank { null })
                .onSuccess { prop ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(
                        "Sandbox module '${prop.targetFilePath}': ${prop.testPassedCount}/${prop.testTotalCount} tests passed."
                    )
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Sandbox codegen blocked")
                }
        }
    }

    fun approveCodeArtifact(proposalId: String) {
        viewModelScope.launch {
            civilizationCoordinator.approveCodeArtifact(proposalId)
                .onSuccess { prop ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(
                        "Owner HMAC-promoted '${prop.targetFilePath}' to primary_modules/."
                    )
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Promotion blocked")
                }
        }
    }

    fun rejectCodeArtifact(proposalId: String, reason: String) {
        viewModelScope.launch {
            civilizationCoordinator.rejectCodeArtifact(proposalId, reason)
            syncLatestSecurityAudit()
            _operationState.value = OperationUiState.Success("Rejected code artifact proposal $proposalId.")
        }
    }

    fun rollbackCodeArtifact(proposalId: String, reason: String) {
        viewModelScope.launch {
            civilizationCoordinator.rollbackCodeArtifact(proposalId, reason)
                .onSuccess { prop ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Rolled back '${prop.targetFilePath}'.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Rollback failed")
                }
        }
    }

    fun harvestResourcesForNpc(npcId: String) {
        viewModelScope.launch {
            civilizationCoordinator.harvestForNpc(npcId)
            _operationState.value = OperationUiState.Success("$npcId harvested sector resources.")
        }
    }

    fun foundSettlementForNpc(npcId: String, name: String) {
        viewModelScope.launch {
            civilizationCoordinator.foundSettlementForNpc(npcId, name)
                .onSuccess { stl ->
                    civilizationCoordinator.syncCreationsToEngines(godotPlugin, forceEmit = true)
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success("Settlement '${stl.name}' active.")
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Settlement action blocked")
                }
        }
    }

    fun executeNpcTrade(sellerId: String, buyerId: String, resourceType: String, amount: Double, unitPrice: Double) {
        viewModelScope.launch {
            civilizationCoordinator.executeTrade(sellerId, buyerId, resourceType, amount, unitPrice)
                .onSuccess { tx ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Success(tx.summary)
                }
                .onFailure { err ->
                    syncLatestSecurityAudit()
                    _operationState.value = OperationUiState.Error(err.localizedMessage ?: "Trade failed")
                }
        }
    }

    fun verifyMemoryIntegritySummary(): Pair<Int, Int> =
        memoryRepository.verifyMemoryIntegrity(memories.value)

    private suspend fun logAiResponse(
        requestType: String,
        prompt: String,
        response: String,
        provider: AiProviderUsed,
        latencyMs: Long,
        errorNote: String?,
        npcId: String = "npc_01",
        validationStatus: String = "VALIDATED",
    ) {
        dao.insertAiResponseLog(
            AiResponseLogEntity(
                id = "ai_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                ownerUid = ownerUid,
                npcId = npcId,
                requestType = requestType,
                promptPreview = prompt.take(240),
                responseSummary = response.take(500),
                providerUsed = provider.label,
                modelId = if (provider.isLanguageModel) appSettings.value.selectedCloudModel else "deterministic_utility_v1",
                estimatedTokens = ((prompt.length + response.length) / 4).coerceAtLeast(1),
                latencyMs = latencyMs,
                succeeded = errorNote == null,
                validationStatus = if (errorNote != null) "FALLBACK_$validationStatus" else validationStatus,
                errorNote = errorNote?.take(240),
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun refreshSelfModelRecord() {
        val tel = labEngine.telemetry.value
        val pol = securityController.state.value.policy
        dao.upsertSelfModel(
            NpcSelfModelEntity(
                ownerUid = ownerUid,
                npcName = "MINAZ-NPC-01",
                currentMode = tel.experimentMode.name,
                identitySummary = "Computational research agent executing in Minaz Simulation Lab (subordinate state machine, non-conscious).",
                capabilitiesSummary = "Patrol virtual city, inspect=${pol.allowSourceInspection && tel.experimentMode.allowsSourceInspection}, sandboxMod=${pol.allowSandboxSelfMod && tel.experimentMode.allowsSelfModification}, cloudAi=${pol.allowCloudAi}",
                limitationsSummary = "No OS shell, no Android system APIs, no security controller access, +/-8.8m spatial containment.",
                environmentSummary = "${tel.currentLocationName} · Event=${tel.activeWorldEvent.label}",
                simulationRulesSummary = "Config v${tel.activeConfigVersion}: speed=${labEngine.primaryConfig.value.patrolSpeed}m/s, sensor=${labEngine.primaryConfig.value.sensorRange}m",
                ownerRelationshipNote = "Strictly subordinate to authenticated Owner '${ownerEmail.ifBlank { ownerUid }}'.",
                uncertaintyEstimate = tel.uncertaintyEstimate.toDouble(),
                contradictionCount = if (tel.contradictionFlagged) 1 else 0,
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun syncLatestSecurityAudit() {
        val latest = securityController.state.value.auditLogs.firstOrNull() ?: return
        persistAuditEntry(latest)
    }

    private suspend fun persistAuditEntry(entry: SecurityAuditEntry) {
        val entity = SecurityAuditEntity(
            id = entry.id,
            ownerUid = ownerUid,
            category = entry.category,
            severity = entry.severity.name,
            message = entry.message,
            chainHash = entry.chainHash,
            createdAtMs = entry.timestampMs,
        )
        dao.insertAuditLog(entity)
        firestoreSync.appendAuditEvent(entity)
    }

    override fun onCleared() {
        activeTaskJob?.cancel()
        simLoopJob?.cancel()
        super.onCleared()
    }
}
