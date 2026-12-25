package com.mechpuzzle.sim.hex

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 2D continuous world-space point in hex-center-distance units
 * (adjacent hex centers are exactly 1.0 unit apart).
 */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(other: Vec2): Vec2 = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2): Vec2 = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Double): Vec2 = Vec2(x * scalar, y * scalar)

    fun distanceSquaredTo(other: Vec2): Double {
        val dx = x - other.x
        val dy = y - other.y
        return dx * dx + dy * dy
    }

    fun distanceTo(other: Vec2): Double = sqrt(distanceSquaredTo(other))

    fun rotateAround(pivot: Vec2, radians: Double): Vec2 {
        val dx = x - pivot.x
        val dy = y - pivot.y
        val c = cos(radians)
        val s = sin(radians)
        return Vec2(
            x = pivot.x + dx * c - dy * s,
            y = pivot.y + dx * s + dy * c
        )
    }

    companion object {
        fun lerp(a: Vec2, b: Vec2, t: Double): Vec2 =
            Vec2(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    }
}

/**
 * Axial hexagonal grid coordinate (q, r) with derived cube coordinate s = -q - r (q + r + s = 0).
 * All rotation and neighbor math is exact integer arithmetic with zero floating-point drift.
 */
@Serializable
data class HexCoord(val q: Int, val r: Int) {
    val s: Int get() = -q - r

    operator fun plus(other: HexCoord): HexCoord = HexCoord(q + other.q, r + other.r)
    operator fun minus(other: HexCoord): HexCoord = HexCoord(q - other.q, r - other.r)
    operator fun times(scale: Int): HexCoord = HexCoord(q * scale, r * scale)
    operator fun unaryMinus(): HexCoord = HexCoord(-q, -r)

    /** Rotates 60 degrees clockwise: (q, r, s) -> (-r, -s, -q). */
    fun rotateCw(): HexCoord = HexCoord(-r, -s)

    /** Rotates 60 degrees counter-clockwise: (q, r, s) -> (-s, -q, -r). */
    fun rotateCcw(): HexCoord = HexCoord(-s, -q)

    /** Rotates by [steps] * 60 degrees clockwise (negative values rotate CCW). */
    fun rotateCw(steps: Int): HexCoord {
        val normalized = Math.floorMod(steps, 6)
        var current = this
        repeat(normalized) {
            current = current.rotateCw()
        }
        return current
    }

    /** Rotates this coordinate around [pivot] by [cwSteps] * 60 degrees clockwise. */
    fun rotateAround(pivot: HexCoord, cwSteps: Int): HexCoord =
        pivot + (this - pivot).rotateCw(cwSteps)

    /** Exact hex grid distance between two axial coordinates. */
    fun distanceTo(other: HexCoord): Int {
        val dq = abs(q - other.q)
        val dr = abs(r - other.r)
        val ds = abs(s - other.s)
        return maxOf(dq, dr, ds)
    }

    /** Returns all 6 adjacent neighbors in clockwise order starting from East (1, 0). */
    fun neighbors(): List<HexCoord> = DIRECTIONS.map { this + it }

    /**
     * Converts this axial hex coordinate into continuous 2D world coordinates
     * (pointy-top layout, y-down screen orientation, adjacent centers distance = 1.0).
     */
    fun toWorld(): Vec2 = Vec2(
        x = q + r * 0.5,
        y = r * HALF_SQRT3
    )

    companion object {
        val ORIGIN = HexCoord(0, 0)
        const val SQRT3 = 1.7320508075688772
        const val HALF_SQRT3 = SQRT3 / 2.0
        const val SIXTY_DEG_RAD = Math.PI / 3.0

        /** Six unit direction vectors ordered clockwise in 60-degree increments. */
        val DIRECTIONS: List<HexCoord> = listOf(
            HexCoord(1, 0),   // 0: 0 deg (East)
            HexCoord(0, 1),   // 1: 60 deg CW (South-East)
            HexCoord(-1, 1),  // 2: 120 deg CW (South-West)
            HexCoord(-1, 0),  // 3: 180 deg CW (West)
            HexCoord(0, -1),  // 4: 240 deg CW (North-West)
            HexCoord(1, -1)   // 5: 300 deg CW (North-East)
        )

        fun direction(rotationSteps: Int): HexCoord =
            DIRECTIONS[Math.floorMod(rotationSteps, 6)]

        fun normalizeRotation(rotationSteps: Int): Int =
            Math.floorMod(rotationSteps, 6)

        /** Converts a continuous world-space point back to the nearest integer HexCoord using cube rounding. */
        fun fromWorld(point: Vec2): HexCoord {
            val rf = point.y / HALF_SQRT3
            val qf = point.x - rf * 0.5
            val sf = -qf - rf

            var rq = qf.roundToInt()
            var rr = rf.roundToInt()
            val rs = sf.roundToInt()

            val qDiff = abs(rq - qf)
            val rDiff = abs(rr - rf)
            val sDiff = abs(rs - sf)

            if (qDiff > rDiff && qDiff > sDiff) {
                rq = -rr - rs
            } else if (rDiff > sDiff) {
                rr = -rq - rs
            }
            return HexCoord(rq, rr)
        }
    }
}
