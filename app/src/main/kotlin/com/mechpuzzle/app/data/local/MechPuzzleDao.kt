package com.mechpuzzle.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MechPuzzleDao {
    @Query("SELECT * FROM solutions WHERE puzzleId = :puzzleId ORDER BY updatedAtEpochMs DESC")
    fun observeSolutionsForPuzzle(puzzleId: String): Flow<List<SolutionEntity>>

    @Query("SELECT * FROM solutions WHERE puzzleId = :puzzleId ORDER BY updatedAtEpochMs DESC")
    suspend fun getSolutionsForPuzzle(puzzleId: String): List<SolutionEntity>

    @Query("SELECT * FROM solutions ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllSolutions(): List<SolutionEntity>

    @Query("SELECT * FROM solutions WHERE solutionId = :solutionId LIMIT 1")
    suspend fun getSolutionById(solutionId: String): SolutionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSolution(entity: SolutionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSolutions(entities: List<SolutionEntity>)

    @Query("DELETE FROM solutions WHERE solutionId = :solutionId")
    suspend fun deleteSolution(solutionId: String)

    @Query("SELECT * FROM puzzle_records")
    fun observeAllRecords(): Flow<List<PuzzleRecordEntity>>

    @Query("SELECT * FROM puzzle_records")
    suspend fun getAllRecords(): List<PuzzleRecordEntity>

    @Query("SELECT * FROM puzzle_records WHERE puzzleId = :puzzleId LIMIT 1")
    suspend fun getRecord(puzzleId: String): PuzzleRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: PuzzleRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<PuzzleRecordEntity>)

    @Query("SELECT puzzleId FROM unlocked_puzzles")
    fun observeUnlockedPuzzleIds(): Flow<List<String>>

    @Query("SELECT puzzleId FROM unlocked_puzzles")
    suspend fun getUnlockedPuzzleIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun unlockPuzzle(entity: UnlockedPuzzleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun unlockPuzzles(entities: List<UnlockedPuzzleEntity>)
}
