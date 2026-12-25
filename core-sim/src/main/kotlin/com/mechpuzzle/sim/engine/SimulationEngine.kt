package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.hex.Vec2
import com.mechpuzzle.sim.model.BondType
import com.mechpuzzle.sim.model.Element
import com.mechpuzzle.sim.model.Instruction
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.MoleculeTemplate
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.SimAtom
import com.mechpuzzle.sim.model.SimBond
import com.mechpuzzle.sim.model.Solution
import com.mechpuzzle.sim.model.SolutionMetrics
import kotlin.math.abs

enum class SimulationStatus {
    READY,
    RUNNING,
    VICTORY,
    ERROR
}

sealed class SimulationError(val message: String, val location: HexCoord? = null, val worldLocation: Vec2? = null) {
    class ArmConflict(message: String, location: HexCoord? = null) :
        SimulationError(message, location, location?.toWorld())

    class Collision(val event: CollisionEvent) :
        SimulationError(event.reason, event.hexCoord, event.worldPosition)
}

data class RenderAtom(
    val id: Int,
    val element: Element,
    val position: Vec2,
    val isWheelReference: Boolean,
    val isHeld: Boolean
)

data class RenderBond(
    val from: Vec2,
    val to: Vec2,
    val type: BondType
)

data class RenderMechanism(
    val partId: String,
    val kind: MechanismKind,
    val basePosition: Vec2,
    val rotationRadians: Double,
    val armLength: Double,
    val isGrabbing: Boolean
)

/**
 * Snapshot of the entire board interpolated at continuous sub-cycle fraction t in [0.0, 1.0].
 * Consumed by both HexBoardCanvas (60 FPS UI) and GifExporter (offscreen loop recorder).
 */
data class RenderFrame(
    val cycle: Int,
    val subCycleT: Double,
    val status: SimulationStatus,
    val productsDelivered: Int,
    val targetProductCount: Int,
    val metrics: SolutionMetrics,
    val atoms: List<RenderAtom>,
    val bonds: List<RenderBond>,
    val mechanisms: List<RenderMechanism>,
    val triggeredGlyphIds: Set<String>,
    val error: SimulationError?
)

private data class TrackRuntime(
    val partId: String,
    val hexes: List<HexCoord>,
    val isClosedLoop: Boolean
) {
    fun indexOf(coord: HexCoord): Int = hexes.indexOf(coord)

    fun step(currentIndex: Int, delta: Int): Int {
        if (hexes.isEmpty()) return 0
        return if (isClosedLoop) {
            Math.floorMod(currentIndex + delta, hexes.size)
        } else {
            (currentIndex + delta).coerceIn(0, hexes.lastIndex)
        }
    }

    fun shortestDelta(fromIndex: Int, toIndex: Int): Int {
        if (fromIndex == toIndex || hexes.isEmpty()) return 0
        if (!isClosedLoop) return toIndex - fromIndex
        val n = hexes.size
        val forward = Math.floorMod(toIndex - fromIndex, n)
        val backward = forward - n
        return if (abs(forward) <= abs(backward)) forward else backward
    }
}

private data class MechanismRuntime(
    val partId: String,
    val kind: MechanismKind,
    val initialPosition: HexCoord,
    val initialRotation: Int,
    val initialLength: Int,
    val track: TrackRuntime?,
    val initialTrackIndex: Int,
    var position: HexCoord = initialPosition,
    var rotation: Int = initialRotation,
    var length: Int = initialLength,
    var trackIndex: Int = initialTrackIndex,
    var isGrabbing: Boolean = false,
    val heldByGripper: MutableMap<Int, Int> = LinkedHashMap(), // gripperIndex -> atomId
    val wheelAtomIds: MutableList<Int> = mutableListOf()
) {
    fun gripperHexes(): List<HexCoord> =
        kind.gripperRotationOffsets().map { offset ->
            position + HexCoord.direction(rotation + offset) * length
        }

    fun copyState(): MechanismRuntime = MechanismRuntime(
        partId = partId,
        kind = kind,
        initialPosition = initialPosition,
        initialRotation = initialRotation,
        initialLength = initialLength,
        track = track,
        initialTrackIndex = initialTrackIndex,
        position = position,
        rotation = rotation,
        length = length,
        trackIndex = trackIndex,
        isGrabbing = isGrabbing,
        heldByGripper = LinkedHashMap(heldByGripper),
        wheelAtomIds = wheelAtomIds.toMutableList()
    )
}

private data class PadRuntime(
    val partId: String,
    val position: HexCoord,
    val rotation: Int,
    val template: MoleculeTemplate
)

private data class CycleTransition(
    val cycleNumber: Int,
    val atomPaths: List<Pair<SimAtom, MotionPath>>,
    val atomBonds: List<SimBond>,
    val heldAtomIds: Set<Int>,
    val mechanismTransitions: List<MechanismTransition>,
    val triggeredGlyphIds: Set<String>,
    val error: SimulationError?
)

private data class MechanismTransition(
    val partId: String,
    val kind: MechanismKind,
    val basePath: MotionPath,
    val startRotationRad: Double,
    val endRotationRad: Double,
    val startLength: Double,
    val endLength: Double,
    val isGrabbing: Boolean
)

/**
 * Deterministic 5-phase Opus Magnum simulation engine.
 * Pure Kotlin JVM with zero Android dependencies.
 */
class SimulationEngine(
    val puzzle: PuzzleDefinition,
    val solution: Solution,
    private val collisionDetector: CollisionDetector = CollisionDetector(),
    private val glyphProcessor: GlyphProcessor = GlyphProcessor()
) {
    private val tracks: List<TrackRuntime>
    private val glyphs: List<PlacedGlyph>
    private val reagentPads: List<PadRuntime>
    private val productPads: List<PadRuntime>
    private val wallCenters: List<Vec2> = puzzle.chamberWalls.map { it.toWorld() }

    private val mechanisms: MutableList<MechanismRuntime> = mutableListOf()
    private val expandedTapes: Map<String, List<Instruction>>
    val loopPeriod: Int

    private val atoms: MutableMap<Int, SimAtom> = LinkedHashMap()
    private val bonds: MutableSet<SimBond> = LinkedHashSet()
    private var nextAtomId: Int = 1

    private val scoreCalculator = ScoreCalculator(puzzle, solution.parts)

    var cycle: Int = 0
        private set
    var productsDelivered: Int = 0
        private set
    var status: SimulationStatus = SimulationStatus.READY
        private set
    var lastError: SimulationError? = null
        private set

    private var lastTransition: CycleTransition? = null
    private val history: MutableList<EngineSnapshot> = mutableListOf()

    private data class EngineSnapshot(
        val cycle: Int,
        val productsDelivered: Int,
        val status: SimulationStatus,
        val lastError: SimulationError?,
        val nextAtomId: Int,
        val atoms: Map<Int, SimAtom>,
        val bonds: Set<SimBond>,
        val mechanisms: List<MechanismRuntime>,
        val visitedHexes: Set<HexCoord>,
        val lastTransition: CycleTransition?
    )

    init {
        tracks = solution.parts.mapNotNull { part ->
            if (part.asMechanism() != MechanismKind.TRACK) return@mapNotNull null
            val hexes = if (part.trackHexes.isNotEmpty()) part.trackHexes else listOf(part.position)
            val closed = hexes.size >= 3 && hexes.first().distanceTo(hexes.last()) == 1
            TrackRuntime(part.partId, hexes, closed)
        }
        glyphs = glyphProcessor.extractGlyphs(solution.parts)

        val reagentMap = puzzle.reagents.associateBy { it.id }
        val productMap = puzzle.products.associateBy { it.id }

        reagentPads = solution.parts.mapNotNull { part ->
            if (!part.isReagent) return@mapNotNull null
            val template = reagentMap[part.reagentOrProductId] ?: puzzle.reagents.firstOrNull()
                ?: return@mapNotNull null
            PadRuntime(part.partId, part.position, HexCoord.normalizeRotation(part.rotation), template)
        }
        productPads = solution.parts.mapNotNull { part ->
            if (!part.isProduct) return@mapNotNull null
            val template = productMap[part.reagentOrProductId] ?: puzzle.products.firstOrNull()
                ?: return@mapNotNull null
            PadRuntime(part.partId, part.position, HexCoord.normalizeRotation(part.rotation), template)
        }

        // Initialize programmable mechanisms
        for (part in solution.parts) {
            val mechKind = part.asMechanism() ?: continue
            if (!mechKind.isProgrammable) continue
            val track = tracks.firstOrNull { it.indexOf(part.position) >= 0 }
            val trackIdx = track?.indexOf(part.position) ?: 0
            val initialLength = if (mechKind == MechanismKind.ELEMENTAL_WHEEL) 1 else part.armLength.coerceIn(1, 3)
            val runtime = MechanismRuntime(
                partId = part.partId,
                kind = mechKind,
                initialPosition = part.position,
                initialRotation = HexCoord.normalizeRotation(part.rotation),
                initialLength = initialLength,
                track = track,
                initialTrackIndex = trackIdx
            )
            mechanisms.add(runtime)
        }

        // Expand RESET and REPEAT instructions across all programmable mechanisms
        val expanded = expandAllTapes(mechanisms, solution.tapes)
        expandedTapes = expanded.first
        loopPeriod = expanded.second

        // Spawn Elemental Wheel reference atoms (2 Salt, 1 Air, 1 Earth, 1 Fire, 1 Water)
        for (mech in mechanisms) {
            if (mech.kind == MechanismKind.ELEMENTAL_WHEEL) {
                WHEEL_ELEMENTS.forEachIndexed { idx, element ->
                    val pos = mech.position + HexCoord.direction(mech.rotation + idx)
                    val atom = spawnAtom(element, pos, wheelOwnerPartId = mech.partId)
                    mech.wheelAtomIds.add(atom.id)
                }
            }
        }

        // Spawn initial reagents on empty reagent pads
        spawnReagentsIfEmpty()

        // Capture Cycle 0 snapshot
        lastTransition = buildIdleTransition(cycleNumber = 0)
        saveSnapshot()
    }

    fun getExpandedTape(partId: String): List<Instruction> =
        expandedTapes[partId].orEmpty()

    fun currentMetrics(): SolutionMetrics = scoreCalculator.metricsAt(cycle)

    fun currentAtoms(): List<SimAtom> = atoms.values.map { it.copy() }

    fun currentBonds(): Set<SimBond> = bonds.toSet()

    fun canStepBackward(): Boolean = history.size > 1

    /**
     * Steps backward by 1 cycle using deterministic state snapshots (supports Step -1 and scrubbing).
     */
    fun stepBackward(): Boolean {
        if (history.size <= 1) return false
        history.removeAt(history.lastIndex)
        restoreSnapshot(history.last())
        return true
    }

    /**
     * Resets the simulation cleanly to Cycle 0.
     */
    fun reset() {
        while (history.size > 1) {
            history.removeAt(history.lastIndex)
        }
        restoreSnapshot(history.first())
    }

    /**
     * Runs up to [maxCycles] cycles or until VICTORY / ERROR.
     */
    fun runUntilComplete(maxCycles: Int = 1000): SimulationStatus {
        while (cycle < maxCycles && status != SimulationStatus.VICTORY && status != SimulationStatus.ERROR) {
            stepCycle()
        }
        return status
    }

    /**
     * Executes exactly one deterministic cycle in 5 strict phases.
     */
    fun stepCycle(): SimulationStatus {
        if (status == SimulationStatus.VICTORY || status == SimulationStatus.ERROR) {
            return status
        }
        status = SimulationStatus.RUNNING

        val tapeIndex = cycle % loopPeriod
        val instructions = mechanisms.associate { mech ->
            val tape = expandedTapes[mech.partId].orEmpty()
            mech.partId to (tape.getOrNull(tapeIndex) ?: Instruction.NOP)
        }

        // =========================================================================
        // PHASE 1: Input Phase (t = 0.0) — Reagent spawn check & Grab / Drop
        // =========================================================================
        spawnReagentsIfEmpty()

        for (mech in mechanisms) {
            if (!mech.kind.isArm) continue
            when (instructions[mech.partId]) {
                Instruction.GRAB -> {
                    mech.isGrabbing = true
                    mech.heldByGripper.clear()
                    mech.gripperHexes().forEachIndexed { gripperIdx, hex ->
                        val atom = atoms.values.firstOrNull { !it.isWheelReference && it.position == hex }
                        if (atom != null) {
                            mech.heldByGripper[gripperIdx] = atom.id
                        }
                    }
                }
                Instruction.DROP -> {
                    mech.isGrabbing = false
                    mech.heldByGripper.clear()
                }
                else -> Unit
            }
        }

        val components = computeConnectedComponents()

        // =========================================================================
        // PHASE 2: Motion Planning (t = 0.0 -> 1.0) & Arm Conflict Detection
        // =========================================================================
        data class PlannedMechanismMove(
            val mech: MechanismRuntime,
            val instruction: Instruction,
            val newPosition: HexCoord,
            val newRotation: Int,
            val newLength: Int,
            val newTrackIndex: Int,
            val basePath: MotionPath,
            val startRotRad: Double,
            val endRotRad: Double,
            val pivotDeltaSteps: Int // +1 CW, -1 CCW, 0 none
        )

        val mechMoves = LinkedHashMap<String, PlannedMechanismMove>()
        for (mech in mechanisms) {
            val instr = instructions[mech.partId] ?: Instruction.NOP
            val startPos = mech.position
            val startRot = mech.rotation
            val startLen = mech.length
            val startTrackIdx = mech.trackIndex

            var endPos = startPos
            var endRot = startRot
            var endLen = startLen
            var endTrackIdx = startTrackIdx
            var deltaRotSteps = 0
            var pivotDeltaSteps = 0

            when (instr) {
                Instruction.ROTATE_CW -> {
                    deltaRotSteps = 1
                    endRot = HexCoord.normalizeRotation(startRot + 1)
                }
                Instruction.ROTATE_CCW -> {
                    deltaRotSteps = -1
                    endRot = HexCoord.normalizeRotation(startRot - 1)
                }
                Instruction.PIVOT_CW -> {
                    if (mech.kind.isArm && mech.heldByGripper.isNotEmpty()) {
                        pivotDeltaSteps = 1
                    }
                }
                Instruction.PIVOT_CCW -> {
                    if (mech.kind.isArm && mech.heldByGripper.isNotEmpty()) {
                        pivotDeltaSteps = -1
                    }
                }
                Instruction.EXTEND -> {
                    if (mech.kind == MechanismKind.PISTON && startLen < 3) {
                        endLen = startLen + 1
                    }
                }
                Instruction.RETRACT -> {
                    if (mech.kind == MechanismKind.PISTON && startLen > 1) {
                        endLen = startLen - 1
                    }
                }
                Instruction.TRACK_PLUS -> {
                    val tr = mech.track
                    if (tr != null) {
                        endTrackIdx = tr.step(startTrackIdx, +1)
                        endPos = tr.hexes[endTrackIdx]
                    }
                }
                Instruction.TRACK_MINUS -> {
                    val tr = mech.track
                    if (tr != null) {
                        endTrackIdx = tr.step(startTrackIdx, -1)
                        endPos = tr.hexes[endTrackIdx]
                    }
                }
                else -> Unit
            }

            val basePath = if (startPos == endPos) {
                MotionPath.Stationary(startPos.toWorld())
            } else {
                MotionPath.Linear(startPos.toWorld(), endPos.toWorld())
            }
            val startRad = startRot * HexCoord.SIXTY_DEG_RAD
            val endRad = startRad + deltaRotSteps * HexCoord.SIXTY_DEG_RAD

            mechMoves[mech.partId] = PlannedMechanismMove(
                mech = mech,
                instruction = instr,
                newPosition = endPos,
                newRotation = endRot,
                newLength = endLen,
                newTrackIndex = endTrackIdx,
                basePath = basePath,
                startRotRad = startRad,
                endRotRad = endRad,
                pivotDeltaSteps = pivotDeltaSteps
            )
        }

        // Compute atom target hexes and continuous MotionPaths, detecting Arm Conflicts
        val atomPaths = LinkedHashMap<Int, MotionPath>()
        val atomTargets = LinkedHashMap<Int, HexCoord>()

        // 2a. Elemental wheel reference atoms
        for (mech in mechanisms) {
            if (mech.kind != MechanismKind.ELEMENTAL_WHEEL) continue
            val move = mechMoves.getValue(mech.partId)
            val rotDeltaSteps = when (move.instruction) {
                Instruction.ROTATE_CW -> 1
                Instruction.ROTATE_CCW -> -1
                else -> 0
            }
            val pivotWorld = mech.position.toWorld()
            for (atomId in mech.wheelAtomIds) {
                val atom = atoms[atomId] ?: continue
                if (rotDeltaSteps != 0) {
                    val target = atom.position.rotateAround(mech.position, rotDeltaSteps)
                    atomTargets[atomId] = target
                    atomPaths[atomId] = MotionPath.Arc(
                        start = atom.position.toWorld(),
                        pivot = pivotWorld,
                        deltaRadians = rotDeltaSteps * HexCoord.SIXTY_DEG_RAD
                    )
                } else {
                    atomTargets[atomId] = atom.position
                    atomPaths[atomId] = MotionPath.Stationary(atom.position.toWorld())
                }
            }
        }

        // 2b. Movable molecule components
        for (component in components) {
            // Find every (mechanism, gripperIndex, heldAtomId) gripping an atom in this component
            val holders = mutableListOf<Triple<MechanismRuntime, Int, Int>>()
            for (mech in mechanisms) {
                if (!mech.kind.isArm) continue
                for ((gIdx, atomId) in mech.heldByGripper) {
                    if (atomId in component) {
                        holders.add(Triple(mech, gIdx, atomId))
                    }
                }
            }

            if (holders.isEmpty()) {
                for (atomId in component) {
                    val atom = atoms.getValue(atomId)
                    atomTargets[atomId] = atom.position
                    atomPaths[atomId] = MotionPath.Stationary(atom.position.toWorld())
                }
                continue
            }

            // Build candidate transform for each holder and verify all holders agree
            fun computeComponentTransform(
                mech: MechanismRuntime,
                gripperIdx: Int
            ): Pair<Map<Int, HexCoord>, Map<Int, MotionPath>> {
                val move = mechMoves.getValue(mech.partId)
                val targets = LinkedHashMap<Int, HexCoord>()
                val paths = LinkedHashMap<Int, MotionPath>()

                when {
                    move.newPosition != mech.position -> {
                        val deltaHex = move.newPosition - mech.position
                        for (atomId in component) {
                            val a = atoms.getValue(atomId)
                            val target = a.position + deltaHex
                            targets[atomId] = target
                            paths[atomId] = MotionPath.Linear(a.position.toWorld(), target.toWorld())
                        }
                    }
                    move.newLength != mech.length -> {
                        val dir = HexCoord.direction(mech.rotation + mech.kind.gripperRotationOffsets()[gripperIdx])
                        val deltaHex = dir * (move.newLength - mech.length)
                        for (atomId in component) {
                            val a = atoms.getValue(atomId)
                            val target = a.position + deltaHex
                            targets[atomId] = target
                            paths[atomId] = MotionPath.Linear(a.position.toWorld(), target.toWorld())
                        }
                    }
                    move.newRotation != mech.rotation -> {
                        val rotSteps = if (move.instruction == Instruction.ROTATE_CW) 1 else -1
                        val pivotWorld = mech.position.toWorld()
                        for (atomId in component) {
                            val a = atoms.getValue(atomId)
                            val target = a.position.rotateAround(mech.position, rotSteps)
                            targets[atomId] = target
                            paths[atomId] = MotionPath.Arc(
                                start = a.position.toWorld(),
                                pivot = pivotWorld,
                                deltaRadians = rotSteps * HexCoord.SIXTY_DEG_RAD
                            )
                        }
                    }
                    move.pivotDeltaSteps != 0 -> {
                        val pivotHex = mech.gripperHexes()[gripperIdx]
                        val pivotWorld = pivotHex.toWorld()
                        for (atomId in component) {
                            val a = atoms.getValue(atomId)
                            val target = a.position.rotateAround(pivotHex, move.pivotDeltaSteps)
                            targets[atomId] = target
                            paths[atomId] = MotionPath.Arc(
                                start = a.position.toWorld(),
                                pivot = pivotWorld,
                                deltaRadians = move.pivotDeltaSteps * HexCoord.SIXTY_DEG_RAD
                            )
                        }
                    }
                    else -> {
                        for (atomId in component) {
                            val a = atoms.getValue(atomId)
                            targets[atomId] = a.position
                            paths[atomId] = MotionPath.Stationary(a.position.toWorld())
                        }
                    }
                }
                return targets to paths
            }

            val (primaryTargets, primaryPaths) = computeComponentTransform(holders[0].first, holders[0].second)
            for (hIdx in 1 until holders.size) {
                val (otherTargets, otherPaths) = computeComponentTransform(holders[hIdx].first, holders[hIdx].second)
                for (atomId in component) {
                    val t1 = primaryTargets.getValue(atomId)
                    val t2 = otherTargets.getValue(atomId)
                    val mid1 = primaryPaths.getValue(atomId).positionAt(0.5)
                    val mid2 = otherPaths.getValue(atomId).positionAt(0.5)
                    if (t1 != t2 || mid1.distanceSquaredTo(mid2) > 1e-6) {
                        val conflictAtom = atoms.getValue(atomId)
                        val err = SimulationError.ArmConflict(
                            message = "Arm conflict on molecule containing atom #${conflictAtom.id}",
                            location = conflictAtom.position
                        )
                        return haltWithError(err, atomPaths, mechMoves.values.map {
                            MechanismTransition(
                                partId = it.mech.partId,
                                kind = it.mech.kind,
                                basePath = it.basePath,
                                startRotationRad = it.startRotRad,
                                endRotationRad = it.endRotRad,
                                startLength = it.mech.length.toDouble(),
                                endLength = it.newLength.toDouble(),
                                isGrabbing = it.mech.isGrabbing
                            )
                        })
                    }
                }
            }

            atomTargets.putAll(primaryTargets)
            atomPaths.putAll(primaryPaths)
        }

        // =========================================================================
        // PHASE 3: Swept Collision Detection (8 sub-steps t in (0.0, 1.0])
        // =========================================================================
        val movingAtomBodies = atoms.values.map { atom ->
            MovingAtomBody(
                atomId = atom.id,
                isWheelReference = atom.isWheelReference,
                path = atomPaths[atom.id] ?: MotionPath.Stationary(atom.position.toWorld())
            )
        }
        val movingPostBodies = mechMoves.values.map { move ->
            MovingPostBody(
                partId = move.mech.partId,
                path = move.basePath
            )
        }
        val mechTransitions = mechMoves.values.map { move ->
            MechanismTransition(
                partId = move.mech.partId,
                kind = move.mech.kind,
                basePath = move.basePath,
                startRotationRad = move.startRotRad,
                endRotationRad = move.endRotRad,
                startLength = move.mech.length.toDouble(),
                endLength = move.newLength.toDouble(),
                isGrabbing = move.mech.isGrabbing
            )
        }

        val collision = collisionDetector.detectCollision(movingAtomBodies, movingPostBodies, wallCenters)
        if (collision != null) {
            return haltWithError(SimulationError.Collision(collision), atomPaths, mechTransitions)
        }

        // =========================================================================
        // PHASE 4: End-of-Cycle Resolution (t = 1.0)
        // =========================================================================
        val transitionAtomsBeforeSnap = atoms.values.map { atom ->
            atom.copy() to (atomPaths[atom.id] ?: MotionPath.Stationary(atom.position.toWorld()))
        }
        val transitionBondsBeforeGlyphs = bonds.toList()

        // Snap mechanisms to end-of-cycle discrete integer coordinates
        for (move in mechMoves.values) {
            move.mech.position = move.newPosition
            move.mech.rotation = move.newRotation
            move.mech.length = move.newLength
            move.mech.trackIndex = move.newTrackIndex
            scoreCalculator.recordHex(move.newPosition)
        }

        // Snap atoms to end-of-cycle discrete integer coordinates
        for ((atomId, targetHex) in atomTargets) {
            val atom = atoms[atomId] ?: continue
            atom.position = targetHex
            scoreCalculator.recordHex(targetHex)
        }

        // Determine currently held atoms (directly gripped by any arm)
        val heldAtomIds = mechanisms.flatMapTo(LinkedHashSet()) { it.heldByGripper.values }

        // Execute Passing glyphs, then Drop glyphs
        val triggeredGlyphs = glyphProcessor.processGlyphs(
            glyphs = glyphs,
            atoms = atoms,
            bonds = bonds,
            heldAtomIds = heldAtomIds,
            spawnAtom = { element, coord ->
                scoreCalculator.recordHex(coord)
                spawnAtom(element, coord, wheelOwnerPartId = null)
            }
        )

        // =========================================================================
        // PHASE 5: Product Check & Scoring
        // =========================================================================
        cycle += 1
        checkProductDelivery(heldAtomIds)

        if (productsDelivered >= puzzle.targetProductCount) {
            status = SimulationStatus.VICTORY
        }

        lastTransition = CycleTransition(
            cycleNumber = cycle,
            atomPaths = transitionAtomsBeforeSnap,
            atomBonds = transitionBondsBeforeGlyphs,
            heldAtomIds = heldAtomIds,
            mechanismTransitions = mechTransitions,
            triggeredGlyphIds = triggeredGlyphs,
            error = null
        )
        saveSnapshot()
        return status
    }

    /**
     * Samples the visual board state at continuous sub-cycle fraction t in [0.0, 1.0].
     * At t == 1.0 (or READY), reflects the snapped post-glyph / post-product state.
     */
    fun sampleFrame(subCycleT: Double): RenderFrame {
        val t = subCycleT.coerceIn(0.0, 1.0)
        val transition = lastTransition

        // At t >= 1.0 or when no motion occurred, show exact current discrete board state
        if (transition == null || (t >= 0.999 && lastError == null)) {
            val heldIds = mechanisms.flatMapTo(LinkedHashSet()) { it.heldByGripper.values }
            val renderAtoms = atoms.values.map { atom ->
                RenderAtom(
                    id = atom.id,
                    element = atom.element,
                    position = atom.position.toWorld(),
                    isWheelReference = atom.isWheelReference,
                    isHeld = atom.id in heldIds
                )
            }
            val atomPosById = renderAtoms.associate { it.id to it.position }
            val renderBonds = bonds.mapNotNull { bond ->
                val a = atomPosById[bond.atomA] ?: return@mapNotNull null
                val b = atomPosById[bond.atomB] ?: return@mapNotNull null
                RenderBond(a, b, bond.type)
            }
            val renderMechs = mechanisms.map { mech ->
                RenderMechanism(
                    partId = mech.partId,
                    kind = mech.kind,
                    basePosition = mech.position.toWorld(),
                    rotationRadians = mech.rotation * HexCoord.SIXTY_DEG_RAD,
                    armLength = mech.length.toDouble(),
                    isGrabbing = mech.isGrabbing
                )
            }
            return RenderFrame(
                cycle = cycle,
                subCycleT = t,
                status = status,
                productsDelivered = productsDelivered,
                targetProductCount = puzzle.targetProductCount,
                metrics = currentMetrics(),
                atoms = renderAtoms,
                bonds = renderBonds,
                mechanisms = renderMechs,
                triggeredGlyphIds = transition?.triggeredGlyphIds.orEmpty(),
                error = lastError
            )
        }

        val effectiveT = if (lastError is SimulationError.Collision) {
            minOf(t, (lastError as SimulationError.Collision).event.subStepT)
        } else {
            t
        }

        val renderAtoms = transition.atomPaths.map { (atom, path) ->
            RenderAtom(
                id = atom.id,
                element = atom.element,
                position = path.positionAt(effectiveT),
                isWheelReference = atom.isWheelReference,
                isHeld = atom.id in transition.heldAtomIds
            )
        }
        val atomPosById = renderAtoms.associate { it.id to it.position }
        val renderBonds = transition.atomBonds.mapNotNull { bond ->
            val a = atomPosById[bond.atomA] ?: return@mapNotNull null
            val b = atomPosById[bond.atomB] ?: return@mapNotNull null
            RenderBond(a, b, bond.type)
        }
        val renderMechs = transition.mechanismTransitions.map { mt ->
            RenderMechanism(
                partId = mt.partId,
                kind = mt.kind,
                basePosition = mt.basePath.positionAt(effectiveT),
                rotationRadians = mt.startRotationRad + (mt.endRotationRad - mt.startRotationRad) * effectiveT,
                armLength = mt.startLength + (mt.endLength - mt.startLength) * effectiveT,
                isGrabbing = mt.isGrabbing
            )
        }

        return RenderFrame(
            cycle = cycle,
            subCycleT = effectiveT,
            status = status,
            productsDelivered = productsDelivered,
            targetProductCount = puzzle.targetProductCount,
            metrics = currentMetrics(),
            atoms = renderAtoms,
            bonds = renderBonds,
            mechanisms = renderMechs,
            triggeredGlyphIds = if (effectiveT >= 0.85) transition.triggeredGlyphIds else emptySet(),
            error = lastError
        )
    }

    private fun haltWithError(
        error: SimulationError,
        atomPaths: Map<Int, MotionPath>,
        mechTransitions: List<MechanismTransition>
    ): SimulationStatus {
        status = SimulationStatus.ERROR
        lastError = error
        val heldIds = mechanisms.flatMapTo(LinkedHashSet()) { it.heldByGripper.values }
        lastTransition = CycleTransition(
            cycleNumber = cycle + 1,
            atomPaths = atoms.values.map { it.copy() to (atomPaths[it.id] ?: MotionPath.Stationary(it.position.toWorld())) },
            atomBonds = bonds.toList(),
            heldAtomIds = heldIds,
            mechanismTransitions = mechTransitions,
            triggeredGlyphIds = emptySet(),
            error = error
        )
        saveSnapshot()
        return status
    }

    private fun spawnAtom(element: Element, coord: HexCoord, wheelOwnerPartId: String?): SimAtom {
        val atom = SimAtom(
            id = nextAtomId++,
            element = element,
            position = coord,
            wheelOwnerPartId = wheelOwnerPartId
        )
        atoms[atom.id] = atom
        scoreCalculator.recordHex(coord)
        return atom
    }

    private fun spawnReagentsIfEmpty() {
        for (pad in reagentPads) {
            val targetCoords = pad.template.atoms.map { spec ->
                spec to (pad.position + spec.offset.rotateCw(pad.rotation))
            }
            val occupied = targetCoords.any { (_, hex) ->
                atoms.values.any { it.position == hex }
            }
            if (occupied) continue

            val spawnedBySpecId = LinkedHashMap<String, SimAtom>()
            for ((spec, hex) in targetCoords) {
                spawnedBySpecId[spec.id] = spawnAtom(spec.element, hex, wheelOwnerPartId = null)
            }
            for (bondSpec in pad.template.bonds) {
                val a = spawnedBySpecId[bondSpec.fromAtomId] ?: continue
                val b = spawnedBySpecId[bondSpec.toAtomId] ?: continue
                bonds.add(SimBond.of(a.id, b.id, bondSpec.type))
            }
        }
    }

    private fun checkProductDelivery(heldAtomIds: Set<Int>) {
        for (pad in productPads) {
            val expectedBySpecId = LinkedHashMap<String, Pair<Element, HexCoord>>()
            for (spec in pad.template.atoms) {
                expectedBySpecId[spec.id] = spec.element to (pad.position + spec.offset.rotateCw(pad.rotation))
            }

            // Locate matching unheld movable atom for every AtomSpec on the pad
            val matchedBySpecId = LinkedHashMap<String, SimAtom>()
            var allMatched = true
            for ((specId, pair) in expectedBySpecId) {
                val (expectedElement, expectedHex) = pair
                val atom = atoms.values.firstOrNull {
                    !it.isWheelReference && it.position == expectedHex && it.element == expectedElement
                }
                if (atom == null || atom.id in heldAtomIds) {
                    allMatched = false
                    break
                }
                matchedBySpecId[specId] = atom
            }
            if (!allMatched) continue

            val matchedIds = matchedBySpecId.values.map { it.id }.toSet()

            // Verify no external bonds attach this product to any outside atom
            val hasExternalBond = bonds.any { bond ->
                val aIn = bond.atomA in matchedIds
                val bIn = bond.atomB in matchedIds
                aIn != bIn
            }
            if (hasExternalBond) continue

            // Verify exact internal bond graph (same pairs and BondTypes)
            val actualInternalBonds = bonds.filter { it.atomA in matchedIds && it.atomB in matchedIds }.toSet()
            val expectedInternalBonds = pad.template.bonds.mapNotNull { spec ->
                val a = matchedBySpecId[spec.fromAtomId] ?: return@mapNotNull null
                val b = matchedBySpecId[spec.toAtomId] ?: return@mapNotNull null
                SimBond.of(a.id, b.id, spec.type)
            }.toSet()

            if (actualInternalBonds != expectedInternalBonds) continue

            // Exact match! Consume product molecule and increment delivered count
            for (atomId in matchedIds) {
                atoms.remove(atomId)
            }
            bonds.removeAll { it.atomA in matchedIds || it.atomB in matchedIds }
            productsDelivered += 1
        }
    }

    private fun computeConnectedComponents(): List<Set<Int>> {
        val visited = HashSet<Int>()
        val result = mutableListOf<Set<Int>>()

        val adjacency = HashMap<Int, MutableList<Int>>()
        for (bond in bonds) {
            adjacency.getOrPut(bond.atomA) { mutableListOf() }.add(bond.atomB)
            adjacency.getOrPut(bond.atomB) { mutableListOf() }.add(bond.atomA)
        }

        for (atom in atoms.values) {
            if (atom.isWheelReference || atom.id in visited) continue
            val comp = LinkedHashSet<Int>()
            val queue = ArrayDeque<Int>()
            queue.add(atom.id)
            visited.add(atom.id)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                comp.add(curr)
                for (next in adjacency[curr].orEmpty()) {
                    val nextAtom = atoms[next]
                    if (nextAtom != null && !nextAtom.isWheelReference && next !in visited) {
                        visited.add(next)
                        queue.add(next)
                    }
                }
            }
            result.add(comp)
        }
        return result
    }

    private fun buildIdleTransition(cycleNumber: Int): CycleTransition {
        val heldIds = mechanisms.flatMapTo(LinkedHashSet()) { it.heldByGripper.values }
        return CycleTransition(
            cycleNumber = cycleNumber,
            atomPaths = atoms.values.map { it.copy() to MotionPath.Stationary(it.position.toWorld()) },
            atomBonds = bonds.toList(),
            heldAtomIds = heldIds,
            mechanismTransitions = mechanisms.map { mech ->
                MechanismTransition(
                    partId = mech.partId,
                    kind = mech.kind,
                    basePath = MotionPath.Stationary(mech.position.toWorld()),
                    startRotationRad = mech.rotation * HexCoord.SIXTY_DEG_RAD,
                    endRotationRad = mech.rotation * HexCoord.SIXTY_DEG_RAD,
                    startLength = mech.length.toDouble(),
                    endLength = mech.length.toDouble(),
                    isGrabbing = mech.isGrabbing
                )
            },
            triggeredGlyphIds = emptySet(),
            error = lastError
        )
    }

    private fun saveSnapshot() {
        history.add(
            EngineSnapshot(
                cycle = cycle,
                productsDelivered = productsDelivered,
                status = status,
                lastError = lastError,
                nextAtomId = nextAtomId,
                atoms = atoms.mapValues { (_, v) -> v.copy() },
                bonds = bonds.toSet(),
                mechanisms = mechanisms.map { it.copyState() },
                visitedHexes = scoreCalculator.visitedHexSnapshot(),
                lastTransition = lastTransition
            )
        )
    }

    private fun restoreSnapshot(snapshot: EngineSnapshot) {
        cycle = snapshot.cycle
        productsDelivered = snapshot.productsDelivered
        status = snapshot.status
        lastError = snapshot.lastError
        nextAtomId = snapshot.nextAtomId
        atoms.clear()
        snapshot.atoms.forEach { (k, v) -> atoms[k] = v.copy() }
        bonds.clear()
        bonds.addAll(snapshot.bonds)
        mechanisms.clear()
        mechanisms.addAll(snapshot.mechanisms.map { it.copyState() })
        scoreCalculator.restoreVisitedHexes(snapshot.visitedHexes)
        lastTransition = snapshot.lastTransition
    }

    companion object {
        /** Reference atoms mounted on an Elemental Wheel at rotation offsets 0..5. */
        val WHEEL_ELEMENTS: List<Element> = listOf(
            Element.SALT,
            Element.AIR,
            Element.EARTH,
            Element.SALT,
            Element.FIRE,
            Element.WATER
        )

        /**
         * Expands RESET and REPEAT meta-instructions for all programmable mechanisms
         * and computes the global loop period T.
         */
        private fun expandAllTapes(
            mechanisms: List<MechanismRuntime>,
            rawTapes: Map<String, List<Instruction>>
        ): Pair<Map<String, List<Instruction>>, Int> {
            // Pass 1: Expand RESET instructions cleanly while tracking virtual arm state
            val resetExpanded = LinkedHashMap<String, List<Instruction>>()
            val repeatPositions = LinkedHashMap<String, Int>()
            val repeatBlocks = LinkedHashMap<String, List<Instruction>>()

            for (mech in mechanisms) {
                val raw = rawTapes[mech.partId].orEmpty()
                val out = mutableListOf<Instruction>()
                var grabbing = false
                var rot = mech.initialRotation
                var len = mech.initialLength
                var trackIdx = mech.initialTrackIndex
                var firstRepeatIdx: Int? = null

                for (instr in raw) {
                    when (instr) {
                        Instruction.RESET -> {
                            if (grabbing) {
                                out.add(Instruction.DROP)
                                grabbing = false
                            }
                            while (len > mech.initialLength) {
                                out.add(Instruction.RETRACT)
                                len -= 1
                            }
                            while (len < mech.initialLength) {
                                out.add(Instruction.EXTEND)
                                len += 1
                            }
                            val rotDiff = shortestRotationSteps(rot, mech.initialRotation)
                            repeat(abs(rotDiff)) {
                                if (rotDiff > 0) {
                                    out.add(Instruction.ROTATE_CW)
                                    rot = HexCoord.normalizeRotation(rot + 1)
                                } else {
                                    out.add(Instruction.ROTATE_CCW)
                                    rot = HexCoord.normalizeRotation(rot - 1)
                                }
                            }
                            val tr = mech.track
                            if (tr != null) {
                                val trackDiff = tr.shortestDelta(trackIdx, mech.initialTrackIndex)
                                repeat(abs(trackDiff)) {
                                    if (trackDiff > 0) {
                                        out.add(Instruction.TRACK_PLUS)
                                        trackIdx = tr.step(trackIdx, +1)
                                    } else {
                                        out.add(Instruction.TRACK_MINUS)
                                        trackIdx = tr.step(trackIdx, -1)
                                    }
                                }
                            }
                        }

                        Instruction.REPEAT -> {
                            if (firstRepeatIdx == null) {
                                firstRepeatIdx = out.size
                                val firstNonNop = out.indexOfFirst { it != Instruction.NOP }.coerceAtLeast(0)
                                val block = if (out.isNotEmpty()) out.subList(firstNonNop, out.size).toList() else listOf(Instruction.NOP)
                                repeatPositions[mech.partId] = firstRepeatIdx
                                repeatBlocks[mech.partId] = block
                            }
                            break
                        }

                        else -> {
                            out.add(instr)
                            when (instr) {
                                Instruction.GRAB -> grabbing = true
                                Instruction.DROP -> grabbing = false
                                Instruction.ROTATE_CW -> rot = HexCoord.normalizeRotation(rot + 1)
                                Instruction.ROTATE_CCW -> rot = HexCoord.normalizeRotation(rot - 1)
                                Instruction.EXTEND -> if (mech.kind == MechanismKind.PISTON && len < 3) len += 1
                                Instruction.RETRACT -> if (mech.kind == MechanismKind.PISTON && len > 1) len -= 1
                                Instruction.TRACK_PLUS -> mech.track?.let { trackIdx = it.step(trackIdx, +1) }
                                Instruction.TRACK_MINUS -> mech.track?.let { trackIdx = it.step(trackIdx, -1) }
                                else -> Unit
                            }
                        }
                    }
                }
                resetExpanded[mech.partId] = out
            }

            // Compute global loop period T across all mechanisms
            var globalPeriod = 1
            for ((partId, tape) in resetExpanded) {
                val repeatIdx = repeatPositions[partId]
                val minLen = if (repeatIdx != null) {
                    val block = repeatBlocks.getValue(partId)
                    // If no other arm is longer, ensure REPEAT expands at least once
                    if (resetExpanded.values.all { it.size <= repeatIdx }) {
                        repeatIdx + block.size
                    } else {
                        tape.size
                    }
                } else {
                    tape.size
                }
                if (minLen > globalPeriod) globalPeriod = minLen
            }

            // Pass 2: Materialize REPEAT up to globalPeriod and pad trailing NOPs to period T
            val finalTapes = LinkedHashMap<String, List<Instruction>>()
            for (mech in mechanisms) {
                val base = resetExpanded[mech.partId].orEmpty().toMutableList()
                val repeatIdx = repeatPositions[mech.partId]
                if (repeatIdx != null) {
                    val block = repeatBlocks.getValue(mech.partId)
                    var offset = 0
                    while (base.size < globalPeriod) {
                        base.add(block[offset % block.size])
                        offset++
                    }
                } else {
                    while (base.size < globalPeriod) {
                        base.add(Instruction.NOP)
                    }
                }
                finalTapes[mech.partId] = base
            }
            return finalTapes to globalPeriod
        }

        private fun shortestRotationSteps(from: Int, to: Int): Int {
            val f = HexCoord.normalizeRotation(from)
            val t = HexCoord.normalizeRotation(to)
            val cw = Math.floorMod(t - f, 6)
            return if (cw <= 3) cw else cw - 6
        }
    }
}
