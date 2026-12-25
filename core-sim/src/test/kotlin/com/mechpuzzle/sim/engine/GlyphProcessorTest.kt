package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.model.BondType
import com.mechpuzzle.sim.model.Element
import com.mechpuzzle.sim.model.GlyphKind
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.SimAtom
import com.mechpuzzle.sim.model.SimBond
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GlyphProcessorTest {

    private val processor = GlyphProcessor()

    private fun runSingleGlyph(
        kind: GlyphKind,
        initialAtoms: List<SimAtom>,
        initialBonds: MutableSet<SimBond> = LinkedHashSet(),
        heldAtomIds: Set<Int> = emptySet(),
        rotation: Int = 0
    ): Pair<MutableMap<Int, SimAtom>, MutableSet<SimBond>> {
        val atoms = initialAtoms.associateByTo(LinkedHashMap()) { it.id }
        var nextId = (atoms.keys.maxOrNull() ?: 0) + 1
        val glyphs = processor.extractGlyphs(
            listOf(PlacedPart("g1", kind.name, HexCoord(0, 0), rotation = rotation))
        )
        processor.processGlyphs(
            glyphs = glyphs,
            atoms = atoms,
            bonds = initialBonds,
            heldAtomIds = heldAtomIds,
            spawnAtom = { el, coord ->
                val spawned = SimAtom(nextId++, el, coord)
                atoms[spawned.id] = spawned
                spawned
            }
        )
        return atoms to initialBonds
    }

    @Test
    fun `bonding glyph bonds two atoms even when held (passing)`() {
        val a1 = SimAtom(1, Element.WATER, HexCoord(0, 0))
        val a2 = SimAtom(2, Element.WATER, HexCoord(1, 0))
        val (_, bonds) = runSingleGlyph(GlyphKind.BONDING, listOf(a1, a2), heldAtomIds = setOf(1, 2))
        assertEquals(setOf(SimBond.of(1, 2, BondType.SINGLE)), bonds)
    }

    @Test
    fun `multi-bonding glyph bonds center atom to all 3 surrounding hexes`() {
        val atoms = listOf(
            SimAtom(1, Element.SALT, HexCoord(0, 0)),
            SimAtom(2, Element.AIR, HexCoord(1, 0)),
            SimAtom(3, Element.FIRE, HexCoord(-1, 1)),
            SimAtom(4, Element.WATER, HexCoord(0, -1))
        )
        val (_, bonds) = runSingleGlyph(GlyphKind.MULTI_BONDING, atoms)
        assertEquals(3, bonds.size)
        assertTrue(SimBond.of(1, 2, BondType.SINGLE) in bonds)
        assertTrue(SimBond.of(1, 3, BondType.SINGLE) in bonds)
        assertTrue(SimBond.of(1, 4, BondType.SINGLE) in bonds)
    }

    @Test
    fun `triplex-bonding creates triple bonds exclusively between Fire atoms`() {
        val atoms = listOf(
            SimAtom(1, Element.FIRE, HexCoord(0, 0)),
            SimAtom(2, Element.FIRE, HexCoord(1, 0)),
            SimAtom(3, Element.WATER, HexCoord(0, 1))
        )
        val (_, bonds) = runSingleGlyph(GlyphKind.TRIPLEX_BONDING, atoms)
        assertEquals(setOf(SimBond.of(1, 2, BondType.TRIPLEX)), bonds)
    }

    @Test
    fun `unbonding destroys single and triplex bonds`() {
        val a1 = SimAtom(1, Element.FIRE, HexCoord(0, 0))
        val a2 = SimAtom(2, Element.FIRE, HexCoord(1, 0))
        val (_, bonds) = runSingleGlyph(
            GlyphKind.UNBONDING,
            listOf(a1, a2),
            initialBonds = linkedSetOf(SimBond.of(1, 2, BondType.TRIPLEX))
        )
        assertTrue(bonds.isEmpty())
    }

    @Test
    fun `calcification converts cardinal elements to Salt even while held`() {
        for (cardinal in Element.CARDINALS) {
            val atom = SimAtom(1, cardinal, HexCoord(0, 0))
            val (atoms, _) = runSingleGlyph(GlyphKind.CALCIFICATION, listOf(atom), heldAtomIds = setOf(1))
            assertEquals(Element.SALT, atoms[1]?.element)
        }
    }

    @Test
    fun `duplication copies cardinal element (including wheel reference) onto Salt`() {
        val wheelFire = SimAtom(1, Element.FIRE, HexCoord(0, 0), wheelOwnerPartId = "wheel1")
        val targetSalt = SimAtom(2, Element.SALT, HexCoord(1, 0))
        val (atoms, _) = runSingleGlyph(GlyphKind.DUPLICATION, listOf(wheelFire, targetSalt), heldAtomIds = setOf(2))
        assertEquals(Element.FIRE, atoms[2]?.element)
    }

    @Test
    fun `projection consumes unheld Quicksilver to upgrade Metal even if Metal is held`() {
        val qs = SimAtom(1, Element.QUICKSILVER, HexCoord(0, 0))
        val lead = SimAtom(2, Element.LEAD, HexCoord(1, 0))
        val (atoms, _) = runSingleGlyph(GlyphKind.PROJECTION, listOf(qs, lead), heldAtomIds = setOf(2))
        assertNull(atoms[1])
        assertEquals(Element.TIN, atoms[2]?.element)
    }

    @Test
    fun `projection does not fire if Quicksilver is held`() {
        val qs = SimAtom(1, Element.QUICKSILVER, HexCoord(0, 0))
        val lead = SimAtom(2, Element.LEAD, HexCoord(1, 0))
        val (atoms, _) = runSingleGlyph(GlyphKind.PROJECTION, listOf(qs, lead), heldAtomIds = setOf(1))
        assertEquals(Element.QUICKSILVER, atoms[1]?.element)
        assertEquals(Element.LEAD, atoms[2]?.element)
    }

    @Test
    fun `purification consumes two identical unheld metals to spawn upgraded metal`() {
        val m1 = SimAtom(1, Element.SILVER, HexCoord(0, 0))
        val m2 = SimAtom(2, Element.SILVER, HexCoord(1, 0))
        val (atoms, _) = runSingleGlyph(GlyphKind.PURIFICATION, listOf(m1, m2))
        assertEquals(1, atoms.size)
        val gold = atoms.values.single()
        assertEquals(Element.GOLD, gold.element)
        assertEquals(HexCoord(0, 1), gold.position)
    }

    @Test
    fun `animismus consumes two unheld Salt atoms to output Vitae and Mors`() {
        val s1 = SimAtom(1, Element.SALT, HexCoord(0, 0))
        val s2 = SimAtom(2, Element.SALT, HexCoord(1, 0))
        val (atoms, _) = runSingleGlyph(GlyphKind.ANIMISMUS, listOf(s1, s2))
        assertEquals(2, atoms.size)
        assertEquals(Element.VITAE, atoms.values.first { it.position == HexCoord(0, 1) }.element)
        assertEquals(Element.MORS, atoms.values.first { it.position == HexCoord(1, -1) }.element)
    }

    @Test
    fun `unification fuses all four cardinals into Quintessence and dispersion splits it back`() {
        val cardinals = listOf(
            SimAtom(1, Element.AIR, HexCoord(1, 0)),
            SimAtom(2, Element.FIRE, HexCoord(0, 1)),
            SimAtom(3, Element.WATER, HexCoord(-1, 0)),
            SimAtom(4, Element.EARTH, HexCoord(0, -1))
        )
        val (unified, _) = runSingleGlyph(GlyphKind.UNIFICATION, cardinals)
        assertEquals(1, unified.size)
        val quint = unified.values.single()
        assertEquals(Element.QUINTESSENCE, quint.element)
        assertEquals(HexCoord(0, 0), quint.position)

        val (dispersed, _) = runSingleGlyph(GlyphKind.DISPERSION, listOf(quint))
        assertEquals(4, dispersed.size)
        assertEquals(Element.CARDINALS, dispersed.values.map { it.element }.toSet())
    }

    @Test
    fun `disposal destroys unheld single atom but ignores held atoms`() {
        val held = SimAtom(1, Element.LEAD, HexCoord(0, 0))
        val (stillThere, _) = runSingleGlyph(GlyphKind.DISPOSAL, listOf(held), heldAtomIds = setOf(1))
        assertEquals(1, stillThere.size)

        val unheld = SimAtom(1, Element.LEAD, HexCoord(0, 0))
        val (gone, _) = runSingleGlyph(GlyphKind.DISPOSAL, listOf(unheld))
        assertTrue(gone.isEmpty())
    }
}
