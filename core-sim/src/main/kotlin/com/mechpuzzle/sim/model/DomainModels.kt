package com.mechpuzzle.sim.model

import com.mechpuzzle.sim.hex.HexCoord
import kotlinx.serialization.Serializable

@Serializable
enum class Element(val symbol: String, val displayName: String) {
    AIR("Ai", "Air"),
    FIRE("Fi", "Fire"),
    WATER("Wa", "Water"),
    EARTH("Ea", "Earth"),
    SALT("Sa", "Salt"),
    QUICKSILVER("Hg", "Quicksilver"),
    LEAD("Pb", "Lead"),
    TIN("Sn", "Tin"),
    IRON("Fe", "Iron"),
    COPPER("Cu", "Copper"),
    SILVER("Ag", "Silver"),
    GOLD("Au", "Gold"),
    VITAE("Vi", "Vitae"),
    MORS("Mo", "Mors"),
    QUINTESSENCE("Qu", "Quintessence");

    val isCardinal: Boolean
        get() = this == AIR || this == FIRE || this == WATER || this == EARTH

    val isMetal: Boolean
        get() = metalTier != null

    val metalTier: Int?
        get() = when (this) {
            LEAD -> 0
            TIN -> 1
            IRON -> 2
            COPPER -> 3
            SILVER -> 4
            GOLD -> 5
            else -> null
        }

    fun nextMetal(): Element? = when (this) {
        LEAD -> TIN
        TIN -> IRON
        IRON -> COPPER
        COPPER -> SILVER
        SILVER -> GOLD
        else -> null
    }

    companion object {
        val CARDINALS: Set<Element> = setOf(AIR, FIRE, WATER, EARTH)
        val METALS: List<Element> = listOf(LEAD, TIN, IRON, COPPER, SILVER, GOLD)
    }
}

@Serializable
enum class BondType {
    SINGLE,
    TRIPLEX
}

@Serializable
enum class MechanismKind(val cost: Int, val displayName: String, val isProgrammable: Boolean) {
    ARM_1(20, "Single Arm", true),
    ARM_2(30, "2-Grip Arm", true),
    ARM_3(30, "3-Grip Arm", true),
    ARM_6(30, "6-Grip Arm", true),
    PISTON(40, "Piston Arm", true),
    TRACK(5, "Track", false),
    ELEMENTAL_WHEEL(30, "Elemental Wheel", true);

    val isArm: Boolean
        get() = this == ARM_1 || this == ARM_2 || this == ARM_3 || this == ARM_6 || this == PISTON

    fun gripperRotationOffsets(): List<Int> = when (this) {
        ARM_1, PISTON -> listOf(0)
        ARM_2 -> listOf(0, 3)
        ARM_3 -> listOf(0, 2, 4)
        ARM_6 -> listOf(0, 1, 2, 3, 4, 5)
        TRACK, ELEMENTAL_WHEEL -> emptyList()
    }
}

enum class GlyphTriggerType {
    PASSING,
    MIXED,
    DROP
}

@Serializable
enum class GlyphKind(
    val cost: Int,
    val displayName: String,
    val triggerType: GlyphTriggerType,
    val localOffsets: List<HexCoord>
) {
    BONDING(
        cost = 10,
        displayName = "Bonding",
        triggerType = GlyphTriggerType.PASSING,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0))
    ),
    MULTI_BONDING(
        cost = 30,
        displayName = "Multi-Bonding",
        triggerType = GlyphTriggerType.PASSING,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0), HexCoord(-1, 1), HexCoord(0, -1))
    ),
    TRIPLEX_BONDING(
        cost = 20,
        displayName = "Triplex-Bonding",
        triggerType = GlyphTriggerType.PASSING,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0), HexCoord(0, 1))
    ),
    UNBONDING(
        cost = 10,
        displayName = "Unbonding",
        triggerType = GlyphTriggerType.PASSING,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0))
    ),
    CALCIFICATION(
        cost = 10,
        displayName = "Calcification",
        triggerType = GlyphTriggerType.PASSING,
        localOffsets = listOf(HexCoord(0, 0))
    ),
    DUPLICATION(
        cost = 20,
        displayName = "Duplication",
        triggerType = GlyphTriggerType.PASSING,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0))
    ),
    PROJECTION(
        cost = 20,
        displayName = "Projection",
        triggerType = GlyphTriggerType.MIXED,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0))
    ),
    PURIFICATION(
        cost = 20,
        displayName = "Purification",
        triggerType = GlyphTriggerType.DROP,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0), HexCoord(0, 1))
    ),
    ANIMISMUS(
        cost = 20,
        displayName = "Animismus",
        triggerType = GlyphTriggerType.DROP,
        localOffsets = listOf(HexCoord(0, 0), HexCoord(1, 0), HexCoord(0, 1), HexCoord(1, -1))
    ),
    UNIFICATION(
        cost = 20,
        displayName = "Unification",
        triggerType = GlyphTriggerType.DROP,
        localOffsets = listOf(
            HexCoord(0, 0),
            HexCoord(1, 0),
            HexCoord(0, 1),
            HexCoord(-1, 0),
            HexCoord(0, -1)
        )
    ),
    DISPERSION(
        cost = 20,
        displayName = "Dispersion",
        triggerType = GlyphTriggerType.DROP,
        localOffsets = listOf(
            HexCoord(0, 0),
            HexCoord(1, 0),
            HexCoord(0, 1),
            HexCoord(-1, 0),
            HexCoord(0, -1)
        )
    ),
    DISPOSAL(
        cost = 0,
        displayName = "Disposal",
        triggerType = GlyphTriggerType.DROP,
        localOffsets = listOf(
            HexCoord(0, 0),
            HexCoord(1, 0),
            HexCoord(0, 1),
            HexCoord(-1, 1),
            HexCoord(-1, 0),
            HexCoord(0, -1),
            HexCoord(1, -1)
        )
    );

    fun worldHexes(origin: HexCoord, rotation: Int): List<HexCoord> =
        localOffsets.map { origin + it.rotateCw(rotation) }
}

@Serializable
enum class Instruction(val code: String, val label: String) {
    NOP(".", "Wait"),
    GRAB("G", "Grab"),
    DROP("D", "Drop"),
    ROTATE_CW("R", "Rotate CW"),
    ROTATE_CCW("L", "Rotate CCW"),
    PIVOT_CW("P", "Pivot CW"),
    PIVOT_CCW("Q", "Pivot CCW"),
    EXTEND("E", "Extend"),
    RETRACT("C", "Retract"),
    TRACK_PLUS("+", "Track +"),
    TRACK_MINUS("-", "Track -"),
    RESET("X", "Reset"),
    REPEAT("O", "Repeat")
}

/**
 * Runtime simulation atom on the hex board.
 */
data class SimAtom(
    val id: Int,
    var element: Element,
    var position: HexCoord,
    val wheelOwnerPartId: String? = null
) {
    val isWheelReference: Boolean get() = wheelOwnerPartId != null
}

/**
 * Undirected bond between two runtime atom IDs (normalized with atomA < atomB).
 */
data class SimBond(
    val atomA: Int,
    val atomB: Int,
    val type: BondType
) {
    companion object {
        fun of(a: Int, b: Int, type: BondType): SimBond =
            if (a < b) SimBond(a, b, type) else SimBond(b, a, type)
    }

    fun connects(a: Int, b: Int): Boolean =
        (atomA == a && atomB == b) || (atomA == b && atomB == a)

    fun other(id: Int): Int? = when (id) {
        atomA -> atomB
        atomB -> atomA
        else -> null
    }
}

/**
 * Connected component of bonded atoms (a molecule).
 */
data class Molecule(
    val atomIds: Set<Int>
)
