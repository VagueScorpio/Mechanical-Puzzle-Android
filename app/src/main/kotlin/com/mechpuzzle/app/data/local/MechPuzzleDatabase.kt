package com.mechpuzzle.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SolutionEntity::class,
        PuzzleRecordEntity::class,
        UnlockedPuzzleEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MechPuzzleDatabase : RoomDatabase() {
    abstract fun dao(): MechPuzzleDao

    companion object {
        @Volatile
        private var instance: MechPuzzleDatabase? = null

        fun getInstance(context: Context): MechPuzzleDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MechPuzzleDatabase::class.java,
                    "mechanical_puzzle.db"
                ).build().also { instance = it }
            }
    }
}
