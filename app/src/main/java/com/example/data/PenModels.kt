package com.example.data

import com.squareup.moshi.JsonClass

enum class TrainingStage(
    val id: String,
    val title: String,
    val subtitle: String,
    val labels: List<String>,
    val targetPerLabel: Int,
) {
    STAGE_1(
        id = "stage_1",
        title = "Stage 1 · a–e",
        subtitle = "~15 cm printed chars, 2s window",
        labels = listOf("a", "b", "c", "d", "e", "still"),
        targetPerLabel = 20,
    ),
    STAGE_2(
        id = "stage_2",
        title = "Stage 2 · a–j",
        subtitle = "Expanded mid-alphabet set",
        labels = listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "still"),
        targetPerLabel = 20,
    ),
    STAGE_3(
        id = "stage_3",
        title = "Stage 3 · a–z + 0–9",
        subtitle = "Full alphabet, digits & space",
        labels = ('a'..'z').map { it.toString() } + ('0'..'9').map { it.toString() } + listOf("space", "still"),
        targetPerLabel = 15,
    );

    companion object {
        fun fromId(id: String): TrainingStage = entries.firstOrNull { it.id == id } ?: STAGE_1
    }
}

enum class MicSource(val badge: String) {
    CMF_SCO("CMF SCO"),
    PHONE_FALLBACK("PHONE MIC"),
    NONE("NO MIC"),
}

enum class MicHealthState {
    OFF,
    WARMING_UP,
    LIVE,
    SILENT_WARNING,
    PERMISSION_REQUIRED,
    ERROR,
}

enum class BleConnectionState {
    BLUETOOTH_OFF,
    PERMISSION_REQUIRED,
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class BleDeviceItem(
    val name: String,
    val address: String,
    val rssi: Int,
    val isScanResult: Boolean,
    val isCmfBuds: Boolean,
    val isBonded: Boolean,
    val lastSeenMs: Long = System.currentTimeMillis(),
)

data class GattCharacteristicInfo(
    val uuid: String,
    val properties: Int,
    val propertyLabels: String,
    val channelRole: String,
)

data class GattServiceInfo(
    val uuid: String,
    val label: String,
    val characteristics: List<GattCharacteristicInfo>,
)

data class HexEventRecord(
    val id: Long,
    val timestampMs: Long,
    val sourceUuid: String,
    val payloadHex: String,
    val actionTag: String,
    val isFastPairTraffic: Boolean,
)

data class FastPairStatus(
    val batteryLeft: Int? = null,
    val batteryRight: Int? = null,
    val batteryCase: Int? = null,
    val lastHex: String = "",
    val packetCount: Int = 0,
    val lastUpdatedMs: Long = 0L,
)

enum class QualityRejectReason(val hinglishMessage: String) {
    NONE(""),
    SILENT_MIC("Mic silent hai (RMS = 0). In-ear detection OFF check karo ya Phone Mic switch karo."),
    FLAT_RSSI("Pen movement detect nahi hui. Phone ke paas ~15 cm bada letter likho."),
    LOW_SIGNAL("Audio aur motion dono weak hain — dobara likho."),
    NO_DATA("2-second buffer ready nahi hai — kuch second ruko."),
}

data class QualityGateResult(
    val accepted: Boolean,
    val reason: QualityRejectReason = QualityRejectReason.NONE,
    val micRms: Float = 0f,
    val rssiSwingDb: Int = 0,
    val accelVariance: Float = 0f,
)

data class PredictionCandidate(
    val label: String,
    val probability: Float,
    val distance: Float,
)

data class PredictionResult(
    val topLabel: String,
    val confidence: Float,
    val candidates: List<PredictionCandidate>,
    val isLowConfidence: Boolean,
    val micRms: Float,
    val rssiSwingDb: Int,
    val accelVariance: Float,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ConfusionReport(
    val evaluatedCount: Int,
    val correctCount: Int,
    val accuracyPercent: Float,
    val labels: List<String>,
    val matrix: List<List<Int>>,
    val perLabelRecall: Map<String, Float>,
    val topConfusedPair: String?,
    val weakestLabel: String?,
    val computedAtMs: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class TrainingSample(
    val id: Long = 0,
    val label: String,
    val stageId: String,
    val timestampMs: Long,
    val micSource: String,
    val micRms: Float,
    val micPeak: Int,
    val rssiSwingDb: Int,
    val rssiPoints: List<Float>,
    val audioEnvelope: List<Float>,
    val spectrumBands: List<Float>,
    val accelEnvelope: List<Float>,
    val accelVariance: Float,
    val zcr: Float,
    val dopplerEnergy: Float,
    val wifiRssiDelta: Int,
    val touchEventCount: Int,
    val durationMs: Int = 2000,
)

@JsonClass(generateAdapter = true)
data class PenWriteBackupPayload(
    val formatVersion: Int = 1,
    val exportedAtMs: Long,
    val appName: String = "PenWrite",
    val samples: List<TrainingSample>,
)

object PenWriteUuids {
    const val GAP_SERVICE = "00001800-0000-1000-8000-00805f9b34fb"
    const val GATT_SERVICE = "00001801-0000-1000-8000-00805f9b34fb"
    const val FAST_PAIR_SERVICE = "0000fd90-0000-1000-8000-00805f9b34fb"
    const val FAST_PAIR_RW = "68745353-0000-1000-8000-00805f9b34fb"
    const val FAST_PAIR_NOTIFY = "ca235943-0000-1000-8000-00805f9b34fb"
    const val NEARBY_SERVICE = "0000fe2c-0000-1000-8000-00805f9b34fb"
    const val VENDOR_SERVICE = "66666666-6666-6666-6666-666666666666"
    const val VENDOR_TOUCH_CHAR = "77777777-7777-7777-7777-777777777777"
    const val CCCD = "00002902-0000-1000-8000-00805f9b34fb"

    fun shortUuid(uuid: String): String {
        val lower = uuid.lowercase()
        return if (lower.endsWith("-0000-1000-8000-00805f9b34fb") && lower.startsWith("0000")) {
            lower.substring(4, 8)
        } else {
            lower.take(8)
        }
    }
}
