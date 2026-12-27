package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MicHealthState
import com.example.data.WrittenTranscriptEntity
import com.example.sensors.AudioUiSnapshot
import com.example.ui.PenWriteUiState
import com.example.ui.components.CaptureRingButton
import com.example.ui.components.PenWriteCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WarningBanner
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun WriteScreen(
    uiState: PenWriteUiState,
    audioState: AudioUiSnapshot,
    sampleCount: Int,
    savedTranscripts: List<WrittenTranscriptEntity>,
    onCaptureLetter: () -> Unit,
    onOverrideLastChar: (String) -> Unit,
    onApplySuggestion: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSpeak: () -> Unit,
    onToggleVoicePrompts: () -> Unit,
    onShareText: (String) -> Unit,
    onSaveTranscript: () -> Unit,
    onDeleteTranscript: (Long) -> Unit,
    onGoToTrain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cursorTransition = rememberInfiniteTransition(label = "cursor")
    val cursorAlpha by cursorTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "cursorAlpha",
    )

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
                Text("Live Writing Studio", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "FREE WRITE • ${uiState.activeStage.title} ($sampleCount samples)",
                    style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                )
            }
            IconButton(
                onClick = onToggleVoicePrompts,
                modifier = Modifier.testTag("toggle_voice_prompts_button"),
            ) {
                Icon(
                    imageVector = if (uiState.voicePromptsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = "Toggle voice prompts",
                    tint = if (uiState.voicePromptsEnabled) AccentCyan else TextSecondary,
                )
            }
        }

        if (sampleCount < 2) {
            WarningBanner(
                message = stringResource(R.string.hint_record_first),
                accent = AccentAmber,
                actionLabel = "Train",
                onAction = onGoToTrain,
            )
        }

        // Oversized Live Text Canvas (legible at 20 cm on table)
        PenWriteCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (uiState.lastPrediction?.isLowConfidence == true) AccentAmber.copy(alpha = 0.6f) else ObsidianBorder,
            contentPadding = 20.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "LIVE CANVAS",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
                )
                StatusPill(
                    label = when (audioState.health) {
                        MicHealthState.LIVE -> "MIC LIVE"
                        MicHealthState.WARMING_UP -> "WARMUP"
                        MicHealthState.SILENT_WARNING -> "SILENT"
                        else -> audioState.source.badge
                    },
                    accent = when (audioState.health) {
                        MicHealthState.LIVE -> AccentEmerald
                        MicHealthState.WARMING_UP -> AccentAmber
                        MicHealthState.SILENT_WARNING -> AccentCoral
                        else -> TextSecondary
                    },
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                if (uiState.writtenText.isEmpty()) {
                    Text(
                        text = "Pen se likho ya WRITE (2s) tap karo…",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            color = TextMuted,
                            fontWeight = FontWeight.Normal,
                        ),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = uiState.writtenText,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 40.sp,
                                lineHeight = 46.sp,
                                color = TextPrimary,
                            ),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "|",
                            style = MaterialTheme.typography.displayMedium.copy(color = AccentCyan),
                            modifier = Modifier.alpha(cursorAlpha),
                        )
                    }
                }
            }

            // Prediction confidence + Hinglish "dobara likho" + quick override candidates
            uiState.lastPrediction?.let { pred ->
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val confPct = (pred.confidence * 100f).toInt()
                    StatusPill(
                        label = if (pred.isLowConfidence) "dobara likho · $confPct%" else "'${pred.topLabel}' · $confPct%",
                        accent = if (pred.isLowConfidence) AccentAmber else AccentEmerald,
                    )
                    Text(
                        text = "rms ${"%.0f".format(pred.micRms)} · Δ${pred.rssiSwingDb}dB",
                        style = MonoNumericStyle.copy(fontSize = 11.sp, color = TextSecondary),
                    )
                }
                if (pred.candidates.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (cand in pred.candidates) {
                            AssistChip(
                                onClick = { onOverrideLastChar(cand.label) },
                                label = {
                                    Text(
                                        text = "${cand.label} ${(cand.probability * 100).toInt()}%",
                                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = ObsidianElevated,
                                    labelColor = TextPrimary,
                                ),
                                modifier = Modifier.testTag("override_chip_${cand.label}"),
                            )
                        }
                    }
                }
            }
        }

        // Dictionary Word Suggestion Chips
        if (uiState.wordSuggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "WORD SUGGESTIONS (DICTIONARY PRIOR)",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (word in uiState.wordSuggestions) {
                        Surface(
                            onClick = { onApplySuggestion(word) },
                            shape = RoundedCornerShape(50),
                            color = AccentCyan.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("word_suggestion_$word"),
                        ) {
                            Text(
                                text = word,
                                style = MaterialTheme.typography.labelLarge.copy(color = AccentCyan),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // Giant Thumb-Friendly 2s Capture Ring
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            CaptureRingButton(
                isCapturing = uiState.isCapturing && uiState.captureMode == "write",
                progress = uiState.captureProgress,
                primaryLabel = if (uiState.isCapturing && uiState.captureMode == "write") "DECODING…" else "WRITE",
                secondaryLabel = if (uiState.isCapturing && uiState.captureMode == "write") {
                    "${"%.1f".format((1f - uiState.captureProgress) * 2f)}s"
                } else "2.0s STROKE",
                accent = AccentEmerald,
                enabled = sampleCount >= 2,
                size = 164.dp,
                testTag = "write_capture_button",
                onClick = onCaptureLetter,
            )
        }

        // Thumb-friendly Macro Controls Row 1: Space / Backspace / Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onSpace,
                modifier = Modifier.weight(1.3f).height(52.dp).testTag("write_space_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.SpaceBar, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_space), maxLines = 1)
            }
            OutlinedButton(
                onClick = onBackspace,
                modifier = Modifier.weight(1.1f).height(52.dp).testTag("write_backspace_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Del", maxLines = 1)
            }
            OutlinedButton(
                onClick = onClear,
                modifier = Modifier.weight(0.95f).height(52.dp).testTag("write_clear_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCoral),
                border = BorderStroke(1.dp, AccentCoral.copy(alpha = 0.4f)),
            ) {
                Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_clear), maxLines = 1)
            }
        }

        // Macro Controls Row 2: Speak TTS / Save / Share
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onSpeak,
                modifier = Modifier.weight(1f).height(50.dp).testTag("write_speak_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_speak), maxLines = 1)
            }
            OutlinedButton(
                onClick = onSaveTranscript,
                enabled = uiState.writtenText.isNotBlank(),
                modifier = Modifier.weight(1f).height(50.dp).testTag("write_save_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_save), maxLines = 1)
            }
            OutlinedButton(
                onClick = { onShareText(uiState.writtenText) },
                enabled = uiState.writtenText.isNotBlank(),
                modifier = Modifier.weight(1f).height(50.dp).testTag("write_share_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_share), maxLines = 1)
            }
        }

        // Saved Transcripts (local Room storage)
        if (savedTranscripts.isNotEmpty()) {
            PenWriteCard(modifier = Modifier.fillMaxWidth(), containerColor = ObsidianCard) {
                Text(
                    text = "Saved Transcripts (${savedTranscripts.size})",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                for (item in savedTranscripts.take(5)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onDeleteTranscript(item.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete transcript", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}
