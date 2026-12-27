package com.example.ml

import com.example.data.ConfusionReport
import com.example.data.PredictionCandidate
import com.example.data.PredictionResult
import com.example.data.TrainingSample
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

object HandwritingClassifier {
    private const val K_NEIGHBORS = 3
    const val LOW_CONFIDENCE_THRESHOLD = 0.52f

    private data class NormStats(val means: FloatArray, val stds: FloatArray)

    fun predict(
        query: TrainingSample,
        trainingSet: List<TrainingSample>,
    ): PredictionResult? {
        if (trainingSet.isEmpty()) return null
        val stats = computeNormStats(trainingSet)
        val qVec = scalarVector(query)

        val distances = trainingSet.map { candidate ->
            candidate.label to fusedDistance(query, qVec, candidate, scalarVector(candidate), stats)
        }.sortedBy { it.second }

        val topK = distances.take(K_NEIGHBORS.coerceAtMost(distances.size))
        val byLabelMinDist = distances.groupBy { it.first }
            .mapValues { (_, pairs) -> pairs.minOf { it.second } }

        // Distance-weighted vote over k-nearest neighbors
        val labelVotes = mutableMapOf<String, Float>()
        for ((label, dist) in topK) {
            val weight = 1f / (dist + 0.08f)
            labelVotes[label] = (labelVotes[label] ?: 0f) + weight
        }

        val logits = labelVotes.mapValues { exp(-((byLabelMinDist[it.key] ?: 1f) * 1.15)).toFloat() * it.value }
        val sumExp = logits.values.sum().coerceAtLeast(1e-6f)
        val candidates = logits.entries
            .map { (label, score) ->
                PredictionCandidate(
                    label = label,
                    probability = (score / sumExp).coerceIn(0f, 1f),
                    distance = byLabelMinDist[label] ?: 0f,
                )
            }
            .sortedByDescending { it.probability }
            .take(4)

        val top = candidates.first()
        return PredictionResult(
            topLabel = top.label,
            confidence = top.probability,
            candidates = candidates,
            isLowConfidence = top.probability < LOW_CONFIDENCE_THRESHOLD,
            micRms = query.micRms,
            rssiSwingDb = query.rssiSwingDb,
            accelVariance = query.accelVariance,
        )
    }

    /**
     * Computes exact Leave-One-Out Cross-Validation accuracy and confusion matrix
     * over the user's real recorded samples.
     */
    fun leaveOneOutEvaluate(samples: List<TrainingSample>): ConfusionReport? {
        if (samples.size < 2) return null
        val labels = samples.map { it.label }.distinct().sorted()
        val labelIndex = labels.withIndex().associate { it.value to it.index }
        val n = labels.size
        val matrix = Array(n) { IntArray(n) }

        var correct = 0
        for (i in samples.indices) {
            val holdout = samples[i]
            val rest = ArrayList<TrainingSample>(samples.size - 1)
            for (j in samples.indices) {
                if (i != j) rest.add(samples[j])
            }
            val pred = predict(holdout, rest) ?: continue
            val r = labelIndex[holdout.label] ?: continue
            val c = labelIndex[pred.topLabel] ?: continue
            matrix[r][c]++
            if (pred.topLabel == holdout.label) correct++
        }

        val perLabelRecall = mutableMapOf<String, Float>()
        var weakestLabel: String? = null
        var weakestRecall = Float.MAX_VALUE
        for (r in 0 until n) {
            val rowSum = matrix[r].sum()
            val recall = if (rowSum > 0) matrix[r][r].toFloat() / rowSum else 0f
            perLabelRecall[labels[r]] = recall
            if (rowSum > 0 && recall < weakestRecall) {
                weakestRecall = recall
                weakestLabel = labels[r]
            }
        }

        // Find top symmetric confusion pair
        var topPair: String? = null
        var topPairCount = 0
        for (r in 0 until n) {
            for (c in (r + 1) until n) {
                val err = matrix[r][c] + matrix[c][r]
                if (err > topPairCount) {
                    topPairCount = err
                    topPair = "${labels[r]} ↔ ${labels[c]} ($err)"
                }
            }
        }

        return ConfusionReport(
            evaluatedCount = samples.size,
            correctCount = correct,
            accuracyPercent = (correct * 100f) / samples.size,
            labels = labels,
            matrix = matrix.map { it.toList() },
            perLabelRecall = perLabelRecall,
            topConfusedPair = topPair,
            weakestLabel = if (weakestRecall < 0.99f) weakestLabel else null,
        )
    }

    private fun fusedDistance(
        a: TrainingSample,
        aVec: FloatArray,
        b: TrainingSample,
        bVec: FloatArray,
        stats: NormStats,
    ): Float {
        // Z-score Euclidean over scalar + spectral descriptors
        var sqSum = 0f
        for (i in aVec.indices) {
            val za = (aVec[i] - stats.means[i]) / stats.stds[i]
            val zb = (bVec[i] - stats.means[i]) / stats.stds[i]
            val d = za - zb
            sqSum += d * d
        }
        val scalarDist = sqrt(sqSum / aVec.size.coerceAtLeast(1))

        // Dynamic Time Warping over temporal friction, RSSI & vibration trajectories
        val audioDtw = dtwDistance(a.audioEnvelope, b.audioEnvelope)
        val rssiDtw = dtwDistance(a.rssiPoints, b.rssiPoints)
        val accelDtw = dtwDistance(a.accelEnvelope, b.accelEnvelope)

        return (scalarDist * 0.40f) + (audioDtw * 0.25f) + (rssiDtw * 0.25f) + (accelDtw * 0.10f)
    }

    private fun scalarVector(s: TrainingSample): FloatArray {
        val vec = FloatArray(DspFeatureExtractor.SPECTRUM_BANDS + 7)
        for (i in 0 until DspFeatureExtractor.SPECTRUM_BANDS) {
            vec[i] = s.spectrumBands.getOrElse(i) { 0f }
        }
        val base = DspFeatureExtractor.SPECTRUM_BANDS
        vec[base] = s.micRms / 500f
        vec[base + 1] = s.rssiSwingDb / 25f
        vec[base + 2] = s.accelVariance * 25f
        vec[base + 3] = s.zcr * 10f
        vec[base + 4] = s.dopplerEnergy
        vec[base + 5] = s.wifiRssiDelta / 10f
        vec[base + 6] = s.touchEventCount.toFloat()
        return vec
    }

    private fun computeNormStats(samples: List<TrainingSample>): NormStats {
        val dim = DspFeatureExtractor.SPECTRUM_BANDS + 7
        val means = FloatArray(dim)
        val stds = FloatArray(dim)
        val vecs = samples.map { scalarVector(it) }
        for (v in vecs) {
            for (i in 0 until dim) means[i] += v[i]
        }
        val n = vecs.size.coerceAtLeast(1).toFloat()
        for (i in 0 until dim) means[i] /= n
        for (v in vecs) {
            for (i in 0 until dim) {
                val d = v[i] - means[i]
                stds[i] += d * d
            }
        }
        for (i in 0 until dim) {
            val s = sqrt(stds[i] / n)
            stds[i] = if (s < 0.05f) 1f else s
        }
        return NormStats(means, stds)
    }

    fun dtwDistance(seqA: List<Float>, seqB: List<Float>): Float {
        if (seqA.isEmpty() || seqB.isEmpty()) return 0f
        val n = seqA.size
        val m = seqB.size
        val prev = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
        val curr = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
        prev[0] = 0f

        for (i in 1..n) {
            curr[0] = Float.POSITIVE_INFINITY
            val ai = seqA[i - 1]
            for (j in 1..m) {
                val cost = abs(ai - seqB[j - 1])
                val bestPrev = min(prev[j], min(curr[j - 1], prev[j - 1]))
                curr[j] = cost + bestPrev
            }
            System.arraycopy(curr, 0, prev, 0, m + 1)
        }
        return prev[m] / (n + m).toFloat().coerceAtLeast(1f)
    }
}
