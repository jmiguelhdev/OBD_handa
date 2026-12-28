package com.example.obdhanda.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.obdhanda.ui.theme.ObdAmber
import com.example.obdhanda.ui.theme.ObdCyan
import com.example.obdhanda.ui.theme.ObdRed

@Composable
fun GaugeCard(
    title: String,
    value: Float?,
    displayValue: String,
    unit: String,
    maxValue: Float,
    minValue: Float = 0f,
    warningFraction: Float = 0.72f,
    dangerFraction: Float = 0.86f,
    accentColor: Color = ObdCyan,
    compact: Boolean = false,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val span = (maxValue - minValue).coerceAtLeast(1f)
    val targetFraction = (((value ?: minValue) - minValue) / span).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 220),
        label = "gauge_$title",
    )

    val activeColor = when {
        value == null -> MaterialTheme.colorScheme.onSurfaceVariant
        animatedFraction >= dangerFraction -> ObdRed
        animatedFraction >= warningFraction -> ObdAmber
        else -> accentColor
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(if (compact) 16.dp else 20.dp),
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (fillHeight) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .padding(horizontal = if (compact) 6.dp else 12.dp, vertical = if (compact) 6.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
        ) {
            Text(
                text = title,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            BoxWithConstraints(
                modifier = Modifier
                    .then(
                        if (fillHeight) {
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                        }
                    )
                    .padding(if (compact) 2.dp else 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val diameter = minOf(maxWidth, maxHeight)
                val valueFontSize = (diameter.value * 0.21f).coerceIn(20f, 52f).sp
                val unitFontSize = (diameter.value * 0.085f).coerceIn(11f, 20f).sp

                Box(
                    modifier = Modifier
                        .then(
                            if (maxWidth >= maxHeight) {
                                Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(1f)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = size.minDimension * 0.11f
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        val topLeft = Offset(inset, inset)
                        val startAngle = 135f
                        val totalSweep = 270f

                        // Base track
                        drawArc(
                            color = trackColor,
                            startAngle = startAngle,
                            sweepAngle = totalSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )

                        // Redline hint arc
                        val dangerStart = startAngle + totalSweep * dangerFraction
                        val dangerSweep = totalSweep * (1f - dangerFraction)
                        drawArc(
                            color = ObdRed.copy(alpha = 0.25f),
                            startAngle = dangerStart,
                            sweepAngle = dangerSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth * 0.6f, cap = StrokeCap.Round),
                        )

                        // Active reading arc
                        if (animatedFraction > 0.005f) {
                            drawArc(
                                color = activeColor,
                                startAngle = startAngle,
                                sweepAngle = totalSweep * animatedFraction,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = displayValue,
                            fontSize = valueFontSize,
                            fontWeight = FontWeight.Bold,
                            color = if (value == null) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                        )
                        Text(
                            text = unit,
                            fontSize = unitFontSize,
                            color = activeColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
