package com.mechpuzzle.app.data.local

import com.mechpuzzle.sim.model.Instruction
import com.mechpuzzle.sim.model.PlacedPart
import com.mechpuzzle.sim.model.PuzzleRecord
import com.mechpuzzle.sim.model.SaveFile
import com.mechpuzzle.sim.model.Solution
import com.mechpuzzle.sim.model.SolutionMetrics
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

object SaveFileSerializer {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val partsListSerializer = ListSerializer(PlacedPart.serializer())
    private val tapesMapSerializer = MapSerializer(
        String.serializer(),
        ListSerializer(Instruction.serializer())
    )

    fun encodeSaveFile(saveFile: SaveFile): String =
        json.encodeToString(SaveFile.serializer(), saveFile)

    fun decodeSaveFile(rawJson: String): SaveFile =
        json.decodeFromString(SaveFile.serializer(), rawJson)

    fun toEntity(solution: Solution): SolutionEntity = SolutionEntity(
        solutionId = solution.solutionId,
        puzzleId = solution.puzzleId,
        name = solution.name,
        updatedAtEpochMs = solution.updatedAtEpochMs,
        cost = solution.metrics?.cost,
        cycles = solution.metrics?.cycles,
        area = solution.metrics?.area,
        partsJson = json.encodeToString(partsListSerializer, solution.parts),
        tapesJson = json.encodeToString(tapesMapSerializer, solution.tapes)
    )

    fun fromEntity(entity: SolutionEntity): Solution = Solution(
        solutionId = entity.solutionId,
        puzzleId = entity.puzzleId,
        name = entity.name,
        updatedAtEpochMs = entity.updatedAtEpochMs,
        metrics = if (entity.cost != null && entity.cycles != null && entity.area != null) {
            SolutionMetrics(entity.cost, entity.cycles, entity.area)
        } else {
            null
        },
        parts = json.decodeFromString(partsListSerializer, entity.partsJson),
        tapes = json.decodeFromString(tapesMapSerializer, entity.tapesJson)
    )

    fun toRecordEntity(puzzleId: String, record: PuzzleRecord): PuzzleRecordEntity =
        PuzzleRecordEntity(
            puzzleId = puzzleId,
            bestCost = record.bestCost,
            bestCycles = record.bestCycles,
            bestArea = record.bestArea,
            solvedAtEpochMs = record.solvedAtEpochMs
        )

    fun fromRecordEntity(entity: PuzzleRecordEntity): PuzzleRecord =
        PuzzleRecord(
            bestCost = entity.bestCost,
            bestCycles = entity.bestCycles,
            bestArea = entity.bestArea,
            solvedAtEpochMs = entity.solvedAtEpochMs
        )
}
