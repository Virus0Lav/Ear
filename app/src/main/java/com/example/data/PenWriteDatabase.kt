package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrainingSampleEntity::class,
        DiagnosticLogEntity::class,
        WrittenTranscriptEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class PenWriteDatabase : RoomDatabase() {
    abstract fun trainingSampleDao(): TrainingSampleDao
    abstract fun diagnosticLogDao(): DiagnosticLogDao
    abstract fun transcriptDao(): TranscriptDao

    companion object {
        @Volatile
        private var INSTANCE: PenWriteDatabase? = null

        fun getInstance(context: Context): PenWriteDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PenWriteDatabase::class.java,
                    "penwrite_local.db",
                ).fallbackToDestructiveMigration(dropAllTables = true).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
