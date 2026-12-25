package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.MechanismKind
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.SolutionMetrics

/**
 * Computes Cost, Cycles, and Area optimization metrics matching Opus Magnum rules:
 * - Cost: sum of all placed mechanisms, track hexes (5 G/hex), and glyphs (reagents & products are free).
 * - Cycles: total cycles elapsed when the target number of products are delivered.
 * - Area: total unique hex coordinates occupied at any point during the run by any
 *   mechanism base, track hex, glyph hex, reagent hex, output hex, elemental wheel atom, or moving atom.
 */
class ScoreCalculator(
    puzzle: PuzzleDefinition,
    parts: List<PlacedPart>
) {
    val totalCost: Int = calculateCost(parts)
    private val visitedHexes: MutableSet<HexCoord> = LinkedHashSet()

    init {
        val reagentMap = puzzle.reagents.associateBy { it.id }
        val productMap = puzzle.products.associateBy { it.id }

        for (part in parts) {
            val mech = part.asMechanism()
            val glyph = part.asGlyph()
            when {
                mech == MechanismKind.TRACK -> {
                    val hexes = if (part.trackHexes.isNotEmpty()) part.trackHexes else listOf(part.position)
                    visitedHexes.addAll(hexes)
                }
                mech == MechanismKind.ELEMENTAL_WHEEL -> {
                    visitedHexes.add(part.position)
                    visitedHexes.addAll(part.position.neighbors())
                }
                mech != null -> {
                    visitedHexes.add(part.position)
                }
                glyph != null -> {
                    visitedHexes.addAll(glyph.worldHexes(part.position, part.rotation))
                }
                part.isReagent -> {
                    val template = reagentMap[part.reagentOrProductId]
                    if (template != null) {
                        for (atom in template.atoms) {
                            visitedHexes.add(part.position + atom.offset.rotateCw(part.rotation))
                        }
                    } else {
                        visitedHexes.add(part.position)
                    }
                }
                part.isProduct -> {
                    val template = productMap[part.reagentOrProductId]
                    if (template != null) {
                        for (atom in template.atoms) {
                            visitedHexes.add(part.position + atom.offset.rotateCw(part.rotation))
                        }
                    } else {
                        visitedHexes.add(part.position)
                    }
                }
            }
        }
    }

    fun recordHex(coord: HexCoord) {
        visitedHexes.add(coord)
    }

    fun recordHexes(coords: Iterable<HexCoord>) {
        visitedHexes.addAll(coords)
    }

    val currentArea: Int
        get() = maxOf(1, visitedHexes.size)

    fun visitedHexSnapshot(): Set<HexCoord> = visitedHexes.toSet()

    fun restoreVisitedHexes(snapshot: Set<HexCoord>) {
        visitedHexes.clear()
        visitedHexes.addAll(snapshot)
    }

    fun metricsAt(cycles: Int): SolutionMetrics = SolutionMetrics(
        cost = totalCost,
        cycles = cycles,
        area = currentArea
    )

    companion object {
        fun calculateCost(parts: List<PlacedPart>): Int {
            var cost = 0
            for (part in parts) {
                val mech = part.asMechanism()
                val glyph = part.asGlyph()
                cost += when {
                    mech == MechanismKind.TRACK -> {
                        val count = if (part.trackHexes.isNotEmpty()) part.trackHexes.size else 1
                        count * MechanismKind.TRACK.cost
                    }
                    mech != null -> mech.cost
                    glyph != null -> glyph.cost
                    else -> 0 // Reagents and product outputs are free
                }
            }
            return cost
        }
    }
}
