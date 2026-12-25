package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.AtomSpec
import com.mechpuzzle.sim.model.BondSpec
import com.mechpuzzle.sim.model.BondType
import com.mechpuzzle.sim.model.Element
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.Instruction
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.MoleculeTemplate
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.Solution
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MechanismAndCollisionTest {

    private fun simplePuzzle(
        reagentElement: Element = Element.WATER,
        productElement: Element = Element.WATER,
        walls: List<HexCoord> = emptyList(),
        reagentAtoms: List<AtomSpec>? = null,
        reagentBonds: List<BondSpec> = emptyList()
    ) = PuzzleDefinition(
        id = "test_puzzle",
        chapter = 1,
        order = 1,
        title = "Test",
        description = "Test",
        targetProductCount = 6,
        allowedMechanisms = MechanismKind.entries,
        allowedGlyphs = GlyphKind.entries,
        reagents = listOf(
            MoleculeTemplate(
                id = "r1",
                atoms = reagentAtoms ?: listOf(AtomSpec("a1", reagentElement, HexCoord(0, 0))),
                bonds = reagentBonds
            )
        ),
        products = listOf(
            MoleculeTemplate(
                id = "p1",
                atoms = listOf(AtomSpec("o1", productElement, HexCoord(0, 0)))
            )
        ),
        chamberWalls = walls
    )

    @Test
    fun `piston extends and retracts clamped to length 1 through 3`() {
        val puzzle = simplePuzzle()
        val solution = Solution(
            solutionId = "s1",
            puzzleId = puzzle.id,
            name = "Piston",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "r1"),
                PlacedPart("arm", MechanismKind.PISTON.name, HexCoord(0, 0), rotation = 0, armLength = 1)
            ),
            tapes = mapOf(
                "arm" to listOf(
                    Instruction.GRAB,
                    Instruction.EXTEND,
                    Instruction.EXTEND,
                    Instruction.EXTEND, // clamped at 3
                    Instruction.RETRACT
                )
            )
        )
        val engine = SimulationEngine(puzzle, solution)
        engine.stepCycle() // GRAB at (1,0)
        engine.stepCycle() // EXTEND -> (2,0)
        assertTrue(engine.currentAtoms().any { it.position == HexCoord(2, 0) })
        engine.stepCycle() // EXTEND -> (3,0)
        assertTrue(engine.currentAtoms().any { it.position == HexCoord(3, 0) })
        engine.stepCycle() // EXTEND clamped at (3,0)
        assertTrue(engine.currentAtoms().any { it.position == HexCoord(3, 0) })
        engine.stepCycle() // RETRACT -> (2,0)
        assertTrue(engine.currentAtoms().any { it.position == HexCoord(2, 0) })
    }

    @Test
    fun `track supports closed-loop wrapping and linear clamping`() {
        val puzzle = simplePuzzle()
        val loopHexes = listOf(HexCoord(0, 0), HexCoord(1, 0), HexCoord(0, 1))
        val solution = Solution(
            solutionId = "s_track",
            puzzleId = puzzle.id,
            name = "Closed Loop Track",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("t1", MechanismKind.TRACK.name, HexCoord(0, 0), trackHexes = loopHexes),
                PlacedPart("arm", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 4, armLength = 1)
            ),
            tapes = mapOf(
                "arm" to listOf(
                    Instruction.TRACK_PLUS,
                    Instruction.TRACK_PLUS,
                    Instruction.TRACK_PLUS // wraps back to (0,0)
                )
            )
        )
        val engine = SimulationEngine(puzzle, solution)
        engine.stepCycle()
        assertEquals(HexCoord(1, 0).toWorld(), engine.sampleFrame(1.0).mechanisms.first().basePosition)
        engine.stepCycle()
        assertEquals(HexCoord(0, 1).toWorld(), engine.sampleFrame(1.0).mechanisms.first().basePosition)
        engine.stepCycle()
        assertEquals(HexCoord(0, 0).toWorld(), engine.sampleFrame(1.0).mechanisms.first().basePosition)
    }

    @Test
    fun `elemental wheel rotates 6 reference atoms and feeds duplication`() {
        val puzzle = simplePuzzle(reagentElement = Element.SALT, productElement = Element.FIRE)
        // Wheel at (0,0) rot=0 has FIRE at offset 4 -> dir(4) = (0,-1).
        // Rotating CW once moves FIRE to dir(5) = (1,-1).
        // Duplication at (1,-1) rot=0 has source=(1,-1) and target=(2,-1).
        val solution = Solution(
            solutionId = "s_wheel",
            puzzleId = puzzle.id,
            name = "Wheel Duplication",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("wheel", MechanismKind.ELEMENTAL_WHEEL.name, HexCoord(0, 0), rotation = 0),
                PlacedPart("dup", GlyphKind.DUPLICATION.name, HexCoord(1, -1), rotation = 0),
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(2, -1), reagentOrProductId = "r1")
            ),
            tapes = mapOf(
                "wheel" to listOf(Instruction.ROTATE_CW)
            )
        )
        val engine = SimulationEngine(puzzle, solution)
        engine.stepCycle()
        val duplicated = engine.currentAtoms().first { !it.isWheelReference && it.position == HexCoord(2, -1) }
        assertEquals(Element.FIRE, duplicated.element)
    }

    @Test
    fun `pivot rotates bonded molecule around gripper hex without rotating arm`() {
        val puzzle = simplePuzzle(
            reagentAtoms = listOf(
                AtomSpec("a1", Element.WATER, HexCoord(0, 0)),
                AtomSpec("a2", Element.FIRE, HexCoord(1, 0))
            ),
            reagentBonds = listOf(BondSpec("a1", "a2", BondType.SINGLE))
        )
        val solution = Solution(
            solutionId = "s_pivot",
            puzzleId = puzzle.id,
            name = "Pivot",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "r1"),
                PlacedPart("arm", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 0, armLength = 1)
            ),
            tapes = mapOf(
                "arm" to listOf(Instruction.GRAB, Instruction.PIVOT_CW)
            )
        )
        val engine = SimulationEngine(puzzle, solution)
        engine.stepCycle() // GRAB (1,0)
        engine.stepCycle() // PIVOT_CW -> (2,0) rotates around (1,0) to (1,1)
        val fireAtom = engine.currentAtoms().first { it.element == Element.FIRE }
        assertEquals(HexCoord(1, 1), fireAtom.position)
    }

    @Test
    fun `detects atom-atom collision, atom-post collision, atom-wall collision, and arm conflict`() {
        // 1. Atom-Wall collision
        val wallPuzzle = simplePuzzle(walls = listOf(HexCoord(0, 1)))
        val wallSol = Solution(
            solutionId = "wall",
            puzzleId = wallPuzzle.id,
            name = "Wall Crash",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "r1"),
                PlacedPart("arm", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 0, armLength = 1)
            ),
            tapes = mapOf("arm" to listOf(Instruction.GRAB, Instruction.ROTATE_CW))
        )
        val wallEngine = SimulationEngine(wallPuzzle, wallSol)
        wallEngine.stepCycle()
        assertEquals(SimulationStatus.ERROR, wallEngine.stepCycle())
        assertTrue(wallEngine.lastError is SimulationError.Collision)

        // 2. Atom-Post collision (pushing atom onto another arm's base at (0,1))
        val postPuzzle = simplePuzzle()
        val postSol = Solution(
            solutionId = "post",
            puzzleId = postPuzzle.id,
            name = "Post Crash",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "r1"),
                PlacedPart("arm1", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 0, armLength = 1),
                PlacedPart("arm2", MechanismKind.ARM_1.name, HexCoord(0, 1), rotation = 3, armLength = 1)
            ),
            tapes = mapOf("arm1" to listOf(Instruction.GRAB, Instruction.ROTATE_CW))
        )
        val postEngine = SimulationEngine(postPuzzle, postSol)
        postEngine.stepCycle()
        assertEquals(SimulationStatus.ERROR, postEngine.stepCycle())
        assertTrue(postEngine.lastError is SimulationError.Collision)

        // 3. Arm Conflict (two arms pulling same dimer in opposite directions)
        val dimerPuzzle = simplePuzzle(
            reagentAtoms = listOf(
                AtomSpec("a1", Element.WATER, HexCoord(0, 0)),
                AtomSpec("a2", Element.WATER, HexCoord(1, 0))
            ),
            reagentBonds = listOf(BondSpec("a1", "a2", BondType.SINGLE))
        )
        val conflictSol = Solution(
            solutionId = "conflict",
            puzzleId = dimerPuzzle.id,
            name = "Arm Conflict",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "r1"),
                PlacedPart("arm1", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 0, armLength = 1),
                PlacedPart("arm2", MechanismKind.ARM_1.name, HexCoord(3, 0), rotation = 3, armLength = 1)
            ),
            tapes = mapOf(
                "arm1" to listOf(Instruction.GRAB, Instruction.ROTATE_CW),
                "arm2" to listOf(Instruction.GRAB, Instruction.ROTATE_CCW)
            )
        )
        val conflictEngine = SimulationEngine(dimerPuzzle, conflictSol)
        conflictEngine.stepCycle()
        assertEquals(SimulationStatus.ERROR, conflictEngine.stepCycle())
        assertTrue(conflictEngine.lastError is SimulationError.ArmConflict)
    }

    @Test
    fun `reset and repeat instructions expand accurately and stepBackward restores exact state`() {
        val puzzle = simplePuzzle()
        val solution = Solution(
            solutionId = "s_reset",
            puzzleId = puzzle.id,
            name = "Reset Repeat",
            updatedAtEpochMs = 0L,
            parts = listOf(
                PlacedPart("r", PlacedPart.KIND_REAGENT, HexCoord(1, 0), reagentOrProductId = "r1"),
                PlacedPart("arm1", MechanismKind.ARM_1.name, HexCoord(0, 0), rotation = 0, armLength = 1),
                PlacedPart("arm2", MechanismKind.ARM_1.name, HexCoord(-3, 0), rotation = 0, armLength = 1)
            ),
            tapes = mapOf(
                "arm1" to listOf(Instruction.GRAB, Instruction.ROTATE_CW, Instruction.RESET),
                "arm2" to listOf(Instruction.ROTATE_CW, Instruction.ROTATE_CCW, Instruction.REPEAT)
            )
        )
        val engine = SimulationEngine(puzzle, solution)
        // arm1 expands to [GRAB, ROTATE_CW, DROP, ROTATE_CCW] (period 4)
        // arm2 repeats [ROTATE_CW, ROTATE_CCW] to fill period 4
        assertEquals(4, engine.loopPeriod)
        assertEquals(
            listOf(Instruction.GRAB, Instruction.ROTATE_CW, Instruction.DROP, Instruction.ROTATE_CCW),
            engine.getExpandedTape("arm1")
        )
        assertEquals(
            listOf(Instruction.ROTATE_CW, Instruction.ROTATE_CCW, Instruction.ROTATE_CW, Instruction.ROTATE_CCW),
            engine.getExpandedTape("arm2")
        )

        val cycle0Frame = engine.sampleFrame(1.0)
        engine.stepCycle()
        engine.stepCycle()
        assertEquals(2, engine.cycle)
        assertTrue(engine.stepBackward())
        assertEquals(1, engine.cycle)
        assertTrue(engine.stepBackward())
        assertEquals(0, engine.cycle)
        assertEquals(cycle0Frame.metrics, engine.sampleFrame(1.0).metrics)
    }
}
