package com.mechpuzzle.app.data.sync

import com.mechpuzzle.sim.model.PuzzleRecord
import com.mechpuzzle.sim.model.SaveFile
import com.mechpuzzle.sim.model.Solution
import com.mechpuzzle.sim.model.SolutionMetrics
import org.junit.Assert.assertEquals
import org.junit.Test

class SaveFileMergerTest {

    @Test
    fun `merge keeps local unchanged when remote is null (offline safety)`() {
        val local = SaveFile(
            playerId = "local_p1",
            lastModifiedEpochMs = 1000L,
            unlockedPuzzleIds = listOf("ch1_01_stabilized_water"),
            records = mapOf(
                "ch1_01_stabilized_water" to PuzzleRecord(50, 34, 6, 1000L)
            )
        )
        assertEquals(local, SaveFileMerger.merge(local, null))
    }

    @Test
    fun `merge unions unlocks, keeps best cost-cycles-area independently, and picks latest solution`() {
        val local = SaveFile(
            playerId = "player_1",
            lastModifiedEpochMs = 2000L,
            unlockedPuzzleIds = listOf("ch1_01_stabilized_water", "ch1_02_refined_salt"),
            records = mapOf(
                "ch1_01_stabilized_water" to PuzzleRecord(bestCost = 40, bestCycles = 50, bestArea = 7, solvedAtEpochMs = 1500L)
            ),
            solutions = listOf(
                Solution("sol_a", "ch1_01_stabilized_water", "Local Older", updatedAtEpochMs = 1000L),
                Solution("sol_b", "ch1_01_stabilized_water", "Local Newer", updatedAtEpochMs = 2000L)
            )
        )

        val remote = SaveFile(
            playerId = "player_1",
            lastModifiedEpochMs = 3000L,
            unlockedPuzzleIds = listOf("ch1_01_stabilized_water", "ch1_03_alchemical_tin"),
            records = mapOf(
                "ch1_01_stabilized_water" to PuzzleRecord(bestCost = 60, bestCycles = 28, bestArea = 9, solvedAtEpochMs = 2500L),
                "ch1_02_refined_salt" to PuzzleRecord(bestCost = 70, bestCycles = 40, bestArea = 10, solvedAtEpochMs = 2600L)
            ),
            solutions = listOf(
                Solution("sol_a", "ch1_01_stabilized_water", "Remote Newer", updatedAtEpochMs = 2200L, metrics = SolutionMetrics(60, 28, 9)),
                Solution("sol_b", "ch1_01_stabilized_water", "Remote Older", updatedAtEpochMs = 1200L),
                Solution("sol_c", "ch1_02_refined_salt", "Remote Only", updatedAtEpochMs = 2600L)
            )
        )

        val merged = SaveFileMerger.merge(local, remote)

        // Union of unlocked levels
        assertEquals(
            listOf("ch1_01_stabilized_water", "ch1_02_refined_salt", "ch1_03_alchemical_tin"),
            merged.unlockedPuzzleIds
        )

        // Best metrics preserved independently without overwriting better scores with worse ones
        val p1 = merged.records.getValue("ch1_01_stabilized_water")
        assertEquals(40, p1.bestCost)   // local 40 beats remote 60
        assertEquals(28, p1.bestCycles) // remote 28 beats local 50
        assertEquals(7, p1.bestArea)    // local 7 beats remote 9
        assertEquals(2500L, p1.solvedAtEpochMs)

        // Remote-only record preserved
        assertEquals(70, merged.records.getValue("ch1_02_refined_salt").bestCost)

        // Solutions merged by latest updatedAtEpochMs
        val byId = merged.solutions.associateBy { it.solutionId }
        assertEquals(3, byId.size)
        assertEquals("Remote Newer", byId.getValue("sol_a").name)
        assertEquals("Local Newer", byId.getValue("sol_b").name)
        assertEquals("Remote Only", byId.getValue("sol_c").name)
    }
}
