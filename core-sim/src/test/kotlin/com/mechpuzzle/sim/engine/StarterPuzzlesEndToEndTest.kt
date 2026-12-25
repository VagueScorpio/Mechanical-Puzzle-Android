package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.levels.CampaignPuzzles
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.Instruction
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleRecord
import com.mechpuzzle.sim.model.SaveFile
import com.mechpuzzle.sim.model.Solution
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StarterPuzzlesEndToEndTest {

    @Test
    fun `starter puzzle 1 stabilized water solves deterministically to 6 products`() {
        val puzzle = CampaignPuzzles.parsePuzzle(CampaignPuzzles.starterPuzzle1Json)
        // Geometry:
        // Reagent Water at (1,0)
        // Arm 1 (len 1) at (0,0) rot=0 -> grabs (1,0), rotates CW to (0,1) [Bonding hex A]
        // Bonding at (0,1) rot=0 -> hexes (0,1) and (1,1)
        // Product dimer at (0,1) rot=0 -> expects Water at (0,1) bonded to Water at (1,1)
        // Arm 2 (len 1) at (2,0) rot=3 -> grabs (1,0), rotates CCW to (1,1) [Bonding hex B]
        // Let's trace!
        // Arm 1: G, R, D, L (places Water at (0,1))
        // Arm 2: ., ., G, L, D, R -> Wait: let's stagger cleanly so they never collide at (1,0)!
        // Even cleaner: Arm 1 grabs Water at (1,0) -> rotates CW to (0,1), drops, returns.
        // Wait: if Product pad is right on top of Bonding (0,1)-(1,1), as soon as Arm 2 drops at (1,1)
        // both atoms bond on Bonding and are immediately delivered as a Product!
        // Let's verify Arm 2 at (2,0) rot=3 (dir3=(-1,0), gripper=(1,0)):
        // Rotate CCW from rot=3 -> rot=2 (dir2=(-1,1), gripper=(2,0)+(-1,1)=(1,1))!
        // Cycle 0: Arm1 GRAB (1,0), Arm2 NOP
        // Cycle 1: Arm1 ROTATE_CW -> moves atom to (0,1), Arm2 NOP
        // Cycle 2: Arm1 DROP (at (0,1)), Arm2 GRAB (fresh Water spawned at (1,0) in Phase 1!)
        // Cycle 3: Arm1 ROTATE_CCW (returns to (1,0)), Arm2 ROTATE_CCW (moves 2nd Water to (1,1) -> BONDS with (0,1)!)
        // Cycle 4: Arm1 NOP, Arm2 DROP (product dimer at (0,1)-(1,1) is now unheld -> DELIVERED!)
        // Cycle 5: Arm1 NOP, Arm2 ROTATE_CW (returns to (1,0))
        val solution = Solution(
            solutionId = "sol_ch1_01",
            puzzleId = puzzle.id,
            name = "Twin Arm Dimer",
            updatedAtEpochMs = 1_700_000_000_000L,
            parts = listOf(
                PlacedPart("reagent_1", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "reagent_water"),
                PlacedPart("bonding_1", GlyphKind.BONDING.name, HexCoord(0, 1), rotation = 0),
                PlacedPart("product_1", PlacedPart.KIND_PRODUCT, HexCoord(0, 1), rotation = 0, reagentOrProductId = "product_water_dimer"),
                PlacedPart("arm_1", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 0, armLength = 1),
                PlacedPart("arm_2", MechanismKind.ARM_1.name, HexCoord(2, 0), rotation = 3, armLength = 1)
            ),
            tapes = mapOf(
                "arm_1" to listOf(
                    Instruction.GRAB,
                    Instruction.ROTATE_CW,
                    Instruction.DROP,
                    Instruction.ROTATE_CCW,
                    Instruction.NOP,
                    Instruction.NOP
                ),
                "arm_2" to listOf(
                    Instruction.NOP,
                    Instruction.NOP,
                    Instruction.GRAB,
                    Instruction.ROTATE_CCW,
                    Instruction.DROP,
                    Instruction.ROTATE_CW
                )
            )
        )

        val run1 = SimulationEngine(puzzle, solution)
        val run2 = SimulationEngine(puzzle, solution)
        assertEquals(SimulationStatus.VICTORY, run1.runUntilComplete(maxCycles = 100))
        assertEquals(SimulationStatus.VICTORY, run2.runUntilComplete(maxCycles = 100))

        assertEquals(6, run1.productsDelivered)
        assertEquals(50, run1.currentMetrics().cost) // 20 + 20 + 10
        assertEquals(run1.currentMetrics(), run2.currentMetrics())
        assertEquals(run1.currentAtoms(), run2.currentAtoms())
    }

    @Test
    fun `starter puzzle 2 refined salt solves deterministically to 6 products`() {
        val puzzle = CampaignPuzzles.parsePuzzle(CampaignPuzzles.starterPuzzle2Json)
        // Geometry:
        // Fire reagent at (0,0), Earth reagent at (3,0)
        // Calcification 1 at (1,0) [Fire -> Salt], Calcification 2 at (2,0) [Earth -> Salt]
        // Bonding at (1,1)-(2,1) rot=0, Product Salt Pair at (1,1)-(2,1) rot=0
        // Arm 1 at (0,1) rot=4 (dir4=(0,-1) -> gripper (0,0)):
        //   CW -> rot=5 (dir5=(1,-1) -> (1,0) Calcification!)
        //   CW -> rot=0 (dir0=(1,0) -> (1,1) Bonding A / Product s1!)
        // Arm 2 at (3,1) rot=4 (dir4=(0,-1) -> gripper (3,0)):
        //   CCW -> rot=3 (dir3=(-1,0) -> (2,1)? Wait: (3,1)+(-1,0)=(2,1)!)
        // Let's check Earth path cleanly:
        // Put Earth at (3,-1), Calcification 2 at (2,0), Arm 2 at (2,1) rot=5 (dir5=(1,-1) -> (3,0))...
        // Simpler: Arm 2 at (3,0) rot=5? Let's calculate exact coords:
        //   Arm 1 at (0,1):
        //     rot=4 -> (0,0) [Fire Reagent]
        //     rot=5 -> (1,0) [Calcification 1]
        //     rot=0 -> (1,1) [Bonding A & Product s1]
        //   Arm 2 at (3,1):
        //     rot=5 -> (4,0) [Earth Reagent]
        //     rot=4 -> (3,0) [Calcification 2]
        //     rot=3 -> (2,1) [Bonding B & Product s2]
        // Both arms run in lockstep!
        //   Cycle 0: GRAB
        //   Cycle 1: Arm1 ROTATE_CW -> (1,0) calcifies Fire->Salt; Arm2 ROTATE_CCW -> (3,0) calcifies Earth->Salt
        //   Cycle 2: Arm1 ROTATE_CW -> (1,1), Arm2 ROTATE_CCW -> (2,1) -> BONDS both Salt atoms!
        //   Cycle 3: DROP -> Product Salt Pair delivered immediately!
        //   Cycle 4..5: RESET (returns in 2 rotations)
        val solution = Solution(
            solutionId = "sol_ch1_02",
            puzzleId = puzzle.id,
            name = "Symmetrical Salt Press",
            updatedAtEpochMs = 1_700_000_000_000L,
            parts = listOf(
                PlacedPart("r_fire", PlacedPart.KIND_REAGENT, HexCoord(0, 0), reagentOrProductId = "reagent_fire"),
                PlacedPart("r_earth", PlacedPart.KIND_REAGENT, HexCoord(4, 0), reagentOrProductId = "reagent_earth"),
                PlacedPart("calc_1", GlyphKind.CALCIFICATION.name, HexCoord(1, 0)),
                PlacedPart("calc_2", GlyphKind.CALCIFICATION.name, HexCoord(3, 0)),
                PlacedPart("bond_1", GlyphKind.BONDING.name, HexCoord(1, 1), rotation = 0),
                PlacedPart("prod_1", PlacedPart.KIND_PRODUCT, HexCoord(1, 1), rotation = 0, reagentOrProductId = "product_salt_pair"),
                PlacedPart("arm_1", MechanismKind.ARM_1.name, HexCoord(0, 1), rotation = 4, armLength = 1),
                PlacedPart("arm_2", MechanismKind.ARM_1.name, HexCoord(3, 1), rotation = 5, armLength = 1)
            ),
            tapes = mapOf(
                "arm_1" to listOf(
                    Instruction.GRAB,
                    Instruction.ROTATE_CW,
                    Instruction.ROTATE_CW,
                    Instruction.RESET
                ),
                "arm_2" to listOf(
                    Instruction.GRAB,
                    Instruction.ROTATE_CCW,
                    Instruction.ROTATE_CCW,
                    Instruction.RESET
                )
            )
        )

        val engine = SimulationEngine(puzzle, solution)
        assertEquals(SimulationStatus.VICTORY, engine.runUntilComplete(maxCycles = 100))
        assertEquals(6, engine.productsDelivered)
        assertEquals(70, engine.currentMetrics().cost) // 20+20+10+10+10
    }

    @Test
    fun `starter puzzle 3 alchemical tin solves deterministically to 6 products`() {
        val puzzle = CampaignPuzzles.parsePuzzle(CampaignPuzzles.starterPuzzle3Json)
        // Geometry:
        // Projection at (1,0) rot=0 -> hex A = (1,0) [Quicksilver], hex B = (2,0) [Metal]
        // Quicksilver reagent at (0,1), Arm 1 at (0,0) rot=1 (dir1=(0,1)):
        //   GRAB (0,1), ROTATE_CCW -> (1,0), DROP, ROTATE_CW -> (0,1)
        // Lead reagent at (2,-1), Product Tin at (3,0)
        // Arm 2 at (3,-1) rot=3 (dir3=(-1,0) -> (2,-1)):
        //   rot=2 -> (3,-1)+(-1,1) = (2,0) [Projection hex B -> Lead upgrades to Tin!]
        //   rot=1 -> (3,-1)+(0,1) = (3,0) [Product Tin!]
        // Cycle 0: Arm1 GRAB Hg, Arm2 GRAB Pb
        // Cycle 1: Arm1 ROTATE_CCW -> (1,0), Arm2 NOP
        // Cycle 2: Arm1 DROP Hg at (1,0), Arm2 ROTATE_CCW -> moves Pb to (2,0) -> Projection consumes Hg, upgrades Pb->Sn!
        // Cycle 3: Arm1 ROTATE_CW, Arm2 ROTATE_CCW -> moves Sn to (3,0)
        // Cycle 4: Arm1 NOP, Arm2 DROP -> Tin delivered!
        // Cycle 5..6: Arm2 ROTATE_CW, ROTATE_CW
        val solution = Solution(
            solutionId = "sol_ch1_03",
            puzzleId = puzzle.id,
            name = "Quicksilver Projector",
            updatedAtEpochMs = 1_700_000_000_000L,
            parts = listOf(
                PlacedPart("r_hg", PlacedPart.KIND_REAGENT, HexCoord(0, 1), reagentOrProductId = "reagent_quicksilver"),
                PlacedPart("r_pb", PlacedPart.KIND_REAGENT, HexCoord(2, -1), reagentOrProductId = "reagent_lead"),
                PlacedPart("proj", GlyphKind.PROJECTION.name, HexCoord(1, 0), rotation = 0),
                PlacedPart("prod_tin", PlacedPart.KIND_PRODUCT, HexCoord(3, 0), reagentOrProductId = "product_tin"),
                PlacedPart("arm_hg", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 1, armLength = 1),
                PlacedPart("arm_pb", MechanismKind.ARM_1.name, HexCoord(3, -1), rotation = 3, armLength = 1)
            ),
            tapes = mapOf(
                "arm_hg" to listOf(
                    Instruction.GRAB,
                    Instruction.ROTATE_CCW,
                    Instruction.DROP,
                    Instruction.ROTATE_CW
                ),
                "arm_pb" to listOf(
                    Instruction.GRAB,
                    Instruction.NOP,
                    Instruction.ROTATE_CCW,
                    Instruction.ROTATE_CCW,
                    Instruction.RESET
                )
            )
        )

        val engine = SimulationEngine(puzzle, solution)
        assertEquals(SimulationStatus.VICTORY, engine.runUntilComplete(maxCycles = 120))
        assertEquals(6, engine.productsDelivered)
        assertEquals(60, engine.currentMetrics().cost) // 20 + 20 + 20
    }

    @Test
    fun `save file schema serializes and deserializes losslessly`() {
        val saveFile = SaveFile(
            schemaVersion = 1,
            playerId = "player_local_01",
            lastModifiedEpochMs = 1_700_000_123_456L,
            unlockedPuzzleIds = listOf("ch1_01_stabilized_water", "ch1_02_refined_salt"),
            records = mapOf(
                "ch1_01_stabilized_water" to PuzzleRecord(
                    bestCost = 50,
                    bestCycles = 35,
                    bestArea = 6,
                    solvedAtEpochMs = 1_700_000_123_000L
                )
            ),
            solutions = listOf(
                Solution(
                    solutionId = "sol_1",
                    puzzleId = "ch1_01_stabilized_water",
                    name = "Starter",
                    updatedAtEpochMs = 1_700_000_123_000L,
                    parts = listOf(PlacedPart("a1", MechanismKind.ARM_1.name, HexCoord(0, 0))),
                    tapes = mapOf("a1" to listOf(Instruction.GRAB, Instruction.ROTATE_CW, Instruction.RESET))
                )
            )
        )
        val encoded = CampaignPuzzles.json.encodeToString(SaveFile.serializer(), saveFile)
        val decoded = CampaignPuzzles.json.decodeFromString(SaveFile.serializer(), encoded)
        assertEquals(saveFile, decoded)
        assertTrue(encoded.contains("\"schemaVersion\": 1"))
    }
}
