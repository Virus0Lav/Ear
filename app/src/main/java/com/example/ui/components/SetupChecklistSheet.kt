package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BleConnectionState
import com.example.data.BleDeviceItem
import com.example.data.MicHealthState
import com.example.data.MicSource
import com.example.sensors.AudioUiSnapshot
import com.example.sensors.BleUiSnapshot
import com.example.sensors.ToneEngineState
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupChecklistSheet(
    bluetoothEnabled: Boolean,
    inEarOffChecked: Boolean,
    phoneSteadyChecked: Boolean,
    bleState: BleUiSnapshot,
    audioState: AudioUiSnapshot,
    toneState: ToneEngineState,
    onToggleInEarOff: () -> Unit,
    onTogglePhoneSteady: () -> Unit,
    onRequestPermissionsAndScan: () -> Unit,
    onConnectDevice: (BleDeviceItem) -> Unit,
    onStartScoMic: () -> Unit,
    onSwitchPhoneMic: () -> Unit,
    onRefreshVolume: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianCard,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.action_setup_checklist),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "Pen ready karne ke liye 4 quick checks",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_setup_sheet_button")) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                        tint = TextSecondary,
                    )
                }
            }

            // 4 Tap-to-Verify Pre-Flight Cards
            ChecklistRow(
                icon = Icons.Rounded.Bluetooth,
                title = "Bluetooth Enabled",
                subtitle = if (bluetoothEnabled) "Ready for BLE scan" else "Settings me Bluetooth ON karo",
                checked = bluetoothEnabled,
                onClick = onRequestPermissionsAndScan,
            )
            ChecklistRow(
                icon = Icons.Rounded.HeadsetOff,
                title = "Nothing X In-Ear Detection OFF",
                subtitle = "Earbud pen me hai — case se bahar rakho, tap to verify",
                checked = inEarOffChecked,
                onClick = onToggleInEarOff,
            )
            ChecklistRow(
                icon = Icons.Rounded.VolumeUp,
                title = "Media Volume 100% (17 kHz tone)",
                subtitle = "Current: ${toneState.mediaVolumePercent}% — tap to refresh",
                checked = toneState.mediaVolumePercent >= 90,
                onClick = onRefreshVolume,
            )
            ChecklistRow(
                icon = Icons.Rounded.PhoneAndroid,
                title = "Phone Flat on Table (15–20 cm)",
                subtitle = "Phone hile bina rakho, paper ke paas — tap to verify",
                checked = phoneSteadyChecked,
                onClick = onTogglePhoneSteady,
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Smart Connect Button & BLE Scan Status
            Button(
                onClick = onRequestPermissionsAndScan,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("connect_cmf_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentCyan,
                    contentColor = ObsidianCanvas,
                ),
            ) {
                Icon(Icons.Rounded.BluetoothSearching, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (bleState.connectionState == BleConnectionState.SCANNING) {
                        "Scanning CMF Buds 2…"
                    } else {
                        stringResource(R.string.action_connect_cmf)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }

            if (bleState.statusMessage.isNotBlank()) {
                Text(
                    text = bleState.statusMessage,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (bleState.connectionState == BleConnectionState.CONNECTED) AccentEmerald else TextSecondary
                    ),
                )
            }

            // Discovered BLE scan devices highlighting CMF Buds 2
            val cmfOrScan = bleState.discoveredDevices.take(5)
            if (cmfOrScan.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (dev in cmfOrScan) {
                        Surface(
                            onClick = { onConnectDevice(dev) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = if (dev.isCmfBuds && dev.isScanResult) AccentCyan.copy(alpha = 0.12f) else ObsidianElevated,
                            border = BorderStroke(
                                1.dp,
                                if (dev.isCmfBuds && dev.isScanResult) AccentCyan else ObsidianBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = dev.name,
                                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary),
                                        )
                                        StatusPill(
                                            label = if (dev.isScanResult) "SCAN" else "PAIRED",
                                            accent = if (dev.isScanResult) AccentEmerald else AccentAmber,
                                        )
                                    }
                                    Text(
                                        text = if (dev.isScanResult) {
                                            "${dev.address}  •  ${dev.rssi} dBm"
                                        } else {
                                            "${dev.address}  •  Classic MAC (status 147)"
                                        },
                                        style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                                    )
                                }
                                Text(
                                    text = if (dev.isScanResult) "Connect" else "Skip",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = if (dev.isScanResult) AccentCyan else TextSecondary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Live 5-second SCO Mic Warmup Progress Box
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, ObsidianBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val micAccent = when (audioState.health) {
                        MicHealthState.LIVE -> AccentEmerald
                        MicHealthState.WARMING_UP -> AccentAmber
                        MicHealthState.SILENT_WARNING, MicHealthState.ERROR -> AccentCoral
                        else -> TextSecondary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = micAccent, modifier = Modifier.size(18.dp))
                            Text("Mic Warmup Status", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill(
                            label = when (audioState.health) {
                                MicHealthState.LIVE -> "MIC LIVE"
                                MicHealthState.WARMING_UP -> "WARMUP ${audioState.warmupElapsedSec}s"
                                MicHealthState.SILENT_WARNING -> "SILENT ${audioState.silenceElapsedSec}s"
                                MicHealthState.PERMISSION_REQUIRED -> "PERM NEEDED"
                                MicHealthState.ERROR -> "MIC ERROR"
                                MicHealthState.OFF -> "OFF"
                            },
                            accent = micAccent,
                            pulsing = audioState.health == MicHealthState.WARMING_UP,
                        )
                    }
                    if (audioState.health == MicHealthState.WARMING_UP) {
                        LinearProgressIndicator(
                            progress = { (audioState.warmupElapsedSec / 5f).coerceIn(0.08f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = AccentAmber,
                            trackColor = ObsidianBorder,
                        )
                    }
                    Text(
                        text = if (audioState.health == MicHealthState.SILENT_WARNING) {
                            stringResource(R.string.hint_mic_silent_warning)
                        } else {
                            "${audioState.scoRoutingNote} • RMS=${"%.0f".format(audioState.currentRms)}"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onStartScoMic,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("start_sco_mic_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Start CMF SCO", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onSwitchPhoneMic,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("switch_phone_mic_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (audioState.source == MicSource.PHONE_FALLBACK) AccentEmerald else ObsidianBorder,
                            ),
                        ) {
                            Text("Phone Mic", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (checked) AccentEmerald.copy(alpha = 0.55f) else ObsidianBorder,
        label = "checkBorder",
    )
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (checked) AccentEmerald.copy(alpha = 0.16f) else ObsidianCard),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) AccentEmerald else AccentCyan,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                )
            }
            Icon(
                imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (checked) "Verified" else "Not verified",
                tint = if (checked) AccentEmerald else TextSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun WarningBanner(
    message: String,
    accent: Color = AccentAmber,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(color = accent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }
    }
}
