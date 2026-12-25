package com.mechpuzzle.sim.model

import com.mechpuzzle.sim.hex.HexCoord
import kotlinx.serialization.Serializable

/**
 * Matches puzzle.schema.json (schemaVersion = 1).
 */
@Serializable
data class PuzzleDefinition(
    val schemaVersion: Int = 1,
    val id: String,
    val chapter: Int,
    val order: Int,
    val title: String,
    val description: String,
    val targetProductCount: Int = 6,
    val allowedMechanisms: List<MechanismKind>,
    val allowedGlyphs: List<GlyphKind>,
    val reagents: List<MoleculeTemplate>,
    val products: List<MoleculeTemplate>,
    val chamberWalls: List<HexCoord> = emptyList()
)

@Serializable
data class MoleculeTemplate(
    val id: String,
    val atoms: List<AtomSpec>,
    val bonds: List<BondSpec> = emptyList()
)

@Serializable
data class AtomSpec(
    val id: String,
    val element: Element,
    val offset: HexCoord
)

@Serializable
data class BondSpec(
    val fromAtomId: String,
    val toAtomId: String,
    val type: BondType
)

/**
 * Matches save_file.schema.json (schemaVersion = 1).
 */
@Serializable
data class SaveFile(
    val schemaVersion: Int = 1,
    val playerId: String,
    val lastModifiedEpochMs: Long,
    val unlockedPuzzleIds: List<String>,
    val records: Map<String, PuzzleRecord> = emptyMap(),
    val solutions: List<Solution> = emptyList()
)

@Serializable
data class PuzzleRecord(
    val bestCost: Int,
    val bestCycles: Int,
    val bestArea: Int,
    val solvedAtEpochMs: Long
)

@Serializable
data class Solution(
    val solutionId: String,
    val puzzleId: String,
    val name: String,
    val updatedAtEpochMs: Long,
    val metrics: SolutionMetrics? = null,
    val parts: List<PlacedPart> = emptyList(),
    val tapes: Map<String, List<Instruction>> = emptyMap()
)

@Serializable
data class SolutionMetrics(
    val cost: Int,
    val cycles: Int,
    val area: Int
)

/**
 * A placed part on the hex board.
 * [kind] is one of [MechanismKind.name], [GlyphKind.name], "REAGENT", or "PRODUCT".
 */
@Serializable
data class PlacedPart(
    val partId: String,
    val kind: String,
    val position: HexCoord,
    val rotation: Int = 0,
    val armLength: Int = 1,
    val trackHexes: List<HexCoord> = emptyList(),
    val reagentOrProductId: String? = null
) {
    fun asMechanism(): MechanismKind? =
        MechanismKind.entries.firstOrNull { it.name == kind }

    fun asGlyph(): GlyphKind? =
        GlyphKind.entries.firstOrNull { it.name == kind }

    val isReagent: Boolean get() = kind == KIND_REAGENT
    val isProduct: Boolean get() = kind == KIND_PRODUCT

    companion object {
        const val KIND_REAGENT = "REAGENT"
        const val KIND_PRODUCT = "PRODUCT"
    }
}
