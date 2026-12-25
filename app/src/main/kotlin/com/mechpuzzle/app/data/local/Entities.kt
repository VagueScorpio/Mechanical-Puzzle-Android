package com.mechpuzzle.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "solutions",
    indices = [Index(value = ["puzzleId"])]
)
data class SolutionEntity(
    @PrimaryKey val solutionId: String,
    val puzzleId: String,
    val name: String,
    val updatedAtEpochMs: Long,
    val cost: Int?,
    val cycles: Int?,
    val area: Int?,
    val partsJson: String,
    val tapesJson: String
)

@Entity(tableName = "puzzle_records")
data class PuzzleRecordEntity(
    @PrimaryKey val puzzleId: String,
    val bestCost: Int,
    val bestCycles: Int,
    val bestArea: Int,
    val solvedAtEpochMs: Long
)

@Entity(tableName = "unlocked_puzzles")
data class UnlockedPuzzleEntity(
    @PrimaryKey val puzzleId: String,
    val unlockedAtEpochMs: Long
)
