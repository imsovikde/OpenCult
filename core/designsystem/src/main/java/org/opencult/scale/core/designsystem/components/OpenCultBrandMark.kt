package org.opencult.scale.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared OpenCult brand mark drawn directly with OpenCultTheme tokens (INV-10).
 * Matches the Android adaptive launcher geometry: four diagonal ITO corner traces,
 * open titanium C aperture ring, and emerald calibration signal core + gate bar.
 */
@Composable
fun OpenCultBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    showBadgeBackground: Boolean = true,
    contentDescription: String? = "OpenCult logo",
) {
    val colors = OpenCultTheme.colors
    val semMod = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(modifier = semMod.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f

        if (showBadgeBackground) {
            val radius = s * (224f / 1024f)
            drawRoundRect(
                color = colors.dockBackground,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = CornerRadius(radius, radius),
            )
            drawRoundRect(
                color = colors.borderSubtle.copy(alpha = if (colors.isDark) 0.9f else 0.35f),
                topLeft = Offset(0.5f, 0.5f),
                size = Size(w - 1f, h - 1f),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = (s * 0.015f).coerceAtLeast(1f)),
            )
        }

        // Scale factor maps the 1024-grid master coordinates cleanly into this Canvas
        val k = if (showBadgeBackground) s / 1024f else (s / 620f)
        val rCorner = 278f * k
        val pillLen = 144f * k
        val pillThick = 60f * k

        // 1. Four diagonal corner electrode capsules in brandCobalt
        val angles = floatArrayOf(225f, 315f, 45f, 135f)
        for (alpha in angles) {
            val rad = Math.toRadians(alpha.toDouble())
            val px = cx + rCorner * cos(rad).toFloat()
            val py = cy + rCorner * sin(rad).toFloat()
            rotate(degrees = alpha + 90f, pivot = Offset(px, py)) {
                drawLine(
                    color = colors.brandCobalt,
                    start = Offset(px - (pillLen - pillThick) / 2f, py),
                    end = Offset(px + (pillLen - pillThick) / 2f, py),
                    strokeWidth = pillThick,
                    cap = StrokeCap.Round,
                )
            }
        }

        // 2. Open white C aperture ring (-40 deg to +40 deg opening on the right)
        val strokeRing = 74f * k
        val rMid = 171f * k
        drawArc(
            color = colors.dockActiveIcon,
            startAngle = 40f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(cx - rMid, cy - rMid),
            size = Size(rMid * 2f, rMid * 2f),
            style = Stroke(width = strokeRing, cap = StrokeCap.Round),
        )

        // 3. Center emerald calibration node + right open-circuit gate pin
        drawCircle(
            color = colors.emerald,
            radius = 44f * k,
            center = Offset(cx, cy),
        )
        val pinCenter = cx + 156f * k
        val pinHalfStraight = (144f - 60f) * k / 2f
        drawLine(
            color = colors.emerald,
            start = Offset(pinCenter - pinHalfStraight, cy),
            end = Offset(pinCenter + pinHalfStraight, cy),
            strokeWidth = pillThick,
            cap = StrokeCap.Round,
        )
    }
}
