package com.example

import com.example.data.QualityRejectReason
import com.example.data.TrainingSample
import com.example.data.TrainingStage
import com.example.ml.DspFeatureExtractor
import com.example.ml.HandwritingClassifier
import com.example.ml.WordPriorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class PenWriteClassifierTest {

    @Test
    fun dspQualityGateRejectsSilentMicForLettersAndAcceptsStill() {
        val silentPcm = ShortArray(32_000) { 0 }
        val rssi = List(15) { -62 }
        val sample = DspFeatureExtractor.extractSample(
            label = "a",
            stageId = TrainingStage.STAGE_1.id,
            micSource = "CMF SCO",
            pcm = silentPcm,
            rssiRaw = rssi,
            accelRaw = List(40) { 0f },
            wifiRssiDelta = 0,
            touchEventCount = 0,
        )
        val letterGate = DspFeatureExtractor.validateQuality(sample, bleConnected = true, isStillLabel = false)
        assertFalse(letterGate.accepted)
        assertEquals(QualityRejectReason.SILENT_MIC, letterGate.reason)

        val stillGate = DspFeatureExtractor.validateQuality(sample, bleConnected = true, isStillLabel = true)
        assertTrue(stillGate.accepted)
    }

    @Test
    fun dspExtractsSpectrumAndValidatesActiveFriction() {
        val pcm = ShortArray(32_000) { i ->
            (sin(2.0 * PI * 900.0 * i / 16_000.0) * 3500.0).toInt().toShort()
        }
        val rssi = listOf(-80, -76, -70, -64, -58, -61, -67, -74, -79, -72, -65, -60, -57)
        val sample = DspFeatureExtractor.extractSample(
            label = "b",
            stageId = TrainingStage.STAGE_1.id,
            micSource = "CMF SCO",
            pcm = pcm,
            rssiRaw = rssi,
            accelRaw = List(40) { i -> if (i % 2 == 0) 0.08f else 0.02f },
            wifiRssiDelta = 2,
            touchEventCount = 0,
        )
        assertEquals(DspFeatureExtractor.ENVELOPE_BINS, sample.audioEnvelope.size)
        assertEquals(DspFeatureExtractor.SPECTRUM_BANDS, sample.spectrumBands.size)
        assertEquals(23, sample.rssiSwingDb)
        assertTrue(sample.micRms > 1000f)
        val gate = DspFeatureExtractor.validateQuality(sample, bleConnected = true, isStillLabel = false)
        assertTrue(gate.accepted)
    }

    @Test
    fun leaveOneOutEvaluatesSeparableClassesWithHighAccuracy() {
        val samples = mutableListOf<TrainingSample>()
        fun makeSample(label: String, rms: Float, swing: Int, curve: List<Float>, bands: List<Float>) = TrainingSample(
            label = label,
            stageId = TrainingStage.STAGE_1.id,
            timestampMs = System.currentTimeMillis(),
            micSource = "CMF SCO",
            micRms = rms,
            micPeak = (rms * 3).toInt(),
            rssiSwingDb = swing,
            rssiPoints = curve,
            audioEnvelope = curve,
            spectrumBands = bands,
            accelEnvelope = List(16) { 0.1f },
            accelVariance = 0.02f,
            zcr = 0.1f,
            dopplerEnergy = 0.2f,
            wifiRssiDelta = 0,
            touchEventCount = 0,
        )

        repeat(4) { i ->
            samples.add(
                makeSample(
                    "a",
                    rms = 200f + i * 5f,
                    swing = 22,
                    curve = List(16) { idx -> idx / 15f },
                    bands = listOf(1f, 0.8f, 0.2f, 0.1f, 0.1f, 0.1f, 0.1f, 0.1f),
                )
            )
            samples.add(
                makeSample(
                    "b",
                    rms = 50f + i * 3f,
                    swing = 10,
                    curve = List(16) { idx -> 1f - idx / 15f },
                    bands = listOf(0.1f, 0.1f, 0.2f, 0.6f, 0.9f, 0.8f, 0.2f, 0.1f),
                )
            )
        }

        val report = HandwritingClassifier.leaveOneOutEvaluate(samples)
        assertNotNull(report)
        assertEquals(8, report!!.evaluatedCount)
        assertEquals(100f, report.accuracyPercent, 0.01f)
    }

    @Test
    fun wordPriorSuggestsStage1WordsByPrefix() {
        val suggestions = WordPriorEngine.suggest("ca", TrainingStage.STAGE_1)
        assertTrue(suggestions.contains("cab"))
        assertTrue(suggestions.contains("cafe"))
    }
}
