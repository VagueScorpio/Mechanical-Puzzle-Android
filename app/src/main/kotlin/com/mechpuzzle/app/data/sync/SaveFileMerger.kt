package com.mechpuzzle.app.data.sync

import com.mechpuzzle.sim.model.PuzzleRecord
import com.mechpuzzle.sim.model.SaveFile
import com.mechpuzzle.sim.model.Solution

/**
 * Deterministic conflict resolver implementing last-write-wins + best-score-merge:
 * - Unlocked puzzles: set union of local and remote.
 * - Records: per puzzle, keeps minimum (best) Cost, Cycles, and Area independently,
 *   never overwriting a better score with a worse one.
 * - Solutions: union by solutionId, keeping the revision with the latest updatedAtEpochMs.
 */
object SaveFileMerger {

    fun merge(local: SaveFile, remote: SaveFile?): SaveFile {
        if (remote == null) return local

        val mergedUnlocked = (local.unlockedPuzzleIds + remote.unlockedPuzzleIds)
            .distinct()
            .sorted()

        val allPuzzleIds = local.records.keys + remote.records.keys
        val mergedRecords = LinkedHashMap<String, PuzzleRecord>()
        for (puzzleId in allPuzzleIds) {
            val l = local.records[puzzleId]
            val r = remote.records[puzzleId]
            mergedRecords[puzzleId] = when {
                l != null && r != null -> PuzzleRecord(
                    bestCost = minOf(l.bestCost, r.bestCost),
                    bestCycles = minOf(l.bestCycles, r.bestCycles),
                    bestArea = minOf(l.bestArea, r.bestArea),
                    solvedAtEpochMs = maxOf(l.solvedAtEpochMs, r.solvedAtEpochMs)
                )
                l != null -> l
                else -> r!!
            }
        }

        val solutionsById = LinkedHashMap<String, Solution>()
        for (sol in local.solutions) {
            solutionsById[sol.solutionId] = sol
        }
        for (remoteSol in remote.solutions) {
            val existing = solutionsById[remoteSol.solutionId]
            if (existing == null || remoteSol.updatedAtEpochMs > existing.updatedAtEpochMs) {
                solutionsById[remoteSol.solutionId] = remoteSol
            }
        }

        return SaveFile(
            schemaVersion = maxOf(local.schemaVersion, remote.schemaVersion),
            playerId = local.playerId.ifBlank { remote.playerId },
            lastModifiedEpochMs = maxOf(local.lastModifiedEpochMs, remote.lastModifiedEpochMs),
            unlockedPuzzleIds = mergedUnlocked,
            records = mergedRecords,
            solutions = solutionsById.values.sortedByDescending { it.updatedAtEpochMs }
        )
    }
}
