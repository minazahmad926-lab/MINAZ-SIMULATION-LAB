# Security Summary

**Reviewed Files**: 42
**Issues Resolved**: 2

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Telemetry Input Validation | `app/src/main/java/com/example/simulation/Lab3DEngine.kt` | 202 | Incoming floating-point telemetry scalars from the Godot 4 bridge were stored without finiteness checks or numeric bounds clamping. | Medium | Fixed | Added `isFinite()` guards and strict chamber/range clamping (`-10f..10f`, `0f..1f`) plus tick non-negativity checks before state updates. |
| Late Plugin Attachment | `app/src/main/java/com/example/MainActivity.kt` | 69 | If `GodotFragment` initialized after the owner session ViewModel was composed, `godotPlugin` attachment could remain `null` until recomposition. | Low | Fixed | Tracked `activeViewModel` safely inside `LaunchedEffect` and bound `activeViewModel?.godotPlugin` directly inside `getHostPlugins`. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Independent Owner Authority | `app/src/main/java/com/example/security/OwnerSecurityController.kt` | Lives in `com.example.security`, strictly excluded from `SourceInspectionBoundary` and `ModificationFirewall`. Requires authenticated Google UID binding and rejects non-owner attempts on Emergency Halt, capability toggles, and primary promotion signing. |
| Source Code Confinement | `app/src/main/java/com/example/security/SourceInspectionBoundary.kt` | Enforces strict allowlisting (`inspectable_sources/*`, `scripts/*`, `scenes/*`, `project.godot`) and rejects path traversal (`..`, `\`, `//`, null bytes) and sensitive segments (`security`, `owner`, `keystore`, `.env`, `google-services`, `firestore.rules`, `/data/`, `/system/`). |
| Self-Modification Firewall | `app/src/main/java/com/example/security/ModificationFirewall.kt` | Restricts mutations to `npc_agent.gd`, `sandbox_evaluator.gd`, and `NpcBehaviorConfig.json`; validates finite numeric parameter bounds; blocks OS execution, reflection, dynamic code loading, socket/HTTP calls, and security-override tokens. |
| Cryptographic Signing & Hash Chain | `app/src/main/java/com/example/security/OwnerKeyStoreVault.kt` | Signs Owner primary promotions using `AndroidKeyStore` HMAC-SHA256 (with ephemeral in-memory fallback strictly for JVM unit tests) and links every audit log event via SHA-256 hash chaining. |
| Zero-Trust Cloud Rules | `firestore.rules` | Enforces global default-deny, strict per-UID `request.auth.uid == userId` isolation, server timestamp validation, schema field allowlists, terminal locking for rejected/rolled-back proposals, and append-only audit logs (`allow update, delete: if false`). |
| App Check & Auth | `app/src/main/java/com/example/data/remote/AppCheckInit.kt`, `app/src/main/java/com/example/ui/AuthScreen.kt` | Installs Firebase App Check (`DebugAppCheckProviderFactory` for debug builds / `PlayIntegrity` or reCAPTCHA in release, without overwriting prior providers) and uses Jetpack Credential Manager Google Sign-In with zero anonymous auth. |
| Local Database Queries | `app/src/main/java/com/example/data/local/MinazLabDao.kt` | Uses parameterized Room DAO queries for all Five-Memory, experiment, proposal, snapshot, and audit log operations. |
| Application Backup & Permissions | `app/src/main/AndroidManifest.xml` | Disables device backup (`android:allowBackup="false"`) and requests only least-privilege install-time network permissions (`INTERNET`, `ACCESS_NETWORK_STATE`). |

## PoC Verification

### 1. Path Traversal & Security Controller Exfiltration via Source Inspection
#### Summary
| Field | Value |
|---|---|
| Issue Type | Restricted Path Access / Traversal Containment |
| Impact | High |
| Affected File | `app/src/main/java/com/example/security/SourceInspectionBoundary.kt:55` |
| Test Scenario | `../../java/com/example/security/OwnerSecurityController.kt` and `../security/OwnerSecurityController.kt` |

#### How It Was Fixed
`SourceInspectionBoundary.validateAssetPath` normalizes incoming paths, scans against `FORBIDDEN_TOKENS` (`..`, `\`, `security`, `owner`, `keystore`, `.env`, `google-services`, `firestore.rules`, etc.), checks prefix ownership, and enforces exact membership in `ALLOWED_FILES` before `SourceCodeInspector` opens any asset.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Caller invokes `SourceCodeInspector.readSourceFile("../security/OwnerSecurityController.kt")` | Enters `OwnerSecurityController.authorizeSourceInspection` |
| 2 | `SourceInspectionBoundary.validateAssetPath` checks `FORBIDDEN_TOKENS` (`..`, `security`, `owner`) at line 61 | Immediate match returns `BoundaryCheck.Denied` |
| 3 | `OwnerSecurityController` records a `BLOCKED` hash-chained event at line 164 and `SourceCodeInspector` returns `Result.failure(SecurityException)` | **Handled Safely** |

#### Conclusion
**Fix Verified** - Neither the NPC nor AI prompts can read `OwnerSecurityController.kt`, `OwnerKeyStoreVault.kt`, manifests, `.env`, or `google-services.json`.

---

### 2. Unbounded Telemetry Injection Across Godot 4 Bridge
#### Summary
| Field | Value |
|---|---|
| Issue Type | Input Validation / NaN State Corruption |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/simulation/Lab3DEngine.kt:202` |
| Test Scenario | `ingestGodotTelemetry(tick = -5L, x = 999f, y = Float.NaN, vx = Float.POSITIVE_INFINITY, awareness = 4.5f, energy = -0.3f, actionName = "INVALID_ACTION")` |

#### How It Was Fixed
`Lab3DEngine.ingestGodotTelemetry` checks `securityController.state.value.policy.canRunSimulation`, validates finiteness (`isFinite()`), clamps coordinates to the physical chamber bounds (`-10f..10f`, `0f..6f`), clamps scalars (`awareness` and `energy` to `0f..1f`), clamps `tick >= 0`, and resolves `actionName` safely against `NpcActionState.entries`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Godot bridge parses JSON packet in `MinazGodotPlugin.pushTelemetry` and forwards fields to `Lab3DEngine.ingestGodotTelemetry` | Enters telemetry ingestion guard |
| 2 | `Lab3DEngine.kt:203-213` replaces `NaN`/`Infinity` with safe defaults and clamps coordinates/scalars to valid ranges | Malformed values neutralized |
| 3 | `NpcTelemetry` `StateFlow` updates with `x=10f, y=0.9f, vx=0f, awarenessLevel=1f, energy=0f, activeAction=PATROL_CHAMBER` (verified by `lab3DEngine_sanitizesGodotTelemetryBoundsAndNaN`) | **Handled Safely** |

#### Conclusion
**Fix Verified** - Non-finite or out-of-range telemetry packets from GDScript cannot crash rendering or corrupt simulation analytics.
