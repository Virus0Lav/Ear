package com.example.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.MicHealthState
import com.example.data.MicSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

data class AudioUiSnapshot(
    val source: MicSource = MicSource.NONE,
    val health: MicHealthState = MicHealthState.OFF,
    val currentRms: Float = 0f,
    val currentPeak: Int = 0,
    val rmsSparkline: List<Float> = emptyList(),
    val warmupElapsedSec: Int = 0,
    val silenceElapsedSec: Int = 0,
    val scoRoutingNote: String = "Idle",
    val isRunning: Boolean = false,
)

class AudioFrictionEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onLog: (channel: String, tag: String, message: String, hex: String) -> Unit,
) {
    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        private const val RING_BUFFER_SECONDS = 8
        private const val RING_BUFFER_SIZE = SAMPLE_RATE_HZ * RING_BUFFER_SECONDS
        private const val FRAME_SIZE = 1600 // 100 ms chunks at 16 kHz
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val ringBuffer = ShortArray(RING_BUFFER_SIZE)
    private val ringLock = Any()
    private var writePos = 0
    private var totalWritten = 0L

    private val rmsHistory = ArrayDeque<Float>(60)
    private val _state = MutableStateFlow(AudioUiSnapshot())
    val state: StateFlow<AudioUiSnapshot> = _state.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start(preferBluetoothSco: Boolean = true) {
        if (!hasRecordPermission()) {
            _state.update {
                it.copy(
                    source = MicSource.NONE,
                    health = MicHealthState.PERMISSION_REQUIRED,
                    scoRoutingNote = "RECORD_AUDIO permission chahiye",
                    isRunning = false,
                )
            }
            return
        }
        stop()

        val routingResult = if (preferBluetoothSco) routeToBluetoothSco() else {
            clearScoRoute()
            MicSource.PHONE_FALLBACK to "Phone mic active (table friction @ 15–20 cm)"
        }
        val activeSource = routingResult.first
        val routingNote = routingResult.second

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            _state.update {
                it.copy(
                    source = MicSource.NONE,
                    health = MicHealthState.ERROR,
                    scoRoutingNote = "16kHz PCM buffer init failed",
                    isRunning = false,
                )
            }
            return
        }

        val audioSourceType = if (activeSource == MicSource.CMF_SCO) {
            MediaRecorder.AudioSource.VOICE_COMMUNICATION
        } else {
            MediaRecorder.AudioSource.MIC
        }

        val recorder = try {
            AudioRecord(
                audioSourceType,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, FRAME_SIZE * 4),
            )
        } catch (t: Exception) {
            _state.update {
                it.copy(
                    source = MicSource.NONE,
                    health = MicHealthState.ERROR,
                    scoRoutingNote = "AudioRecord error: ${t.message}",
                    isRunning = false,
                )
            }
            onLog("SCO", "INIT_ERR", "AudioRecord creation failed: ${t.message}", "")
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            _state.update {
                it.copy(
                    source = MicSource.NONE,
                    health = MicHealthState.ERROR,
                    scoRoutingNote = "AudioRecord state uninitialized",
                    isRunning = false,
                )
            }
            return
        }

        audioRecord = recorder
        val sessionStartMs = System.currentTimeMillis()
        var lastNonZeroMs = 0L

        synchronized(ringLock) {
            writePos = 0
            totalWritten = 0L
        }
        synchronized(rmsHistory) { rmsHistory.clear() }

        _state.update {
            it.copy(
                source = activeSource,
                health = if (activeSource == MicSource.CMF_SCO) MicHealthState.WARMING_UP else MicHealthState.WARMING_UP,
                scoRoutingNote = routingNote,
                warmupElapsedSec = 0,
                silenceElapsedSec = 0,
                isRunning = true,
            )
        }
        onLog("SCO", "SESSION_START", "Persistent 16kHz ring buffer started ($activeSource): $routingNote", "")

        recordJob = scope.launch(Dispatchers.IO) {
            try {
                recorder.startRecording()
            } catch (t: Exception) {
                _state.update {
                    it.copy(health = MicHealthState.ERROR, scoRoutingNote = "startRecording failed: ${t.message}", isRunning = false)
                }
                return@launch
            }

            val chunk = ShortArray(FRAME_SIZE)
            while (isActive) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    var sumSq = 0.0
                    var peak = 0
                    synchronized(ringLock) {
                        for (i in 0 until read) {
                            val s = chunk[i]
                            ringBuffer[writePos] = s
                            writePos = (writePos + 1) % RING_BUFFER_SIZE
                            totalWritten++
                            val av = abs(s.toInt())
                            if (av > peak) peak = av
                            sumSq += s.toDouble() * s.toDouble()
                        }
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val now = System.currentTimeMillis()
                    if (rms > 0.5f) {
                        lastNonZeroMs = now
                    }
                    val elapsedSec = ((now - sessionStartMs) / 1000L).toInt()
                    val silenceSec = if (lastNonZeroMs == 0L) elapsedSec else ((now - lastNonZeroMs) / 1000L).toInt()

                    val health = when {
                        rms > 0.5f -> MicHealthState.LIVE
                        silenceSec >= 8 -> MicHealthState.SILENT_WARNING
                        else -> MicHealthState.WARMING_UP
                    }

                    val sparkSnapshot: List<Float>
                    synchronized(rmsHistory) {
                        rmsHistory.addLast(rms)
                        while (rmsHistory.size > 48) rmsHistory.removeFirst()
                        sparkSnapshot = rmsHistory.toList()
                    }

                    _state.update { prev ->
                        prev.copy(
                            health = health,
                            currentRms = rms,
                            currentPeak = peak,
                            rmsSparkline = sparkSnapshot,
                            warmupElapsedSec = elapsedSec,
                            silenceElapsedSec = silenceSec,
                        )
                    }
                }
            }
        }
    }

    fun stop() {
        recordJob?.cancel()
        recordJob = null
        audioRecord?.let { rec ->
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (_: Exception) {
            }
            try {
                rec.release()
            } catch (_: Exception) {
            }
        }
        audioRecord = null
        clearScoRoute()
        _state.update {
            it.copy(
                health = MicHealthState.OFF,
                source = MicSource.NONE,
                currentRms = 0f,
                currentPeak = 0,
                isRunning = false,
                scoRoutingNote = "Mic session stopped",
            )
        }
    }

    fun switchToPhoneMic() {
        onLog("SCO", "FALLBACK", "Switching to Phone Mic fallback (15–20 cm table friction)", "")
        start(preferBluetoothSco = false)
    }

    fun sliceRecentSamples(durationMs: Int = 2000): ShortArray {
        val count = ((SAMPLE_RATE_HZ * durationMs) / 1000).coerceIn(1, RING_BUFFER_SIZE)
        val out = ShortArray(count)
        synchronized(ringLock) {
            val available = totalWritten.coerceAtMost(count.toLong()).toInt()
            if (available == 0) return ShortArray(0)
            val start = (writePos - available + RING_BUFFER_SIZE) % RING_BUFFER_SIZE
            val destOffset = count - available
            for (i in 0 until available) {
                out[destOffset + i] = ringBuffer[(start + i) % RING_BUFFER_SIZE]
            }
        }
        return out
    }

    private fun routeToBluetoothSco(): Pair<MicSource, String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scoDevice = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
            if (scoDevice != null) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                val ok = audioManager.setCommunicationDevice(scoDevice)
                if (ok) {
                    MicSource.CMF_SCO to "SCO routed to ${scoDevice.productName} (warmup ~5s)"
                } else {
                    onLog("SCO", "ROUTE_FALSE", "setCommunicationDevice(bt) returned FALSE — falling back to Phone Mic", "")
                    audioManager.mode = AudioManager.MODE_NORMAL
                    MicSource.PHONE_FALLBACK to "setCommunicationDevice=FALSE → Phone Mic fallback"
                }
            } else {
                onLog("SCO", "NO_SCO_DEV", "No TYPE_BLUETOOTH_SCO device available — using Phone Mic", "")
                MicSource.PHONE_FALLBACK to "No SCO earbud found → Phone Mic fallback"
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.startBluetoothSco()
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = true
            MicSource.CMF_SCO to "Legacy Bluetooth SCO requested (warmup ~5s)"
        }
    }

    private fun clearScoRoute() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    fun release() = stop()
}
