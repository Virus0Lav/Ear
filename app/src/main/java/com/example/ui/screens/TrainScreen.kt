package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MicHealthState
import com.example.data.TrainingSample
import com.example.data.TrainingStage
import com.example.sensors.AudioUiSnapshot
import com.example.sensors.BleUiSnapshot
import com.example.ui.PenWriteUiState
import com.example.ui.components.CaptureRingButton
import com.example.ui.components.PenWriteCard
import com.example.ui.components.SignalSparkline
import com.example.ui.components.StatusPill
import com.example.ui.components.WarningBanner
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TrainScreen(
    uiState: PenWriteUiState,
    bleState: BleUiSnapshot,
    audioState: AudioUiSnapshot,
    allSamples: List<TrainingSample>,
    onSelectStage: (TrainingStage) -> Unit,
    onSelectLabel: (String) -> Unit,
    onRecordSample: () -> Unit,
    onDeleteLast: () -> Unit,
    onClearLabel: () -> Unit,
    onStartScoMic: () -> Unit,
    onSwitchPhoneMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    val stage = uiState.activeStage
    val countsByLabel = remember(allSamples) {
        allSamples.groupingBy { it.label }.eachCount()
    }
    val activeLabel = uiState.selectedTrainLabel
    val activeCount = countsByLabel[activeLabel] ?: 0
    val weakestLabel = uiState.confusionReport?.weakestLabel
    val stageTotal = stage.labels.sumOf { (countsByLabel[it] ?: 0).coerceAtMost(stage.targetPerLabel) }
    val stageGoal = stage.labels.size * stage.targetPerLabel

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = ObsidianElevated,
            title = { Text("Clear '$activeLabel' samples?") },
            text = { Text("Is label ke saare $activeCount local samples delete ho jayenge.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearLabel()
                    },
                    modifier = Modifier.testTag("confirm_clear_label_button"),
                ) {
                    Text("Delete", color = AccentCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header & Stage selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Guided Calibration", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "$stageTotal / $stageGoal target samples • Auto-advance ON",
                    style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                )
            }
            StatusPill(
                label = when (audioState.health) {
                    MicHealthState.LIVE -> "MIC LIVE"
                    MicHealthState.WARMING_UP -> "WARMUP ${audioState.warmupElapsedSec}s"
                    MicHealthState.SILENT_WARNING -> "SILENT"
                    else -> audioState.source.badge
                },
                accent = when (audioState.health) {
                    MicHealthState.LIVE -> AccentEmerald
                    MicHealthState.WARMING_UP -> AccentAmber
                    MicHealthState.SILENT_WARNING, MicHealthState.ERROR -> AccentCoral
                    else -> TextSecondary
                },
                pulsing = audioState.health == MicHealthState.WARMING_UP,
                onClick = if (!audioState.isRunning) onStartScoMic else null,
            )
        }

        // Stage Progression Chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (s in TrainingStage.entries) {
                FilterChip(
                    selected = stage == s,
                    onClick = { onSelectStage(s) },
                    label = { Text(s.title) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = AccentCyan,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = stage == s,
                        selectedBorderColor = AccentCyan,
                        borderColor = ObsidianBorder,
                    ),
                    modifier = Modifier.testTag("stage_chip_${s.id}"),
                )
            }
        }

        // Letter Selector Rail with mini progress badges
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (lbl in stage.labels) {
                val count = countsByLabel[lbl] ?: 0
                val isComplete = count >= stage.targetPerLabel
                val isSelected = lbl == activeLabel
                val isWeak = lbl == weakestLabel && !isSelected

                val borderColor = when {
                    isSelected -> AccentCyan
                    isWeak -> AccentAmber
                    isComplete -> AccentEmerald.copy(alpha = 0.55f)
                    else -> ObsidianBorder
                }
                val bgColor = when {
                    isSelected -> AccentCyan.copy(alpha = 0.16f)
                    isWeak -> AccentAmber.copy(alpha = 0.12f)
                    isComplete -> AccentEmerald.copy(alpha = 0.10f)
                    else -> ObsidianElevated
                }
                Surface(
                    onClick = { onSelectLabel(lbl) },
                    shape = RoundedCornerShape(16.dp),
                    color = bgColor,
                    border = BorderStroke(if (isSelected) 1.6.dp else 1.dp, borderColor),
                    modifier = Modifier.testTag("train_label_chip_$lbl"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (lbl == "still") "STILL" else if (lbl == "space") "SPC" else lbl,
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = if (isSelected) AccentCyan else if (isWeak) AccentAmber else TextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "$count/${stage.targetPerLabel}",
                            style = MonoNumericStyle.copy(
                                fontSize = 10.sp,
                                color = if (isComplete) AccentEmerald else TextSecondary,
                            ),
                        )
                    }
                }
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

        // Live Signal Strip: dual sparklines
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SignalSparkline(
                values = audioState.rmsSparkline,
                accent = AccentEmerald,
                title = "Mic Friction",
                valueText = "${"%.0f".format(audioState.currentRms)} RMS",
                minValue = 0f,
                contentDesc = stringResource(R.string.cd_mic_sparkline),
                modifier = Modifier.weight(1f),
            )
            SignalSparkline(
                values = bleState.rssiSparkline,
                accent = AccentCyan,
                title = "BLE RSSI",
                valueText = bleState.latestRssiDbm?.let { "$it dBm" } ?: "—",
                minValue = -95f,
                maxValue = -35f,
                contentDesc = stringResource(R.string.cd_rssi_sparkline),
                modifier = Modifier.weight(1f),
            )
        }

        // Active Target Prompt Card & 2s Capture Ring
        PenWriteCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = when (activeLabel) {
                        "still" -> "Pen bilkul steady rakho (2s)"
                        "space" -> "Space gesture karo (2s)"
                        else -> "Bada ~15 cm printed '$activeLabel' likho"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary),
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = if (activeLabel == "still") "·" else if (activeLabel == "space") "␣" else activeLabel,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 64.sp,
                        color = AccentCyan,
                    ),
                )

                LinearProgressIndicator(
                    progress = { (activeCount.toFloat() / stage.targetPerLabel).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(0.75f).height(6.dp).clip(RoundedCornerShape(4.dp)),
                    color = if (activeCount >= stage.targetPerLabel) AccentEmerald else AccentCyan,
                    trackColor = ObsidianBorder,
                )
                Text(
                    text = "$activeCount of ${stage.targetPerLabel} valid samples",
                    style = MonoNumericStyle.copy(fontSize = 12.sp, color = TextSecondary),
                )

                Spacer(modifier = Modifier.height(4.dp))

                CaptureRingButton(
                    isCapturing = uiState.isCapturing && uiState.captureMode == "train",
                    progress = uiState.captureProgress,
                    primaryLabel = if (uiState.isCapturing && uiState.captureMode == "train") "LIKHO…" else "RECORD",
                    secondaryLabel = if (uiState.isCapturing && uiState.captureMode == "train") {
                        "${"%.1f".format((1f - uiState.captureProgress) * 2f)}s"
                    } else "2.0s WINDOW",
                    accent = AccentCyan,
                    size = 160.dp,
                    testTag = "train_record_button",
                    onClick = onRecordSample,
                )

                // Instant Quality Gate feedback
                val msg = uiState.lastSavedMessage
                val gate = uiState.lastQualityGate
                if (msg != null && gate != null) {
                    val accent = if (gate.accepted) AccentEmerald else AccentCoral
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (gate.accepted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = accent,
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            )
                        }
                    }
                }
            }
        }

        // Safe Bottom Edge Undo & Clear Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onDeleteLast,
                enabled = activeCount > 0,
                modifier = Modifier.weight(1f).height(50.dp).testTag("train_delete_last_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Undo, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_delete_last), maxLines = 1)
            }
            OutlinedButton(
                onClick = { showClearConfirm = true },
                enabled = activeCount > 0,
                modifier = Modifier.weight(1f).height(50.dp).testTag("train_clear_label_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (activeCount > 0) AccentCoral.copy(alpha = 0.5f) else ObsidianBorder),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = if (activeCount > 0) AccentCoral else TextSecondary)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    stringResource(R.string.action_clear_label),
                    color = if (activeCount > 0) AccentCoral else TextSecondary,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
