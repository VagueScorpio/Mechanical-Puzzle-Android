package com.mechpuzzle.sim.engine

import com.mechpuzzle.sim.hex.HexCoord
import com.mechpuzzle.sim.hex.Vec2

/**
 * Describes how a single atom or arm base moves continuously across t in [0.0, 1.0].
 */
sealed interface MotionPath {
    fun positionAt(t: Double): Vec2

    data class Stationary(val point: Vec2) : MotionPath {
        override fun positionAt(t: Double): Vec2 = point
    }

    data class Linear(val start: Vec2, val end: Vec2) : MotionPath {
        override fun positionAt(t: Double): Vec2 = Vec2.lerp(start, end, t)
    }

    data class Arc(
        val start: Vec2,
        val pivot: Vec2,
        val deltaRadians: Double
    ) : MotionPath {
        override fun positionAt(t: Double): Vec2 =
            start.rotateAround(pivot, deltaRadians * t)
    }
}

data class MovingAtomBody(
    val atomId: Int,
    val isWheelReference: Boolean,
    val path: MotionPath
)

data class MovingPostBody(
    val partId: String,
    val path: MotionPath
)

data class CollisionEvent(
    val reason: String,
    val subStepT: Double,
    val worldPosition: Vec2,
    val hexCoord: HexCoord
)

/**
 * 8-substep swept circle collision detector.
 *
 * Geometry note: Adjacent hex centers are 1.0 hex-unit apart.
 * A length-1 arm rotating 60 degrees passes an exterior adjacent hex at minimum distance
 * sqrt(3) - 1 ≈ 0.73205 hex-units, whereas a length-2 arm passes an interior hex at
 * 2 - sqrt(3) ≈ 0.26795 hex-units.
 * Choosing atomRadius = 0.35 (2*r = 0.70 < 0.732) prevents false positives on length-1 sweeps
 * while catching every true Opus Magnum atom-atom, atom-post, and atom-wall collision.
 */
class CollisionDetector(
    val subSteps: Int = DEFAULT_SUB_STEPS,
    val atomRadius: Double = DEFAULT_ATOM_RADIUS,
    val postRadius: Double = DEFAULT_POST_RADIUS,
    val wallRadius: Double = DEFAULT_WALL_RADIUS
) {
    private val atomAtomThresholdSq = (atomRadius * 2.0) * (atomRadius * 2.0)
    private val atomPostThresholdSq = (atomRadius + postRadius) * (atomRadius + postRadius)
    private val atomWallThresholdSq = (atomRadius + wallRadius) * (atomRadius + wallRadius)

    fun detectCollision(
        atoms: List<MovingAtomBody>,
        posts: List<MovingPostBody>,
        wallCenters: List<Vec2>
    ): CollisionEvent? {
        if (atoms.isEmpty()) return null

        for (step in 1..subSteps) {
            val t = step.toDouble() / subSteps.toDouble()

            val atomPositions = Array(atoms.size) { i -> atoms[i].path.positionAt(t) }
            val postPositions = Array(posts.size) { i -> posts[i].path.positionAt(t) }

            // 1. Atom vs Atom
            for (i in atoms.indices) {
                val p1 = atomPositions[i]
                for (j in i + 1 until atoms.size) {
                    val p2 = atomPositions[j]
                    if (p1.distanceSquaredTo(p2) < atomAtomThresholdSq) {
                        val mid = Vec2.lerp(p1, p2, 0.5)
                        return CollisionEvent(
                            reason = "Atom collision between atoms #${atoms[i].atomId} and #${atoms[j].atomId}",
                            subStepT = t,
                            worldPosition = mid,
                            hexCoord = HexCoord.fromWorld(mid)
                        )
                    }
                }
            }

            // 2. Movable Atom vs Arm/Wheel Base Posts
            for (i in atoms.indices) {
                if (atoms[i].isWheelReference) continue
                val pAtom = atomPositions[i]
                for (j in posts.indices) {
                    val pPost = postPositions[j]
                    if (pAtom.distanceSquaredTo(pPost) < atomPostThresholdSq) {
                        val mid = Vec2.lerp(pAtom, pPost, 0.5)
                        return CollisionEvent(
                            reason = "Atom #${atoms[i].atomId} collided with mechanism base ${posts[j].partId}",
                            subStepT = t,
                            worldPosition = mid,
                            hexCoord = HexCoord.fromWorld(mid)
                        )
                    }
                }
            }

            // 3. Movable Atom vs Chamber Walls
            if (wallCenters.isNotEmpty()) {
                for (i in atoms.indices) {
                    if (atoms[i].isWheelReference) continue
                    val pAtom = atomPositions[i]
                    for (wall in wallCenters) {
                        if (pAtom.distanceSquaredTo(wall) < atomWallThresholdSq) {
                            val mid = Vec2.lerp(pAtom, wall, 0.5)
                            return CollisionEvent(
                                reason = "Atom #${atoms[i].atomId} collided with chamber wall",
                                subStepT = t,
                                worldPosition = mid,
                                hexCoord = HexCoord.fromWorld(mid)
                            )
                        }
                    }
                }
            }
        }
        return null
    }

    companion object {
        const val DEFAULT_SUB_STEPS = 8
        const val DEFAULT_ATOM_RADIUS = 0.35
        const val DEFAULT_POST_RADIUS = 0.32
        const val DEFAULT_WALL_RADIUS = 0.35
    }
}
