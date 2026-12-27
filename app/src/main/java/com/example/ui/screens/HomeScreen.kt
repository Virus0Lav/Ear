package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BleConnectionState
import com.example.data.MicHealthState
import com.example.data.MicSource
import com.example.sensors.AudioUiSnapshot
import com.example.sensors.BleUiSnapshot
import com.example.ui.PenWriteUiState
import com.example.ui.components.BrandPenEmblem
import com.example.ui.components.MetricBadge
import com.example.ui.components.PenWriteCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WarningBanner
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

@Composable
fun HomeScreen(
    uiState: PenWriteUiState,
    bleState: BleUiSnapshot,
    audioState: AudioUiSnapshot,
    sampleCount: Int,
    onOpenSetup: () -> Unit,
    onNavigateTrain: () -> Unit,
    onNavigateWrite: () -> Unit,
    onNavigateProbe: () -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onShareLogs: () -> Unit,
    onSwitchPhoneMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bleAccent = when (bleState.connectionState) {
        BleConnectionState.CONNECTED -> AccentEmerald
        BleConnectionState.SCANNING, BleConnectionState.CONNECTING -> AccentAmber
        BleConnectionState.BLUETOOTH_OFF, BleConnectionState.ERROR, BleConnectionState.PERMISSION_REQUIRED -> AccentCoral
        BleConnectionState.DISCONNECTED -> TextSecondary
    }

    val micAccent = when (audioState.health) {
        MicHealthState.LIVE -> AccentEmerald
        MicHealthState.WARMING_UP -> AccentAmber
        MicHealthState.SILENT_WARNING, MicHealthState.ERROR, MicHealthState.PERMISSION_REQUIRED -> AccentCoral
        MicHealthState.OFF -> TextSecondary
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Brand Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandPenEmblem(size = 42.dp)
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge.copy(color = TextPrimary),
                    )
                    Text(
                        text = stringResource(R.string.brand_tagline),
                        style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary),
                    )
                }
            }
            StatusPill(
                label = if (bleState.connectionState == BleConnectionState.CONNECTED) {
                    bleState.latestRssiDbm?.let { "$it dBm" } ?: "BLE ON"
                } else "Setup",
                accent = if (bleState.connectionState == BleConnectionState.CONNECTED) AccentCyan else AccentAmber,
                onClick = onOpenSetup,
                modifier = Modifier.testTag("home_setup_pill"),
            )
        }

        // Live Earbud & Mic Telemetry Card
        PenWriteCard(
            onClick = onOpenSetup,
            modifier = Modifier.fillMaxWidth().testTag("home_telemetry_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(bleAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = stringResource(R.string.cd_connection_status),
                            tint = bleAccent,
                        )
                    }
                    Column {
                        Text(
                            text = if (bleState.connectedName.isNotBlank()) bleState.connectedName else "CMF Buds 2 Not Connected",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (bleState.connectedAddress.isNotBlank()) {
                                "SCAN ${bleState.connectedAddress}"
                            } else {
                                "Tap to run Pre-Flight & BLE scan"
                            },
                            style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                        )
                    }
                }
                val fp = bleState.fastPairStatus
                if (fp.batteryLeft != null || fp.batteryRight != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.BatteryStd, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(16.dp))
                        Text(
                            text = "L${fp.batteryLeft ?: "-"}% R${fp.batteryRight ?: "-"}%",
                            style = MonoNumericStyle.copy(fontSize = 11.sp, color = AccentEmerald),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    label = when (audioState.health) {
                        MicHealthState.LIVE -> "MIC LIVE"
                        MicHealthState.WARMING_UP -> "SCO WARMUP ${audioState.warmupElapsedSec}s"
                        MicHealthState.SILENT_WARNING -> "SILENT MIC"
                        MicHealthState.PERMISSION_REQUIRED -> "MIC PERM"
                        MicHealthState.ERROR -> "MIC ERR"
                        MicHealthState.OFF -> "MIC OFF"
                    },
                    accent = micAccent,
                    pulsing = audioState.health == MicHealthState.WARMING_UP,
                )
                StatusPill(
                    label = audioState.source.badge,
                    accent = if (audioState.source == MicSource.CMF_SCO) AccentCyan else if (audioState.source == MicSource.PHONE_FALLBACK) AccentEmerald else TextSecondary,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "RMS ${"%.0f".format(audioState.currentRms)}",
                    style = MonoNumericStyle.copy(fontSize = 12.sp, color = TextSecondary),
                )
            }
        }

        if (audioState.health == MicHealthState.SILENT_WARNING) {
            WarningBanner(
                message = stringResource(R.string.hint_mic_silent_warning),
                accent = AccentCoral,
                actionLabel = "Phone Mic",
                onAction = onSwitchPhoneMic,
            )
        }

        // Primary Hero Action Cards
        HeroActionCard(
            title = "Start Writing",
            subtitle = "Live letter-by-letter text canvas with word suggestions & TTS readback",
            badge = "WRITE MODE",
            icon = Icons.Rounded.Edit,
            gradientStart = Color(0xFF0A2E39),
            gradientEnd = Color(0xFF101925),
            accent = AccentCyan,
            onClick = onNavigateWrite,
            modifier = Modifier.testTag("hero_write_card"),
        )

        HeroActionCard(
            title = "Train My Handwriting",
            subtitle = "${uiState.activeStage.title} • ${uiState.activeStage.subtitle}",
            badge = "GUIDED CALIBRATION",
            icon = Icons.Rounded.ModelTraining,
            gradientStart = Color(0xFF0B2F25),
            gradientEnd = Color(0xFF101925),
            accent = AccentEmerald,
            onClick = onNavigateTrain,
            modifier = Modifier.testTag("hero_train_card"),
        )

        // Model Health Card
        PenWriteCard(
            onClick = onNavigateProbe,
            modifier = Modifier.fillMaxWidth().testTag("model_health_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Model Health (On-Device)",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "100% Offline",
                    style = MaterialTheme.typography.labelSmall.copy(color = AccentEmerald),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricBadge(
                    label = "Real Samples",
                    value = "$sampleCount",
                    accent = AccentCyan,
                    modifier = Modifier.weight(1f),
                )
                MetricBadge(
                    label = "LOO Accuracy",
                    value = uiState.confusionReport?.let { "${"%.1f".format(it.accuracyPercent)}%" } ?: "—%",
                    accent = uiState.confusionReport?.let {
                        if (it.accuracyPercent >= 85f) AccentEmerald else if (it.accuracyPercent >= 60f) AccentAmber else AccentCoral
                    } ?: TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                MetricBadge(
                    label = "Top Confusion",
                    value = uiState.confusionReport?.topConfusedPair ?: "None",
                    accent = if (uiState.confusionReport?.topConfusedPair != null) AccentAmber else TextSecondary,
                    modifier = Modifier.weight(1.1f),
                )
            }
            if (sampleCount == 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.hint_record_first),
                    style = MaterialTheme.typography.bodyMedium.copy(color = AccentAmber),
                )
            }
        }

        // Utility Row: Probe, Backup, Restore, Share Logs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UtilityTile(
                icon = Icons.Rounded.Troubleshoot,
                label = "Probe",
                onClick = onNavigateProbe,
                modifier = Modifier.weight(1f).testTag("util_probe_button"),
            )
            UtilityTile(
                icon = Icons.Rounded.Upload,
                label = "Backup",
                onClick = onBackupJson,
                modifier = Modifier.weight(1f).testTag("util_backup_button"),
            )
            UtilityTile(
                icon = Icons.Rounded.Download,
                label = "Restore",
                onClick = onRestoreJson,
                modifier = Modifier.weight(1f).testTag("util_restore_button"),
            )
            UtilityTile(
                icon = Icons.Rounded.Share,
                label = "Logs",
                onClick = onShareLogs,
                modifier = Modifier.weight(1f).testTag("util_logs_button"),
            )
        }

        // Pre-Flight Checklist shortcut pill
        Surface(
            onClick = onOpenSetup,
            modifier = Modifier.fillMaxWidth().testTag("open_preflight_button"),
            shape = RoundedCornerShape(16.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, ObsidianBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                Text(
                    text = "Pre-Flight Setup & Smart Connect",
                    style = MaterialTheme.typography.labelLarge.copy(color = TextPrimary),
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun HeroActionCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    gradientStart: Color,
    gradientEnd: Color,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(gradientStart, gradientEnd)))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold),
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(color = TextPrimary),
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary),
                    modifier = Modifier.fillMaxWidth(0.92f),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Open Studio",
                        style = MaterialTheme.typography.labelLarge.copy(color = accent),
                    )
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun UtilityTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = AccentCyan, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(color = TextPrimary),
                maxLines = 1,
            )
        }
    }
}
