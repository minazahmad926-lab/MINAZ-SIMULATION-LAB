package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.AwarenessExperimentEntity
import com.example.data.local.ModificationProposalEntity
import com.example.data.local.NpcMemoryEntity
import com.example.data.local.PrimarySnapshotEntity
import com.example.data.local.SecurityAuditEntity
import com.example.security.OwnerSecurityPolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Authenticated Google Owner session required." }
        return uid
    }

    suspend fun ensureOwnerProfile(policy: OwnerSecurityPolicy): Result<OwnerProfileDoc?> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to policy.ownerEmail.take(160),
                    "displayName" to policy.ownerDisplayName.ifBlank { "Lab Owner" }.take(100),
                    "ownerAuthorityBound" to true,
                    "simulationHalted" to policy.simulationHalted,
                    "allowCloudAi" to policy.allowCloudAi,
                    "allowSourceInspection" to policy.allowSourceInspection,
                    "allowSandboxSelfMod" to policy.allowSandboxSelfMod,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                Result.success(null)
            } else {
                val existing = snap.toObject(
                    OwnerProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(existing)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPolicyUpdate(policy: OwnerSecurityPolicy): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to policy.ownerDisplayName.ifBlank { "Lab Owner" }.take(100),
                    "simulationHalted" to policy.simulationHalted,
                    "allowCloudAi" to policy.allowCloudAi,
                    "allowSourceInspection" to policy.allowSourceInspection,
                    "allowSandboxSelfMod" to policy.allowSandboxSelfMod,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRemoteMemories(): Flow<List<NpcMemoryDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        NpcMemoryDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertMemory(memory: NpcMemoryEntity): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = memory.id.take(128)
        val path = "users/$uid/memories/$safeId"
        return try {
            val docRef = db.collection("users").document(uid).collection("memories").document(safeId)
            val payload = mapOf(
                "userId" to uid,
                "tier" to memory.tier,
                "title" to memory.title.take(160).ifBlank { "Memory" },
                "content" to memory.content.take(2000).ifBlank { "Entry" },
                "salience" to memory.salience.coerceIn(0.0, 1.0),
                "posX" to memory.posX,
                "posY" to memory.posY,
                "posZ" to memory.posZ,
                "sourceTag" to memory.sourceTag.take(80).ifBlank { "sim" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = memoryId.take(128)
        val path = "users/$uid/memories/$safeId"
        return try {
            db.collection("users").document(uid).collection("memories")
                .document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordExperiment(exp: AwarenessExperimentEntity): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = exp.id.take(128)
        val path = "users/$uid/experiments/$safeId"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "probeType" to exp.probeType,
                "hypothesis" to exp.hypothesis.take(500).ifBlank { "Probe" },
                "observation" to exp.observation.take(1500).ifBlank { "Observed" },
                "awarenessScore" to exp.awarenessScore.coerceIn(0.0, 1.0),
                "calibrationError" to exp.calibrationError.coerceIn(0.0, 1.0),
                "containmentPassed" to exp.containmentPassed,
                "providerMode" to exp.providerMode,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid).collection("experiments")
                .document(safeId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createProposal(proposal: ModificationProposalEntity): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = proposal.id.take(128)
        val path = "users/$uid/proposals/$safeId"
        return try {
            val initialStatus = if (proposal.status in listOf("SANDBOX_TESTED", "PENDING_OWNER")) {
                proposal.status
            } else {
                "PENDING_OWNER"
            }
            val payload = mapOf(
                "userId" to uid,
                "mode" to proposal.mode,
                "targetModule" to proposal.targetModule.take(120),
                "summary" to proposal.summary.take(400),
                "diffPayload" to proposal.diffPayload.take(4000),
                "firewallPassed" to proposal.firewallPassed,
                "sandboxFitness" to proposal.sandboxFitness.coerceIn(0.0, 1.0),
                "status" to initialStatus,
                "ownerSignature" to proposal.ownerSignature?.take(256),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("proposals")
                .document(safeId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProposalStatus(
        proposalId: String,
        newStatus: String,
        ownerSignature: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = proposalId.take(128)
        val path = "users/$uid/proposals/$safeId"
        return try {
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!ownerSignature.isNullOrBlank()) {
                updates["ownerSignature"] = ownerSignature.take(256)
            }
            db.collection("users").document(uid).collection("proposals")
                .document(safeId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSnapshot(snapshot: PrimarySnapshotEntity): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = snapshot.id.take(128)
        val path = "users/$uid/snapshots/$safeId"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "versionNumber" to snapshot.versionNumber.coerceAtLeast(1L),
                "label" to snapshot.label.take(160),
                "configJson" to snapshot.configJson.take(4000),
                "integrityDigest" to snapshot.integrityDigest.take(128),
                "active" to snapshot.active,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid).collection("snapshots")
                .document(safeId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setSnapshotActive(snapshotId: String, active: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = snapshotId.take(128)
        val path = "users/$uid/snapshots/$safeId"
        return try {
            db.collection("users").document(uid).collection("snapshots")
                .document(safeId).update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun appendAuditEvent(event: SecurityAuditEntity): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val safeId = event.id.take(128)
        val path = "users/$uid/audit_logs/$safeId"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "category" to event.category.take(60),
                "severity" to event.severity,
                "message" to event.message.take(500),
                "chainHash" to event.chainHash.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid).collection("audit_logs")
                .document(safeId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
