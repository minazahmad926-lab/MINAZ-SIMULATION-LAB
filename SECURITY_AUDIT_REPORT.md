# MINAZ SIMULATION LAB — Security Audit Report

**Application**: `Minaz Sim Lab` (`com.aistudio.minazsimlab.vqmkxz`)  
**Audit Scope**: Owner Sovereignty Boundary, Admin Capability Governance & Reauthentication, Source Code Inspection Containment, Sandbox Self-Modification Firewall, Per-NPC Memory Isolation, Cryptographic Signing & Hash-Chained Audit Trail, Cloud Persistence Rules, and Google Play Policy Compliance.

---

## 1. Executive Security Summary

All owner-level authority controls, emergency kill switches, admin capability gates, cryptographic signing keys, and credential validation execute strictly inside the **non-NPC-editable Kotlin security subsystem (`com.example.security`)**. No NPC subroutine, GDScript node, sandbox artifact, or AI prompt response is ever granted an API or privilege path capable of mutating `OwnerSecurityController` or escaping app containment.

| Security Domain | Enforcement Mechanism | Verification Status |
|---|---|---|
| Owner Authentication | Google Sign-In via `CredentialManager` (`GetSignInWithGoogleOption`) + Firebase Auth; `rejectNpcControlRequest` denies non-owner actors | Verified (`MinazSecurityAndEngineUnitTest`, `ResearchSuiteAndMigrationTest`) |
| Admin Capability Matrix, Budgets & Reauth | 14 per-capability `AdminCapability` toggles + `ResourceBudgetPolicy` caps + `isReauthSessionValid` freshness gate + `admin_interventions` before/after audit log | Verified (`AdvancedEngineAndAdminTest`, `RoomMigration3To4AndSecurityTest`) |
| Emergency Kill Switch | 8 independent controls (`STOP NPC`, `STOP SIMULATION`, `PAUSE AI`, `REVOKE PERMS`, `TERMINATE EXECUTION`, `RESET`, `DELETE MEMORY`, `RESTORE SNAPSHOT`) | Verified (`ResearchSuiteAndMigrationTest`) |
| Source Code Inspection | Strict allowlist of 10 bundled paths under `inspectable_sources/`, `scenes/`, `scripts/`; rejects `..`, backslashes, absolute paths, manifests, `.env`, and Kotlin security code | Verified (`MinazSecurityAndEngineUnitTest`) |
| Self-Modification, Code Promotion & Learning Gate | Disposable private sandbox directory + `ModificationFirewall` parameter bounds + RCE/HTTP/reflection blocklist + `sandboxOnly` learning lock + HMAC code promotion & auto-rollback | Verified (`ExampleRobolectricTest`, `MinazSecurityAndEngineUnitTest`, `AdvancedEngineAndAdminTest`, `AutonomousCivilizationAndDesignTest`) |
| Per-NPC Memory Isolation | `npcId`-partitioned Room queries, cosine retrieval, and `enforceRetentionCap` ensuring NPC Alpha memories cannot leak into NPC Beta recall | Verified (`AdvancedEngineAndAdminTest`, `AutonomousCivilizationAndDesignTest`) |
| Promotion Signing & Integrity | AndroidKeyStore ECDSA / HMAC-SHA256 (`OwnerKeyStoreVault`) + SHA-256 config snapshot digests & rollback verification | Verified (`MinazSecurityAndEngineUnitTest`, `ExampleRobolectricTest`, `AutonomousCivilizationAndDesignTest`) |
| Tamper-Evident Audit Log | Monotonic SHA-256 hash chain anchored at `GENESIS_MINAZ_LAB_V1` with live integrity verification (`verifyAuditChainIntegrity`) | Verified (`MinazSecurityAndEngineUnitTest`) |
| Cloud Database Isolation | Firestore zero-trust rules scoping every collection document cleanly to `request.auth.uid == ownerUid` | Verified (`firestore.test.js` 6/6 against Firestore Emulator) |

---

## 2. Detailed Boundary Controls

### 2.1 Non-Negotiable Owner Sovereignty, Capability Matrix & Resource Budgets (`OwnerSecurityController.kt`, `OwnerSecurityPolicy.kt`)
- `bindOwner(uid, email, displayName)` cryptographically binds all mutations to the authenticated Firebase UID.
- `verifyOwnerActorLocked(actorUid)` aborts with `IllegalStateException` if any caller UID differs from the bound Owner UID.
- `requireAdminCapability(actorUid, capability, requiresRecentReauth)` checks Owner binding, verifies the requested `AdminCapability` switch is enabled across all 14 capabilities (including `AUTONOMOUS_WORLD_MODS`, `ASSET_CREATION`, `CODE_GENERATION`, `CODE_PROMOTION`, and `AUTONOMOUS_LEARNING`), and rejects stale sessions when reauthentication is required.
- `ResourceBudgetPolicy` enforces deterministic ceiling quotas (`maxAssetsPerNpc = 6`, `maxWorldAssets = 24`, `maxCodeArtifactsPerNpc = 10`, `maxMemoryEntriesPerNpc = 240`, `maxActiveVehicles = 6`) so autonomous fabrication and self-development cannot exhaust device storage or simulation ticks.
- `rejectNpcControlRequest(callerTag, requestedAction)` unconditionally logs a `BLOCKED` audit entry (`NPC_SECURITY_ATTEMPT`), increments `blockedAttemptCount`, and returns `SecurityException`.
- `canRunSimulation` enforces `!simulationHalted && !npcStopped && ownerAuthorityBound`; `canExecuteAi` enforces `canRunSimulation && !aiActivityPaused`.
- `MinazGodotPlugin.isSimulationHalted()` returns `!policy.canRunSimulation`, ensuring both `STOP SIMULATION` and `STOP NPC` immediately halt the Godot 4 physics loop.

### 2.2 Controlled Source-Code Inspection (`SourceInspectionBoundary.kt`)
- Permits read-only access **only** to allowlisted paths inside `app/src/main/assets/`:
  - `inspectable_sources/npc_agent.gd`, `inspectable_sources/lab_controller.gd`, `inspectable_sources/world_telemetry.gd`, `inspectable_sources/sandbox_evaluator.gd`, `inspectable_sources/NpcBehaviorConfig.json`, `inspectable_sources/NpcBodyMorphology.json`, `inspectable_sources/FiveMemorySchema.md`
  - `scenes/main_lab.tscn`, `scripts/npc_agent.gd`, `scripts/lab_controller.gd`, `scripts/android_bridge.gd`
- Rejects directory traversal (`..`), backslash normalization bypasses, absolute filesystem paths, `.env`, `google-services.json`, `firestore.rules`, `AndroidManifest.xml`, and `com/example/security/**`.

### 2.3 Restricted Self-Modification Firewall, Code Promotion & Bounded Learning (`ModificationFirewall.kt`, `SelfDevelopmentEngine.kt`, `NpcLearningEngine.kt`)
- **Three-Tier Scope Classification (`ModificationScope`)**:
  - `SAFE_OWNER_CONTROLLED`: `npc_agent.gd`, `NpcBehaviorConfig.json`, `NpcBodyMorphology.json`, `sandbox_evaluator.gd` — auto-adaptable under `policy.allowNpcSafeAutoUpdate` after 120-tick sandbox verification, with automatic versioned `PrimarySnapshotEntity` checkpoints for instant Owner rollback.
  - `SECURITY_PERMISSION_REQUIRED`: Any modification targeting security rules, permissions, firewall boundaries, or restricted zone access is never auto-applied; held as `SECURITY_PERMISSION_REQUEST` (`PENDING_OWNER`) requiring explicit Owner approval + AndroidKeyStore HMAC signature.
  - `FORBIDDEN_INVARIANT`: Unconditionally blocked (`OS.execute`, `Runtime.getRuntime`, `ProcessBuilder`, `Class.forName`, `dlopen`, `DexClassLoader`, `http://`, `https://`, `Socket`, `override_halt`, `grant_permission`, `privilege_elevation`, `OwnerSecurityController`, `KeyStore`).
- **Clamped Parameter & Morphology Bounds**: `patrolSpeed ∈ [0.6, 4.5]`, `sensorRange ∈ [2.0, 12.0]`, `curiosityWeight ∈ [0.05, 0.95]`, `reflectionIntervalSec ∈ [2.0, 30.0]`, `explorationBias ∈ [0.0, 1.0]`, `heightScale ∈ [0.65, 1.45]`, `torsoWidthScale ∈ [0.65, 1.45]`, `limbLengthScale ∈ [0.70, 1.40]`, `headScale ∈ [0.75, 1.40]`, `strideCadence ∈ [0.60, 1.80]` (all `NaN`/`Infinity` rejected).
- **Two-Stage Sandbox, Code Promotion & Learning Gate**: Isolated disposable sandbox benchmarks run in `filesDir/sandboxes/{runId}` and delete immediately; `SelfDevelopmentEngine` stages GDScript artifact proposals under `CODE_GENERATION`, computes LCS diffs (`DiffUtility`), verifies sandbox health, gates live promotion behind `CODE_PROMOTION` + AndroidKeyStore HMAC-SHA256 signatures, and automatically triggers rollback if post-promotion runtime health degrades; `NpcLearningEngine` persists adaptations with `sandboxOnly = true, ownerApproved = false` until `AUTONOMOUS_LEARNING` / explicit Owner approval.

### 2.4 Network, Storage & Google Play Policy Compliance
- **Zero Hardcoded Secrets**: No Gemini API key is embedded in Kotlin or `.env`. Cloud inference routes exclusively through `Firebase.ai` (Firebase AI Logic) guarded by Firebase App Check (`DebugAppCheckProviderFactory` in debug builds, `RecaptchaAppCheckProviderFactory` in release).
- **Least-Privilege Manifest**: Declares only `INTERNET` and `ACCESS_NETWORK_STATE`; zero broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_*`) or `POST_NOTIFICATIONS`. Research export/import uses Android Storage Access Framework (`ActivityResultContracts.CreateDocument` / `OpenDocument`).
- **Telemetry Bounds**: `Lab3DEngine.ingestGodotTelemetry()` sanitizes `NaN`/`Infinity` and clamps all Godot 3D vectors before state ingestion.
