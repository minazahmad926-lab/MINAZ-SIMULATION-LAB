# MINAZ SIMULATION LAB (`Minaz Sim Lab`)

An autonomous 3D Virtual City & Chamber Multi-Agent NPC intelligence, creative 3D fabrication & physics, emergent civilization & trade, persistent Five-Memory, simulation-awareness research, bounded source inspection, restricted self-development, Admin Intelligence Center, and owner-sovereign security laboratory built with **Kotlin**, **Jetpack Compose (Material 3)**, **Navigation Compose**, **Godot 4 (`org.godotengine:godot:4.4.0.stable`)**, **Room v4**, **DataStore Preferences**, and **Firebase (Auth, Firestore, AI Logic, App Check)**.

## Architecture Overview

1. **Independent Owner Security Controller, Resource Budgets & Admin Capability Matrix (`com.example.security`)**
   - Isolated outside all NPC-inspectable and NPC-modifiable modules (`OwnerSecurityController`, `OwnerKeyStoreVault`, `SourceInspectionBoundary`, `ModificationFirewall`).
   - Enforces Google Sign-In (`CredentialManager`) Owner binding, all 8 Emergency Kill Switch controls (`STOP NPC`, `STOP SIMULATION`, `PAUSE ALL AI ACTIVITY`, `REVOKE NPC PERMISSIONS`, `TERMINATE ACTIVE EXECUTION` with monotonic execution-epoch bumping, `RESET SIMULATION`, `DELETE NPC MEMORY`, `RESTORE LAST VERIFIED SNAPSHOT`), `allowNpcSafeAutoUpdate` Owner toggle, three-tier `ModificationScope` (`SAFE_OWNER_CONTROLLED`, `SECURITY_PERMISSION_REQUIRED`, `FORBIDDEN_INVARIANT`), granular `AdminCapability` toggles (including `AUTONOMOUS_WORLD_MODS`, `ASSET_CREATION`, `CODE_GENERATION`, `CODE_PROMOTION`, and `AUTONOMOUS_LEARNING`), `ResourceBudgetPolicy` caps (`maxAssetsPerNpc`, `maxWorldAssets`, `maxCodeArtifactsPerNpc`, `maxMemoryEntriesPerNpc`, `maxActiveVehicles`), reauthentication session freshness (`isReauthSessionValid`), unconditional rejection of NPC-originated control requests (`rejectNpcControlRequest`), AndroidKeyStore HMAC-SHA256 promotion signatures, and SHA-256 hash-chained audit logs.
2. **Multi-Agent Full 2D/3D Virtual City, Creative 3D Fabrication & Civilization (`godot_project/` + `com.example.simulation` + `com.example.creation`)**
   - Synchronized simulation world (`Lab3DEngine`, `WorldNavigationEngine`, `MultiAgentWorldManager`) featuring zoned spatial sectors (`Research`, `Danger`, `Restricted`, `Safe`, `Experiment`, `Observation`), dynamic weather (`CLEAR`, `FOG`, `MAGNETIC_STORM`, `SOLAR_SURGE`), day/night cycle (`simTimeHours`), speed scaling (`0.5x`–`4.0x`), single/batch stepping (`+1`/`+10` ticks), A* grid pathfinding with stuck recovery, multi-NPC spawning/despawning/freezing/teleportation/peer communication, and full world snapshot persistence (`world_snapshots`).
   - **Creative 3D Design & Physics (`CreativeDesignEngine`, `WorldCreationAndPhysicsEngine`)**: Synthesizes structural 3D blueprints (`HOUSE`, `VEHICLE`, `TOOL`, `MACHINE`, `INFRASTRUCTURE`) with support-footprint & aspect-ratio validation, blueprint redesign/evolution, resource harvesting, asset fabrication, vehicle mounting/driving/parking kinematics, fuel & durability physics, and repair/refuel cycles.
   - **Emergent Civilization (`CivilizationEngine`, `CivilizationCoordinator`)**: Peer-to-peer resource trading with relationship trust updates, settlement founding & tier expansion, and cooperative multi-step construction tasks.
   - **Sandboxed Self-Development (`SelfDevelopmentEngine`, `DiffUtility`)**: Generates and tests bounded GDScript artifacts inside disposable sandboxes, presents LCS unified & side-by-side line diffs, requires Owner HMAC-SHA256 promotion approval, and supports automatic rollback on runtime degradation.
   - Three synchronized viewport renderers rendering NPCs alongside live generated houses/vehicles/machines and settlements: **2D City Map** (`World2DMapCanvas`), **GLES 3D** (`LabGlSurfaceView`), and **Godot 4 3D** (`GodotHost` / `GodotFragment` + `MinazGodotPlugin` via `Engine.get_singleton("MinazLabBridge")`).
3. **Cognitive Architecture, Personality, Explainability & Hybrid AI (`com.example.intelligence` + `com.example.ai`)**
   - **Personality & Autonomous Goal Synthesis (`NpcPersonalityEngine`)**: Maintains per-NPC adaptive personality traits (`curiosity`, `creativity`, `sociability`, `caution`, `diligence`), generates context-driven goals (`BUILD_SHELTER`, `FABRICATE_VEHICLE`, `FORGE_TOOL`, `GATHER_RESOURCES`, `EXPLORE_FRONTIER`, `TRADE_WITH_PEER`), and enforces anti-stagnation stall breaking (`MAX_STALL_CYCLES = 5`).
   - **Hierarchical Goal Planning (`GoalPlanningEngine`)**: Dependency-checked goals (`ACTIVE`, `BLOCKED`, `COMPLETED`, `FAILED`), multi-step plans, automatic detour replanning on clearance drops, and retry tracking.
   - **Decision Explainability (`DecisionExplainabilityEngine`)**: Scores all 6 candidate actions per cycle with calibrated confidence, epistemic uncertainty, memory evidence references, and explicit rejection rationales.
   - **Bounded Learning (`NpcLearningEngine`)**: Adapts per-NPC action utility from execution rewards inside `sandboxOnly` bounds until explicit Owner approval.
   - **Hybrid AI Router (`HybridAiRouter`)**: Combines `LocalNpcIntelligenceEngine` and `CloudGeminiProvider` (Firebase AI Logic) while enforcing Owner security locks, offline mode, network gating, and session quotas.
   - **Epistemic Guardrail**: Explicitly frames simulated self-awareness, internal state parameters, and uncertainty estimates as bounded computational state tracking—never biological consciousness.
4. **Persistent Storage Architecture (`com.example.data.local`, `com.example.data.preferences`, `com.example.data.export`)**
   - **Room Database v4 (`MinazLabDatabase`)** with verified non-destructive `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4` across **33 entities**: `npc_memories`, `awareness_experiments`, `modification_proposals`, `primary_snapshots`, `security_audit_logs`, `decision_records`, `code_inspection_records`, `ai_response_logs`, `experiment_runs`, `npc_self_model`, `npc_profiles`, `npc_goals`, `npc_plans`, `npc_plan_steps`, `npc_intentions`, `npc_perceptions`, `npc_learning_records`, `npc_relationships`, `npc_action_results`, `admin_interventions`, `experiment_definitions`, `experiment_metrics`, `candidate_evaluations`, `memory_relations`, `memory_retrieval_logs`, `world_snapshots`, `npc_personality_profiles`, `generated_assets`, `resource_inventories`, `economic_transactions`, `settlements`, `construction_tasks`, and `code_artifact_proposals`.
   - **Five-Memory Repository (`FiveMemoryRepository`)**: Per-NPC (`npcId`-scoped) `WORKING` (capped at 12), `EPISODIC`, `SEMANTIC`, `PROCEDURAL`, and `REFLECTIVE` tiers with TF/cosine retrieval, automatic relation edges, retrieval audit logging, working-to-episodic consolidation, retention cap enforcement (`enforceRetentionCap`), and Owner memory correction.
   - **DataStore Preferences & SAF Exchange (`AppPreferencesDataStore`, `ResearchDataExchange`)**: Persists Mode A–D selection, AI policy, quotas, seeds, and zero-permission Android SAF JSON/CSV export & import.
5. **22-Screen Jetpack Compose Research Interface (`com.example.ui`)**
   - Navigation Compose shell (`MinazLabShell`, `LabRoute`) covering all core research screens plus the **Admin Intelligence Center** (10 sub-tabs: Live Monitor, Reasoning & Intentions, Goal Tree & Plans, Memory Graph, 21×21 Behavioral Heatmap, Compare NPCs, Safe Intervention & Audit Log, Creative 3D, Self-Dev Code, Civilization) and **Custom Experiment Suite** (CRUD, clone, pause/resume, 5-run Baseline vs Candidate 95% CI statistical comparison, bounded learning analytics, AI output validation telemetry).

## Build, Test & Install Instructions

### Prerequisites
- Android SDK (API 36), JDK 17/21, Gradle 9.3+ (use `gradle`, not `./gradlew`).
- Firebase project configuration (`app/google-services.json`, `app/src/main/res/values/firebase_applet_config.xml`) provisioned for Firebase Auth (Google Sign-In), Firestore (custom DB ID `ai-studio-android-minazsim-cb10ea48-fcb6-443f-94b6-3e0ca29af956`), and Firebase AI Logic.
- Release APK signing requires environment variables `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` (`keyAlias = "upload"`).

### Commands
```bash
# Run all JVM unit & Robolectric integration tests
gradle :app:testDebugUnitTest

# Run Android Lint verification
gradle lint

# Build debug APK
gradle :app:assembleDebug

# Verify debug APK SHA-256 checksum
sha256sum app/build/outputs/apk/debug/app-debug.apk

# Run Firestore Security Rules unit tests against local emulator
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## Verification Results

- **Kotlin & Android Compilation (`gradle :app:assembleDebug` / `compile_applet`)**: Succeeded cleanly.
- **GDScript Bridge Parity (`diff -u godot_project/scripts app/src/main/assets/scripts`)**: Verified (`android_bridge.gd`, `lab_controller.gd`).
- **Automated JVM Unit & Robolectric Suite (`gradle :app:testDebugUnitTest`)**: Executed and passed **`36/36`** tests across:
  - `MinazSecurityAndEngineUnitTest` (6/6): Owner authority binding, kill switch, SHA-256 audit hash-chain & tamper detection, path traversal blocking, firewall escalation rejection, bounded 3D kinematics, HybridAiRouter Mode A vs Mode C & halt enforcement, Godot telemetry sanitization.
  - `ExampleRobolectricTest` (6/6): App config, Five-Memory tiers/consolidation/cosine ranking, SourceCodeInspector, isolated disposable sandbox + owner promotion & rollback, all 5 Awareness Probes, AuthScreen Google Sign-In UI.
  - `ResearchSuiteAndMigrationTest` (8/8): All 8 emergency kill-switch controls & `rejectNpcControlRequest`, Room DB v1->v2->v3->v4 upgrade preservation (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`), DataStore persistence, HybridAiRouter offline/network/quota enforcement + NPC dialogue, Virtual City object interaction + memory correction + JSON/CSV SAF export/import, all 10 Reproducible Experiments (`ExperimentSuiteEngine` Exp 1..10), `MinazLabShell` multi-screen Compose navigation, Virtual City geometry + `LabGlSurfaceView` accessibility + `LabViewModel` controls.
  - `AdvancedEngineAndAdminTest` (5/5): Room DB v2->v3->v4 migration (`MIGRATION_2_3`, `MIGRATION_3_4`), hierarchical goal dependency blocking & detour replanning, calibrated decision explainability & `sandboxOnly` learning approval gate, A* navigation + multi-agent memory isolation + capability matrix gate + world snapshot restore + 5-run 95% CI experiment trial, and `AdminIntelligenceCenterScreen` (heatmap & memory graph tabs) + `CustomExperimentsScreen` Compose shell UI test.
  - `AutonomousMorphologyAndSecurityGateTest` (3/3): Autonomous morphology & locomotion adaptation across Owner-controlled live files (`NpcBodyMorphology.json`, `NpcBehaviorConfig.json`, `npc_agent.gd`, `sandbox_evaluator.gd`) with instant Owner rollback, strict Owner permission hold (`SECURITY_PERMISSION_REQUEST` -> `PENDING_OWNER` -> HMAC approval) + unconditional invariant blocking, and `Lab3DEngine` locomotion speed/elevation/`gaitPhase` kinematics.
  - `RoomMigration3To4AndSecurityTest` (2/2): Direct Room DB v3->v4 upgrade (`MIGRATION_3_4`) preserving all pre-existing v3 tables/rows while creating all 7 civilization & self-dev tables, and `MinazLabShell` Security Monitoring Center Compose UI verification of capability toggles & resource budget cards.
  - `AutonomousCivilizationAndDesignTest` (4/4): Creative 3D blueprint generation, resource harvesting, House & 4-wheel Vehicle fabrication, driving kinematics & repair/refuel physics; Civilization resource trading, settlement founding, and cooperative construction completion; Sandboxed GDScript self-development, LCS unified/side-by-side diffing, HMAC promotion, and automatic rollback; Personality adaptation, autonomous goal synthesis, anti-stagnation stall recovery, and Five-Memory retention cap enforcement.
  - `MainActivityLaunchTest` (1/1) & `ExampleUnitTest` (1/1).
- **Debug APK Artifact**: `app/build/outputs/apk/debug/app-debug.apk`
  - **SHA-256 Checksum**: `5a2d5bd6d42013dd42fd9b0f0b97bf4be035f2ee2b29aebe542cf23c88c97d9e`

## Known Limitations

1. **On-Device Local AI Engine**: Local inference uses deterministic rule-based utility planning, TF/cosine memory ranking, static symbol parsing, and calibration math rather than bundling multi-gigabyte local GGUF neural weights inside the APK.
2. **Godot 4 Surface Rendering in Headless / Software Emulators**: The full `GodotFragment` GLES3 viewport requires hardware OpenGL ES 3.0+ driver support on a physical Android device or GPU-accelerated emulator; interactive synchronized **2D City Map** and **GLES 3D** viewports run alongside the Godot 4 toggle.
3. **Cloud Release Signing**: Only the debug APK (`debug.keystore`) can be built in this cloud environment without user-supplied release keystore credentials (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`).
4. **Physical Device Execution**: Instrumented tests (`androidTest/`) and interactive Google Sign-In Play Services UI cannot execute inside a headless server build container without a live Android emulator/device.
