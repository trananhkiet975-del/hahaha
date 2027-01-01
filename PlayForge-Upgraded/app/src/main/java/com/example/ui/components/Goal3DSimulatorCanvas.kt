package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.football.ShotOutcomeType
import com.example.football.ShotParams3D
import com.example.football.ShotPhysics3D
import com.example.football.ShotSimulationResult
import com.example.football.Vec3
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Broadcast-grade interactive 3D perspective goal simulator rendered in Jetpack Compose Canvas.
 * Includes volumetric floodlights, tiered stadium crowd, penalty box markings, top-bins targets,
 * Magnus trajectory glow + apex drop line, mini top-down curve radar, diving keeper, jumping wall,
 * rippling net impact, firework goal burst, and tap-to-aim lateral steering.
 */
@Composable
fun Goal3DSimulatorCanvas(
    params: ShotParams3D,
    result: ShotSimulationResult,
    animationProgress: Float,
    burstProgress: Float,
    modifier: Modifier = Modifier,
    onTapAimAngle: ((Float) -> Unit)? = null,
) {
    val isScoring = result.outcome == ShotOutcomeType.TOP_BINS_GOLAZO || result.outcome == ShotOutcomeType.GOAL
    val outcomeAccent = when (result.outcome) {
        ShotOutcomeType.TOP_BINS_GOLAZO -> CyberAmber
        ShotOutcomeType.GOAL -> EmeraldMint
        ShotOutcomeType.CROSSBAR_POST -> CyberAmber
        else -> SignalCoral
    }

    val apexHeightM = result.points.maxOfOrNull { it.y } ?: 0f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .border(1.5.dp, outcomeAccent.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .background(Color(0xFF060E1B))
            .semantics { contentDescription = "Mô phỏng khung thành 3D. Chạm để chọn hướng sút ngang." },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onTapAimAngle) {
                    if (onTapAimAngle != null) {
                        detectTapGestures { offset ->
                            val normX = ((offset.x / size.width.coerceAtLeast(1)) - 0.5f) * 2f
                            onTapAimAngle((normX * 24f).coerceIn(-24f, 24f))
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.33f
            val focal = min(w, h) * 1.20f
            val camHeight = 1.92f
            val camBack = 5.4f

            fun project(v: Vec3): Pair<Offset, Float> {
                val depth = max(1.2f, v.z + camBack)
                val scale = focal / depth
                val px = w * 0.5f + v.x * scale
                val py = horizonY + (camHeight - v.y) * scale
                return Offset(px, py) to scale
            }

            // 1. Night stadium sky, angled volumetric floodlight beams & crowd tier
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF040A15), Color(0xFF0B1C34), Color(0xFF10313E)),
                    startY = 0f,
                    endY = horizonY,
                ),
                size = Size(w, horizonY),
            )
            // Left volumetric beam
            val leftBeam = Path().apply {
                moveTo(w * 0.08f, 0f)
                lineTo(w * 0.22f, 0f)
                lineTo(w * 0.55f, horizonY + h * 0.25f)
                lineTo(w * 0.10f, horizonY + h * 0.25f)
                close()
            }
            drawPath(
                leftBeam,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x28E0F7FA), Color(0x0500E5FF), Color.Transparent),
                    startY = 0f,
                    endY = horizonY + h * 0.25f,
                ),
            )
            // Right volumetric beam
            val rightBeam = Path().apply {
                moveTo(w * 0.78f, 0f)
                lineTo(w * 0.92f, 0f)
                lineTo(w * 0.90f, horizonY + h * 0.25f)
                lineTo(w * 0.45f, horizonY + h * 0.25f)
                close()
            }
            drawPath(
                rightBeam,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x26FFF8E1), Color(0x05FFB300), Color.Transparent),
                    startY = 0f,
                    endY = horizonY + h * 0.25f,
                ),
            )
            // Twin floodlight halos
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66E0F7FA), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.07f),
                    radius = w * 0.26f,
                ),
                center = Offset(w * 0.14f, h * 0.07f),
                radius = w * 0.26f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x60FFF3C4), Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.07f),
                    radius = w * 0.26f,
                ),
                center = Offset(w * 0.86f, h * 0.07f),
                radius = w * 0.26f,
            )

            // Tiered stadium stands silhouette + subtle crowd lights
            drawRect(
                color = Color(0xFF091322),
                topLeft = Offset(0f, horizonY - h * 0.11f),
                size = Size(w, h * 0.11f),
            )
            drawLine(
                color = ElectricCyan.copy(alpha = 0.22f),
                start = Offset(0f, horizonY - h * 0.11f),
                end = Offset(w, horizonY - h * 0.11f),
                strokeWidth = 2f,
            )
            for (s in 0..26) {
                val sx = (s + 0.5f) / 27f * w
                val sy = horizonY - h * (0.025f + (s % 4) * 0.019f)
                val dotColor = when (s % 5) {
                    0 -> ElectricCyan.copy(alpha = 0.35f)
                    2 -> CyberAmber.copy(alpha = 0.32f)
                    else -> Color(0x33FFFFFF)
                }
                drawCircle(dotColor, radius = 2.1f, center = Offset(sx, sy))
            }

            // 2. Perspective mowed-grass pitch
            val maxZ = params.distanceM + 8f
            val stripeCount = 9
            for (i in 0 until stripeCount) {
                val z1 = (i.toFloat() / stripeCount) * maxZ
                val z2 = ((i + 1).toFloat() / stripeCount) * maxZ
                val p1 = project(Vec3(-15f, 0f, z1)).first
                val p2 = project(Vec3(15f, 0f, z1)).first
                val p3 = project(Vec3(15f, 0f, z2)).first
                val p4 = project(Vec3(-15f, 0f, z2)).first
                val grassColor = if (i % 2 == 0) Color(0xFF0E5338) else Color(0xFF0A412C)
                val stripePath = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    lineTo(p4.x, p4.y)
                    close()
                }
                drawPath(stripePath, color = grassColor)
            }
            // Depth vignette on lower pitch
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x33041410), Color.Transparent, Color(0x66030911)),
                    startY = horizonY,
                    endY = h,
                ),
                topLeft = Offset(0f, horizonY),
                size = Size(w, h - horizonY),
            )

            // White penalty box markings projected in 3D
            val goalZ = params.distanceM
            val boxLineColor = Color(0xB8FFFFFF)
            drawLine3D(Vec3(-12.5f, 0f, goalZ), Vec3(12.5f, 0f, goalZ), boxLineColor, 2.5f, ::project)
            val boxDepth = max(4f, goalZ - 16.5f)
            drawLine3D(Vec3(-10f, 0f, goalZ), Vec3(-10f, 0f, boxDepth), boxLineColor, 2f, ::project)
            drawLine3D(Vec3(10f, 0f, goalZ), Vec3(10f, 0f, boxDepth), boxLineColor, 2f, ::project)
            if (goalZ > 17f) {
                drawLine3D(Vec3(-10f, 0f, boxDepth), Vec3(10f, 0f, boxDepth), boxLineColor, 2f, ::project)
            }
            // Penalty spot
            val penSpot = project(Vec3(0f, 0.01f, max(1f, goalZ - 11f)))
            drawCircle(Color(0xCCFFFFFF), radius = max(2.2f, penSpot.second * 0.14f), center = penSpot.first)

            // 3. 3D Goal frame, net grid (with ripple), and sharp top-bins targets
            val hw = ShotPhysics3D.GOAL_HALF_WIDTH
            val gh = ShotPhysics3D.GOAL_HEIGHT
            val backDepth = 1.95f

            val topBinLeft = project(Vec3(-hw + 0.56f, gh - 0.50f, goalZ)).first
            val topBinRight = project(Vec3(hw - 0.56f, gh - 0.50f, goalZ)).first
            val binRadius = project(Vec3(0f, 0f, goalZ)).second * 0.56f
            listOf(topBinLeft, topBinRight).forEach { corner ->
                drawCircle(CyberAmber.copy(alpha = 0.20f), radius = binRadius, center = corner)
                drawCircle(CyberAmber.copy(alpha = 0.72f), radius = binRadius, center = corner, style = Stroke(2f))
                drawCircle(CyberAmber.copy(alpha = 0.45f), radius = binRadius * 0.48f, center = corner, style = Stroke(1.4f))
            }

            // Rippling net grid
            val netBulge = if (isScoring && burstProgress > 0f) sin(burstProgress * PI.toFloat()) * 1.0f else 0f
            val gp = result.goalCrossPoint
            val netColor = Color(0x52FFFFFF)
            for (ix in 0..12) {
                val nx = -hw + (ix / 12f) * (hw * 2f)
                val bulge = if (gp != null && netBulge > 0f) {
                    netBulge * max(0f, 1f - abs(nx - gp.x) / 1.8f)
                } else 0f
                drawLine3D(
                    Vec3(nx, 0f, goalZ + backDepth + bulge),
                    Vec3(nx, gh, goalZ + backDepth + bulge * 0.7f),
                    netColor,
                    1.2f,
                    ::project,
                )
            }
            for (iy in 0..6) {
                val ny = (iy / 6f) * gh
                val bulge = if (gp != null && netBulge > 0f) {
                    netBulge * max(0f, 1f - abs(ny - gp.y) / 1.3f)
                } else 0f
                drawLine3D(
                    Vec3(-hw, ny, goalZ + backDepth),
                    Vec3(hw, ny, goalZ + backDepth + bulge),
                    netColor,
                    1.2f,
                    ::project,
                )
            }
            // Side stanchions
            drawLine3D(Vec3(-hw, 0f, goalZ), Vec3(-hw, 0f, goalZ + backDepth), Color(0x88FFFFFF), 2f, ::project)
            drawLine3D(Vec3(hw, 0f, goalZ), Vec3(hw, 0f, goalZ + backDepth), Color(0x88FFFFFF), 2f, ::project)
            drawLine3D(Vec3(-hw, gh, goalZ), Vec3(-hw, gh, goalZ + backDepth), Color(0x88FFFFFF), 2f, ::project)
            drawLine3D(Vec3(hw, gh, goalZ), Vec3(hw, gh, goalZ + backDepth), Color(0x88FFFFFF), 2f, ::project)

            // Main goal posts & crossbar with crisp shadow
            drawLine3D(Vec3(-hw, 0f, goalZ), Vec3(-hw, gh, goalZ), Color.White, 5.5f, ::project)
            drawLine3D(Vec3(hw, 0f, goalZ), Vec3(hw, gh, goalZ), Color.White, 5.5f, ::project)
            drawLine3D(Vec3(-hw, gh, goalZ), Vec3(hw, gh, goalZ), Color.White, 5.5f, ::project)

            // 4. Animated diving goalkeeper
            val diveT = if (animationProgress > 0f) animationProgress.coerceIn(0f, 1f) else 0f
            val keeperCurX = params.keeperX + (result.keeperTargetX - params.keeperX) * (diveT * diveT)
            val keeperDiveLean = (result.keeperTargetX - params.keeperX).coerceIn(-1.25f, 1.25f) * diveT
            val keeperBasePair = project(Vec3(keeperCurX, 0f, goalZ - 0.35f))
            val keeperScale = keeperBasePair.second
            val keeperHead = project(Vec3(keeperCurX + keeperDiveLean * 0.45f, 1.65f, goalZ - 0.35f)).first
            drawCircle(Color(0x55000000), radius = keeperScale * 0.42f, center = keeperBasePair.first)
            drawLine(
                color = Color(0xFF1E88E5),
                start = keeperBasePair.first,
                end = keeperHead,
                strokeWidth = (keeperScale * 0.34f).coerceIn(8f, 26f),
                cap = StrokeCap.Round,
            )
            drawCircle(
                Color(0xFFFFEA00),
                radius = (keeperScale * 0.14f).coerceIn(4f, 10f),
                center = Offset(keeperHead.x + keeperDiveLean * keeperScale * 0.45f, keeperHead.y - keeperScale * 0.12f),
            )
            drawCircle(Color(0xFFFFCCBC), radius = (keeperScale * 0.17f).coerceIn(5f, 12f), center = keeperHead)

            // 5. Jumping defensive wall (free kicks)
            if (params.hasWall) {
                val wallZ = min(9.15f, params.distanceM * 0.48f)
                val wallJump = if (animationProgress in 0.12f..0.65f) {
                    sin((animationProgress - 0.12f) / 0.53f * PI.toFloat()) * 0.36f
                } else 0f
                val wallXs = listOf(-0.96f, -0.32f, 0.32f, 0.96f)
                for (dx in wallXs) {
                    val wx = params.wallCenterX + dx
                    val foot = project(Vec3(wx, wallJump, wallZ)).first
                    val top = project(Vec3(wx, 1.84f + wallJump, wallZ)).first
                    val s = project(Vec3(wx, 0f, wallZ)).second
                    drawCircle(Color(0x44000000), radius = s * 0.28f, center = project(Vec3(wx, 0f, wallZ)).first)
                    drawLine(
                        color = SignalCoral.copy(alpha = 0.92f),
                        start = foot,
                        end = top,
                        strokeWidth = (s * 0.28f).coerceIn(8f, 22f),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(Color(0xFF263238), radius = (s * 0.14f).coerceIn(4f, 11f), center = top)
                }
            }

            // 6. Trajectory shadow + neon curve + apex drop indicator
            val pts = result.points
            if (pts.size >= 2) {
                val shadowPath = Path()
                val arcPath = Path()
                val activeCount = if (animationProgress > 0f) {
                    max(2, (pts.size * animationProgress).toInt().coerceAtMost(pts.size))
                } else {
                    pts.size
                }

                var apexPoint = pts.first()
                for (i in 0 until activeCount) {
                    val p3 = pts[i]
                    if (p3.y > apexPoint.y) apexPoint = p3
                    val pShadow = project(Vec3(p3.x, 0.02f, p3.z)).first
                    val pArc = project(p3).first
                    if (i == 0) {
                        shadowPath.moveTo(pShadow.x, pShadow.y)
                        arcPath.moveTo(pArc.x, pArc.y)
                    } else {
                        shadowPath.lineTo(pShadow.x, pShadow.y)
                        arcPath.lineTo(pArc.x, pArc.y)
                    }
                }

                if (animationProgress in 0.01f..0.99f) {
                    val fullPath = Path()
                    pts.forEachIndexed { idx, p3 ->
                        val p = project(p3).first
                        if (idx == 0) fullPath.moveTo(p.x, p.y) else fullPath.lineTo(p.x, p.y)
                    }
                    drawPath(
                        fullPath,
                        color = Color.White.copy(alpha = 0.24f),
                        style = Stroke(width = 2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))),
                    )
                }

                // Apex height guide line down to grass shadow
                if (apexPoint.y > 0.7f) {
                    val aTop = project(apexPoint).first
                    val aBot = project(Vec3(apexPoint.x, 0.02f, apexPoint.z)).first
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = aTop,
                        end = aBot,
                        strokeWidth = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
                    )
                    drawCircle(Color.White.copy(alpha = 0.55f), radius = 3.5f, center = aTop)
                }

                drawPath(shadowPath, color = Color(0x66000000), style = Stroke(width = 4.2f, cap = StrokeCap.Round))
                drawPath(arcPath, color = outcomeAccent.copy(alpha = 0.34f), style = Stroke(width = 13f, cap = StrokeCap.Round))
                drawPath(
                    arcPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(ElectricCyan, if (isScoring) outcomeAccent else SignalCoral),
                    ),
                    style = Stroke(width = 5f, cap = StrokeCap.Round),
                )

                // Goal plane impact reticle
                gp?.let { gPoint ->
                    val (gOff, gScale) = project(gPoint)
                    val markerR = (gScale * 0.25f).coerceIn(8f, 17f)
                    drawCircle(outcomeAccent.copy(alpha = 0.28f), radius = markerR * 1.55f, center = gOff)
                    drawCircle(outcomeAccent, radius = markerR, center = gOff, style = Stroke(2.8f))
                    drawLine(outcomeAccent, Offset(gOff.x - markerR * 1.2f, gOff.y), Offset(gOff.x + markerR * 1.2f, gOff.y), strokeWidth = 1.6f)
                    drawLine(outcomeAccent, Offset(gOff.x, gOff.y - markerR * 1.2f), Offset(gOff.x, gOff.y + markerR * 1.2f), strokeWidth = 1.6f)
                }

                // 7. Animated 3D soccer ball
                val ballIdx = if (animationProgress > 0f) {
                    ((pts.size - 1) * animationProgress).toInt().coerceIn(0, pts.lastIndex)
                } else {
                    0
                }
                val ball3 = pts[ballIdx]
                val (bPos, bScale) = project(ball3)
                val ballShadow = project(Vec3(ball3.x, 0.02f, ball3.z)).first
                val bRadius = (bScale * ShotPhysics3D.BALL_RADIUS * 1.92f).coerceIn(6f, 22f)
                drawCircle(Color(0x88000000), radius = bRadius * 0.9f, center = ballShadow)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, Color(0xFFE0E0E0), Color(0xFF90A4AE)),
                        center = Offset(bPos.x - bRadius * 0.28f, bPos.y - bRadius * 0.28f),
                        radius = bRadius * 1.2f,
                    ),
                    radius = bRadius,
                    center = bPos,
                )
                drawCircle(Color(0xFF102027), radius = bRadius * 0.28f, center = bPos)

                // 8. Celebratory Goal Firework / Shockwave Burst
                if (isScoring && burstProgress > 0f && gp != null) {
                    val center = project(gp).first
                    val maxR = min(w, h) * 0.30f
                    drawCircle(
                        color = outcomeAccent.copy(alpha = (1f - burstProgress) * 0.85f),
                        radius = maxR * burstProgress,
                        center = center,
                        style = Stroke(width = (1f - burstProgress) * 8f + 1f),
                    )
                    val sparkCount = 16
                    for (k in 0 until sparkCount) {
                        val theta = (k.toFloat() / sparkCount) * 2f * PI.toFloat()
                        val dist = maxR * burstProgress * (0.65f + (k % 3) * 0.25f)
                        val sx = center.x + cos(theta) * dist
                        val sy = center.y + sin(theta) * dist
                        drawCircle(
                            color = (if (k % 2 == 0) CyberAmber else ElectricCyan).copy(alpha = (1f - burstProgress)),
                            radius = (1f - burstProgress) * 6.5f + 1.5f,
                            center = Offset(sx, sy),
                        )
                    }
                }
            }

            // 9. Mini Top-Down Curve Radar (bottom-right)
            val radarW = 74f
            val radarH = 88f
            val rx = w - radarW - 14f
            val ry = h - radarH - 14f
            drawRect(Color(0x99060E1B), topLeft = Offset(rx, ry), size = Size(radarW, radarH))
            drawRect(OutlineSubtle.copy(alpha = 0.65f), topLeft = Offset(rx, ry), size = Size(radarW, radarH), style = Stroke(1.5f))
            // Goal line on radar
            val gLeft = rx + radarW * 0.20f
            val gRight = rx + radarW * 0.80f
            drawLine(Color.White, Offset(gLeft, ry + 8f), Offset(gRight, ry + 8f), strokeWidth = 2.6f)
            // Keeper dot on radar
            val kNormX = ((params.keeperX / ShotPhysics3D.GOAL_HALF_WIDTH) * 0.30f + 0.50f).coerceIn(0.15f, 0.85f)
            drawCircle(Color(0xFF42A5F5), radius = 4f, center = Offset(rx + radarW * kNormX, ry + 13f))
            // Wall bar on radar
            if (params.hasWall) {
                val wallZNorm = 1f - (min(9.15f, params.distanceM * 0.48f) / max(1f, params.distanceM)).coerceIn(0.1f, 0.9f)
                val wy = ry + 10f + (radarH - 22f) * wallZNorm
                drawLine(SignalCoral, Offset(rx + radarW * 0.34f, wy), Offset(rx + radarW * 0.66f, wy), strokeWidth = 3f)
            }
            // Top-down shot curve on radar
            if (pts.size >= 2) {
                val rPath = Path()
                pts.forEachIndexed { i, p3 ->
                    val px = rx + radarW * (0.5f + (p3.x / 6.2f)).coerceIn(0.06f, 0.94f)
                    val py = ry + 10f + (radarH - 20f) * (1f - (p3.z / max(1f, params.distanceM)).coerceIn(0f, 1f))
                    if (i == 0) rPath.moveTo(px, py) else rPath.lineTo(px, py)
                }
                drawPath(rPath, color = outcomeAccent, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
            }
        }

        // Top-left live telemetry HUD chip
        Surface(
            color = Color(0xCC060E1B),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
        ) {
            Text(
                text = "${params.distanceM.toInt()}m • ${result.speedKmh} km/h • Cong ${String.format(Locale.getDefault(), "%.1f", result.curveMeters)}m",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // Top-right outcome badge
        Surface(
            color = Color(0xCC060E1B),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .border(1.dp, outcomeAccent.copy(alpha = 0.8f), RoundedCornerShape(10.dp)),
        ) {
            Text(
                text = result.outcome.labelVi,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = outcomeAccent,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // Bottom-left flight apex & time pill
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                color = Color(0xBF060E1B),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.border(1.dp, OutlineSubtle.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
            ) {
                Text(
                    text = "Đỉnh ${String.format(Locale.getDefault(), "%.1f", apexHeightM)}m • ${String.format(Locale.getDefault(), "%.2f", result.flightTimeSec)}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawLine3D(
    a: Vec3,
    b: Vec3,
    color: Color,
    strokeWidth: Float,
    project: (Vec3) -> Pair<Offset, Float>,
) {
    drawLine(
        color = color,
        start = project(a).first,
        end = project(b).first,
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
}
