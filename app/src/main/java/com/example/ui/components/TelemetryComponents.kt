package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.MonoNumericStyle
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PenWriteCard(
    modifier: Modifier = Modifier,
    containerColor: Color = ObsidianCard,
    borderColor: Color = ObsidianBorder,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseAlpha",
    )
    val dotAlpha = if (pulsing) pulseAlpha else 1f
    val bgColor = accent.copy(alpha = 0.14f)
    val borderColor = accent.copy(alpha = 0.36f)

    val rowModifier = modifier
        .clip(RoundedCornerShape(50))
        .background(bgColor)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = rowModifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun BrandPenEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF0E2534), Color(0xFF0A141D)))
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val w = this.size.width
            val h = this.size.height
            // Acoustic wave arc
            val arcPath = Path().apply {
                moveTo(w * 0.68f, h * 0.16f)
                cubicTo(w * 0.90f, h * 0.32f, w * 0.90f, h * 0.60f, w * 0.68f, h * 0.72f)
            }
            drawPath(
                path = arcPath,
                color = AccentEmerald,
                style = Stroke(width = w * 0.10f, cap = StrokeCap.Round),
            )
            // Stylized pen nib diamond
            val nib = Path().apply {
                moveTo(w * 0.56f, h * 0.14f)
                lineTo(w * 0.72f, h * 0.30f)
                lineTo(w * 0.34f, h * 0.76f)
                lineTo(w * 0.14f, h * 0.86f)
                lineTo(w * 0.22f, h * 0.62f)
                close()
            }
            drawPath(path = nib, color = AccentCyan)
            // Baseline ink stroke
            val ink = Path().apply {
                moveTo(w * 0.12f, h * 0.92f)
                quadraticTo(w * 0.45f, h * 0.82f, w * 0.88f, h * 0.90f)
            }
            drawPath(
                path = ink,
                color = Color(0xFFF1F5F9),
                style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun SignalSparkline(
    values: List<Float>,
    accent: Color,
    title: String,
    valueText: String,
    modifier: Modifier = Modifier,
    minValue: Float? = null,
    maxValue: Float? = null,
    emptyHint: String = "Waiting for signal…",
    contentDesc: String = title,
) {
    Surface(
        modifier = modifier.semantics { contentDescription = contentDesc },
        shape = RoundedCornerShape(16.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
                    maxLines = 1,
                )
                Text(
                    text = valueText,
                    style = MonoNumericStyle.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                if (values.size < 2) {
                    Text(
                        text = emptyHint,
                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary.copy(alpha = 0.65f)),
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val lo = minValue ?: (values.minOrNull() ?: 0f)
                        val hi = maxValue ?: (values.maxOrNull() ?: 1f)
                        val range = (hi - lo).coerceAtLeast(1f)

                        // Baseline midline
                        drawLine(
                            color = Color.White.copy(alpha = 0.08f),
                            start = Offset(0f, h * 0.5f),
                            end = Offset(w, h * 0.5f),
                            strokeWidth = 1f,
                        )

                        val linePath = Path()
                        val fillPath = Path()
                        val step = w / (values.size - 1).coerceAtLeast(1)

                        values.forEachIndexed { idx, v ->
                            val x = idx * step
                            val norm = ((v - lo) / range).coerceIn(0f, 1f)
                            val y = h - (norm * (h - 4f)) - 2f
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo((values.size - 1) * step, h)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(accent.copy(alpha = 0.30f), Color.Transparent)
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = accent,
                            style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        val lastNorm = ((values.last() - lo) / range).coerceIn(0f, 1f)
                        val lastY = h - (lastNorm * (h - 4f)) - 2f
                        drawCircle(
                            color = accent,
                            radius = 4f,
                            center = Offset(w, lastY),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CaptureRingButton(
    isCapturing: Boolean,
    progress: Float,
    primaryLabel: String,
    secondaryLabel: String,
    accent: Color,
    enabled: Boolean = true,
    size: Dp = 156.dp,
    testTag: String = "capture_ring_button",
    onClick: () -> Unit,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (isCapturing) progress.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 80),
        label = "captureProgress",
    )
    val ringColor by animateColorAsState(
        targetValue = if (isCapturing) AccentAmber else accent,
        animationSpec = tween(220),
        label = "ringColor",
    )
    val innerBg = if (enabled) {
        if (isCapturing) ringColor.copy(alpha = 0.22f) else accent.copy(alpha = 0.14f)
    } else {
        ObsidianElevated
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled && !isCapturing, onClick = onClick)
            .testTag(testTag)
            .semantics { contentDescription = "$primaryLabel $secondaryLabel" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val strokeWidth = 10.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
            // Outer track
            drawArc(
                color = ObsidianBorder,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            // Active progress sweep
            if (animatedProgress > 0.005f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            } else if (enabled) {
                drawArc(
                    color = accent.copy(alpha = 0.45f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(size - 30.dp)
                .clip(CircleShape)
                .background(innerBg),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (enabled) TextPrimary else TextSecondary,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = secondaryLabel,
                    style = MonoNumericStyle.copy(
                        fontSize = 11.sp,
                        color = if (enabled) ringColor else TextSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
fun MetricBadge(
    label: String,
    value: String,
    accent: Color = AccentCyan,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MonoNumericStyle.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            ),
            maxLines = 1,
        )
    }
}
