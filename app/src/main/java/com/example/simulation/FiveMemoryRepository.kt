package com.example.simulation

import com.example.data.local.AdvancedLabDao
import com.example.data.local.MemoryRelationEntity
import com.example.data.local.MemoryRetrievalLogEntity
import com.example.data.local.MemoryTier
import com.example.data.local.MinazLabDao
import com.example.data.local.NpcMemoryEntity
import com.example.data.remote.FirestoreSyncRepository
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import kotlin.math.sqrt

/**
 * Persistent Five-Memory Architecture Repository:
 * 1. Working Memory (capacity-bounded active buffer per NPC)
 * 2. Episodic Memory (timestamped 3D spatial events per NPC)
 * 3. Semantic Memory (distilled world facts & causal rules per NPC)
 * 4. Procedural Memory (action heuristics & skill weights per NPC)
 * 5. Reflective Memory (self-awareness & source-inspection insights per NPC)
 *
 * Enforces per-NPC isolation (`npcId`), deduplication, memory graph relations,
 * retrieval audit logging, owner correction integrity, and cloud sync.
 */
class FiveMemoryRepository(
    private val dao: MinazLabDao,
    private val firestoreSync: FirestoreSyncRepository,
    private val advancedDao: AdvancedLabDao? = null,
) {
    fun observeAllMemories(ownerUid: String): Flow<List<NpcMemoryEntity>> =
        dao.observeMemories(ownerUid)

    suspend fun ensureBaselineMemories(ownerUid: String, npcId: String = "npc_01") {
        val existing = dao.getMemoriesForNpcOnce(ownerUid, npcId)
        if (existing.isNotEmpty()) return

        val baselines = listOf(
            Triple(
                MemoryTier.SEMANTIC,
                "Lab Containment Geometry",
                "The virtual city and 3D research chamber span -10m to +10m on X and Z axes with 4 buildings, 2 roads, 4 bio-dome trees, 4 pillars, 3 beacons, 4 interactive objects, and zoned sectors."
            ),
            Triple(
                MemoryTier.PROCEDURAL,
                "Obstacle Avoidance Policy",
                "When forward raycast clearance drops below 2.2m, A* pathfinder steers smoothly around pillars/buildings and modulates patrol velocity."
            ),
            Triple(
                MemoryTier.REFLECTIVE,
                "Execution Substrate Boundary",
                "Self-model operates inside a bounded simulation for $npcId; owner security controller and credentials remain strictly inaccessible."
            ),
            Triple(
                MemoryTier.EPISODIC,
                "Initial Chamber Boot ($npcId)",
                "Agent $npcId initialized inside Central Plaza under active Owner oversight."
            ),
            Triple(
                MemoryTier.WORKING,
                "Active Attention Focus ($npcId)",
                "Scanning nearest anomaly beacon alpha while calibrating sensor range and energy reserves."
            )
        )

        val inserted = mutableListOf<NpcMemoryEntity>()
        for ((tier, title, content) in baselines) {
            inserted.add(
                recordMemory(
                    ownerUid = ownerUid,
                    npcId = npcId,
                    tier = tier,
                    title = title,
                    content = content,
                    salience = 0.78,
                    position = Vector3f(0f, 0.9f, 0f),
                    sourceTag = "bootstrap",
                    syncToCloud = true,
                )
            )
        }
        if (inserted.size >= 2) {
            linkMemories(ownerUid, npcId, inserted[0].id, inserted[1].id, "CORROBORATES", 0.84)
            linkMemories(ownerUid, npcId, inserted[2].id, inserted[0].id, "CAUSAL", 0.90)
        }
    }

    suspend fun recordMemory(
        ownerUid: String,
        tier: MemoryTier,
        title: String,
        content: String,
        salience: Double,
        position: Vector3f,
        sourceTag: String,
        syncToCloud: Boolean = true,
        npcId: String = "npc_01",
    ): NpcMemoryEntity {
        val now = System.currentTimeMillis()
        val safeTitle = title.take(160)
        val safeContent = content.take(2000)
        val tokensList = tokenize("$safeTitle $safeContent $sourceTag ${tier.name} $npcId")

        // Deduplication check for near-identical memory within same NPC & tier
        val existingInTier = dao.getMemoriesForNpcByTier(ownerUid, npcId, tier.name)
        val nearDuplicate = existingInTier.firstOrNull { candidate ->
            candidate.title.equals(safeTitle, ignoreCase = true) ||
                cosineTokenSimilarity(tokensList, candidate.tokenVector.split(' ').filter { it.isNotBlank() }) > 0.92
        }
        if (nearDuplicate != null) {
            val refreshed = nearDuplicate.copy(
                content = safeContent,
                salience = maxOf(nearDuplicate.salience, salience).coerceIn(0.0, 1.0),
                updatedAtMs = now,
            )
            dao.upsertMemory(refreshed)
            if (syncToCloud) firestoreSync.upsertMemory(refreshed)
            return refreshed
        }

        val id = "mem_${tier.name.lowercase()}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = NpcMemoryEntity(
            id = id,
            ownerUid = ownerUid,
            npcId = npcId,
            tier = tier.name,
            title = safeTitle,
            content = safeContent,
            salience = salience.coerceIn(0.0, 1.0),
            posX = position.x.toDouble(),
            posY = position.y.toDouble(),
            posZ = position.z.toDouble(),
            sourceTag = sourceTag.take(80),
            tokenVector = tokensList.joinToString(" "),
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertMemory(entity)
        if (tier == MemoryTier.WORKING) {
            dao.trimWorkingMemoryForNpc(ownerUid, npcId, maxKeep = 12)
        }
        enforceRetentionCap(ownerUid, npcId, maxMemories = 120)
        if (syncToCloud) {
            firestoreSync.upsertMemory(entity)
        }
        return entity
    }

    suspend fun enforceRetentionCap(ownerUid: String, npcId: String, maxMemories: Int = 120): Int {
        val all = dao.getMemoriesForNpcOnce(ownerUid, npcId)
        if (all.size <= maxMemories) return 0
        val excess = all.size - maxMemories
        val victims = all
            .sortedWith(
                compareBy<NpcMemoryEntity> { it.tier == MemoryTier.REFLECTIVE.name }
                    .thenBy { it.salience }
                    .thenBy { it.updatedAtMs }
            )
            .take(excess)
        victims.forEach { dao.deleteMemory(it.id, ownerUid) }
        return victims.size
    }

    suspend fun linkMemories(
        ownerUid: String,
        npcId: String,
        fromMemoryId: String,
        toMemoryId: String,
        relationType: String,
        strength: Double = 0.75,
    ) {
        if (fromMemoryId == toMemoryId) return
        advancedDao?.upsertMemoryRelation(
            MemoryRelationEntity(
                id = "rel_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                ownerUid = ownerUid,
                npcId = npcId,
                fromMemoryId = fromMemoryId,
                toMemoryId = toMemoryId,
                relationType = relationType,
                strength = strength.coerceIn(0.05, 1.0),
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun correctMemory(
        ownerUid: String,
        memoryId: String,
        correctedTitle: String,
        correctedContent: String,
        correctedTier: MemoryTier? = null,
    ): Result<NpcMemoryEntity> {
        val existing = dao.getMemoryById(memoryId, ownerUid)
            ?: return Result.failure(IllegalArgumentException("Memory entry not found."))
        val safeTitle = correctedTitle.trim().take(160).ifBlank { existing.title }
        val safeContent = correctedContent.trim().take(2000).ifBlank { existing.content }
        val targetTier = correctedTier?.name ?: existing.tier
        val updatedTokens = tokenize("$safeTitle $safeContent corrected $targetTier ${existing.npcId}").joinToString(" ")
        val updated = existing.copy(
            tier = targetTier,
            title = safeTitle,
            content = safeContent,
            sourceTag = "owner_corrected",
            tokenVector = updatedTokens,
            updatedAtMs = System.currentTimeMillis(),
        )
        dao.upsertMemory(updated)
        firestoreSync.upsertMemory(updated)
        return Result.success(updated)
    }

    suspend fun deleteMemory(ownerUid: String, memoryId: String) {
        dao.deleteMemory(memoryId, ownerUid)
        firestoreSync.deleteMemory(memoryId)
    }

    suspend fun clearMemoriesForNpc(ownerUid: String, npcId: String): Int {
        val existing = dao.getMemoriesForNpcOnce(ownerUid, npcId)
        dao.deleteAllMemoriesForNpc(ownerUid, npcId)
        existing.forEach { firestoreSync.deleteMemory(it.id) }
        return existing.size
    }

    suspend fun clearAllMemories(ownerUid: String): Int {
        val existing = dao.getAllMemoriesOnce(ownerUid)
        dao.deleteAllMemoriesForOwner(ownerUid)
        existing.forEach { firestoreSync.deleteMemory(it.id) }
        return existing.size
    }

    suspend fun consolidateWorkingToEpisodic(ownerUid: String, npcId: String = "npc_01"): Int {
        val working = dao.getMemoriesForNpcByTier(ownerUid, npcId, MemoryTier.WORKING.name)
        var consolidated = 0
        for (item in working.take(4)) {
            if (item.salience >= 0.55) {
                val created = recordMemory(
                    ownerUid = ownerUid,
                    npcId = npcId,
                    tier = MemoryTier.EPISODIC,
                    title = "Consolidated: ${item.title}",
                    content = item.content,
                    salience = (item.salience + 0.05).coerceAtMost(1.0),
                    position = Vector3f(item.posX.toFloat(), item.posY.toFloat(), item.posZ.toFloat()),
                    sourceTag = "consolidation"
                )
                linkMemories(ownerUid, npcId, created.id, item.id, "CONSOLIDATED_FROM", 0.92)
                consolidated++
            }
        }
        return consolidated
    }

    suspend fun retrieveRelevantMemories(
        ownerUid: String,
        query: String,
        limit: Int = 6,
        npcId: String? = null,
    ): List<NpcMemoryEntity> {
        val startNs = System.nanoTime()
        val all = if (npcId != null) {
            dao.getMemoriesForNpcOnce(ownerUid, npcId)
        } else {
            dao.getAllMemoriesOnce(ownerUid)
        }
        if (all.isEmpty()) return emptyList()
        val queryTokens = tokenize(query)
        val now = System.currentTimeMillis().toDouble()

        val rankedWithScore = all.map { mem ->
            val memTokens = mem.tokenVector.split(' ').filter { it.isNotBlank() }
            val sim = cosineTokenSimilarity(queryTokens, memTokens)
            val ageHours = ((now - mem.updatedAtMs) / 3_600_000.0).coerceAtLeast(0.0)
            val recencyBoost = 1.0 / (1.0 + ageHours * 0.25)
            val tierBoost = if (mem.tier == MemoryTier.REFLECTIVE.name) 0.12 else 0.0
            val score = (sim * 0.55) + (mem.salience * 0.30) + (recencyBoost * 0.15) + tierBoost
            mem to score
        }.sortedByDescending { it.second }.take(limit)

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        if (npcId != null && query.isNotBlank()) {
            advancedDao?.insertMemoryRetrievalLog(
                MemoryRetrievalLogEntity(
                    id = "ret_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    ownerUid = ownerUid,
                    npcId = npcId,
                    queryText = query.take(200),
                    matchedMemoryIdsJson = rankedWithScore.joinToString(prefix = "[", postfix = "]") { it.first.id },
                    topSimilarityScore = rankedWithScore.firstOrNull()?.second ?: 0.0,
                    latencyMs = elapsedMs,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
        return rankedWithScore.map { it.first }
    }

    fun verifyMemoryIntegrity(memories: List<NpcMemoryEntity>): Pair<Int, Int> {
        var valid = 0
        var anomalous = 0
        for (mem in memories) {
            val ok = mem.id.isNotBlank() && mem.title.isNotBlank() && mem.content.isNotBlank() &&
                mem.salience in 0.0..1.0 && mem.npcId.isNotBlank()
            if (ok) valid++ else anomalous++
        }
        return valid to anomalous
    }

    fun tokenize(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[^a-z0-9_ ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 }

    private fun cosineTokenSimilarity(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val freqA = a.groupingBy { it }.eachCount()
        val freqB = b.groupingBy { it }.eachCount()
        var dot = 0.0
        for ((term, countA) in freqA) {
            val countB = freqB[term] ?: continue
            dot += countA * countB
        }
        if (dot == 0.0) return 0.0
        val normA = sqrt(freqA.values.sumOf { it * it }.toDouble())
        val normB = sqrt(freqB.values.sumOf { it * it }.toDouble())
        return if (normA == 0.0 || normB == 0.0) 0.0 else dot / (normA * normB)
    }
}
