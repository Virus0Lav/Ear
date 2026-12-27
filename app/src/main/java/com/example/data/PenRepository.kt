package com.example.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PenRepository(
    private val sampleDao: TrainingSampleDao,
    private val logDao: DiagnosticLogDao,
    private val transcriptDao: TranscriptDao,
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(PenWriteBackupPayload::class.java).indent("  ")

    val allSamples: Flow<List<TrainingSample>> = sampleDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    val recentLogs: Flow<List<DiagnosticLogEntity>> = logDao.observeRecent()

    val savedTranscripts: Flow<List<WrittenTranscriptEntity>> = transcriptDao.observeAll()

    suspend fun saveSample(sample: TrainingSample): Long {
        val id = sampleDao.insert(sample.toEntity())
        appendLog(
            channel = "TRAIN",
            tag = "SAMPLE_SAVED",
            message = "Saved '${sample.label}' (${sample.micSource}) rms=${"%.0f".format(sample.micRms)} swing=${sample.rssiSwingDb}dB",
        )
        return id
    }

    suspend fun deleteLastForLabel(label: String): Int {
        val count = sampleDao.deleteLastForLabel(label)
        if (count > 0) {
            appendLog(channel = "TRAIN", tag = "UNDO", message = "Deleted last sample for '$label'")
        }
        return count
    }

    suspend fun clearLabel(label: String): Int {
        val count = sampleDao.clearLabel(label)
        appendLog(channel = "TRAIN", tag = "CLEAR_LABEL", message = "Cleared $count samples for '$label'")
        return count
    }

    suspend fun clearAllSamples() {
        sampleDao.clearAll()
        appendLog(channel = "TRAIN", tag = "CLEAR_ALL", message = "Cleared all training samples")
    }

    suspend fun appendLog(
        channel: String,
        tag: String,
        message: String,
        payloadHex: String = "",
    ) {
        logDao.insert(
            DiagnosticLogEntity(
                timestampMs = System.currentTimeMillis(),
                channel = channel,
                tag = tag,
                payloadHex = payloadHex,
                message = message,
            )
        )
    }

    suspend fun clearLogs() {
        logDao.clearAll()
    }

    suspend fun saveTranscript(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        transcriptDao.insert(
            WrittenTranscriptEntity(
                text = trimmed,
                timestampMs = System.currentTimeMillis(),
                characterCount = trimmed.length,
            )
        )
    }

    suspend fun deleteTranscript(id: Long) {
        transcriptDao.deleteById(id)
    }

    suspend fun exportBackupJson(): String {
        val samples = sampleDao.getAllSnapshot().map { it.toDomain() }
        val payload = PenWriteBackupPayload(
            formatVersion = 1,
            exportedAtMs = System.currentTimeMillis(),
            samples = samples,
        )
        return backupAdapter.toJson(payload)
    }

    suspend fun importBackupJson(json: String): Result<Int> = runCatching {
        val payload = backupAdapter.fromJson(json)
            ?: throw IllegalArgumentException("Invalid PenWrite JSON format")
        val entities = payload.samples.map { it.copy(id = 0).toEntity() }
        sampleDao.insertAll(entities)
        appendLog(
            channel = "SYSTEM",
            tag = "RESTORE_JSON",
            message = "Restored ${entities.size} samples from backup JSON",
        )
        entities.size
    }

    suspend fun formatLogsForShare(): String {
        val logs = logDao.getExportSnapshot()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("=== PenWrite Diagnostics Export ===")
        sb.appendLine("Exported: ${fmt.format(Date())}")
        sb.appendLine("Entries: ${logs.size}")
        sb.appendLine()
        for (entry in logs) {
            val hexSuffix = if (entry.payloadHex.isNotBlank()) " | HEX=${entry.payloadHex}" else ""
            sb.appendLine("[${fmt.format(Date(entry.timestampMs))}] ${entry.channel}/${entry.tag}: ${entry.message}$hexSuffix")
        }
        return sb.toString()
    }

    private fun TrainingSampleEntity.toDomain(): TrainingSample = TrainingSample(
        id = id,
        label = label,
        stageId = stageId,
        timestampMs = timestampMs,
        micSource = micSource,
        micRms = micRms,
        micPeak = micPeak,
        rssiSwingDb = rssiSwingDb,
        rssiPoints = decodeFloats(rssiPointsCsv),
        audioEnvelope = decodeFloats(audioEnvelopeCsv),
        spectrumBands = decodeFloats(spectrumBandsCsv),
        accelEnvelope = decodeFloats(accelEnvelopeCsv),
        accelVariance = accelVariance,
        zcr = zcr,
        dopplerEnergy = dopplerEnergy,
        wifiRssiDelta = wifiRssiDelta,
        touchEventCount = touchEventCount,
        durationMs = durationMs,
    )

    private fun TrainingSample.toEntity(): TrainingSampleEntity = TrainingSampleEntity(
        id = id,
        label = label,
        stageId = stageId,
        timestampMs = timestampMs,
        micSource = micSource,
        micRms = micRms,
        micPeak = micPeak,
        rssiSwingDb = rssiSwingDb,
        rssiPointsCsv = encodeFloats(rssiPoints),
        audioEnvelopeCsv = encodeFloats(audioEnvelope),
        spectrumBandsCsv = encodeFloats(spectrumBands),
        accelEnvelopeCsv = encodeFloats(accelEnvelope),
        accelVariance = accelVariance,
        zcr = zcr,
        dopplerEnergy = dopplerEnergy,
        wifiRssiDelta = wifiRssiDelta,
        touchEventCount = touchEventCount,
        durationMs = durationMs,
    )

    private fun encodeFloats(values: List<Float>): String =
        values.joinToString(",") { "%.4f".format(Locale.US, it) }

    private fun decodeFloats(csv: String): List<Float> =
        if (csv.isBlank()) emptyList()
        else csv.split(",").mapNotNull { it.trim().toFloatOrNull() }
}
