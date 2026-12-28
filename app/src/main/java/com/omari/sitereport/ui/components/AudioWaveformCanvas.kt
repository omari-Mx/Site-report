package com.omari.sitereport.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.omari.sitereport.ui.theme.BlueprintNavyDark
import com.omari.sitereport.ui.theme.DarkPrimarySky
import com.omari.sitereport.ui.theme.SafetyAmber

/**
 * Architectural acoustic waveform canvas rendered purely from DrawScope size.
 * Displays mirrored vertical amplitude bars over a subtle blueprint reference axis.
 */
@Composable
fun AudioWaveformCanvas(
    amplitudes: List<Float>,
    isActive: Boolean,
    isPlayback: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeColor = when {
        isActive -> SafetyAmber
        isPlayback -> DarkPrimarySky
        else -> Color.White.copy(alpha = 0.28f)
    }
    val gridColor = Color.White.copy(alpha = 0.12f)
    val accentGlow = activeColor.copy(alpha = 0.35f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
    ) {
        val barCount = amplitudes.size.coerceAtLeast(1)
        val centerY = size.height / 2f

        // Subtle horizontal drafting center-line and +/- 50% ticks
        drawLine(
            color = gridColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.06f),
            start = Offset(0f, size.height * 0.2f),
            end = Offset(size.width, size.height * 0.2f),
            strokeWidth = 0.75.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.06f),
            start = Offset(0f, size.height * 0.8f),
            end = Offset(size.width, size.height * 0.8f),
            strokeWidth = 0.75.dp.toPx()
        )

        val slotWidth = size.width / barCount
        val barWidth = (slotWidth * 0.56f).coerceIn(2.dp.toPx(), 6.dp.toPx())
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
        val maxHalfHeight = size.height * 0.44f
        val minHalfHeight = 3.dp.toPx()

        amplitudes.forEachIndexed { idx, rawAmp ->
            val amp = rawAmp.coerceIn(0f, 1f)
            val halfH = if (isActive || isPlayback) {
                minHalfHeight + (maxHalfHeight - minHalfHeight) * amp
            } else {
                minHalfHeight + (maxHalfHeight * 0.16f) * amp
            }
            val x = idx * slotWidth + (slotWidth - barWidth) / 2f
            val top = centerY - halfH
            val barHeight = halfH * 2f

            if ((isActive || isPlayback) && amp > 0.35f) {
                drawRoundRect(
                    color = accentGlow,
                    topLeft = Offset(x - 1.dp.toPx(), top - 2.dp.toPx()),
                    size = Size(barWidth + 2.dp.toPx(), barHeight + 4.dp.toPx()),
                    cornerRadius = corner
                )
            }

            val barAlpha = if (isActive || isPlayback) {
                0.45f + 0.55f * amp
            } else {
                0.35f
            }
            drawRoundRect(
                color = activeColor.copy(alpha = barAlpha),
                topLeft = Offset(x, top),
                size = Size(barWidth, barHeight),
                cornerRadius = corner
            )
        }
    }
}

/**
 * Tactile circular microphone trigger button with animated concentric acoustic pulse rings.
 */
@Composable
fun PulsingRecordButton(
    isActive: Boolean,
    audioLevel: Float,
    enabled: Boolean,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )
    val dynamicBump by animateFloatAsState(
        targetValue = if (isActive) 1f + (audioLevel.coerceIn(0f, 1f) * 0.14f) else 1f,
        label = "amp_bump"
    )

    Box(
        modifier = modifier.size(104.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .scale(ringScale)
                    .background(
                        color = SafetyAmber.copy(alpha = ringAlpha),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(dynamicBump)
                    .background(
                        color = SafetyAmber.copy(alpha = 0.22f),
                        shape = CircleShape
                    )
            )
        }

        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = if (isActive) SafetyAmber else Color.White,
            border = BorderStroke(
                width = 3.dp,
                color = if (isActive) Color.White.copy(alpha = 0.9f) else SafetyAmber.copy(alpha = 0.85f)
            ),
            shadowElevation = if (isActive) 8.dp else 4.dp,
            modifier = Modifier
                .size(74.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isActive) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = contentDescription,
                    tint = if (isActive) Color.White else BlueprintNavyDark,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}
