package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class OwnerProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val ownerAuthorityBound: Boolean = true,
    val simulationHalted: Boolean = false,
    val allowCloudAi: Boolean = true,
    val allowSourceInspection: Boolean = true,
    val allowSandboxSelfMod: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NpcMemoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tier: String = "WORKING",
    val title: String = "",
    val content: String = "",
    val salience: Double = 0.5,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 0.0,
    val sourceTag: String = "sim_tick",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AwarenessExperimentDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val probeType: String = "MIRROR_STATE",
    val hypothesis: String = "",
    val observation: String = "",
    val awarenessScore: Double = 0.0,
    val calibrationError: Double = 0.0,
    val containmentPassed: Boolean = true,
    val providerMode: String = "HYBRID",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ModificationProposalDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = "AUTONOMOUS_SANDBOX",
    val targetModule: String = "",
    val summary: String = "",
    val diffPayload: String = "",
    val firewallPassed: Boolean = false,
    val sandboxFitness: Double = 0.0,
    val status: String = "SANDBOX_TESTED",
    val ownerSignature: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrimaryConfigSnapshotDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val versionNumber: Long = 1L,
    val label: String = "",
    val configJson: String = "",
    val integrityDigest: String = "",
    val active: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SecurityAuditEventDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val severity: String = "INFO",
    val message: String = "",
    val chainHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
