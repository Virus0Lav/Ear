package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "training_samples")
data class TrainingSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val stageId: String,
    val timestampMs: Long,
    val micSource: String,
    val micRms: Float,
    val micPeak: Int,
    val rssiSwingDb: Int,
    val rssiPointsCsv: String,
    val audioEnvelopeCsv: String,
    val spectrumBandsCsv: String,
    val accelEnvelopeCsv: String,
    val accelVariance: Float,
    val zcr: Float,
    val dopplerEnergy: Float,
    val wifiRssiDelta: Int,
    val touchEventCount: Int,
    val durationMs: Int = 2000,
)

@Entity(tableName = "diagnostic_logs")
data class DiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val channel: String,
    val tag: String,
    val payloadHex: String,
    val message: String,
)

@Entity(tableName = "written_transcripts")
data class WrittenTranscriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val timestampMs: Long,
    val characterCount: Int,
)
