package com.example.ml

import com.example.data.QualityGateResult
import com.example.data.QualityRejectReason
import com.example.data.TrainingSample
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

object DspFeatureExtractor {
    const val ENVELOPE_BINS = 16
    const val SPECTRUM_BANDS = 8
    private const val FFT_SIZE = 512

    fun extractSample(
        label: String,
        stageId: String,
        micSource: String,
        pcm: ShortArray,
        rssiRaw: List<Int>,
        accelRaw: List<Float>,
        wifiRssiDelta: Int,
        touchEventCount: Int,
        sampleRateHz: Int = 16_000,
    ): TrainingSample {
        val (rms, peak, zcr) = computeAudioStats(pcm)
        val audioEnv = computeAudioEnvelope(pcm, ENVELOPE_BINS)
        val spectrum = computeLogSpectrumBands(pcm, sampleRateHz, SPECTRUM_BANDS)
        val dopplerEnergy = spectrum.takeLast(2).average().toFloat()

        val rssiSwing = if (rssiRaw.size >= 2) {
            (rssiRaw.maxOrNull() ?: 0) - (rssiRaw.minOrNull() ?: 0)
        } else 0
        val rssiResampled = resampleAndNormalize(rssiRaw.map { it.toFloat() }, ENVELOPE_BINS)

        val accelEnv = resampleFloats(accelRaw, ENVELOPE_BINS)
        val accelVar = computeVariance(accelRaw)

        return TrainingSample(
            label = label,
            stageId = stageId,
            timestampMs = System.currentTimeMillis(),
            micSource = micSource,
            micRms = rms,
            micPeak = peak,
            rssiSwingDb = rssiSwing,
            rssiPoints = rssiResampled,
            audioEnvelope = normalizeEnvelope(audioEnv),
            spectrumBands = spectrum,
            accelEnvelope = normalizeEnvelope(accelEnv),
            accelVariance = accelVar,
            zcr = zcr,
            dopplerEnergy = dopplerEnergy,
            wifiRssiDelta = wifiRssiDelta,
            touchEventCount = touchEventCount,
            durationMs = 2000,
        )
    }

    fun validateQuality(
        sample: TrainingSample,
        bleConnected: Boolean,
        isStillLabel: Boolean,
    ): QualityGateResult {
        if (isStillLabel) {
            return QualityGateResult(
                accepted = true,
                micRms = sample.micRms,
                rssiSwingDb = sample.rssiSwingDb,
                accelVariance = sample.accelVariance,
            )
        }
        if (sample.micRms < 0.5f && sample.micPeak == 0) {
            return QualityGateResult(
                accepted = false,
                reason = QualityRejectReason.SILENT_MIC,
                micRms = sample.micRms,
                rssiSwingDb = sample.rssiSwingDb,
                accelVariance = sample.accelVariance,
            )
        }
        val hasMotion = sample.rssiSwingDb >= 2 || sample.accelVariance >= 0.002f
        if (bleConnected && !hasMotion) {
            return QualityGateResult(
                accepted = false,
                reason = QualityRejectReason.FLAT_RSSI,
                micRms = sample.micRms,
                rssiSwingDb = sample.rssiSwingDb,
                accelVariance = sample.accelVariance,
            )
        }
        if (sample.micRms < 2f && !hasMotion) {
            return QualityGateResult(
                accepted = false,
                reason = QualityRejectReason.LOW_SIGNAL,
                micRms = sample.micRms,
                rssiSwingDb = sample.rssiSwingDb,
                accelVariance = sample.accelVariance,
            )
        }
        return QualityGateResult(
            accepted = true,
            micRms = sample.micRms,
            rssiSwingDb = sample.rssiSwingDb,
            accelVariance = sample.accelVariance,
        )
    }

    private fun computeAudioStats(pcm: ShortArray): Triple<Float, Int, Float> {
        if (pcm.isEmpty()) return Triple(0f, 0, 0f)
        var sumSq = 0.0
        var peak = 0
        var zeroCrossings = 0
        var prev = pcm[0].toInt()
        for (s in pcm) {
            val v = s.toInt()
            val av = if (v < 0) -v else v
            if (av > peak) peak = av
            sumSq += v.toDouble() * v.toDouble()
            if ((v >= 0 && prev < 0) || (v < 0 && prev >= 0)) zeroCrossings++
            prev = v
        }
        val rms = sqrt(sumSq / pcm.size).toFloat()
        val zcr = zeroCrossings.toFloat() / pcm.size.toFloat()
        return Triple(rms, peak, zcr)
    }

    private fun computeAudioEnvelope(pcm: ShortArray, bins: Int): List<Float> {
        if (pcm.isEmpty()) return List(bins) { 0f }
        val binSize = (pcm.size / bins).coerceAtLeast(1)
        return List(bins) { b ->
            val start = b * binSize
            val end = if (b == bins - 1) pcm.size else ((b + 1) * binSize).coerceAtMost(pcm.size)
            if (start >= end) 0f else {
                var sumSq = 0.0
                for (i in start until end) {
                    val v = pcm[i].toDouble()
                    sumSq += v * v
                }
                sqrt(sumSq / (end - start)).toFloat()
            }
        }
    }

    /**
     * Computes 8 log-spaced frequency band energies (MFCC-inspired filterbank) using
     * an iterative Cooley-Tukey radix-2 FFT with a Hann window.
     */
    fun computeLogSpectrumBands(pcm: ShortArray, sampleRateHz: Int, bandCount: Int): List<Float> {
        if (pcm.size < FFT_SIZE) return List(bandCount) { 0f }
        val bands = FloatArray(bandCount)
        val hop = ((pcm.size - FFT_SIZE) / 8).coerceAtLeast(FFT_SIZE / 2)
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val window = DoubleArray(FFT_SIZE) { i -> 0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1))) }

        // Logarithmic band boundaries between 100 Hz and Nyquist (sampleRate/2)
        val minFreq = 100.0
        val maxFreq = (sampleRateHz / 2.0).coerceAtLeast(1000.0)
        val logMin = ln(minFreq)
        val logMax = ln(maxFreq)
        val halfBins = FFT_SIZE / 2
        val binFreqStep = sampleRateHz.toDouble() / FFT_SIZE

        var frameCount = 0
        var offset = 0
        while (offset + FFT_SIZE <= pcm.size) {
            for (i in 0 until FFT_SIZE) {
                real[i] = (pcm[offset + i].toDouble() / 32768.0) * window[i]
                imag[i] = 0.0
            }
            fftInPlace(real, imag)

            for (k in 1 until halfBins) {
                val freq = k * binFreqStep
                if (freq < minFreq || freq > maxFreq) continue
                val ratio = ((ln(freq) - logMin) / (logMax - logMin)).coerceIn(0.0, 0.9999)
                val b = (ratio * bandCount).toInt()
                val mag = sqrt(real[k] * real[k] + imag[k] * imag[k])
                bands[b] += mag.toFloat()
            }
            frameCount++
            offset += hop
        }

        if (frameCount == 0) return List(bandCount) { 0f }
        return bands.map { e -> ln(1.0 + (e / frameCount).toDouble()).toFloat() }
    }

    private fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenR = cos(ang)
            val wLenI = kotlin.math.sin(ang)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wR - imag[i + k + len / 2] * wI
                    val vI = real[i + k + len / 2] * wI + imag[i + k + len / 2] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }

    fun resampleAndNormalize(values: List<Float>, targetSize: Int): List<Float> {
        val resampled = resampleFloats(values, targetSize)
        return normalizeEnvelope(resampled)
    }

    fun resampleFloats(values: List<Float>, targetSize: Int): List<Float> {
        if (values.isEmpty()) return List(targetSize) { 0f }
        if (values.size == 1) return List(targetSize) { values[0] }
        return List(targetSize) { idx ->
            val pos = idx.toFloat() * (values.size - 1) / (targetSize - 1).coerceAtLeast(1)
            val lo = pos.toInt().coerceIn(0, values.size - 1)
            val hi = (lo + 1).coerceIn(0, values.size - 1)
            val frac = pos - lo
            values[lo] * (1f - frac) + values[hi] * frac
        }
    }

    private fun normalizeEnvelope(values: List<Float>): List<Float> {
        if (values.isEmpty()) return values
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 0f
        val range = max - min
        if (range < 1e-5f) return List(values.size) { 0f }
        return values.map { (it - min) / range }
    }

    private fun computeVariance(values: List<Float>): Float {
        if (values.size < 2) return 0f
        val mean = values.average().toFloat()
        var sum = 0f
        for (v in values) {
            val d = v - mean
            sum += d * d
        }
        return sum / values.size
    }
}
