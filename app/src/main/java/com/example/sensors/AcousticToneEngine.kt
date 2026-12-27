package com.example.sensors

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.sin

data class ToneEngineState(
    val isPlaying: Boolean = false,
    val frequencyHz: Int = 17_000,
    val mediaVolumePercent: Int = 0,
)

class AcousticToneEngine(context: Context) {
    companion object {
        const val SAMPLE_RATE = 48_000
        const val TARGET_FREQ_HZ = 17_000
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var track: AudioTrack? = null

    private val _state = MutableStateFlow(ToneEngineState(mediaVolumePercent = readMediaVolumePercent()))
    val state: StateFlow<ToneEngineState> = _state.asStateFlow()

    fun refreshVolume(): Int {
        val pct = readMediaVolumePercent()
        _state.update { it.copy(mediaVolumePercent = pct) }
        return pct
    }

    fun toggle() {
        if (_state.value.isPlaying) stop() else start()
    }

    fun start() {
        stop()
        try {
            // Exactly integer cycles for click-free looping: 17,000 Hz at 48,000 Hz -> 48 samples = 17 cycles
            val numSamples = SAMPLE_RATE / 10 // 4800 samples = 1700 exact cycles
            val pcm = ShortArray(numSamples)
            val twoPiF = 2.0 * PI * TARGET_FREQ_HZ / SAMPLE_RATE
            for (i in pcm.indices) {
                pcm[i] = (sin(twoPiF * i) * 24_000).toInt().toShort()
            }

            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()

            audioTrack.write(pcm, 0, pcm.size)
            audioTrack.setLoopPoints(0, numSamples, -1)
            audioTrack.play()
            track = audioTrack
            _state.update {
                it.copy(isPlaying = true, mediaVolumePercent = readMediaVolumePercent())
            }
        } catch (_: Exception) {
            _state.update { it.copy(isPlaying = false, mediaVolumePercent = readMediaVolumePercent()) }
        }
    }

    fun stop() {
        track?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            try {
                it.release()
            } catch (_: Exception) {
            }
        }
        track = null
        _state.update { it.copy(isPlaying = false, mediaVolumePercent = readMediaVolumePercent()) }
    }

    private fun readMediaVolumePercent(): Int {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current * 100f) / max).toInt().coerceIn(0, 100)
    }

    fun release() = stop()
}
