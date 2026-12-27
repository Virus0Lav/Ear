package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

data class PhoneSensorsSnapshot(
    val accelMagnitude: Float = 0f,
    val accelVariance: Float = 0f,
    val wifiRssiDbm: Int = -127,
    val wifiRssiDelta: Int = 0,
    val wifiConnected: Boolean = false,
)

data class TimestampedAccel(val timestampMs: Long, val magnitude: Float)

class PhoneSensorFusion(
    private val context: Context,
    private val scope: CoroutineScope,
) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val gravity = FloatArray(3)
    private val accelHistory = ArrayDeque<TimestampedAccel>(500)
    private val wifiHistory = ArrayDeque<Pair<Long, Int>>(40)

    private val _state = MutableStateFlow(PhoneSensorsSnapshot())
    val state: StateFlow<PhoneSensorsSnapshot> = _state.asStateFlow()

    private var wifiPollJob: Job? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        wifiPollJob = scope.launch {
            while (isActive) {
                pollWifiRssi()
                delay(500L)
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        sensorManager.unregisterListener(this)
        wifiPollJob?.cancel()
        wifiPollJob = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val alpha = 0.8f
        gravity[0] = alpha * gravity[0] + (1 - alpha) * event.values[0]
        gravity[1] = alpha * gravity[1] + (1 - alpha) * event.values[1]
        gravity[2] = alpha * gravity[2] + (1 - alpha) * event.values[2]

        val lx = event.values[0] - gravity[0]
        val ly = event.values[1] - gravity[1]
        val lz = event.values[2] - gravity[2]
        val mag = sqrt(lx * lx + ly * ly + lz * lz)

        val now = System.currentTimeMillis()
        val variance: Float
        synchronized(accelHistory) {
            accelHistory.addLast(TimestampedAccel(now, mag))
            while (accelHistory.size > 400) accelHistory.removeFirst()
            val recent = accelHistory.filter { it.timestampMs >= now - 2000L }.map { it.magnitude }
            variance = computeVariance(recent)
        }
        _state.update { it.copy(accelMagnitude = mag, accelVariance = variance) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun sliceRecentAccel(durationMs: Long = 2000L): List<Float> {
        val cutoff = System.currentTimeMillis() - durationMs
        return synchronized(accelHistory) {
            accelHistory.filter { it.timestampMs >= cutoff }.map { it.magnitude }
        }
    }

    fun recentWifiDelta(durationMs: Long = 2000L): Int {
        val cutoff = System.currentTimeMillis() - durationMs
        val vals = synchronized(wifiHistory) {
            wifiHistory.filter { it.first >= cutoff && it.second > -127 }.map { it.second }
        }
        if (vals.size < 2) return 0
        return (vals.maxOrNull() ?: 0) - (vals.minOrNull() ?: 0)
    }

    private fun pollWifiRssi() {
        val rssi = readWifiRssiSafely()
        val connected = rssi > -127
        val now = System.currentTimeMillis()
        val delta: Int
        synchronized(wifiHistory) {
            wifiHistory.addLast(now to rssi)
            while (wifiHistory.size > 30) wifiHistory.removeFirst()
            val valid = wifiHistory.filter { it.first >= now - 4000L && it.second > -127 }.map { it.second }
            delta = if (valid.size >= 2) (valid.maxOrNull() ?: 0) - (valid.minOrNull() ?: 0) else 0
        }
        _state.update {
            it.copy(
                wifiRssiDbm = rssi,
                wifiRssiDelta = delta,
                wifiConnected = connected,
            )
        }
    }

    private fun readWifiRssiSafely(): Int {
        return try {
            val activeNet = connectivityManager.activeNetwork ?: return -127
            val caps = connectivityManager.getNetworkCapabilities(activeNet) ?: return -127
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return -127
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps.transportInfo as? WifiInfo
            } else {
                @Suppress("DEPRECATION")
                wifiManager.connectionInfo
            }
            val rssi = info?.rssi ?: -127
            if (rssi <= -127 || rssi >= 0) -127 else rssi
        } catch (_: Exception) {
            -127
        }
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

    fun release() = stop()
}
