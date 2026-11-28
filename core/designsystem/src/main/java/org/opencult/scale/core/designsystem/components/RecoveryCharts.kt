package org.opencult.scale.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.collections.immutable.ImmutableList
import org.opencult.scale.core.designsystem.theme.OpenCultMotion
import org.opencult.scale.core.designsystem.theme.OpenCultTheme

/**
 * Circular 240-degree readiness meter arc gauge rendered cleanly in [Canvas] with
 * tabular center marker positioning, reduced-motion snap parity, and zero narrow-width crashes.
 */
@Composable
fun RecoveryReadinessGaugeCanvas(
    score: Int?,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val reducedMotion = OpenCultTheme.reducedMotion
    val targetFraction = ((score ?: 0).coerceIn(0, 100)) / 100f
    val progress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = OpenCultMotion.telemetryGlide(reducedMotion),
        label = "recovery_gauge_progress",
    )

    Canvas(
        modifier = modifier
            .size(104.dp)
            .semantics {
                contentDescription = if (score != null) {
                    "Recovery readiness score gauge at $score out of 100"
                } else {
                    "Recovery readiness gauge awaiting Health Connect signals"
                }
            },
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val strokePx = 10.dp.toPx()
        val inset = strokePx / 2f + 4.dp.toPx()
        val diameter = (minOf(size.width, size.height) - inset * 2f).coerceAtLeast(12f)
        val topLeft = Offset(
            x = (size.width - diameter) / 2f,
            y = (size.height - diameter) / 2f,
        )
        val arcSize = Size(diameter, diameter)
        val startAngle = 150f
        val fullSweep = 240f
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

        drawArc(
            color = colors.borderSubtle,
            startAngle = startAngle,
            sweepAngle = fullSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )

        if (score != null && progress > 0.005f) {
            val activeSweep = (fullSweep * progress).coerceIn(1f, fullSweep)
            drawArc(
                color = accentColor,
                startAngle = startAngle,
                sweepAngle = activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )

            val radius = diameter / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val tipRad = (startAngle + activeSweep) * PI / 180.0
            val tipCenter = Offset(
                x = cx + radius * cos(tipRad).toFloat(),
                y = cy + radius * sin(tipRad).toFloat(),
            )
            drawCircle(
                color = colors.canvas,
                radius = 4.dp.toPx(),
                center = tipCenter,
            )
            drawCircle(
                color = accentColor,
                radius = 2.dp.toPx(),
                center = tipCenter,
            )
        }
    }
}

@Immutable
data class SleepStageSegment(
    val label: String,
    val minutes: Int,
    val fraction: Float,
    val color: Color,
)

/**
 * Custom rounded-capsule sleep stage distribution strip showing Deep / REM / Light / Awake ratios.
 */
@Composable
fun SleepStagesBreakdownBar(
    stages: ImmutableList<SleepStageSegment>,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val clipPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .semantics { contentDescription = "Sleep architecture breakdown bar" },
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = colors.borderSubtle,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = radius,
        )

        val validStages = stages.filter { it.fraction > 0f }
        if (validStages.isEmpty()) return@Canvas

        clipPath.rewind()
        clipPath.addRoundRect(RoundRect(Rect(Offset.Zero, size), radius))
        clipPath(clipPath) {
            val gapPx = 2.dp.toPx()
            val totalGap = gapPx * (validStages.size - 1).coerceAtLeast(0)
            val usableW = (size.width - totalGap).coerceAtLeast(1f)
            val sumFrac = validStages.sumOf { it.fraction.toDouble() }.toFloat().coerceAtLeast(0.001f)
            var cursorX = 0f
            validStages.forEachIndexed { idx, seg ->
                val segW = if (idx == validStages.lastIndex) {
                    (size.width - cursorX).coerceAtLeast(0f)
                } else {
                    usableW * (seg.fraction / sumFrac)
                }
                if (segW > 0.5f) {
                    drawRect(
                        color = seg.color,
                        topLeft = Offset(cursorX, 0f),
                        size = Size(segW, size.height),
                    )
                }
                cursorX += segW + gapPx
            }
        }
    }
}
