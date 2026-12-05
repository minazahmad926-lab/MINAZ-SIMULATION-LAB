# MINAZ SIMULATION LAB — System Architecture

## 1. High-Level Architectural Topology

**MINAZ SIMULATION LAB** (`Minaz Sim Lab`, `com.aistudio.minazsimlab.vqmkxz`) follows **Clean Architecture + MVVM** organized around an absolute **Owner Sovereignty Boundary** that isolates security controls, capability governance, authentication, and credentials from all NPC-accessible modules.

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    JETPACK COMPOSE + MATERIAL 3 UI (22 Screens)             │
│  AuthScreen · MinazLabShell · AdminIntelligenceCenter (10 Tabs) · LabViewModel│
│  AdminCivilizationAndCreationScreens · Security & Control · CustomExperiments│
└───────────────┬──────────────────────┬───────────────────────────┬──────────┘
                │                      │                           │
┌───────────────▼──────────┐ ┌─────────▼──────────────┐ ┌──────────▼──────────┐
│  OWNER SECURITY LAYER    │ │ INTELLIGENCE & CREATION│ │ MULTI-AGENT 2D/3D   │
│ (Non-NPC-Editable Kotlin)│ │                        │ │                     │
│ • OwnerSecurityController│ │ • GoalPlanningEngine   │ │ • Lab3DEngine       │
│ • AdminCapability (14)   │ │ • NpcPersonalityEngine │ │ • WorldNavigation   │
│ • ResourceBudgetPolicy   │ │ • DecisionExplainability│ │ • MultiAgentWorld   │
│ • OwnerKeyStoreVault     │ │ • NpcLearningEngine    │ │ • LabGlSurfaceView  │
│ • SourceInspectionBound. │ │ • CreativeDesignEngine │ │ • World2DMapCanvas  │
│ • ModificationFirewall   │ │ • Civilization & SelfDev│ │ • MinazGodotPlugin  │
└───────────────┬──────────┘ └─────────┬──────────────┘ └──────────┬──────────┘
                │                      │                           │
┌───────────────▼──────────────────────▼───────────────────────────▼──────────┐
│                 PERSISTENCE, SANDBOX & CLOUD SYNC LAYER                     │
│ • Room DB v4 (`MinazLabDatabase`, 33 entities, `MIGRATION_1_2`, `2_3`, `3_4`)│
│ • FiveMemoryRepository (`npcId`-scoped 5 tiers + Relation Graph + Retention)│
│ • SimulationStateRepository (Autosave & Named `world_snapshots`)            │
│ • SandboxEngine + AppPreferencesDataStore + ResearchDataExchange (SAF)      │
│ • FirestoreSyncRepository + Firebase Auth (Google Sign-In) + App Check      │
└─────────────────────────────────────────────────────────────────────────────┘
```

## 2. Independent Owner Security Boundary (`com.example.security`)

- **Isolation**: Security modules live strictly in Kotlin (`com.example.security`) outside `app/src/main/assets/` and are permanently blocked by `SourceInspectionBoundary`.
- **Owner Authority Binding, Capability Matrix & Resource Budgets**:
  - `OwnerSecurityController` requires an authenticated Firebase Google Sign-In UID (`CredentialManager`) before simulation execution, source inspection, or cloud AI calls are enabled.
  - Enforces 14 per-capability Owner toggles (`AdminCapability`: `SPAWN_DESPAWN_NPC`, `TELEPORT_NPC`, `EDIT_GOAL_PLAN`, `FREEZE_UNFREEZE_NPC`, `MODIFY_WORLD_ENV`, `FORCE_BEHAVIOR_MODE`, `TRIGGER_EXPERIMENT`, `APPROVE_SELF_MOD`, `EXPORT_DELETE_DATA`, `AUTONOMOUS_WORLD_MODS`, `ASSET_CREATION`, `CODE_GENERATION`, `CODE_PROMOTION`, `AUTONOMOUS_LEARNING`), `ResourceBudgetPolicy` caps (`maxAssetsPerNpc`, `maxWorldAssets`, `maxCodeArtifactsPerNpc`, `maxMemoryEntriesPerNpc`, `maxActiveVehicles`), and high-impact reauthentication freshness (`isReauthSessionValid`, `refreshReauthSession`).
- **8 Emergency Kill Switch Controls**:
  1. `STOP NPC` (`stopNpc` / `resumeNpc`)
  2. `STOP SIMULATION` (`emergencyHalt` / `resumeSimulation`)
  3. `PAUSE ALL AI ACTIVITY` (`pauseAllAiActivity`)
  4. `REVOKE NPC PERMISSIONS` (`revokeAllNpcPermissions`)
  5. `TERMINATE ACTIVE EXECUTION` (`terminateActiveExecution` — cancels coroutine jobs & increments `activeExecutionEpoch`)
  6. `RESET SIMULATION` (`resetSimulationWorld` — resets `Lab3DEngine` + emits Godot `reset_requested`)
  7. `DELETE NPC MEMORY` (`clearAllNpcMemories`)
  8. `RESTORE LAST VERIFIED SNAPSHOT` (`restoreLastVerifiedSnapshot` — verifies SHA-256 config digest & rolls back)

## 3. Multi-Agent Simulation, Creative 3D Fabrication & Godot 4.4 Integration (`com.example.simulation`, `com.example.creation`, `godot_project/`)

- **Virtual City Spatial Domain (`-10m .. +10m`)**:
  - **6 Named World Zones** (`WorldZoneType`: `Research`, `Danger`, `Restricted`, `Safe`, `Experiment`, `Observation`) with visibility/energy modifiers.
  - **4 Buildings with Rooms**, **2 Roads**, **4 Bio-Dome Trees**, **4 Containment Pillars**, **3 Anomaly Beacons**, **4 Interactive Objects**, plus dynamically fabricated **Generated Assets (`HOUSE`, `VEHICLE`, `TOOL`, `MACHINE`, `INFRASTRUCTURE`)** and **Settlements**.
  - **Dynamic Environment & Controls**: `WeatherType` (`CLEAR`, `FOG`, `MAGNETIC_STORM`, `SOLAR_SURGE`), day/night cycle (`simTimeHours`), speed multiplier (`0.5x`–`4.0x`), manual `+1` / `+10` batch tick stepping, A* grid pathfinding (`WorldNavigationEngine`) avoiding buildings, pillars, and `RESTRICTED` zones, and multi-NPC coordination (`MultiAgentWorldManager`) with proximity peer messaging.
- **Creative 3D Design, Physics & Civilization (`com.example.creation`)**:
  - `CreativeDesignEngine`: Procedural 3D `DesignBlueprint` synthesis & redesign with material costing and multi-point ground-contact stability validation (ensuring 4-wheel vehicles compute full wheelbase stance).
  - `WorldCreationAndPhysicsEngine`: Resource harvesting, fabrication against `ResourceBudgetPolicy`, vehicle driving/parking kinematics, fuel & durability wear, and repair/refuel cycles.
  - `CivilizationEngine` & `CivilizationCoordinator`: Peer trading with trust updates, settlement founding & infrastructure tiers, and cooperative multi-step construction tasks.
  - `SelfDevelopmentEngine` & `DiffUtility`: Sandboxed GDScript generation/verification, LCS unified & side-by-side diffs, Owner HMAC promotion, and automatic runtime-health rollback.
- **Three Synchronized Renderers**:
  1. **GLES 3D (`LabGlSurfaceView`)**: OpenGL ES 2.0 interactive orbit/zoom 3D viewport rendering weather-tinted skies, zones, buildings, trees, pillars, beacons, A* waypoints, generated 3D assets, settlements, primary & peer NPCs, and awareness halos.
  2. **Godot 4 3D (`GodotFragment` + `MinazGodotPlugin`)**: Native Godot 4.4 (`gl_compatibility`) scene (`main_lab.tscn`) driven by GDScript (`android_bridge.gd`, `lab_controller.gd`, `npc_agent.gd`, `world_telemetry.gd`) communicating via `Engine.get_singleton("MinazLabBridge")` with synchronized zone, weather, speed, peer-NPC, asset fabrication, and settlement bridge commands.
  3. **2D City Map (`World2DMapCanvas`)**: Top-down tactical Jetpack Compose Canvas showing zones, buildings, generated assets, settlements, A* paths, peer NPCs, weather tint, and NPC headings.

## 4. Cognitive Engines, Persistent Five-Memory & Room v4 Schema (`com.example.intelligence` & `com.example.data.local`)

- **Personality, Planning & Explainability**: `NpcPersonalityEngine` maintains adaptive traits, synthesizes context-aware autonomous goals, and prevents loops via `MAX_STALL_CYCLES = 5`; `GoalPlanningEngine` manages prioritized dependency-checked goals and multi-step spatial plans with clearance-triggered detour replanning; `DecisionExplainabilityEngine` evaluates all 6 candidate actions with calibrated confidence, uncertainty, and rejection rationales; `NpcLearningEngine` logs `sandboxOnly` utility adaptations until Owner approval.
- **Per-NPC Five Memory Architecture (`FiveMemoryRepository`)**: `WORKING` (capped at 12), `EPISODIC`, `SEMANTIC`, `PROCEDURAL`, and `REFLECTIVE` tiers partitioned strictly by `(ownerUid, npcId)`, backed by `memory_relations` edges, `memory_retrieval_logs` latency/similarity audits, and `enforceRetentionCap` pruning that prioritizes `REFLECTIVE` memories.
- **Room Database v4 (`MinazLabDatabase`)**: Non-destructive `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4` across **33 entities** adding multi-agent profiles, goals/plans/steps/intentions, perceptions, learning records, relationships, action results, admin intervention audit records, custom experiment definitions/metrics, candidate evaluations, memory graph edges/logs, `world_snapshots`, `npc_personality_profiles`, `generated_assets`, `resource_inventories`, `economic_transactions`, `settlements`, `construction_tasks`, and `code_artifact_proposals`.

## 5. Admin Intelligence Center & Custom Experiments (`com.example.ui`)

- **Admin Intelligence Center**: 10 live diagnostic & governance tabs (`Live Monitor`, `Reasoning & Intentions`, `Goal Tree & Plans`, `Memory Graph`, `21×21 Behavioral Heatmap`, `Compare NPCs`, `Intervention & Audit`, `Creative 3D`, `Self-Dev Code`, `Civilization`) scoped per selected NPC.
- **Custom Experiment Suite (`ResearchExperimentManager`)**: Create, clone, pause/resume, delete, and execute 5-run Baseline vs Candidate comparative trials with mean, standard deviation, and 95% confidence intervals alongside bounded learning and AI output validation telemetry.
- **Epistemic Discipline**: All cognitive outputs, probes (`AwarenessProbeType`), reproducible experiments (`ExperimentSuiteEngine` Exp 1–10), and Admin monitors explicitly frame simulated self-awareness as computational state tracking only—never biological consciousness.
