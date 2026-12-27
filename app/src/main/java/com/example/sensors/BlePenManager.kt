package com.example.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.BleConnectionState
import com.example.data.BleDeviceItem
import com.example.data.FastPairStatus
import com.example.data.GattCharacteristicInfo
import com.example.data.GattServiceInfo
import com.example.data.HexEventRecord
import com.example.data.PenWriteUuids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class BleUiSnapshot(
    val connectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedName: String = "",
    val connectedAddress: String = "",
    val latestRssiDbm: Int? = null,
    val rssiSparkline: List<Float> = emptyList(),
    val rssiSampleRateHz: Float = 0f,
    val discoveredDevices: List<BleDeviceItem> = emptyList(),
    val gattServices: List<GattServiceInfo> = emptyList(),
    val vendorNotifyEnabled: Boolean = false,
    val vendorTouchEvents: List<HexEventRecord> = emptyList(),
    val vendorTouchCount: Int = 0,
    val fastPairStatus: FastPairStatus = FastPairStatus(),
    val activeActionTag: String = "Untagged",
    val statusMessage: String = "Ready to scan CMF Buds 2",
    val cmfOnlyFilter: Boolean = false,
)

data class TimestampedRssi(val timestampMs: Long, val rssiDbm: Int)

@SuppressLint("MissingPermission")
class BlePenManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onLog: (channel: String, tag: String, message: String, hex: String) -> Unit,
) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(BleUiSnapshot())
    val state: StateFlow<BleUiSnapshot> = _state.asStateFlow()

    private val scanDeviceCache = mutableMapOf<String, BluetoothDevice>()
    private val deviceListMap = mutableMapOf<String, BleDeviceItem>()
    private val rssiHistory = ArrayDeque<TimestampedRssi>(120)
    private val touchTimestamps = ArrayDeque<Long>(60)
    private val eventIdGen = AtomicLong(1L)
    private val connectingGuard = AtomicBoolean(false)
    private val descriptorQueue = ArrayDeque<Pair<BluetoothGattCharacteristic, String>>()

    private var activeGatt: BluetoothGatt? = null
    private var rssiPollJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var isScanning = false

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun setActionTag(tag: String) {
        _state.update { it.copy(activeActionTag = tag) }
    }

    fun setCmfOnlyFilter(enabled: Boolean) {
        _state.update { it.copy(cmfOnlyFilter = enabled) }
    }

    fun refreshPairedDevices() {
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.PERMISSION_REQUIRED,
                    statusMessage = "Bluetooth permission grant karo",
                )
            }
            return
        }
        val adapter = bluetoothAdapter ?: return
        try {
            val bonded = adapter.bondedDevices.orEmpty()
            for (device in bonded) {
                val addr = device.address ?: continue
                if (!deviceListMap.containsKey(addr)) {
                    val name = device.name ?: "Paired Device"
                    deviceListMap[addr] = BleDeviceItem(
                        name = name,
                        address = addr,
                        rssi = 0,
                        isScanResult = false,
                        isCmfBuds = isCmfName(name),
                        isBonded = true,
                    )
                }
            }
            publishDevices()
        } catch (t: SecurityException) {
            onLog("BLE", "SEC_ERR", "Cannot read bonded devices: ${t.message}", "")
        }
    }

    fun startScan(autoConnectCmf: Boolean = false) {
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.PERMISSION_REQUIRED,
                    statusMessage = "BLE Scan & Connect permission chahiye",
                )
            }
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.BLUETOOTH_OFF,
                    statusMessage = "Bluetooth OFF hai — pehle enable karo",
                )
            }
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "BLE scanner unavailable on this device",
                )
            }
            return
        }
        stopScan()
        refreshPairedDevices()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        autoConnectPending = autoConnectCmf
        isScanning = true
        _state.update {
            it.copy(
                connectionState = if (activeGatt != null) BleConnectionState.CONNECTED else BleConnectionState.SCANNING,
                statusMessage = if (autoConnectCmf) "CMF Buds 2 dhoondh raha hoon…" else "Scanning nearby BLE devices…",
            )
        }
        onLog("BLE", "SCAN_START", "Started BLE low-latency scan (autoConnectCmf=$autoConnectCmf)", "")

        try {
            scanner.startScan(null, settings, scanCallback)
        } catch (t: Exception) {
            isScanning = false
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "Scan error: ${t.message}",
                )
            }
            onLog("BLE", "SCAN_ERR", "startScan failed: ${t.message}", "")
            return
        }

        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(14_000L)
            if (isScanning) {
                stopScan()
                if (activeGatt == null) {
                    _state.update {
                        it.copy(
                            connectionState = BleConnectionState.DISCONNECTED,
                            statusMessage = if (it.discoveredDevices.any { d -> d.isCmfBuds && d.isScanResult }) {
                                "Scan complete — CMF Buds 2 mila!"
                            } else {
                                "Scan complete — CMF Buds 2 BLE advert nahi mila"
                            },
                        )
                    }
                }
            }
        }
    }

    @Volatile
    private var autoConnectPending = false

    fun stopScan() {
        scanTimeoutJob?.cancel()
        if (!isScanning) return
        isScanning = false
        autoConnectPending = false
        if (hasBlePermissions()) {
            try {
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
            } catch (_: Exception) {
            }
        }
        if (activeGatt == null && !connectingGuard.get()) {
            _state.update {
                if (it.connectionState == BleConnectionState.SCANNING) {
                    it.copy(connectionState = BleConnectionState.DISCONNECTED, statusMessage = "Scan stopped")
                } else it
            }
        }
    }

    fun connectByAddress(address: String) {
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(connectionState = BleConnectionState.PERMISSION_REQUIRED, statusMessage = "Permission missing")
            }
            return
        }
        val scanDevice = scanDeviceCache[address]
        if (scanDevice == null) {
            // Classic paired MAC causes GATT status 147 timeout on CMF Buds 2
            val msg = "Classic paired MAC skipped (status 147 timeout). Pehle BLE SCAN result select karo."
            _state.update { it.copy(statusMessage = msg) }
            onLog("BLE", "CLASSIC_REJECTED", "Refused classic MAC $address to prevent GATT 147 timeout", "")
            return
        }
        if (!connectingGuard.compareAndSet(false, true)) {
            onLog("BLE", "CONNECT_SKIP", "Duplicate connect ignored for $address", "")
            return
        }
        stopScan()
        activeGatt?.let {
            try {
                it.disconnect()
                it.close()
            } catch (_: Exception) {
            }
            activeGatt = null
        }

        val name = deviceListMap[address]?.name ?: scanDevice.name ?: "BLE Device"
        _state.update {
            it.copy(
                connectionState = BleConnectionState.CONNECTING,
                connectedName = name,
                connectedAddress = address,
                gattServices = emptyList(),
                vendorNotifyEnabled = false,
                statusMessage = "Connecting to $name ($address)…",
            )
        }
        onLog("BLE", "GATT_CONNECT", "Connecting to BLE scan device $name [$address]", "")

        try {
            activeGatt = scanDevice.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (t: Exception) {
            connectingGuard.set(false)
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "Connect failed: ${t.message}",
                )
            }
            onLog("BLE", "GATT_ERR", "connectGatt threw: ${t.message}", "")
        }
    }

    fun disconnect() {
        stopScan()
        rssiPollJob?.cancel()
        descriptorQueue.clear()
        connectingGuard.set(false)
        activeGatt?.let { gatt ->
            try {
                gatt.disconnect()
                gatt.close()
            } catch (_: Exception) {
            }
        }
        activeGatt = null
        synchronized(rssiHistory) { rssiHistory.clear() }
        _state.update {
            it.copy(
                connectionState = BleConnectionState.DISCONNECTED,
                connectedName = "",
                connectedAddress = "",
                latestRssiDbm = null,
                rssiSparkline = emptyList(),
                gattServices = emptyList(),
                vendorNotifyEnabled = false,
                statusMessage = "Disconnected",
            )
        }
        onLog("BLE", "DISCONNECTED", "User disconnected GATT session", "")
    }

    fun clearTouchLogs() {
        synchronized(touchTimestamps) { touchTimestamps.clear() }
        _state.update {
            it.copy(vendorTouchEvents = emptyList(), vendorTouchCount = 0)
        }
    }

    fun sliceRecentRssi(durationMs: Long = 2000L): List<Int> {
        val now = System.currentTimeMillis()
        val cutoff = now - durationMs
        return synchronized(rssiHistory) {
            rssiHistory.filter { it.timestampMs >= cutoff }.map { it.rssiDbm }
        }
    }

    fun countRecentTouchEvents(durationMs: Long = 2000L): Int {
        val cutoff = System.currentTimeMillis() - durationMs
        return synchronized(touchTimestamps) {
            touchTimestamps.count { it >= cutoff }
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val addr = device.address ?: return
            val advName = result.scanRecord?.deviceName ?: run {
                try {
                    device.name
                } catch (_: SecurityException) {
                    null
                }
            } ?: "Unknown BLE"
            val isCmf = isCmfName(advName)
            val isBonded = try {
                device.bondState == BluetoothDevice.BOND_BONDED
            } catch (_: SecurityException) {
                false
            }

            scanDeviceCache[addr] = device
            deviceListMap[addr] = BleDeviceItem(
                name = advName,
                address = addr,
                rssi = result.rssi,
                isScanResult = true,
                isCmfBuds = isCmf,
                isBonded = isBonded,
                lastSeenMs = System.currentTimeMillis(),
            )
            publishDevices()

            if (isCmf && autoConnectPending && activeGatt == null && !connectingGuard.get()) {
                autoConnectPending = false
                onLog("BLE", "CMF_FOUND", "Auto-connecting CMF Buds 2 scan advert $addr (rssi=${result.rssi})", "")
                connectByAddress(addr)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _state.update {
                it.copy(
                    connectionState = BleConnectionState.ERROR,
                    statusMessage = "BLE scan failed (code=$errorCode)",
                )
            }
            onLog("BLE", "SCAN_FAIL", "ScanCallback failed with code=$errorCode", "")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectingGuard.set(false)
                    onLog("BLE", "CONNECTED", "GATT connected (status=$status) to ${gatt.device.address}, discovering services…", "")
                    _state.update {
                        it.copy(
                            connectionState = BleConnectionState.CONNECTED,
                            statusMessage = "Connected — discovering GATT…",
                        )
                    }
                    try {
                        gatt.discoverServices()
                    } catch (t: Exception) {
                        onLog("BLE", "DISC_ERR", "discoverServices failed: ${t.message}", "")
                    }
                    startRssiPolling(gatt)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectingGuard.set(false)
                    rssiPollJob?.cancel()
                    descriptorQueue.clear()
                    val statusNote = if (status == 147) " (status 147 timeout — classic MAC?)" else " (status=$status)"
                    onLog("BLE", "DISCONNECTED", "GATT disconnected$statusNote", "")
                    try {
                        gatt.close()
                    } catch (_: Exception) {
                    }
                    activeGatt = null
                    _state.update {
                        it.copy(
                            connectionState = BleConnectionState.DISCONNECTED,
                            vendorNotifyEnabled = false,
                            latestRssiDbm = null,
                            statusMessage = "Disconnected$statusNote",
                        )
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onLog("BLE", "DISC_FAIL", "Service discovery failed status=$status", "")
                return
            }
            descriptorQueue.clear()
            val mappedServices = gatt.services.map { service ->
                val sUuid = service.uuid.toString().lowercase()
                val sLabel = when (sUuid) {
                    PenWriteUuids.GAP_SERVICE -> "GAP (Generic Access)"
                    PenWriteUuids.GATT_SERVICE -> "GATT (Generic Attribute)"
                    PenWriteUuids.FAST_PAIR_SERVICE -> "Google Fast Pair (status/battery)"
                    PenWriteUuids.NEARBY_SERVICE -> "Google Nearby"
                    PenWriteUuids.VENDOR_SERVICE -> "VENDOR (Nothing/CMF control)"
                    else -> "Service ${PenWriteUuids.shortUuid(sUuid)}"
                }
                val chars = service.characteristics.map { ch ->
                    val cUuid = ch.uuid.toString().lowercase()
                    val role = when (cUuid) {
                        PenWriteUuids.VENDOR_TOUCH_CHAR -> "TOUCH / IN-EAR (notify)"
                        PenWriteUuids.FAST_PAIR_NOTIFY -> "FAST PAIR ONLY (no touch count)"
                        PenWriteUuids.FAST_PAIR_RW -> "Fast Pair read/write"
                        else -> "Characteristic"
                    }
                    if (cUuid == PenWriteUuids.VENDOR_TOUCH_CHAR || cUuid == PenWriteUuids.FAST_PAIR_NOTIFY) {
                        descriptorQueue.addLast(ch to cUuid)
                    }
                    GattCharacteristicInfo(
                        uuid = cUuid,
                        properties = ch.properties,
                        propertyLabels = formatProperties(ch.properties),
                        channelRole = role,
                    )
                }
                GattServiceInfo(uuid = sUuid, label = sLabel, characteristics = chars)
            }
            _state.update {
                it.copy(
                    gattServices = mappedServices,
                    statusMessage = "GATT ready (${mappedServices.size} services)",
                )
            }
            onLog("BLE", "GATT_MAP", "Discovered ${mappedServices.size} services on ${gatt.device.address}", "")
            enableNextNotification(gatt)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            val charUuid = descriptor.characteristic?.uuid?.toString()?.lowercase().orEmpty()
            onLog("BLE", "CCCD_WRITE", "00002902 on ${PenWriteUuids.shortUuid(charUuid)} status=$status", "")
            if (charUuid == PenWriteUuids.VENDOR_TOUCH_CHAR && status == BluetoothGatt.GATT_SUCCESS) {
                _state.update { it.copy(vendorNotifyEnabled = true) }
            }
            enableNextNotification(gatt)
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val now = System.currentTimeMillis()
            val spark: List<Float>
            val rateHz: Float
            synchronized(rssiHistory) {
                rssiHistory.addLast(TimestampedRssi(now, rssi))
                while (rssiHistory.size > 80) rssiHistory.removeFirst()
                val recent = rssiHistory.takeLast(40)
                spark = recent.map { it.rssiDbm.toFloat() }
                rateHz = if (recent.size >= 2) {
                    val spanSec = ((recent.last().timestampMs - recent.first().timestampMs) / 1000f).coerceAtLeast(0.15f)
                    (recent.size - 1) / spanSec
                } else 0f
            }
            _state.update {
                it.copy(
                    latestRssiDbm = rssi,
                    rssiSparkline = spark,
                    rssiSampleRateHz = rateHz,
                )
            }
        }

        @Deprecated("Legacy API < 33 callback")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                handleCharacteristicPayload(characteristic.uuid.toString().lowercase(), characteristic.value ?: ByteArray(0))
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            handleCharacteristicPayload(characteristic.uuid.toString().lowercase(), value)
        }
    }

    private fun handleCharacteristicPayload(charUuid: String, value: ByteArray) {
        val hex = value.joinToString(" ") { "%02x".format(it) }
        val now = System.currentTimeMillis()

        // Isolate Fast Pair ca235943 from vendor touch events
        if (charUuid == PenWriteUuids.FAST_PAIR_NOTIFY) {
            val parsed = parseFastPairBattery(value)
            val record = HexEventRecord(
                id = eventIdGen.getAndIncrement(),
                timestampMs = now,
                sourceUuid = "ca235943",
                payloadHex = hex,
                actionTag = "FAST_PAIR",
                isFastPairTraffic = true,
            )
            _state.update { snapshot ->
                snapshot.copy(
                    fastPairStatus = snapshot.fastPairStatus.copy(
                        batteryLeft = parsed.first ?: snapshot.fastPairStatus.batteryLeft,
                        batteryRight = parsed.second ?: snapshot.fastPairStatus.batteryRight,
                        batteryCase = parsed.third ?: snapshot.fastPairStatus.batteryCase,
                        lastHex = hex,
                        packetCount = snapshot.fastPairStatus.packetCount + 1,
                        lastUpdatedMs = now,
                    ),
                    vendorTouchEvents = (listOf(record) + snapshot.vendorTouchEvents).take(40),
                )
            }
            onLog("FAST_PAIR", "CA235943", "Status/battery packet (not counted as touch)", hex)
            return
        }

        if (charUuid == PenWriteUuids.VENDOR_TOUCH_CHAR) {
            val tag = _state.value.activeActionTag
            synchronized(touchTimestamps) {
                touchTimestamps.addLast(now)
                while (touchTimestamps.size > 60) touchTimestamps.removeFirst()
            }
            val record = HexEventRecord(
                id = eventIdGen.getAndIncrement(),
                timestampMs = now,
                sourceUuid = "77777777",
                payloadHex = hex,
                actionTag = tag,
                isFastPairTraffic = false,
            )
            _state.update { snapshot ->
                snapshot.copy(
                    vendorTouchCount = snapshot.vendorTouchCount + 1,
                    vendorTouchEvents = (listOf(record) + snapshot.vendorTouchEvents).take(40),
                )
            }
            onLog("VENDOR_7777", tag.uppercase().replace(" ", "_"), "Vendor touch/in-ear payload", hex)
        }
    }

    private fun enableNextNotification(gatt: BluetoothGatt) {
        val next = descriptorQueue.removeFirstOrNull() ?: return
        val (characteristic, _) = next
        try {
            gatt.setCharacteristicNotification(characteristic, true)
            val cccd = characteristic.getDescriptor(UUID.fromString(PenWriteUuids.CCCD))
            if (cccd != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            } else {
                enableNextNotification(gatt)
            }
        } catch (t: Exception) {
            onLog("BLE", "NOTIFY_ERR", "Failed enabling notify: ${t.message}", "")
            enableNextNotification(gatt)
        }
    }

    private fun startRssiPolling(gatt: BluetoothGatt) {
        rssiPollJob?.cancel()
        rssiPollJob = scope.launch {
            while (isActive && activeGatt === gatt) {
                try {
                    gatt.readRemoteRssi()
                } catch (_: Exception) {
                }
                delay(150L) // ~13-17 points per 2-second sample
            }
        }
    }

    private fun publishDevices() {
        val sorted = deviceListMap.values.sortedWith(
            compareByDescending<BleDeviceItem> { it.isCmfBuds && it.isScanResult }
                .thenByDescending { it.isCmfBuds }
                .thenByDescending { it.isScanResult }
                .thenByDescending { if (it.rssi == 0) -200 else it.rssi }
        )
        _state.update { it.copy(discoveredDevices = sorted) }
    }

    private fun parseFastPairBattery(bytes: ByteArray): Triple<Int?, Int?, Int?> {
        // Best-effort parse for Google Fast Pair battery notification frames when present
        if (bytes.size >= 4 && (bytes[0].toInt() and 0xFF) == 0x55) {
            val pcts = bytes.drop(3).map { it.toInt() and 0x7F }.filter { it in 1..100 }
            if (pcts.size >= 3) return Triple(pcts[0], pcts[1], pcts[2])
        }
        return Triple(null, null, null)
    }

    private fun isCmfName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.contains("cmf") || lower.contains("buds 2") || lower.contains("nothing")
    }

    private fun formatProperties(props: Int): String = buildList {
        if (props and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("READ")
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("WRITE")
        if (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("WNR")
        if (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("NOTIFY")
        if (props and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("IND")
    }.joinToString("+").ifBlank { "props=$props" }

    fun release() {
        disconnect()
    }
}
