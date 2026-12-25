package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.BondType
import com.mechpuzzle.sim.model.Element
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.SimAtom
import com.mechpuzzle.sim.model.SimBond

data class PlacedGlyph(
    val partId: String,
    val kind: GlyphKind,
    val hexes: List<HexCoord>
)

/**
 * Executes Phase 4 End-of-Cycle glyph transformations in strict order:
 * 1. Passing & Mixed glyphs (Bonding, Multi-Bonding, Triplex-Bonding, Unbonding,
 *    Calcification, Duplication, Projection)
 * 2. Drop glyphs (Purification, Animismus, Unification, Dispersion, Disposal)
 */
class GlyphProcessor {

    fun extractGlyphs(parts: List<PlacedPart>): List<PlacedGlyph> =
        parts.mapNotNull { part ->
            val kind = part.asGlyph() ?: return@mapNotNull null
            PlacedGlyph(
                partId = part.partId,
                kind = kind,
                hexes = kind.worldHexes(part.position, part.rotation)
            )
        }

    /**
     * Applies all passing/mixed glyphs first, then drop glyphs.
     * Returns the set of glyph partIds that triggered during this cycle (for UI highlight flashes).
     */
    fun processGlyphs(
        glyphs: List<PlacedGlyph>,
        atoms: MutableMap<Int, SimAtom>,
        bonds: MutableSet<SimBond>,
        heldAtomIds: Set<Int>,
        spawnAtom: (Element, HexCoord) -> SimAtom
    ): Set<String> {
        val triggered = LinkedHashSet<String>()

        fun atomAt(coord: HexCoord): SimAtom? =
            atoms.values.firstOrNull { it.position == coord }

        fun isUnheldSingleMovable(atom: SimAtom?): Boolean {
            if (atom == null || atom.isWheelReference) return false
            if (atom.id in heldAtomIds) return false
            return bonds.none { it.atomA == atom.id || it.atomB == atom.id }
        }

        fun removeAtom(atom: SimAtom) {
            atoms.remove(atom.id)
            bonds.removeAll { it.atomA == atom.id || it.atomB == atom.id }
        }

        fun addBond(a: SimAtom, b: SimAtom, type: BondType): Boolean {
            if (a.isWheelReference || b.isWheelReference) return false
            val existing = bonds.firstOrNull { it.connects(a.id, b.id) }
            if (existing != null) {
                if (type == BondType.TRIPLEX && existing.type != BondType.TRIPLEX) {
                    bonds.remove(existing)
                    bonds.add(SimBond.of(a.id, b.id, BondType.TRIPLEX))
                    return true
                }
                return false
            }
            bonds.add(SimBond.of(a.id, b.id, type))
            return true
        }

        // Pass 1: Passing & Mixed glyphs
        for (glyph in glyphs) {
            when (glyph.kind) {
                GlyphKind.BONDING -> {
                    val a = atomAt(glyph.hexes[0])
                    val b = atomAt(glyph.hexes[1])
                    if (a != null && b != null && addBond(a, b, BondType.SINGLE)) {
                        triggered.add(glyph.partId)
                    }
                }

                GlyphKind.MULTI_BONDING -> {
                    val center = atomAt(glyph.hexes[0])
                    if (center != null && !center.isWheelReference) {
                        var didBond = false
                        for (i in 1 until glyph.hexes.size) {
                            val outer = atomAt(glyph.hexes[i])
                            if (outer != null && addBond(center, outer, BondType.SINGLE)) {
                                didBond = true
                            }
                        }
                        if (didBond) triggered.add(glyph.partId)
                    }
                }

                GlyphKind.TRIPLEX_BONDING -> {
                    val present = glyph.hexes.mapNotNull { atomAt(it) }
                        .filter { !it.isWheelReference && it.element == Element.FIRE }
                    var didBond = false
                    for (i in present.indices) {
                        for (j in i + 1 until present.size) {
                            if (addBond(present[i], present[j], BondType.TRIPLEX)) {
                                didBond = true
                            }
                        }
                    }
                    if (didBond) triggered.add(glyph.partId)
                }

                GlyphKind.UNBONDING -> {
                    val a = atomAt(glyph.hexes[0])
                    val b = atomAt(glyph.hexes[1])
                    if (a != null && b != null) {
                        val removed = bonds.removeAll { it.connects(a.id, b.id) }
                        if (removed) triggered.add(glyph.partId)
                    }
                }

                GlyphKind.CALCIFICATION -> {
                    val atom = atomAt(glyph.hexes[0])
                    if (atom != null && !atom.isWheelReference && atom.element.isCardinal) {
                        atom.element = Element.SALT
                        triggered.add(glyph.partId)
                    }
                }

                GlyphKind.DUPLICATION -> {
                    // Hex A can be a movable atom OR an Elemental Wheel reference atom
                    val source = atomAt(glyph.hexes[0])
                    val target = atomAt(glyph.hexes[1])
                    if (source != null && source.element.isCardinal &&
                        target != null && !target.isWheelReference && target.element == Element.SALT
                    ) {
                        target.element = source.element
                        triggered.add(glyph.partId)
                    }
                }

                GlyphKind.PROJECTION -> {
                    // Mixed: unheld Quicksilver on hex A upgrades Metal on hex B (even if held)
                    val quicksilver = atomAt(glyph.hexes[0])
                    val metal = atomAt(glyph.hexes[1])
                    val upgraded = metal?.element?.nextMetal()
                    if (isUnheldSingleMovable(quicksilver) &&
                        quicksilver!!.element == Element.QUICKSILVER &&
                        metal != null && !metal.isWheelReference && upgraded != null
                    ) {
                        removeAtom(quicksilver)
                        metal.element = upgraded
                        triggered.add(glyph.partId)
                    }
                }

                else -> Unit // Handled in Drop pass
            }
        }

        // Pass 2: Drop glyphs (require unheld, unbonded movable atoms)
        for (glyph in glyphs) {
            when (glyph.kind) {
                GlyphKind.PURIFICATION -> {
                    val a = atomAt(glyph.hexes[0])
                    val b = atomAt(glyph.hexes[1])
                    val outHex = glyph.hexes[2]
                    if (isUnheldSingleMovable(a) &&
                        isUnheldSingleMovable(b) &&
                        a!!.element == b!!.element &&
                        a.element.nextMetal() != null &&
                        atomAt(outHex) == null
                    ) {
                        val next = a.element.nextMetal()!!
                        removeAtom(a)
                        removeAtom(b)
                        spawnAtom(next, outHex)
                        triggered.add(glyph.partId)
                    }
                }

                GlyphKind.ANIMISMUS -> {
                    val a = atomAt(glyph.hexes[0])
                    val b = atomAt(glyph.hexes[1])
                    val vitaeHex = glyph.hexes[2]
                    val morsHex = glyph.hexes[3]
                    if (isUnheldSingleMovable(a) &&
                        isUnheldSingleMovable(b) &&
                        a!!.element == Element.SALT &&
                        b!!.element == Element.SALT &&
                        atomAt(vitaeHex) == null &&
                        atomAt(morsHex) == null
                    ) {
                        removeAtom(a)
                        removeAtom(b)
                        spawnAtom(Element.VITAE, vitaeHex)
                        spawnAtom(Element.MORS, morsHex)
                        triggered.add(glyph.partId)
                    }
                }

                GlyphKind.UNIFICATION -> {
                    val centerHex = glyph.hexes[0]
                    if (atomAt(centerHex) == null) {
                        val outerAtoms = (1..4).map { atomAt(glyph.hexes[it]) }
                        if (outerAtoms.all { isUnheldSingleMovable(it) }) {
                            val elements = outerAtoms.map { it!!.element }.toSet()
                            if (elements == Element.CARDINALS) {
                                outerAtoms.forEach { removeAtom(it!!) }
                                spawnAtom(Element.QUINTESSENCE, centerHex)
                                triggered.add(glyph.partId)
                            }
                        }
                    }
                }

                GlyphKind.DISPERSION -> {
                    val centerAtom = atomAt(glyph.hexes[0])
                    val outHexes = glyph.hexes.subList(1, 5)
                    if (isUnheldSingleMovable(centerAtom) &&
                        centerAtom!!.element == Element.QUINTESSENCE &&
                        outHexes.all { atomAt(it) == null }
                    ) {
                        removeAtom(centerAtom)
                        spawnAtom(Element.AIR, outHexes[0])
                        spawnAtom(Element.FIRE, outHexes[1])
                        spawnAtom(Element.WATER, outHexes[2])
                        spawnAtom(Element.EARTH, outHexes[3])
                        triggered.add(glyph.partId)
                    }
                }

                GlyphKind.DISPOSAL -> {
                    val centerAtom = atomAt(glyph.hexes[0])
                    if (isUnheldSingleMovable(centerAtom)) {
                        removeAtom(centerAtom!!)
                        triggered.add(glyph.partId)
                    }
                }

                else -> Unit
            }
        }

        return triggered
    }
}
