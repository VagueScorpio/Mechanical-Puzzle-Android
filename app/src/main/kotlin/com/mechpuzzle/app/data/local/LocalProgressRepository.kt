package com.mechpuzzle.app.data.local

import android.content.Context
import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.PuzzleRecord
import com.mechpuzzle.sim.model.SaveFile
import com.mechpuzzle.sim.model.Solution
import com.mechpuzzle.sim.model.SolutionMetrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class LocalProgressRepository(
    private val context: Context,
    private val dao: MechPuzzleDao,
    val campaignLoader: CampaignAssetLoader
) {
    private val prefs by lazy {
        context.getSharedPreferences("mech_puzzle_prefs", Context.MODE_PRIVATE)
    }

    fun getOrCreatePlayerId(): String {
        val existing = prefs.getString(KEY_PLAYER_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "player_${UUID.randomUUID().toString().take(12)}"
        prefs.edit().putString(KEY_PLAYER_ID, created).apply()
        return created
    }

    suspend fun ensureInitialUnlocks() {
        val puzzles = campaignLoader.loadAllPuzzles()
        val first = puzzles.firstOrNull() ?: return
        dao.unlockPuzzle(UnlockedPuzzleEntity(first.id, System.currentTimeMillis()))
    }

    fun observeUnlockedPuzzleIds(): Flow<Set<String>> =
        dao.observeUnlockedPuzzleIds().map { it.toSet() }

    fun observeAllRecords(): Flow<Map<String, PuzzleRecord>> =
        dao.observeAllRecords().map { list ->
            list.associate { it.puzzleId to SaveFileSerializer.fromRecordEntity(it) }
        }

    fun observeSolutionsForPuzzle(puzzleId: String): Flow<List<Solution>> =
        dao.observeSolutionsForPuzzle(puzzleId).map { entities ->
            entities.map { SaveFileSerializer.fromEntity(it) }
        }

    suspend fun getOrCreateDefaultSolution(puzzle: PuzzleDefinition): Solution {
        val existing = dao.getSolutionsForPuzzle(puzzle.id)
        if (existing.isNotEmpty()) {
            return SaveFileSerializer.fromEntity(existing.first())
        }
        val starter = createStarterSolution(puzzle, name = "Machine 1")
        saveSolution(starter)
        return starter
    }

    suspend fun createNewSolution(puzzle: PuzzleDefinition, name: String): Solution {
        val solution = createStarterSolution(puzzle, name)
        saveSolution(solution)
        return solution
    }

    suspend fun saveSolution(solution: Solution) {
        val updated = solution.copy(updatedAtEpochMs = System.currentTimeMillis())
        dao.upsertSolution(SaveFileSerializer.toEntity(updated))
    }

    suspend fun deleteSolution(solutionId: String) {
        dao.deleteSolution(solutionId)
    }

    /**
     * Records a puzzle victory, merging best Cost/Cycles/Area without ever overwriting
     * a better score with a worse one, and unlocks the next puzzle in campaign order.
     */
    suspend fun recordVictory(puzzleId: String, solution: Solution, metrics: SolutionMetrics) {
        val now = System.currentTimeMillis()
        val existing = dao.getRecord(puzzleId)
        val merged = if (existing == null) {
            PuzzleRecordEntity(
                puzzleId = puzzleId,
                bestCost = metrics.cost,
                bestCycles = metrics.cycles,
                bestArea = metrics.area,
                solvedAtEpochMs = now
            )
        } else {
            PuzzleRecordEntity(
                puzzleId = puzzleId,
                bestCost = minOf(existing.bestCost, metrics.cost),
                bestCycles = minOf(existing.bestCycles, metrics.cycles),
                bestArea = minOf(existing.bestArea, metrics.area),
                solvedAtEpochMs = now
            )
        }
        dao.upsertRecord(merged)
        dao.upsertSolution(
            SaveFileSerializer.toEntity(
                solution.copy(updatedAtEpochMs = now, metrics = metrics)
            )
        )

        // Unlock next puzzle in campaign sequence
        val all = campaignLoader.loadAllPuzzles()
        val idx = all.indexOfFirst { it.id == puzzleId }
        if (idx >= 0 && idx + 1 < all.size) {
            dao.unlockPuzzle(UnlockedPuzzleEntity(all[idx + 1].id, now))
        }
    }

    suspend fun exportSaveFile(): SaveFile {
        ensureInitialUnlocks()
        val unlocked = dao.getUnlockedPuzzleIds().sorted()
        val records = dao.getAllRecords().associate {
            it.puzzleId to SaveFileSerializer.fromRecordEntity(it)
        }
        val solutions = dao.getAllSolutions().map { SaveFileSerializer.fromEntity(it) }
        val lastModified = maxOf(
            solutions.maxOfOrNull { it.updatedAtEpochMs } ?: 0L,
            records.values.maxOfOrNull { it.solvedAtEpochMs } ?: 0L,
            System.currentTimeMillis()
        )
        return SaveFile(
            schemaVersion = 1,
            playerId = getOrCreatePlayerId(),
            lastModifiedEpochMs = lastModified,
            unlockedPuzzleIds = unlocked,
            records = records,
            solutions = solutions
        )
    }

    suspend fun applyMergedSaveFile(merged: SaveFile) {
        val now = System.currentTimeMillis()
        dao.unlockPuzzles(merged.unlockedPuzzleIds.map { UnlockedPuzzleEntity(it, now) })
        dao.upsertRecords(merged.records.map { (id, rec) -> SaveFileSerializer.toRecordEntity(id, rec) })
        dao.upsertSolutions(merged.solutions.map { SaveFileSerializer.toEntity(it) })
    }

    companion object {
        private const val KEY_PLAYER_ID = "player_id"

        fun createStarterSolution(puzzle: PuzzleDefinition, name: String): Solution {
            val parts = mutableListOf<PlacedPart>()
            puzzle.reagents.forEachIndexed { idx, reagent ->
                parts.add(
                    PlacedPart(
                        partId = "reagent_${idx + 1}",
                        kind = PlacedPart.KIND_REAGENT,
                        position = HexCoord(-2, idx * 2 - (puzzle.reagents.size - 1)),
                        rotation = 0,
                        reagentOrProductId = reagent.id
                    )
                )
            }
            puzzle.products.forEachIndexed { idx, product ->
                parts.add(
                    PlacedPart(
                        partId = "product_${idx + 1}",
                        kind = PlacedPart.KIND_PRODUCT,
                        position = HexCoord(2, idx * 2 - (puzzle.products.size - 1)),
                        rotation = 0,
                        reagentOrProductId = product.id
                    )
                )
            }
            return Solution(
                solutionId = "sol_${UUID.randomUUID().toString().take(12)}",
                puzzleId = puzzle.id,
                name = name,
                updatedAtEpochMs = System.currentTimeMillis(),
                metrics = null,
                parts = parts,
                tapes = emptyMap()
            )
        }
    }
}
