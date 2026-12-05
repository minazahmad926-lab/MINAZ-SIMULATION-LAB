package com.example.creation

enum class DiffLineKind {
    EQUAL,
    ADDED,
    REMOVED,
    MODIFIED,
}

data class SideBySideDiffRow(
    val leftLineNum: Int?,
    val leftText: String,
    val rightLineNum: Int?,
    val rightText: String,
    val kind: DiffLineKind,
)

/**
 * Deterministic Longest-Common-Subsequence (LCS) Unified & Side-by-Side Diff Engine.
 */
object DiffUtility {

    private enum class OpType { EQUAL, REMOVE, ADD }

    private data class DiffOp(
        val type: OpType,
        val oldLineNum: Int?,
        val newLineNum: Int?,
        val text: String,
    )

    private fun computeOps(oldText: String, newText: String): List<DiffOp> {
        val oldLines = if (oldText.isEmpty()) emptyList() else oldText.lines()
        val newLines = if (newText.isEmpty()) emptyList() else newText.lines()
        val n = oldLines.size
        val m = newLines.size

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val ops = mutableListOf<DiffOp>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                oldLines[i] == newLines[j] -> {
                    ops += DiffOp(OpType.EQUAL, i + 1, j + 1, oldLines[i])
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    ops += DiffOp(OpType.REMOVE, i + 1, null, oldLines[i])
                    i++
                }
                else -> {
                    ops += DiffOp(OpType.ADD, null, j + 1, newLines[j])
                    j++
                }
            }
        }
        while (i < n) {
            ops += DiffOp(OpType.REMOVE, i + 1, null, oldLines[i])
            i++
        }
        while (j < m) {
            ops += DiffOp(OpType.ADD, null, j + 1, newLines[j])
            j++
        }
        return ops
    }

    fun unifiedDiff(oldText: String, newText: String, filePath: String, contextLines: Int = 3): String {
        val ops = computeOps(oldText, newText)
        if (ops.none { it.type != OpType.EQUAL }) {
            return "--- a/$filePath\n+++ b/$filePath\n(No line differences)"
        }

        val sb = StringBuilder()
        sb.appendLine("--- a/$filePath")
        sb.appendLine("+++ b/$filePath")

        // Identify changed indices and merge overlapping context hunks
        val changeIndices = ops.indices.filter { ops[it].type != OpType.EQUAL }
        val hunks = mutableListOf<IntRange>()
        for (idx in changeIndices) {
            val start = (idx - contextLines).coerceAtLeast(0)
            val end = (idx + contextLines).coerceAtMost(ops.lastIndex)
            if (hunks.isEmpty() || start > hunks.last().last + 1) {
                hunks += start..end
            } else {
                hunks[hunks.lastIndex] = hunks.last().first..end
            }
        }

        for (range in hunks) {
            val slice = ops.subList(range.first, range.last + 1)
            val oldStart = slice.firstOrNull { it.oldLineNum != null }?.oldLineNum ?: 0
            val newStart = slice.firstOrNull { it.newLineNum != null }?.newLineNum ?: 0
            val oldCount = slice.count { it.type != OpType.ADD }
            val newCount = slice.count { it.type != OpType.REMOVE }
            sb.appendLine("@@ -$oldStart,$oldCount +$newStart,$newCount @@")
            for (op in slice) {
                val prefix = when (op.type) {
                    OpType.EQUAL -> " "
                    OpType.REMOVE -> "-"
                    OpType.ADD -> "+"
                }
                sb.appendLine("$prefix${op.text}")
            }
        }
        return sb.toString().trimEnd()
    }

    fun sideBySideDiff(oldText: String, newText: String): List<SideBySideDiffRow> {
        val ops = computeOps(oldText, newText)
        val rows = mutableListOf<SideBySideDiffRow>()
        var idx = 0
        while (idx < ops.size) {
            val op = ops[idx]
            when (op.type) {
                OpType.EQUAL -> {
                    rows += SideBySideDiffRow(op.oldLineNum, op.text, op.newLineNum, op.text, DiffLineKind.EQUAL)
                    idx++
                }
                OpType.REMOVE -> {
                    val removes = mutableListOf<DiffOp>()
                    while (idx < ops.size && ops[idx].type == OpType.REMOVE) {
                        removes += ops[idx]
                        idx++
                    }
                    val adds = mutableListOf<DiffOp>()
                    while (idx < ops.size && ops[idx].type == OpType.ADD) {
                        adds += ops[idx]
                        idx++
                    }
                    val maxLen = maxOf(removes.size, adds.size)
                    for (k in 0 until maxLen) {
                        val r = removes.getOrNull(k)
                        val a = adds.getOrNull(k)
                        val kind = when {
                            r != null && a != null -> DiffLineKind.MODIFIED
                            r != null -> DiffLineKind.REMOVED
                            else -> DiffLineKind.ADDED
                        }
                        rows += SideBySideDiffRow(
                            leftLineNum = r?.oldLineNum,
                            leftText = r?.text ?: "",
                            rightLineNum = a?.newLineNum,
                            rightText = a?.text ?: "",
                            kind = kind
                        )
                    }
                }
                OpType.ADD -> {
                    rows += SideBySideDiffRow(null, "", op.newLineNum, op.text, DiffLineKind.ADDED)
                    idx++
                }
            }
        }
        return rows
    }
}
