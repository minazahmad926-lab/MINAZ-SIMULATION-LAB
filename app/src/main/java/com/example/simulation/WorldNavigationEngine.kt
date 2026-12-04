package com.example.simulation

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Deterministic Grid A* Pathfinder & Stuck-Recovery Navigation Engine.
 * Maps the -10m..+10m Virtual City onto a 1m-resolution 21x21 grid, marking buildings,
 * pillars, and Restricted zones as inflated obstacles.
 */
class WorldNavigationEngine {

    private val minCoord = -10
    private val maxCoord = 10

    private data class Node(
        val gx: Int,
        val gz: Int,
        val g: Float,
        val f: Float,
    )

    fun computePath(
        start: Vector3f,
        goal: Vector3f,
        buildings: List<CityBuilding>,
        pillars: List<Vector3f>,
        restrictedZones: List<WorldZone> = emptyList(),
    ): List<Vector3f> {
        val sx = start.x.roundToInt().coerceIn(minCoord + 1, maxCoord - 1)
        val sz = start.z.roundToInt().coerceIn(minCoord + 1, maxCoord - 1)
        val gx = goal.x.roundToInt().coerceIn(minCoord + 1, maxCoord - 1)
        val gz = goal.z.roundToInt().coerceIn(minCoord + 1, maxCoord - 1)

        if (sx == gx && sz == gz) return listOf(goal)

        val blocked = mutableSetOf<Pair<Int, Int>>()
        for (x in minCoord..maxCoord) {
            for (z in minCoord..maxCoord) {
                if (x == minCoord || x == maxCoord || z == minCoord || z == maxCoord) {
                    blocked.add(x to z)
                    continue
                }
                val fx = x.toFloat()
                val fz = z.toFloat()
                val inBuilding = buildings.any { b ->
                    abs(fx - b.x) <= (b.width * 0.5f + 0.5f) && abs(fz - b.z) <= (b.depth * 0.5f + 0.5f)
                }
                val nearPillar = pillars.any { p ->
                    sqrt((fx - p.x) * (fx - p.x) + (fz - p.z) * (fz - p.z)) < 1.25f
                }
                val inRestricted = restrictedZones.any { zInfo ->
                    fx in zInfo.minX..zInfo.maxX && fz in zInfo.minZ..zInfo.maxZ
                }
                if (inBuilding || nearPillar || inRestricted) {
                    blocked.add(x to z)
                }
            }
        }
        // Always ensure start and goal cells are walkable so partial routes don't stall
        blocked.remove(sx to sz)
        blocked.remove(gx to gz)

        val open = PriorityQueue<Node>(compareBy { it.f })
        val gScore = mutableMapOf<Pair<Int, Int>, Float>()
        val cameFrom = mutableMapOf<Pair<Int, Int>, Pair<Int, Int>>()
        val closed = mutableSetOf<Pair<Int, Int>>()

        val startKey = sx to sz
        gScore[startKey] = 0f
        open.add(Node(sx, sz, 0f, heuristic(sx, sz, gx, gz)))

        val dirs = listOf(
            1 to 0, -1 to 0, 0 to 1, 0 to -1,
            1 to 1, 1 to -1, -1 to 1, -1 to -1
        )

        var iterations = 0
        while (open.isNotEmpty() && iterations < 900) {
            iterations++
            val current = open.poll() ?: break
            val curKey = current.gx to current.gz
            if (curKey == (gx to gz)) {
                return reconstruct(cameFrom, curKey, goal)
            }
            if (!closed.add(curKey)) continue

            for ((dx, dz) in dirs) {
                val nx = current.gx + dx
                val nz = current.gz + dz
                val nKey = nx to nz
                if (nx !in minCoord..maxCoord || nz !in minCoord..maxCoord) continue
                if (nKey in blocked || nKey in closed) continue
                val stepCost = if (dx != 0 && dz != 0) 1.414f else 1.0f
                val tentativeG = current.g + stepCost
                if (tentativeG < (gScore[nKey] ?: Float.MAX_VALUE)) {
                    cameFrom[nKey] = curKey
                    gScore[nKey] = tentativeG
                    open.add(Node(nx, nz, tentativeG, tentativeG + heuristic(nx, nz, gx, gz)))
                }
            }
        }
        // Fallback direct waypoint if completely fenced
        return listOf(Vector3f(goal.x.coerceIn(-8.8f, 8.8f), 0.9f, goal.z.coerceIn(-8.8f, 8.8f)))
    }

    private fun heuristic(x1: Int, z1: Int, x2: Int, z2: Int): Float {
        val dx = (x1 - x2).toFloat()
        val dz = (z1 - z2).toFloat()
        return sqrt(dx * dx + dz * dz)
    }

    private fun reconstruct(
        cameFrom: Map<Pair<Int, Int>, Pair<Int, Int>>,
        endKey: Pair<Int, Int>,
        exactGoal: Vector3f,
    ): List<Vector3f> {
        val path = mutableListOf<Vector3f>()
        var cursor: Pair<Int, Int>? = endKey
        while (cursor != null) {
            path.add(Vector3f(cursor.first.toFloat(), 0.9f, cursor.second.toFloat()))
            cursor = cameFrom[cursor]
        }
        path.reverse()
        if (path.isNotEmpty()) {
            path[path.lastIndex] = Vector3f(exactGoal.x.coerceIn(-8.8f, 8.8f), 0.9f, exactGoal.z.coerceIn(-8.8f, 8.8f))
        }
        return path
    }
}
