package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BleConnectionState
import com.example.data.BleDeviceItem
import com.example.data.ConfusionReport
import com.example.data.DiagnosticLogEntity
import com.example.data.PenWriteUuids
import com.example.data.TrainingSample
import com.example.sensors.BleUiSnapshot
import com.example.sensors.PhoneSensorsSnapshot
import com.example.sensors.ToneEngineState
import com.example.ui.PenWriteUiState
import com.example.ui.components.MetricBadge
import com.example.ui.components.PenWriteCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WarningBanner
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val vendorActionTags = listOf("Untagged", "Single Tap", "Double Tap", "Hold", "In-Ear", "Out-of-Ear", "Case")

@Composable
fun ProbeScreen(
    uiState: PenWriteUiState,
    bleState: BleUiSnapshot,
    toneState: ToneEngineState,
    phoneSensors: PhoneSensorsSnapshot,
    allSamples: List<TrainingSample>,
    logs: List<DiagnosticLogEntity>,
    onReevaluate: () -> Unit,
    onScanBle: () -> Unit,
    onStopScan: () -> Unit,
    onToggleCmfFilter: () -> Unit,
    onConnectDevice: (BleDeviceItem) -> Unit,
    onDisconnect: () -> Unit,
    onSelectActionTag: (String) -> Unit,
    onClearTouchLogs: () -> Unit,
    onToggleTone17kHz: () -> Unit,
    onShareLogs: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRawLogs by remember { mutableStateOf(false) }
    var showGattMap by remember { mutableStateOf(true) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Accuracy & Probe", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "LOO-CV • Confusion Matrix • BLE / 77777777",
                    style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                )
            }
            IconButton(onClick = onShareLogs, modifier = Modifier.testTag("probe_share_logs_button")) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share_logs), tint = AccentCyan)
            }
        }

        // LOO-CV Accuracy Hero Card & Confusion Matrix
        PenWriteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Leave-One-Out Accuracy", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = uiState.confusionReport?.let {
                            "${it.correctCount} / ${it.evaluatedCount} correct • Top pair: ${it.topConfusedPair ?: "None"}"
                        } ?: "Kam se kam 2 samples record karo",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                    )
                }
                OutlinedButton(
                    onClick = onReevaluate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("probe_reevaluate_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Eval", maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            uiState.confusionReport?.let { report ->
                Text(
                    text = "${"%.1f".format(report.accuracyPercent)}%",
                    style = MaterialTheme.typography.displayMedium.copy(
                        color = if (report.accuracyPercent >= 85f) AccentEmerald else if (report.accuracyPercent >= 60f) AccentAmber else AccentCoral,
                    ),
                )
                Spacer(modifier = Modifier.height(10.dp))
                ConfusionMatrixGrid(report = report)
            }
        }

        // Per-Letter RSSI Trajectory Sparklines
        if (allSamples.isNotEmpty()) {
            PenWriteCard(modifier = Modifier.fillMaxWidth()) {
                Text("Per-Letter Mean RSSI Trajectory", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Normalized shape across 2s window (13–17 BLE polls)",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                )
                Spacer(modifier = Modifier.height(10.dp))
                val grouped = remember(allSamples) {
                    allSamples.filter { it.rssiPoints.size >= 2 }.groupBy { it.label }
                }
                if (grouped.isEmpty()) {
                    Text(
                        text = "Abhi koi BLE RSSI trajectory saved nahi hai — CMF Buds 2 connect karke record karo.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                    )
                } else {
                    val palette = listOf(AccentCyan, AccentEmerald, AccentAmber, AccentCoral, AccentIndigo, Color(0xFF38BDF8))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        grouped.entries.forEachIndexed { idx, (label, samples) ->
                            val bins = samples.first().rssiPoints.size
                            val meanCurve = List(bins) { b ->
                                samples.map { it.rssiPoints.getOrElse(b) { 0f } }.average().toFloat()
                            }
                            val accent = palette[idx % palette.size]
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianElevated,
                                border = BorderStroke(1.dp, ObsidianBorder),
                            ) {
                                Column(
                                    modifier = Modifier.width(106.dp).padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(label, style = MaterialTheme.typography.titleMedium.copy(color = accent))
                                        Text("n=${samples.size}", style = MonoNumericStyle.copy(fontSize = 10.sp, color = TextSecondary))
                                    }
                                    Canvas(modifier = Modifier.fillMaxWidth().height(34.dp)) {
                                        val w = size.width
                                        val h = size.height
                                        val path = Path()
                                        val step = w / (meanCurve.size - 1).coerceAtLeast(1)
                                        meanCurve.forEachIndexed { i, v ->
                                            val x = i * step
                                            val y = h - (v.coerceIn(0f, 1f) * (h - 4f)) - 2f
                                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                        }
                                        drawPath(path, color = accent, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 17 kHz Speaker Tone & Phone-Side Sensors
        PenWriteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AccentCyan)
                    Column {
                        Text("17 kHz Tone & Phone Sensors", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Media vol: ${toneState.mediaVolumePercent}% • Non-root safe",
                            style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                        )
                    }
                }
                Switch(
                    checked = toneState.isPlaying,
                    onCheckedChange = { onToggleTone17kHz() },
                    modifier = Modifier.testTag("toggle_17khz_switch"),
                )
            }
            if (toneState.mediaVolumePercent < 80) {
                Spacer(modifier = Modifier.height(8.dp))
                WarningBanner(message = stringResource(R.string.hint_volume_low), accent = AccentAmber)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricBadge(
                    label = "Accel Var",
                    value = "%.4f".format(phoneSensors.accelVariance),
                    accent = AccentCyan,
                    modifier = Modifier.weight(1f),
                )
                MetricBadge(
                    label = "WiFi RSSI",
                    value = if (phoneSensors.wifiConnected) "${phoneSensors.wifiRssiDbm}" else "-127",
                    accent = if (phoneSensors.wifiConnected) AccentEmerald else TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                MetricBadge(
                    label = "WiFi Δ",
                    value = "${phoneSensors.wifiRssiDelta} dB",
                    accent = AccentIndigo,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // BLE Scan & GATT Inspector
        PenWriteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("BLE Scan & GATT Inspector", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = bleState.statusMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilterChip(
                    selected = bleState.cmfOnlyFilter,
                    onClick = onToggleCmfFilter,
                    label = { Text("CMF") },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = if (bleState.connectionState == BleConnectionState.SCANNING) onStopScan else onScanBle,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("probe_scan_ble_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = ObsidianCanvas),
                ) {
                    Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (bleState.connectionState == BleConnectionState.SCANNING) "Stop" else "Scan BLE")
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = bleState.connectionState == BleConnectionState.CONNECTED,
                    modifier = Modifier.weight(0.8f).height(48.dp).testTag("probe_disconnect_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Disconnect", maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.hint_ble_classic_warning),
                style = MaterialTheme.typography.bodyMedium.copy(color = AccentAmber),
            )
            Spacer(modifier = Modifier.height(8.dp))

            val visibleDevices = if (bleState.cmfOnlyFilter) {
                bleState.discoveredDevices.filter { it.isCmfBuds }
            } else {
                bleState.discoveredDevices
            }
            if (visibleDevices.isEmpty()) {
                Text(
                    text = "No BLE devices scanned yet.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (dev in visibleDevices.take(10)) {
                        Surface(
                            onClick = { onConnectDevice(dev) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (dev.isCmfBuds && dev.isScanResult) AccentCyan.copy(alpha = 0.12f) else ObsidianElevated,
                            border = BorderStroke(1.dp, if (dev.isCmfBuds && dev.isScanResult) AccentCyan else ObsidianBorder),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(dev.name, style = MaterialTheme.typography.labelLarge.copy(color = TextPrimary), maxLines = 1)
                                        StatusPill(
                                            label = if (dev.isScanResult) "SCAN" else "PAIRED",
                                            accent = if (dev.isScanResult) AccentEmerald else AccentAmber,
                                        )
                                    }
                                    Text(
                                        text = if (dev.isScanResult) "${dev.address}  •  ${dev.rssi} dBm" else dev.address,
                                        style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                                    )
                                }
                                Text(
                                    text = if (dev.isScanResult) "Connect" else "147!",
                                    style = MonoNumericStyle.copy(
                                        fontSize = 11.sp,
                                        color = if (dev.isScanResult) AccentCyan else AccentCoral,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (bleState.gattServices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { showGattMap = !showGattMap }.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("GATT Service Map (${bleState.gattServices.size})", style = MaterialTheme.typography.labelLarge.copy(color = AccentCyan))
                    Icon(if (showGattMap) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = AccentCyan)
                }
                AnimatedVisibility(visible = showGattMap) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (svc in bleState.gattServices) {
                            val isVendor = svc.uuid == PenWriteUuids.VENDOR_SERVICE
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isVendor) AccentCyan.copy(alpha = 0.08f) else ObsidianElevated,
                                border = BorderStroke(1.dp, if (isVendor) AccentCyan.copy(alpha = 0.5f) else ObsidianBorder),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text(
                                        text = "${PenWriteUuids.shortUuid(svc.uuid)} • ${svc.label}",
                                        style = MonoNumericStyle.copy(fontSize = 11.sp, color = if (isVendor) AccentCyan else TextPrimary),
                                    )
                                    for (ch in svc.characteristics) {
                                        Text(
                                            text = "  ${PenWriteUuids.shortUuid(ch.uuid)} [${ch.propertyLabels}] ${ch.channelRole}",
                                            style = MonoNumericStyle.copy(fontSize = 10.sp, color = TextSecondary),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Vendor 77777777 Hex Payload Logger + Fast Pair isolation notice
        PenWriteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vendor 77777777 Hex Logger", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Touch events: ${bleState.vendorTouchCount} • Fast Pair pkts: ${bleState.fastPairStatus.packetCount}",
                        style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                    )
                }
                OutlinedButton(
                    onClick = onClearTouchLogs,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Clear")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.hint_fast_pair_note),
                style = MaterialTheme.typography.bodyMedium.copy(color = AccentAmber),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (tag in vendorActionTags) {
                    FilterChip(
                        selected = bleState.activeActionTag == tag,
                        onClick = { onSelectActionTag(tag) },
                        label = { Text(tag, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (bleState.vendorTouchEvents.isEmpty()) {
                Text(
                    text = "No vendor 77777777 or Fast Pair packets captured yet.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (ev in bleState.vendorTouchEvents.take(12)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = timeFmt.format(Date(ev.timestampMs)),
                                style = MonoNumericStyle.copy(fontSize = 10.sp, color = TextSecondary),
                            )
                            Text(
                                text = if (ev.isFastPairTraffic) "FP" else ev.actionTag.take(8),
                                style = MonoNumericStyle.copy(
                                    fontSize = 10.sp,
                                    color = if (ev.isFastPairTraffic) AccentAmber else AccentEmerald,
                                ),
                            )
                            Text(
                                text = ev.payloadHex,
                                style = MonoNumericStyle.copy(fontSize = 10.sp, color = TextPrimary),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Raw System Logs
        PenWriteCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showRawLogs = !showRawLogs }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Raw Diagnostic Logs (${logs.size})", style = MaterialTheme.typography.titleMedium)
                Icon(if (showRawLogs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = TextSecondary)
            }
            AnimatedVisibility(visible = showRawLogs) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onShareLogs, modifier = Modifier.height(48.dp)) { Text("Export") }
                        OutlinedButton(onClick = onClearLogs, modifier = Modifier.height(48.dp)) { Text("Clear Logs") }
                    }
                    for (entry in logs.take(40)) {
                        Text(
                            text = "[${timeFmt.format(Date(entry.timestampMs))}] ${entry.channel}/${entry.tag}: ${entry.message}" +
                                if (entry.payloadHex.isNotBlank()) " [${entry.payloadHex}]" else "",
                            style = MonoNumericStyle.copy(fontSize = 10.sp, color = TextSecondary),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ConfusionMatrixGrid(report: ConfusionReport) {
    val labels = report.labels
    val maxVal = report.matrix.flatten().maxOrNull()?.coerceAtLeast(1) ?: 1
    Column(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Header row
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(modifier = Modifier.width(42.dp))
            for (c in labels) {
                Text(
                    text = c.take(3),
                    style = MonoNumericStyle.copy(fontSize = 10.sp, color = TextSecondary),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(36.dp),
                )
            }
        }
        for (r in labels.indices) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = labels[r].take(4),
                    style = MonoNumericStyle.copy(fontSize = 10.sp, color = AccentCyan),
                    modifier = Modifier.width(42.dp),
                )
                for (c in labels.indices) {
                    val v = report.matrix[r][c]
                    val ratio = v.toFloat() / maxVal
                    val cellColor = when {
                        v == 0 -> ObsidianElevated
                        r == c -> AccentEmerald.copy(alpha = 0.25f + ratio * 0.65f)
                        else -> AccentCoral.copy(alpha = 0.25f + ratio * 0.65f)
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(cellColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (v > 0) "$v" else "·",
                            style = MonoNumericStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = if (v > 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (v > 0) TextPrimary else TextSecondary.copy(alpha = 0.5f),
                            ),
                        )
                    }
                }
            }
        }
    }
}
