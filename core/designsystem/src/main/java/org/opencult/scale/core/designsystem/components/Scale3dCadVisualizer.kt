package org.opencult.scale.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import org.opencult.scale.core.designsystem.theme.OpenCultMotion
import org.opencult.scale.core.designsystem.theme.OpenCultTheme

enum class ScaleCadModel {
    STANDARD_4E,
    PRO_8E,
}

enum class ScaleCadStage {
    DETECTING_SCAN,
    STEP_ON,
    SETTLING_WEIGHT,
    ELECTRODE_WARNING,
    MEASURING_BIA,
    HOLD_HANDLES,
    MEASURING_HEART_RATE,
    LOCKED_COMPLETE,
}

enum class ScaleCadSegment {
    LEFT_FOOT_PAD,
    RIGHT_FOOT_PAD,
    LEFT_HANDLE,
    RIGHT_HANDLE,
    TRUNK,
}

@Immutable
data class ScaleCadUiState(
    val model: ScaleCadModel = ScaleCadModel.STANDARD_4E,
    val stage: ScaleCadStage = ScaleCadStage.DETECTING_SCAN,
    val deviceDetected: Boolean = false,
    val footCircuitClosed: Boolean = false,
    val handlebarCircuitClosed: Boolean = false,
    val liveWeightKg: Double? = null,
    val heartRateBpm: Int? = null,
    val activeSegments: Set<ScaleCadSegment> = emptySet(),
    val faultSegments: Set<ScaleCadSegment> = emptySet(),
    val isPartialContact: Boolean = false,
)

private data class Vec3(val x: Float, val y: Float, val z: Float)

private class CadPathCache {
    val shadow = Path()
    val outerTop = Path()
    val outerBottom = Path()
    val skirt = Path()
    val glassSheen = Path()
    val innerRim = Path()
    val scratch = Path()
    val ecgWave = Path()
    val heartPath = Path()
}

private const val CAD_PERSPECTIVE_FOCAL = 4.6f
private const val CAD_CORNER_RADIUS = 0.23f

/**
 * Hardware-matched 3D CAD engineering twin of the Cult Smart Scale (4 glass-mounted metallic
 * corner electrodes + 7-segment LED) and Cult Smart Scale Pro (4 conductive glass quadrants +
 * chrome center medallion + retractable handlebar). Reflects real-time BLE settling compression,
 * circuit continuity/warnings, segmental faults, and BPM-synced cardiac pulse + ECG waveform.
 */
@Composable
fun Scale3dCadVisualizer(
    state: ScaleCadUiState,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val reducedMotion = OpenCultTheme.reducedMotion
    val paths = remember { CadPathCache() }

    val loadDepthTarget = when {
        state.stage == ScaleCadStage.DETECTING_SCAN || state.stage == ScaleCadStage.STEP_ON -> 0f
        state.liveWeightKg != null -> 0.042f
        else -> 0.024f
    }
    val deckCompression by animateFloatAsState(
        targetValue = loadDepthTarget,
        animationSpec = OpenCultMotion.cadPoseGlide(reducedMotion),
        label = "cadDeckCompression",
    )

    val pitchTargetRad = when (state.stage) {
        ScaleCadStage.DETECTING_SCAN -> 0.60f
        ScaleCadStage.HOLD_HANDLES -> 0.56f
        ScaleCadStage.MEASURING_HEART_RATE -> 0.52f
        else -> 0.55f
    }
    val pitchRad by animateFloatAsState(
        targetValue = pitchTargetRad,
        animationSpec = OpenCultMotion.cadPoseGlide(reducedMotion),
        label = "cadPitch",
    )

    val handleLiftTarget = when {
        state.model != ScaleCadModel.PRO_8E -> 0f
        state.stage == ScaleCadStage.HOLD_HANDLES -> 0.25f
        state.stage == ScaleCadStage.MEASURING_BIA ||
            state.stage == ScaleCadStage.MEASURING_HEART_RATE ||
            state.stage == ScaleCadStage.LOCKED_COMPLETE -> 0.16f
        else -> 0f
    }
    val handleLift by animateFloatAsState(
        targetValue = handleLiftTarget,
        animationSpec = OpenCultMotion.cadPoseGlide(reducedMotion),
        label = "cadHandleLift",
    )

    val isAmbientMoving = !reducedMotion &&
        (state.stage == ScaleCadStage.DETECTING_SCAN ||
            state.stage == ScaleCadStage.STEP_ON ||
            state.stage == ScaleCadStage.SETTLING_WEIGHT ||
            state.stage == ScaleCadStage.ELECTRODE_WARNING ||
            state.stage == ScaleCadStage.MEASURING_BIA ||
            state.stage == ScaleCadStage.HOLD_HANDLES ||
            state.stage == ScaleCadStage.MEASURING_HEART_RATE)

    val infiniteTransition = if (isAmbientMoving) {
        rememberInfiniteTransition(label = "scaleCadCycle")
    } else {
        null
    }

    val scanSweep by infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = OpenCultMotion.ScaleScanSweepMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cadScanSweep",
    ) ?: remember { mutableFloatStateOf(0.5f) }

    val circuitPhase by infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = OpenCultMotion.ScaleCircuitFlowMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cadCircuitFlow",
    ) ?: remember { mutableFloatStateOf(0.35f) }

    val yawSweepDeg by infiniteTransition?.animateFloat(
        initialValue = -OpenCultMotion.ScaleTiltedYawDeg,
        targetValue = OpenCultMotion.ScaleTiltedYawDeg,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = OpenCultMotion.AmbientRadarCycleMs * 2),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cadYawSweep",
    ) ?: remember { mutableFloatStateOf(0f) }

    val activeYawDeg = when {
        reducedMotion -> 0f
        state.stage == ScaleCadStage.DETECTING_SCAN -> yawSweepDeg
        state.stage == ScaleCadStage.STEP_ON -> yawSweepDeg * 0.45f
        else -> 0f
    }
    val yawRad = (activeYawDeg * PI / 180.0).toFloat()

    // Lifecycle-gated InfiniteTransition pulse locked directly to measured heartRateBpm cadence.
    val isHeartStage = state.stage == ScaleCadStage.MEASURING_HEART_RATE ||
        (state.stage == ScaleCadStage.LOCKED_COMPLETE && state.heartRateBpm != null)
    val heartTransition = if (isHeartStage && !reducedMotion) {
        rememberInfiniteTransition(label = "scaleCadHeart")
    } else {
        null
    }
    val heartBeatPhase by heartTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = OpenCultMotion.heartBeatCycleMs(state.heartRateBpm),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cadHeartBeatPhase",
    ) ?: remember { mutableFloatStateOf(0.15f) }

    val semanticSummary = remember(state) { buildCadSemantics(state) }

    Canvas(
        modifier = modifier.semantics {
            contentDescription = semanticSummary
        },
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas

        val minDim = minOf(size.width, size.height)
        val hasHandlebars = state.model == ScaleCadModel.PRO_8E
        val projectionScale = minDim * if (hasHandlebars) 0.34f else 0.39f
        val center = Offset(
            x = size.width * 0.5f,
            y = size.height * if (hasHandlebars) 0.545f else 0.50f,
        )

        val deckTopZ = -deckCompression
        val deckBottomZ = deckTopZ - 0.135f
        val glassTopOutline = rememberRoundedSquareRing(z = deckTopZ, radius = CAD_CORNER_RADIUS)
        val glassBottomOutline = rememberRoundedSquareRing(z = deckBottomZ, radius = CAD_CORNER_RADIUS)

        // 0. Subtle ambient optical platform halo reflecting live hardware stage.
        val ambientAuraColor = when {
            state.stage == ScaleCadStage.ELECTRODE_WARNING || state.isPartialContact -> colors.goldAmber.copy(alpha = 0.22f)
            state.stage == ScaleCadStage.MEASURING_HEART_RATE -> colors.coralAlert.copy(alpha = 0.24f)
            state.stage == ScaleCadStage.LOCKED_COMPLETE -> colors.emerald.copy(alpha = 0.24f)
            state.footCircuitClosed || state.deviceDetected -> colors.brandCobalt.copy(alpha = 0.18f)
            else -> Color.Transparent
        }
        if (ambientAuraColor.alpha > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ambientAuraColor, Color.Transparent),
                    center = center,
                    radius = projectionScale * 1.48f,
                ),
                radius = projectionScale * 1.48f,
                center = center,
            )
        }

        // 1. Floor ambient shadow beneath leveling feet.
        drawCadFloorShadow(
            paths = paths,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = projectionScale,
            shadowColor = colors.cadShadowAmbient,
            compression = deckCompression,
        )

        // 2. Corner rubber leveling feet under extruded base.
        drawCornerFeet3d(
            paths = paths,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = projectionScale,
            bottomZ = deckBottomZ,
            footColor = colors.cadChassisBevel,
            rimColor = colors.cadMetalShadow,
        )

        // 3. Extruded 3D side bevel chassis wall.
        drawExtrudedChassisSkirt(
            paths = paths,
            topRing = glassTopOutline,
            bottomRing = glassBottomOutline,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = projectionScale,
            bevelDark = colors.cadChassisBevel,
            bevelHighlight = colors.cadMetalShadow.copy(alpha = 0.48f),
        )

        // 4. Smoked tempered glass deck + diagonal optical reflection + chamfer edge.
        buildProjectedPath(
            target = paths.outerTop,
            points = glassTopOutline,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = projectionScale,
        )
        drawPath(
            path = paths.outerTop,
            brush = Brush.linearGradient(
                colors = listOf(colors.cadGlassHighlight, colors.cadChassisTop, colors.cadChassisBevel),
                start = Offset(center.x - projectionScale, center.y - projectionScale),
                end = Offset(center.x + projectionScale, center.y + projectionScale),
            ),
        )
        clipPath(paths.outerTop) {
            drawGlassSheenAndGrid(
                paths = paths,
                state = state,
                yawRad = yawRad,
                pitchRad = pitchRad,
                center = center,
                scalePx = projectionScale,
                deckTopZ = deckTopZ,
                scanSweep = scanSweep,
                reducedMotion = reducedMotion,
                sheenColor = colors.cadGlassHighlight.copy(alpha = 0.44f),
                cobaltColor = colors.brandCobalt,
                emeraldColor = colors.emerald,
                warningColor = colors.goldAmber,
                alertColor = colors.coralAlert,
            )
        }
        drawPath(
            path = paths.outerTop,
            color = when {
                state.stage == ScaleCadStage.ELECTRODE_WARNING -> colors.coralAlert.copy(alpha = 0.85f)
                state.stage == ScaleCadStage.MEASURING_HEART_RATE -> colors.coralAlert.copy(alpha = 0.65f)
                state.stage == ScaleCadStage.LOCKED_COMPLETE -> colors.emerald.copy(alpha = 0.85f)
                state.deviceDetected || state.footCircuitClosed -> colors.brandCobalt.copy(alpha = 0.72f)
                else -> colors.cadMetalShadow.copy(alpha = 0.65f)
            },
            style = Stroke(width = (minDim * 0.011f).coerceAtLeast(1.2f)),
        )

        // 5. Model-specific hardware topology (4 diagonal silver electrodes OR 4 ITO quadrants + handlebar).
        if (state.model == ScaleCadModel.STANDARD_4E) {
            drawStandard4EElectrodes(
                paths = paths,
                state = state,
                yawRad = yawRad,
                pitchRad = pitchRad,
                center = center,
                scalePx = projectionScale,
                surfaceZ = deckTopZ + 0.010f,
                scanSweep = scanSweep,
                circuitPhase = circuitPhase,
                reducedMotion = reducedMotion,
                metalBright = colors.cadMetalBright,
                metalMid = colors.cadMetalMid,
                metalShadow = colors.cadMetalShadow,
                emerald = colors.emerald,
                cobalt = colors.brandCobalt,
                amber = colors.goldAmber,
                coral = colors.coralAlert,
            )
        } else {
            drawPro8EQuadrantsAndHandlebar(
                paths = paths,
                state = state,
                yawRad = yawRad,
                pitchRad = pitchRad,
                center = center,
                scalePx = projectionScale,
                surfaceZ = deckTopZ + 0.010f,
                handleLift = handleLift,
                circuitPhase = circuitPhase,
                reducedMotion = reducedMotion,
                chassisBevel = colors.cadChassisBevel,
                metalBright = colors.cadMetalBright,
                metalMid = colors.cadMetalMid,
                metalShadow = colors.cadMetalShadow,
                emerald = colors.emerald,
                cobalt = colors.brandCobalt,
                amber = colors.goldAmber,
                coral = colors.coralAlert,
            )
        }

        // 6. Center Cult sunburst mark + live cardiac heartbeat / ECG ring.
        drawCenterCultMedallionAndHeartbeat(
            paths = paths,
            state = state,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = projectionScale,
            surfaceZ = deckTopZ + 0.012f,
            heartBeatPhase = heartBeatPhase,
            reducedMotion = reducedMotion,
            metalBright = colors.cadMetalBright,
            chassisBevel = colors.cadChassisBevel,
            coral = colors.coralAlert,
            cobalt = colors.brandCobalt,
            emerald = colors.emerald,
        )

        // 7. Embedded 7-segment weight LED matrix & BT/Heart glyphs on glass header.
        drawSevenSegmentGlassDisplay(
            paths = paths,
            state = state,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = projectionScale,
            surfaceZ = deckTopZ + 0.008f,
            scanSweep = scanSweep,
            heartBeatPhase = heartBeatPhase,
            reducedMotion = reducedMotion,
            ledActive = colors.cadLedActive,
            ledOff = colors.cadLedOff,
            bezelFill = colors.cadChassisBevel,
            cobalt = colors.brandCobalt,
            coral = colors.coralAlert,
            amber = colors.goldAmber,
            emerald = colors.emerald,
        )
    }
}

private fun project3d(
    p: Vec3,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
): Offset {
    val cosYaw = cos(yawRad)
    val sinYaw = sin(yawRad)
    val cosPitch = cos(pitchRad)
    val sinPitch = sin(pitchRad)

    val x1 = p.x * cosYaw - p.y * sinYaw
    val y1 = p.x * sinYaw + p.y * cosYaw
    val z1 = p.z

    val camDepth = -y1 * sinPitch - z1 * cosPitch
    val perspective = CAD_PERSPECTIVE_FOCAL / (CAD_PERSPECTIVE_FOCAL + camDepth).coerceAtLeast(1.3f)
    val screenYOffset = y1 * cosPitch - z1 * sinPitch
    return Offset(
        x = center.x + x1 * scalePx * perspective,
        y = center.y + screenYOffset * scalePx * perspective,
    )
}

private fun rememberRoundedSquareRing(z: Float, radius: Float): List<Vec3> {
    val pts = ArrayList<Vec3>(44)
    val edge = 1f - radius
    val corners = listOf(
        Triple(edge, -edge, -PI / 2.0),
        Triple(edge, edge, 0.0),
        Triple(-edge, edge, PI / 2.0),
        Triple(-edge, -edge, PI),
    )
    corners.forEach { (cx, cy, startAngle) ->
        val quarterTurn = PI / 2.0
        for (i in 0..8) {
            val stepFraction = i / 8.0
            val a = startAngle + (quarterTurn * stepFraction)
            pts.add(
                Vec3(
                    x = cx + (radius * cos(a)).toFloat(),
                    y = cy + (radius * sin(a)).toFloat(),
                    z = z,
                ),
            )
        }
    }
    return pts
}

private fun buildProjectedPath(
    target: Path,
    points: List<Vec3>,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    closed: Boolean = true,
) {
    target.rewind()
    if (points.isEmpty()) return
    val p0 = project3d(points[0], yawRad, pitchRad, center, scalePx)
    target.moveTo(p0.x, p0.y)
    for (i in 1 until points.size) {
        val pi = project3d(points[i], yawRad, pitchRad, center, scalePx)
        target.lineTo(pi.x, pi.y)
    }
    if (closed) target.close()
}

private fun DrawScope.drawCadFloorShadow(
    paths: CadPathCache,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    shadowColor: Color,
    compression: Float,
) {
    val dropZ = -0.19f - compression * 0.25f
    val ring = rememberRoundedSquareRing(z = dropZ, radius = CAD_CORNER_RADIUS)
    val expanded = ring.map { Vec3(it.x * 1.07f, it.y * 1.07f + 0.07f, it.z) }
    buildProjectedPath(paths.shadow, expanded, yawRad, pitchRad, center, scalePx)
    drawPath(path = paths.shadow, color = shadowColor.copy(alpha = shadowColor.alpha * 0.55f))
    val inner = ring.map { Vec3(it.x * 1.01f, it.y * 1.01f + 0.04f, it.z + 0.01f) }
    buildProjectedPath(paths.shadow, inner, yawRad, pitchRad, center, scalePx)
    drawPath(path = paths.shadow, color = shadowColor)
}

private fun DrawScope.drawCornerFeet3d(
    paths: CadPathCache,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    bottomZ: Float,
    footColor: Color,
    rimColor: Color,
) {
    val footPositions = listOf(
        -0.76f to 0.78f,
        0.76f to 0.78f,
        -0.76f to -0.76f,
        0.76f to -0.76f,
    )
    footPositions.forEach { (fx, fy) ->
        val pTop = project3d(Vec3(fx, fy, bottomZ), yawRad, pitchRad, center, scalePx)
        val pBot = project3d(Vec3(fx, fy, bottomZ - 0.055f), yawRad, pitchRad, center, scalePx)
        paths.scratch.rewind()
        val halfW = scalePx * 0.085f
        paths.scratch.moveTo(pTop.x - halfW, pTop.y)
        paths.scratch.lineTo(pTop.x + halfW, pTop.y)
        paths.scratch.lineTo(pBot.x + halfW * 0.88f, pBot.y)
        paths.scratch.lineTo(pBot.x - halfW * 0.88f, pBot.y)
        paths.scratch.close()
        drawPath(paths.scratch, color = footColor)
        drawLine(
            color = rimColor.copy(alpha = 0.4f),
            start = Offset(pBot.x - halfW * 0.82f, pBot.y),
            end = Offset(pBot.x + halfW * 0.82f, pBot.y),
            strokeWidth = (scalePx * 0.012f).coerceAtLeast(1f),
        )
    }
}

private fun DrawScope.drawExtrudedChassisSkirt(
    paths: CadPathCache,
    topRing: List<Vec3>,
    bottomRing: List<Vec3>,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    bevelDark: Color,
    bevelHighlight: Color,
) {
    // Draw quad faces along the visible perimeter so oblique camera angles preserve solid 3D walls.
    for (i in topRing.indices) {
        val next = (i + 1) % topRing.size
        val aTop = project3d(topRing[i], yawRad, pitchRad, center, scalePx)
        val bTop = project3d(topRing[next], yawRad, pitchRad, center, scalePx)
        val bBot = project3d(bottomRing[next], yawRad, pitchRad, center, scalePx)
        val aBot = project3d(bottomRing[i], yawRad, pitchRad, center, scalePx)

        // Only draw front/side visible wall facets (normal facing viewer).
        if (bBot.y >= bTop.y - 2f || aBot.y >= aTop.y - 2f) {
            paths.skirt.rewind()
            paths.skirt.moveTo(aTop.x, aTop.y)
            paths.skirt.lineTo(bTop.x, bTop.y)
            paths.skirt.lineTo(bBot.x, bBot.y)
            paths.skirt.lineTo(aBot.x, aBot.y)
            paths.skirt.close()
            drawPath(
                path = paths.skirt,
                color = bevelDark,
            )
            drawLine(
                color = bevelHighlight,
                start = aTop,
                end = bTop,
                strokeWidth = (scalePx * 0.014f).coerceAtLeast(1f),
            )
        }
    }
}

private fun DrawScope.drawGlassSheenAndGrid(
    paths: CadPathCache,
    state: ScaleCadUiState,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    deckTopZ: Float,
    scanSweep: Float,
    reducedMotion: Boolean,
    sheenColor: Color,
    cobaltColor: Color,
    emeraldColor: Color,
    warningColor: Color,
    alertColor: Color,
) {
    // Authentic upper-left diagonal glass reflection matching Curefit scale photos.
    val sheenPts = listOf(
        Vec3(-1.05f, -1.05f, deckTopZ),
        Vec3(-0.08f, -1.05f, deckTopZ),
        Vec3(-1.05f, 0.06f, deckTopZ),
    )
    buildProjectedPath(paths.glassSheen, sheenPts, yawRad, pitchRad, center, scalePx)
    drawPath(paths.glassSheen, color = sheenColor)

    // Subtle CAD architectural grid lines on glass deck.
    val gridAlpha = when (state.stage) {
        ScaleCadStage.DETECTING_SCAN, ScaleCadStage.STEP_ON -> 0.14f
        else -> 0.07f
    }
    val gridColor = when (state.stage) {
        ScaleCadStage.ELECTRODE_WARNING -> alertColor.copy(alpha = 0.14f)
        ScaleCadStage.LOCKED_COMPLETE -> emeraldColor.copy(alpha = 0.16f)
        else -> cobaltColor.copy(alpha = gridAlpha)
    }
    val steps = listOf(-0.6f, -0.3f, 0f, 0.3f, 0.6f)
    steps.forEach { coord ->
        drawLine(
            color = gridColor,
            start = project3d(Vec3(coord, -0.96f, deckTopZ + 0.002f), yawRad, pitchRad, center, scalePx),
            end = project3d(Vec3(coord, 0.96f, deckTopZ + 0.002f), yawRad, pitchRad, center, scalePx),
            strokeWidth = (scalePx * 0.006f).coerceAtLeast(0.8f),
        )
        drawLine(
            color = gridColor,
            start = project3d(Vec3(-0.96f, coord, deckTopZ + 0.002f), yawRad, pitchRad, center, scalePx),
            end = project3d(Vec3(0.96f, coord, deckTopZ + 0.002f), yawRad, pitchRad, center, scalePx),
            strokeWidth = (scalePx * 0.006f).coerceAtLeast(0.8f),
        )
    }

    // Active optical laser sweep during discovery / step-on / settling.
    if (state.stage == ScaleCadStage.DETECTING_SCAN ||
        state.stage == ScaleCadStage.SETTLING_WEIGHT ||
        state.stage == ScaleCadStage.STEP_ON
    ) {
        val beamY = if (reducedMotion) 0.0f else (-0.95f + scanSweep * 1.90f)
        val beamColor = when (state.stage) {
            ScaleCadStage.SETTLING_WEIGHT -> warningColor
            ScaleCadStage.DETECTING_SCAN -> if (state.deviceDetected) emeraldColor else cobaltColor
            else -> cobaltColor
        }
        val bLeft = project3d(Vec3(-0.98f, beamY, deckTopZ + 0.005f), yawRad, pitchRad, center, scalePx)
        val bRight = project3d(Vec3(0.98f, beamY, deckTopZ + 0.005f), yawRad, pitchRad, center, scalePx)
        val trailStart = project3d(Vec3(0f, beamY - 0.18f, deckTopZ + 0.004f), yawRad, pitchRad, center, scalePx)
        val trailEnd = project3d(Vec3(0f, beamY + 0.04f, deckTopZ + 0.004f), yawRad, pitchRad, center, scalePx)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, beamColor.copy(alpha = 0.24f), Color.Transparent),
                startY = minOf(trailStart.y, trailEnd.y),
                endY = maxOf(trailStart.y, trailEnd.y),
            ),
        )
        drawLine(
            color = beamColor.copy(alpha = 0.85f),
            start = bLeft,
            end = bRight,
            strokeWidth = (scalePx * 0.016f).coerceAtLeast(1.4f),
            cap = StrokeCap.Round,
        )
    }
}

private data class PillPadSpec(
    val cx: Float,
    val cy: Float,
    val angleRad: Float,
    val segment: ScaleCadSegment,
)

private fun DrawScope.drawStandard4EElectrodes(
    paths: CadPathCache,
    state: ScaleCadUiState,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    surfaceZ: Float,
    scanSweep: Float,
    circuitPhase: Float,
    reducedMotion: Boolean,
    metalBright: Color,
    metalMid: Color,
    metalShadow: Color,
    emerald: Color,
    cobalt: Color,
    amber: Color,
    coral: Color,
) {
    // Geometry matches cult_smart_scale.png: 4 radial 45-degree stadium pads + bilateral foot loop.
    val pads = listOf(
        PillPadSpec(-0.56f, -0.44f, (PI / 4.0).toFloat(), ScaleCadSegment.LEFT_FOOT_PAD),
        PillPadSpec(0.56f, -0.44f, (-PI / 4.0).toFloat(), ScaleCadSegment.RIGHT_FOOT_PAD),
        PillPadSpec(-0.56f, 0.50f, (-PI / 4.0).toFloat(), ScaleCadSegment.LEFT_FOOT_PAD),
        PillPadSpec(0.56f, 0.50f, (PI / 4.0).toFloat(), ScaleCadSegment.RIGHT_FOOT_PAD),
    )

    val pulseAlpha = if (reducedMotion) 0.78f else (0.45f + 0.45f * abs(sin(scanSweep * PI)).toFloat())

    pads.forEach { pad ->
        val isSegmentFault = pad.segment in state.faultSegments ||
            ((state.stage == ScaleCadStage.ELECTRODE_WARNING || state.isPartialContact) &&
                pad.segment !in state.activeSegments)
        val isSegmentActive = !isSegmentFault && (
            state.footCircuitClosed ||
                pad.segment in state.activeSegments ||
                (state.stage == ScaleCadStage.LOCKED_COMPLETE && state.faultSegments.isEmpty())
            )

        val padRing = buildStadiumPoints3d(
            cx = pad.cx,
            cy = pad.cy,
            z = surfaceZ,
            halfLength = 0.25f,
            halfRadius = 0.105f,
            angleRad = pad.angleRad,
        )
        val bevelRing = padRing.map { Vec3(it.x, it.y, surfaceZ - 0.008f) }
        val padCenterScreen = project3d(Vec3(pad.cx, pad.cy, surfaceZ), yawRad, pitchRad, center, scalePx)

        // Subsurface diffuser glow under active/warned corner electrode pads.
        val glowColor = when {
            isSegmentFault -> coral.copy(alpha = pulseAlpha * 0.42f)
            isSegmentActive && state.stage == ScaleCadStage.MEASURING_HEART_RATE -> emerald.copy(alpha = 0.36f)
            isSegmentActive -> emerald.copy(alpha = 0.40f)
            state.stage == ScaleCadStage.STEP_ON -> cobalt.copy(alpha = pulseAlpha * 0.28f)
            else -> Color.Transparent
        }
        if (glowColor.alpha > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = padCenterScreen,
                    radius = scalePx * 0.34f,
                ),
                radius = scalePx * 0.34f,
                center = padCenterScreen,
            )
        }

        buildProjectedPath(paths.scratch, bevelRing, yawRad, pitchRad, center, scalePx)
        drawPath(paths.scratch, color = metalShadow.copy(alpha = 0.85f))

        buildProjectedPath(paths.scratch, padRing, yawRad, pitchRad, center, scalePx)
        drawPath(
            path = paths.scratch,
            brush = Brush.linearGradient(
                colors = listOf(metalBright, metalMid, metalShadow),
                start = Offset(padCenterScreen.x - scalePx * 0.2f, padCenterScreen.y - scalePx * 0.15f),
                end = Offset(padCenterScreen.x + scalePx * 0.2f, padCenterScreen.y + scalePx * 0.15f),
            ),
        )
        // Specular optical glaze over closed corner pad metal.
        if (isSegmentActive) {
            drawPath(
                path = paths.scratch,
                color = emerald.copy(alpha = if (reducedMotion) 0.18f else 0.14f + 0.10f * pulseAlpha),
            )
        }

        val ringColor = when {
            isSegmentFault -> coral.copy(alpha = pulseAlpha)
            isSegmentActive && state.stage == ScaleCadStage.MEASURING_HEART_RATE -> emerald
            isSegmentActive -> emerald.copy(alpha = 0.94f)
            state.stage == ScaleCadStage.SETTLING_WEIGHT -> amber.copy(alpha = 0.78f)
            state.stage == ScaleCadStage.STEP_ON || state.stage == ScaleCadStage.DETECTING_SCAN ->
                cobalt.copy(alpha = if (state.stage == ScaleCadStage.STEP_ON) pulseAlpha else 0.35f)
            else -> metalBright.copy(alpha = 0.45f)
        }
        drawPath(
            path = paths.scratch,
            color = ringColor,
            style = Stroke(
                width = (scalePx * if (isSegmentFault || isSegmentActive) 0.026f else 0.014f).coerceAtLeast(1.4f),
            ),
        )

        // Corner foot-placement reticle dot inside pad during STEP_ON.
        if (state.stage == ScaleCadStage.STEP_ON) {
            drawCircle(
                color = cobalt.copy(alpha = pulseAlpha * 0.85f),
                radius = (scalePx * 0.036f).coerceAtLeast(2.2f),
                center = padCenterScreen,
                style = Stroke(width = (scalePx * 0.010f).coerceAtLeast(1f)),
            )
        }

        // Highlight corner guide bracket around pads when electrode contact is open or incomplete.
        if (isSegmentFault) {
            val haloRing = buildStadiumPoints3d(
                cx = pad.cx,
                cy = pad.cy,
                z = surfaceZ + 0.008f,
                halfLength = 0.295f,
                halfRadius = 0.145f,
                angleRad = pad.angleRad,
            )
            buildProjectedPath(paths.scratch, haloRing, yawRad, pitchRad, center, scalePx)
            drawPath(
                path = paths.scratch,
                color = amber.copy(alpha = pulseAlpha * 0.85f),
                style = Stroke(
                    width = (scalePx * 0.015f).coerceAtLeast(1.2f),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), phase = circuitPhase * 42f),
                ),
            )
        }
    }

    // Draw bilateral 50 kHz foot-to-foot impedance arc OR open-circuit warning bridge.
    drawBilateralCircuitOverlay(
        paths = paths,
        state = state,
        yawRad = yawRad,
        pitchRad = pitchRad,
        center = center,
        scalePx = scalePx,
        surfaceZ = surfaceZ + 0.012f,
        circuitPhase = circuitPhase,
        pulseAlpha = pulseAlpha,
        emerald = emerald,
        cobalt = cobalt,
        amber = amber,
        coral = coral,
    )
}

private fun DrawScope.drawPro8EQuadrantsAndHandlebar(
    paths: CadPathCache,
    state: ScaleCadUiState,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    surfaceZ: Float,
    handleLift: Float,
    circuitPhase: Float,
    reducedMotion: Boolean,
    chassisBevel: Color,
    metalBright: Color,
    metalMid: Color,
    metalShadow: Color,
    emerald: Color,
    cobalt: Color,
    amber: Color,
    coral: Color,
) {
    // 4 ITO quadrant seams (vertical + horizontal cross grooves matching cult_smart_scale_pro.png).
    val seamStroke = (scalePx * 0.022f).coerceAtLeast(1.8f)
    drawLine(
        color = chassisBevel,
        start = project3d(Vec3(0f, -0.96f, surfaceZ), yawRad, pitchRad, center, scalePx),
        end = project3d(Vec3(0f, 0.96f, surfaceZ), yawRad, pitchRad, center, scalePx),
        strokeWidth = seamStroke,
    )
    drawLine(
        color = chassisBevel,
        start = project3d(Vec3(-0.96f, 0.02f, surfaceZ), yawRad, pitchRad, center, scalePx),
        end = project3d(Vec3(0.96f, 0.02f, surfaceZ), yawRad, pitchRad, center, scalePx),
        strokeWidth = seamStroke,
    )

    // Left / Right foot ITO quadrant perimeters.
    val leftFault = ScaleCadSegment.LEFT_FOOT_PAD in state.faultSegments
    val rightFault = ScaleCadSegment.RIGHT_FOOT_PAD in state.faultSegments
    val leftActive = ScaleCadSegment.LEFT_FOOT_PAD in state.activeSegments || state.footCircuitClosed
    val rightActive = ScaleCadSegment.RIGHT_FOOT_PAD in state.activeSegments || state.footCircuitClosed

    listOf(
        Triple(-0.48f, leftFault, leftActive),
        Triple(0.48f, rightFault, rightActive),
    ).forEach { (qx, isFault, isActive) ->
        val quadColor = when {
            isFault -> coral.copy(alpha = 0.85f)
            isActive -> emerald.copy(alpha = 0.72f)
            state.stage == ScaleCadStage.STEP_ON -> cobalt.copy(alpha = 0.42f)
            else -> Color.Transparent
        }
        if (quadColor.alpha > 0f) {
            val zonePts = listOf(
                Vec3(qx - 0.34f, -0.68f, surfaceZ + 0.002f),
                Vec3(qx + 0.34f, -0.68f, surfaceZ + 0.002f),
                Vec3(qx + 0.34f, 0.74f, surfaceZ + 0.002f),
                Vec3(qx - 0.34f, 0.74f, surfaceZ + 0.002f),
            )
            buildProjectedPath(paths.scratch, zonePts, yawRad, pitchRad, center, scalePx)
            drawPath(
                path = paths.scratch,
                color = quadColor,
                style = Stroke(
                    width = (scalePx * 0.018f).coerceAtLeast(1.4f),
                    pathEffect = if (isFault) PathEffect.dashPathEffect(floatArrayOf(12f, 8f), circuitPhase * 40f) else null,
                ),
            )
        }
    }

    // 3D Retractable Handlebar assembly above rear bezel (-1.16y -> lifted closer to user when holding handles).
    val handleY = -1.17f + handleLift * 0.45f
    val handleZ = surfaceZ + 0.045f + handleLift

    // Tether cords from dock ports up to handlebar bridge when lifted.
    if (handleLift > 0.02f) {
        val tetherWidth = (scalePx * 0.016f).coerceAtLeast(1.2f)
        val tetherColor = if (state.handlebarCircuitClosed) emerald else cobalt
        drawLine(
            color = tetherColor.copy(alpha = 0.78f),
            start = project3d(Vec3(-0.22f, -0.96f, surfaceZ), yawRad, pitchRad, center, scalePx),
            end = project3d(Vec3(-0.18f, handleY, handleZ), yawRad, pitchRad, center, scalePx),
            strokeWidth = tetherWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tetherColor.copy(alpha = 0.78f),
            start = project3d(Vec3(0.22f, -0.96f, surfaceZ), yawRad, pitchRad, center, scalePx),
            end = project3d(Vec3(0.18f, handleY, handleZ), yawRad, pitchRad, center, scalePx),
            strokeWidth = tetherWidth,
            cap = StrokeCap.Round,
        )
    }

    val barLeft = project3d(Vec3(-0.74f, handleY, handleZ), yawRad, pitchRad, center, scalePx)
    val barRight = project3d(Vec3(0.74f, handleY, handleZ), yawRad, pitchRad, center, scalePx)
    val barThickness = scalePx * 0.14f

    // Anodized matte center cylinder.
    drawLine(
        color = chassisBevel,
        start = barLeft,
        end = barRight,
        strokeWidth = barThickness,
        cap = StrokeCap.Round,
    )

    // Left brushed-chrome handle grip sleeve.
    drawHandleGripSleeve(
        pStart = project3d(Vec3(-0.70f, handleY, handleZ + 0.01f), yawRad, pitchRad, center, scalePx),
        pEnd = project3d(Vec3(-0.16f, handleY, handleZ + 0.01f), yawRad, pitchRad, center, scalePx),
        thickness = barThickness * 0.78f,
        isFault = ScaleCadSegment.LEFT_HANDLE in state.faultSegments,
        isActive = ScaleCadSegment.LEFT_HANDLE in state.activeSegments || state.handlebarCircuitClosed,
        isPrompted = state.stage == ScaleCadStage.HOLD_HANDLES,
        reducedMotion = reducedMotion,
        circuitPhase = circuitPhase,
        metalBright = metalBright,
        metalMid = metalMid,
        metalShadow = metalShadow,
        emerald = emerald,
        cobalt = cobalt,
        amber = amber,
        coral = coral,
    )

    // Right brushed-chrome handle grip sleeve.
    drawHandleGripSleeve(
        pStart = project3d(Vec3(0.16f, handleY, handleZ + 0.01f), yawRad, pitchRad, center, scalePx),
        pEnd = project3d(Vec3(0.70f, handleY, handleZ + 0.01f), yawRad, pitchRad, center, scalePx),
        thickness = barThickness * 0.78f,
        isFault = ScaleCadSegment.RIGHT_HANDLE in state.faultSegments,
        isActive = ScaleCadSegment.RIGHT_HANDLE in state.activeSegments || state.handlebarCircuitClosed,
        isPrompted = state.stage == ScaleCadStage.HOLD_HANDLES,
        reducedMotion = reducedMotion,
        circuitPhase = circuitPhase,
        metalBright = metalBright,
        metalMid = metalMid,
        metalShadow = metalShadow,
        emerald = emerald,
        cobalt = cobalt,
        amber = amber,
        coral = coral,
    )
}

private fun DrawScope.drawHandleGripSleeve(
    pStart: Offset,
    pEnd: Offset,
    thickness: Float,
    isFault: Boolean,
    isActive: Boolean,
    isPrompted: Boolean,
    reducedMotion: Boolean,
    circuitPhase: Float,
    metalBright: Color,
    metalMid: Color,
    metalShadow: Color,
    emerald: Color,
    cobalt: Color,
    amber: Color,
    coral: Color,
) {
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(metalBright, metalMid, metalShadow),
            startY = minOf(pStart.y, pEnd.y) - thickness * 0.5f,
            endY = maxOf(pStart.y, pEnd.y) + thickness * 0.5f,
        ),
        start = pStart,
        end = pEnd,
        strokeWidth = thickness,
        cap = StrokeCap.Round,
    )
    val accent = when {
        isFault -> coral.copy(alpha = 0.90f)
        isActive -> emerald.copy(alpha = 0.85f)
        isPrompted -> {
            val alpha = if (reducedMotion) 0.82f else (0.45f + 0.45f * abs(sin(circuitPhase * PI)).toFloat())
            cobalt.copy(alpha = alpha)
        }
        else -> null
    }
    if (accent != null) {
        drawLine(
            color = accent,
            start = pStart,
            end = pEnd,
            strokeWidth = thickness * 1.16f,
            cap = StrokeCap.Round,
        )
        // Re-stroke core highlight so metallic reflection stays crisp inside aura.
        drawLine(
            color = if (isFault) amber.copy(alpha = 0.95f) else metalBright.copy(alpha = 0.88f),
            start = pStart,
            end = pEnd,
            strokeWidth = thickness * 0.42f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawBilateralCircuitOverlay(
    paths: CadPathCache,
    state: ScaleCadUiState,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    surfaceZ: Float,
    circuitPhase: Float,
    pulseAlpha: Float,
    emerald: Color,
    cobalt: Color,
    amber: Color,
    coral: Color,
) {
    val openWarning = state.stage == ScaleCadStage.ELECTRODE_WARNING || state.isPartialContact
    val activeArc = !openWarning && (
        state.footCircuitClosed ||
            state.stage == ScaleCadStage.MEASURING_BIA ||
            state.stage == ScaleCadStage.MEASURING_HEART_RATE ||
            state.stage == ScaleCadStage.LOCKED_COMPLETE
        )

    if (!activeArc && !openWarning && state.stage != ScaleCadStage.STEP_ON) return

    val strokePx = (scalePx * 0.022f).coerceAtLeast(1.8f)

    if (openWarning) {
        // Honest open-circuit / partial-pad indicator: dashed coral traces breaking cleanly at center gap.
        val leftStart = project3d(Vec3(-0.52f, 0.36f, surfaceZ), yawRad, pitchRad, center, scalePx)
        val leftBreak = project3d(Vec3(-0.18f, 0.36f, surfaceZ), yawRad, pitchRad, center, scalePx)
        val rightStart = project3d(Vec3(0.52f, 0.36f, surfaceZ), yawRad, pitchRad, center, scalePx)
        val rightBreak = project3d(Vec3(0.18f, 0.36f, surfaceZ), yawRad, pitchRad, center, scalePx)
        val gapEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), circuitPhase * 36f)
        drawLine(coral.copy(alpha = pulseAlpha), leftStart, leftBreak, strokeWidth = strokePx, cap = StrokeCap.Round, pathEffect = gapEffect)
        drawLine(coral.copy(alpha = pulseAlpha), rightStart, rightBreak, strokeWidth = strokePx, cap = StrokeCap.Round, pathEffect = gapEffect)

        // Open-switch break + X glyph across center bridge between -0.14 and +0.14.
        val gapA = project3d(Vec3(-0.12f, 0.36f, surfaceZ + 0.01f), yawRad, pitchRad, center, scalePx)
        val gapUp = project3d(Vec3(0.08f, 0.24f, surfaceZ + 0.04f), yawRad, pitchRad, center, scalePx)
        drawLine(amber.copy(alpha = 0.95f), gapA, gapUp, strokeWidth = strokePx * 1.1f, cap = StrokeCap.Round)
        val crossSize = strokePx * 1.8f
        val gapMid = Offset((leftBreak.x + rightBreak.x) * 0.5f, (leftBreak.y + rightBreak.y) * 0.5f)
        drawLine(
            coral.copy(alpha = pulseAlpha),
            Offset(gapMid.x - crossSize, gapMid.y - crossSize),
            Offset(gapMid.x + crossSize, gapMid.y + crossSize),
            strokeWidth = strokePx * 0.85f,
            cap = StrokeCap.Round,
        )
        drawLine(
            coral.copy(alpha = pulseAlpha),
            Offset(gapMid.x + crossSize, gapMid.y - crossSize),
            Offset(gapMid.x - crossSize, gapMid.y + crossSize),
            strokeWidth = strokePx * 0.85f,
            cap = StrokeCap.Round,
        )
        drawCircle(amber, radius = strokePx * 1.25f, center = gapA)
        drawCircle(coral, radius = strokePx * 1.25f, center = rightBreak)
        return
    }

    if (state.stage == ScaleCadStage.STEP_ON) {
        val leftHint = project3d(Vec3(-0.46f, 0.42f, surfaceZ), yawRad, pitchRad, center, scalePx)
        val rightHint = project3d(Vec3(0.46f, 0.42f, surfaceZ), yawRad, pitchRad, center, scalePx)
        val midHint = project3d(Vec3(0f, 0.30f, surfaceZ), yawRad, pitchRad, center, scalePx)
        paths.scratch.rewind()
        paths.scratch.moveTo(leftHint.x, leftHint.y)
        paths.scratch.quadraticTo(midHint.x, midHint.y, rightHint.x, rightHint.y)
        drawPath(
            path = paths.scratch,
            color = cobalt.copy(alpha = pulseAlpha * 0.65f),
            style = Stroke(width = strokePx * 0.85f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), circuitPhase * 40f)),
        )
        return
    }

    // Closed 4-corner tetra-polar 50 kHz circuit + bilateral foot bridge & animated carrier nodes.
    val leftTop = project3d(Vec3(-0.56f, -0.36f, surfaceZ), yawRad, pitchRad, center, scalePx)
    val leftBot = project3d(Vec3(-0.56f, 0.42f, surfaceZ), yawRad, pitchRad, center, scalePx)
    val rightTop = project3d(Vec3(0.56f, -0.36f, surfaceZ), yawRad, pitchRad, center, scalePx)
    val rightBot = project3d(Vec3(0.56f, 0.42f, surfaceZ), yawRad, pitchRad, center, scalePx)
    val centerBridge = project3d(Vec3(0f, 0.04f, surfaceZ + 0.015f), yawRad, pitchRad, center, scalePx)

    val circuitColor = if (state.stage == ScaleCadStage.LOCKED_COMPLETE) emerald else cobalt
    val flowDash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), -circuitPhase * 48f)

    drawLine(emerald.copy(alpha = 0.72f), leftTop, leftBot, strokeWidth = strokePx * 0.9f, cap = StrokeCap.Round)
    drawLine(emerald.copy(alpha = 0.72f), rightTop, rightBot, strokeWidth = strokePx * 0.9f, cap = StrokeCap.Round)
    // Subtle cross-chassis Sense/Drive lines coupling all 4 corner pads.
    drawLine(cobalt.copy(alpha = 0.28f), leftTop, centerBridge, strokeWidth = strokePx * 0.55f, pathEffect = flowDash)
    drawLine(cobalt.copy(alpha = 0.28f), rightTop, centerBridge, strokeWidth = strokePx * 0.55f, pathEffect = flowDash)
    drawLine(cobalt.copy(alpha = 0.28f), leftBot, centerBridge, strokeWidth = strokePx * 0.55f, pathEffect = flowDash)
    drawLine(cobalt.copy(alpha = 0.28f), rightBot, centerBridge, strokeWidth = strokePx * 0.55f, pathEffect = flowDash)

    val bridgeMid = project3d(Vec3(0f, 0.32f, surfaceZ + 0.03f), yawRad, pitchRad, center, scalePx)
    paths.scratch.rewind()
    paths.scratch.moveTo(leftBot.x, leftBot.y)
    paths.scratch.quadraticTo(bridgeMid.x, bridgeMid.y, rightBot.x, rightBot.y)
    drawPath(
        path = paths.scratch,
        color = circuitColor.copy(alpha = 0.88f),
        style = Stroke(width = strokePx, cap = StrokeCap.Round, pathEffect = flowDash),
    )

    // Animated dual signal carrier packets along the bilateral foot bridge.
    listOf(circuitPhase, (circuitPhase + 0.5f) % 1f).forEach { t ->
        val oneMinusT = 1f - t
        val packetX = oneMinusT * oneMinusT * leftBot.x + 2f * oneMinusT * t * bridgeMid.x + t * t * rightBot.x
        val packetY = oneMinusT * oneMinusT * leftBot.y + 2f * oneMinusT * t * bridgeMid.y + t * t * rightBot.y
        drawCircle(color = cobalt.copy(alpha = 0.32f), radius = strokePx * 2.4f, center = Offset(packetX, packetY))
        drawCircle(color = emerald, radius = strokePx * 1.15f, center = Offset(packetX, packetY))
    }
}

private fun DrawScope.drawCenterCultMedallionAndHeartbeat(
    paths: CadPathCache,
    state: ScaleCadUiState,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    surfaceZ: Float,
    heartBeatPhase: Float,
    reducedMotion: Boolean,
    metalBright: Color,
    chassisBevel: Color,
    coral: Color,
    cobalt: Color,
    emerald: Color,
) {
    val medCenter = project3d(Vec3(0f, 0.02f, surfaceZ), yawRad, pitchRad, center, scalePx)
    val isHeartStage = state.stage == ScaleCadStage.MEASURING_HEART_RATE ||
        (state.stage == ScaleCadStage.LOCKED_COMPLETE && state.heartRateBpm != null)

    if (state.model == ScaleCadModel.PRO_8E) {
        val medRadius = scalePx * 0.145f
        drawCircle(color = chassisBevel, radius = medRadius, center = medCenter)
        drawCircle(
            color = metalBright.copy(alpha = 0.82f),
            radius = medRadius,
            center = medCenter,
            style = Stroke(width = (scalePx * 0.012f).coerceAtLeast(1f)),
        )
    }

    if (isHeartStage) {
        // Double-peak systolic/diastolic pulse curve aligned 1:1 with heartBeatPhase in [0, 1).
        val systole = exp(-((heartBeatPhase - 0.14f) * (heartBeatPhase - 0.14f)) / 0.0045f)
        val diastole = 0.62f * exp(-((heartBeatPhase - 0.32f) * (heartBeatPhase - 0.32f)) / 0.006f)
        val pulseStrength = if (reducedMotion) 0.5f else (systole + diastole).coerceIn(0f, 1.15f)

        // Dual concentric expanding cardiac pressure waves across tempered glass deck.
        if (!reducedMotion) {
            listOf(0.10f, 0.56f).forEach { phaseOffset ->
                val rippleT = ((heartBeatPhase - phaseOffset).mod(1f))
                val rippleRadius = scalePx * (0.14f + rippleT * 0.68f)
                val rippleAlpha = ((1f - rippleT) * 0.42f).coerceIn(0f, 0.42f)
                drawCircle(
                    color = coral.copy(alpha = rippleAlpha),
                    radius = rippleRadius,
                    center = medCenter,
                    style = Stroke(width = (scalePx * 0.015f).coerceAtLeast(1.1f)),
                )
            }
        }

        // Glow halo + vector anatomical heart beating at true heartRateBpm cadence.
        val heartScale = scalePx * (0.095f + 0.026f * pulseStrength)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coral.copy(alpha = 0.48f + 0.25f * pulseStrength), Color.Transparent),
                center = medCenter,
                radius = heartScale * 2.2f,
            ),
            radius = heartScale * 2.2f,
            center = medCenter,
        )
        drawVectorHeart(
            path = paths.heartPath,
            center = medCenter,
            size = heartScale,
            fillColor = coral,
        )

        // Real-time scrolling P-QRS-T ECG wave trace below the center medallion on lower glass deck.
        drawEcgWaveformBand(
            paths = paths,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = scalePx,
            surfaceZ = surfaceZ + 0.004f,
            heartBeatPhase = heartBeatPhase,
            reducedMotion = reducedMotion,
            traceColor = if (state.stage == ScaleCadStage.LOCKED_COMPLETE && state.heartRateBpm != null) emerald else coral,
            trackColor = cobalt.copy(alpha = 0.22f),
        )
        return
    }

    // Standard Cult geometric sunburst emblem etched into center of deck.
    val iconRadius = scalePx * 0.075f
    val iconStroke = (scalePx * 0.014f).coerceAtLeast(1.1f)
    val iconColor = when (state.stage) {
        ScaleCadStage.LOCKED_COMPLETE -> emerald
        ScaleCadStage.ELECTRODE_WARNING -> metalBright.copy(alpha = 0.65f)
        else -> metalBright.copy(alpha = 0.9f)
    }
    drawCircle(
        color = iconColor,
        radius = iconRadius * 0.22f,
        center = Offset(medCenter.x, medCenter.y - iconRadius * 0.42f),
        style = Stroke(width = iconStroke),
    )
    for (i in 0 until 5) {
        val a = (-PI / 2.0) + (i - 2) * 0.55
        val rInner = iconRadius * 0.44f
        val rOuter = iconRadius * 0.85f
        drawLine(
            color = iconColor,
            start = Offset(
                medCenter.x + (rInner * cos(a)).toFloat(),
                medCenter.y - iconRadius * 0.1f + (rInner * sin(a)).toFloat(),
            ),
            end = Offset(
                medCenter.x + (rOuter * cos(a)).toFloat(),
                medCenter.y - iconRadius * 0.1f + (rOuter * sin(a)).toFloat(),
            ),
            strokeWidth = iconStroke,
            cap = StrokeCap.Round,
        )
    }
    // Lower chevron silhouette legs of Cult figure.
    drawLine(
        color = iconColor,
        start = Offset(medCenter.x, medCenter.y + iconRadius * 0.08f),
        end = Offset(medCenter.x - iconRadius * 0.46f, medCenter.y + iconRadius * 0.58f),
        strokeWidth = iconStroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = iconColor,
        start = Offset(medCenter.x, medCenter.y + iconRadius * 0.08f),
        end = Offset(medCenter.x + iconRadius * 0.46f, medCenter.y + iconRadius * 0.58f),
        strokeWidth = iconStroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawVectorHeart(
    path: Path,
    center: Offset,
    size: Float,
    fillColor: Color,
) {
    path.rewind()
    val w = size
    val h = size
    path.moveTo(center.x, center.y + h * 0.72f)
    path.cubicTo(
        center.x - w * 1.12f,
        center.y + h * 0.05f,
        center.x - w * 0.78f,
        center.y - h * 0.92f,
        center.x,
        center.y - h * 0.25f,
    )
    path.cubicTo(
        center.x + w * 0.78f,
        center.y - h * 0.92f,
        center.x + w * 1.12f,
        center.y + h * 0.05f,
        center.x,
        center.y + h * 0.72f,
    )
    path.close()
    drawPath(path = path, color = fillColor)
}

private fun DrawScope.drawEcgWaveformBand(
    paths: CadPathCache,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    surfaceZ: Float,
    heartBeatPhase: Float,
    reducedMotion: Boolean,
    traceColor: Color,
    trackColor: Color,
) {
    val baselineStart = project3d(Vec3(-0.46f, 0.68f, surfaceZ), yawRad, pitchRad, center, scalePx)
    val baselineEnd = project3d(Vec3(0.46f, 0.68f, surfaceZ), yawRad, pitchRad, center, scalePx)
    drawLine(
        color = trackColor,
        start = baselineStart,
        end = baselineEnd,
        strokeWidth = (scalePx * 0.010f).coerceAtLeast(1f),
        cap = StrokeCap.Round,
    )

    paths.ecgWave.rewind()
    val sampleCount = 46
    for (i in 0..sampleCount) {
        val u = i / sampleCount.toFloat()
        val worldX = -0.44f + u * 0.88f
        val localBeat = if (reducedMotion) (u * 1.8f) % 1f else ((u * 1.6f - heartBeatPhase).mod(1f))
        val ecgAmp = ecgAmplitudeAt(localBeat)
        val p = project3d(
            Vec3(worldX, 0.68f - ecgAmp * 0.16f, surfaceZ + ecgAmp * 0.04f),
            yawRad,
            pitchRad,
            center,
            scalePx,
        )
        if (i == 0) {
            paths.ecgWave.moveTo(p.x, p.y)
        } else {
            paths.ecgWave.lineTo(p.x, p.y)
        }
    }
    drawPath(
        path = paths.ecgWave,
        color = traceColor,
        style = Stroke(
            width = (scalePx * 0.020f).coerceAtLeast(1.6f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )

    // Luminous leading phosphor bead riding along the live projected ECG waveform.
    val scanU = if (reducedMotion) 0.55f else heartBeatPhase
    val leadLocalBeat = if (reducedMotion) (scanU * 1.8f) % 1f else ((scanU * 1.6f - heartBeatPhase).mod(1f))
    val leadAmp = ecgAmplitudeAt(leadLocalBeat)
    val leadPoint = project3d(
        Vec3(-0.44f + scanU * 0.88f, 0.68f - leadAmp * 0.16f, surfaceZ + leadAmp * 0.04f),
        yawRad,
        pitchRad,
        center,
        scalePx,
    )
    drawCircle(
        color = traceColor.copy(alpha = 0.35f),
        radius = (scalePx * 0.036f).coerceAtLeast(3f),
        center = leadPoint,
    )
    drawCircle(
        color = traceColor,
        radius = (scalePx * 0.018f).coerceAtLeast(1.8f),
        center = leadPoint,
    )
}

private fun ecgAmplitudeAt(phase: Float): Float {
    // Classic P-QRS-T synthetic waveform profile scaled inside [-0.35, +1.0].
    val pWave = 0.16f * exp(-((phase - 0.18f) * (phase - 0.18f)) / 0.0020f)
    val qDip = -0.18f * exp(-((phase - 0.30f) * (phase - 0.30f)) / 0.0005f)
    val rPeak = 1.00f * exp(-((phase - 0.34f) * (phase - 0.34f)) / 0.0004f)
    val sDip = -0.32f * exp(-((phase - 0.38f) * (phase - 0.38f)) / 0.0005f)
    val tWave = 0.28f * exp(-((phase - 0.60f) * (phase - 0.60f)) / 0.0045f)
    return pWave + qDip + rPeak + sDip + tWave
}

private fun DrawScope.drawSevenSegmentGlassDisplay(
    paths: CadPathCache,
    state: ScaleCadUiState,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    surfaceZ: Float,
    scanSweep: Float,
    heartBeatPhase: Float,
    reducedMotion: Boolean,
    ledActive: Color,
    ledOff: Color,
    bezelFill: Color,
    cobalt: Color,
    coral: Color,
    amber: Color,
    emerald: Color,
) {
    // Upper recessed display bezel position matching cult_smart_scale.png top LED module.
    val bezelCorners = listOf(
        Vec3(-0.34f, -0.84f, surfaceZ - 0.002f),
        Vec3(0.34f, -0.84f, surfaceZ - 0.002f),
        Vec3(0.34f, -0.60f, surfaceZ - 0.002f),
        Vec3(-0.34f, -0.60f, surfaceZ - 0.002f),
    )
    buildProjectedPath(paths.scratch, bezelCorners, yawRad, pitchRad, center, scalePx)
    drawPath(
        path = paths.scratch,
        color = bezelFill.copy(alpha = 0.72f),
    )
    drawPath(
        path = paths.scratch,
        color = ledOff.copy(alpha = 0.65f),
        style = Stroke(width = (scalePx * 0.007f).coerceAtLeast(0.8f)),
    )

    val digitText = when {
        state.liveWeightKg != null -> {
            val clamped = state.liveWeightKg.coerceIn(0.0, 999.9)
            if (clamped >= 100.0) {
                String.format(Locale.US, "%5.1f", clamped)
            } else {
                String.format(Locale.US, "%5.2f", clamped)
            }
        }
        state.stage == ScaleCadStage.DETECTING_SCAN || state.stage == ScaleCadStage.STEP_ON -> "----"
        else -> "0.00"
    }
    val digitsOnly = digitText.filter { it != '.' }.take(4).padStart(4, ' ')
    val dotAfterIndex = digitText.indexOf('.').let { dotIdx ->
        if (dotIdx <= 0) -1 else dotIdx - 1
    }

    val digitTint = when (state.stage) {
        ScaleCadStage.ELECTRODE_WARNING -> amber
        ScaleCadStage.LOCKED_COMPLETE -> emerald
        else -> ledActive
    }

    val startX = -0.25f
    val digitSpacing = 0.135f
    val digitW = 0.088f
    val digitH = 0.138f
    val digitY = -0.72f
    val segStroke = (scalePx * 0.014f).coerceAtLeast(1.2f)

    digitsOnly.forEachIndexed { idx, ch ->
        val cx = startX + idx * digitSpacing
        drawProjectedSevenSegmentChar(
            char = ch,
            showDot = idx == dotAfterIndex,
            cx = cx,
            cy = digitY,
            width = digitW,
            height = digitH,
            z = surfaceZ + 0.004f,
            yawRad = yawRad,
            pitchRad = pitchRad,
            center = center,
            scalePx = scalePx,
            strokePx = segStroke,
            onColor = digitTint,
            offColor = ledOff.copy(alpha = 0.42f),
        )
    }

    // Status LED indicators on right side of LED cluster (wireless beacon + heart indicator).
    val btCenter = project3d(Vec3(0.255f, -0.76f, surfaceZ + 0.004f), yawRad, pitchRad, center, scalePx)
    val btAlpha = if (state.deviceDetected || state.liveWeightKg != null) 0.95f else {
        if (reducedMotion) 0.55f else 0.35f + 0.55f * abs(sin(scanSweep * PI)).toFloat()
    }
    drawCircle(
        color = cobalt.copy(alpha = btAlpha),
        radius = (scalePx * 0.022f).coerceAtLeast(2f),
        center = btCenter,
    )

    val hrLedCenter = project3d(Vec3(0.255f, -0.68f, surfaceZ + 0.004f), yawRad, pitchRad, center, scalePx)
    val hrActive = state.stage == ScaleCadStage.MEASURING_HEART_RATE || state.heartRateBpm != null
    val hrPulseScale = if (hrActive && !reducedMotion) {
        1f + 0.35f * exp(-((heartBeatPhase - 0.14f) * (heartBeatPhase - 0.14f)) / 0.005f)
    } else {
        1f
    }
    drawCircle(
        color = if (hrActive) coral else ledOff.copy(alpha = 0.5f),
        radius = (scalePx * 0.020f * hrPulseScale).coerceAtLeast(1.8f),
        center = hrLedCenter,
    )
}

private fun DrawScope.drawProjectedSevenSegmentChar(
    char: Char,
    showDot: Boolean,
    cx: Float,
    cy: Float,
    width: Float,
    height: Float,
    z: Float,
    yawRad: Float,
    pitchRad: Float,
    center: Offset,
    scalePx: Float,
    strokePx: Float,
    onColor: Color,
    offColor: Color,
) {
    // Bitmask: a(top)=1, b(top-right)=2, c(bot-right)=4, d(bot)=8, e(bot-left)=16, f(top-left)=32, g(mid)=64
    val mask = when (char) {
        '0' -> 0b0111111
        '1' -> 0b0000110
        '2' -> 0b1011011
        '3' -> 0b1001111
        '4' -> 0b1100110
        '5' -> 0b1101101
        '6' -> 0b1111101
        '7' -> 0b0000111
        '8' -> 0b1111111
        '9' -> 0b1101111
        '-' -> 0b1000000
        else -> 0
    }
    val hw = width * 0.5f
    val hh = height * 0.5f
    val inset = width * 0.08f
    val segLines = listOf(
        Pair(Vec3(cx - hw + inset, cy - hh, z), Vec3(cx + hw - inset, cy - hh, z)), // a
        Pair(Vec3(cx + hw, cy - hh + inset, z), Vec3(cx + hw, cy - inset, z)), // b
        Pair(Vec3(cx + hw, cy + inset, z), Vec3(cx + hw, cy + hh - inset, z)), // c
        Pair(Vec3(cx - hw + inset, cy + hh, z), Vec3(cx + hw - inset, cy + hh, z)), // d
        Pair(Vec3(cx - hw, cy + inset, z), Vec3(cx - hw, cy + hh - inset, z)), // e
        Pair(Vec3(cx - hw, cy - hh + inset, z), Vec3(cx - hw, cy - inset, z)), // f
        Pair(Vec3(cx - hw + inset, cy, z), Vec3(cx + hw - inset, cy, z)), // g
    )
    segLines.forEachIndexed { segIdx, (a, b) ->
        val lit = (mask and (1 shl segIdx)) != 0
        drawLine(
            color = if (lit) onColor else offColor,
            start = project3d(a, yawRad, pitchRad, center, scalePx),
            end = project3d(b, yawRad, pitchRad, center, scalePx),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
    if (showDot) {
        val dotPos = project3d(Vec3(cx + hw + width * 0.24f, cy + hh, z), yawRad, pitchRad, center, scalePx)
        drawCircle(color = onColor, radius = strokePx * 0.62f, center = dotPos)
    }
}

private fun buildStadiumPoints3d(
    cx: Float,
    cy: Float,
    z: Float,
    halfLength: Float,
    halfRadius: Float,
    angleRad: Float,
): List<Vec3> {
    val straight = (halfLength - halfRadius).coerceAtLeast(0.02f)
    val localPts = ArrayList<Pair<Float, Float>>(24)
    // Right endcap (-PI/2 .. +PI/2)
    for (i in 0..8) {
        val a = -PI / 2.0 + PI * (i / 8.0)
        localPts.add((straight + halfRadius * cos(a)).toFloat() to (halfRadius * sin(a)).toFloat())
    }
    // Left endcap (+PI/2 .. +3PI/2)
    for (i in 0..8) {
        val a = PI / 2.0 + PI * (i / 8.0)
        localPts.add((-straight + halfRadius * cos(a)).toFloat() to (halfRadius * sin(a)).toFloat())
    }
    val cosA = cos(angleRad)
    val sinA = sin(angleRad)
    return localPts.map { (lx, ly) ->
        Vec3(
            x = cx + lx * cosA - ly * sinA,
            y = cy + lx * sinA + ly * cosA,
            z = z,
        )
    }
}

private fun buildCadSemantics(state: ScaleCadUiState): String = when (state.stage) {
    ScaleCadStage.DETECTING_SCAN ->
        if (state.deviceDetected) "Scale hardware model ready and paired"
        else "Interactive hardware model scanning for your scale"
    ScaleCadStage.STEP_ON -> "Hardware model awaiting bare feet on the electrodes"
    ScaleCadStage.SETTLING_WEIGHT -> "Hardware model stabilizing live weight"
    ScaleCadStage.ELECTRODE_WARNING -> "Hardware model showing open electrode contact warning"
    ScaleCadStage.MEASURING_BIA -> "Hardware model showing closed foot impedance circuit"
    ScaleCadStage.HOLD_HANDLES -> "Hardware model prompting handlebar grip hold"
    ScaleCadStage.MEASURING_HEART_RATE ->
        if (state.heartRateBpm != null) "Hardware model pulsing heart rate wave at ${state.heartRateBpm} beats per minute"
        else "Hardware model measuring heart rate wave"
    ScaleCadStage.LOCKED_COMPLETE -> "Hardware model measurement complete"
}
