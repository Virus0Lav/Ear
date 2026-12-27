package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrainingSampleDao {
    @Query("SELECT * FROM training_samples ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TrainingSampleEntity>>

    @Query("SELECT * FROM training_samples ORDER BY timestampMs ASC")
    suspend fun getAllSnapshot(): List<TrainingSampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sample: TrainingSampleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(samples: List<TrainingSampleEntity>)

    @Query("DELETE FROM training_samples WHERE id = (SELECT id FROM training_samples WHERE label = :label ORDER BY timestampMs DESC LIMIT 1)")
    suspend fun deleteLastForLabel(label: String): Int

    @Query("DELETE FROM training_samples WHERE label = :label")
    suspend fun clearLabel(label: String): Int

    @Query("DELETE FROM training_samples")
    suspend fun clearAll()
}

@Dao
interface DiagnosticLogDao {
    @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMs DESC LIMIT 250")
    fun observeRecent(): Flow<List<DiagnosticLogEntity>>

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMs DESC LIMIT 500")
    suspend fun getExportSnapshot(): List<DiagnosticLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: DiagnosticLogEntity): Long

    @Query("DELETE FROM diagnostic_logs")
    suspend fun clearAll()
}

@Dao
interface TranscriptDao {
    @Query("SELECT * FROM written_transcripts ORDER BY timestampMs DESC LIMIT 50")
    fun observeAll(): Flow<List<WrittenTranscriptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transcript: WrittenTranscriptEntity): Long

    @Query("DELETE FROM written_transcripts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
