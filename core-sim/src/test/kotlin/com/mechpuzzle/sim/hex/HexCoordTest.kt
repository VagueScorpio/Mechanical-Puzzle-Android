package com.mechpuzzle.sim.hex

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class HexCoordTest {

    @Test
    fun `cube invariant q + r + s equals zero`() {
        for (q in -5..5) {
            for (r in -5..5) {
                val c = HexCoord(q, r)
                assertEquals(0, c.q + c.r + c.s)
            }
        }
    }

    @Test
    fun `six clockwise rotations return to origin vector exactly`() {
        val start = HexCoord(2, -1)
        var current = start
        repeat(6) {
            current = current.rotateCw()
        }
        assertEquals(start, current)
        assertEquals(start, start.rotateCw(6))
        assertEquals(start, start.rotateCw(-6))
    }

    @Test
    fun `clockwise and counter-clockwise rotations are exact inverses`() {
        val samples = listOf(
            HexCoord(1, 0), HexCoord(0, 1), HexCoord(-1, 1),
            HexCoord(3, -2), HexCoord(-4, 2)
        )
        for (v in samples) {
            assertEquals(v, v.rotateCw().rotateCcw())
            assertEquals(v, v.rotateCcw().rotateCw())
            assertEquals(v.rotateCw(), HexCoord(-v.r, -v.s))
            assertEquals(v.rotateCcw(), HexCoord(-v.s, -v.q))
        }
    }

    @Test
    fun `rotateAround pivots accurately around arbitrary hex`() {
        val pivot = HexCoord(2, 1)
        val point = HexCoord(3, 1) // +d0 from pivot
        assertEquals(HexCoord(2, 2), point.rotateAround(pivot, 1))
        assertEquals(HexCoord(1, 2), point.rotateAround(pivot, 2))
        assertEquals(HexCoord(1, 1), point.rotateAround(pivot, 3))
        assertEquals(HexCoord(2, 0), point.rotateAround(pivot, 4))
        assertEquals(HexCoord(3, 0), point.rotateAround(pivot, 5))
        assertEquals(point, point.rotateAround(pivot, 6))
    }

    @Test
    fun `adjacent hex centers are exactly 1_0 world unit apart and round-trip cleanly`() {
        val originWorld = HexCoord.ORIGIN.toWorld()
        for (dir in HexCoord.DIRECTIONS) {
            val dist = originWorld.distanceTo(dir.toWorld())
            assertTrue(abs(dist - 1.0) < 1e-9, "Expected 1.0, got $dist")
        }
        for (q in -6..6) {
            for (r in -6..6) {
                val c = HexCoord(q, r)
                assertEquals(c, HexCoord.fromWorld(c.toWorld()))
            }
        }
    }
}
