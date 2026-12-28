package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive 3D perspective goal simulator rendered at 60fps in Jetpack Compose Canvas.
 * Projects true 3D FIFA goal coordinates (7.32m x 2.44m) with Magnus curve, ground shadow,
 * jumping free-kick wall, diving goalkeeper, rippling net impact, and celebratory goal sparks.
 */
@Composable
fun Goal3DSimulatorCanvas(
    params: ShotParams3D,
    result: ShotSimulationResult,
    animationProgress: Float, // 0f = full preview, 0.01..1f = live animated flight
    burstProgress: Float,     // 0f..1f celebratory firework burst on goal impact
    modifier: Modifier = Modifier,
) {
    val isScoring = result.outcome == ShotOutcomeType.TOP_BINS_GOLAZO || result.outcome == ShotOutcomeType.GOAL
    val outcomeAccent = when (result.outcome) {
        ShotOutcomeType.TOP_BINS_GOLAZO -> CyberAmber
        ShotOutcomeType.GOAL -> EmeraldMint
        ShotOutcomeType.CROSSBAR_POST -> CyberAmber
        else -> SignalCoral
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.5.dp, outcomeAccent.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .background(Color(0xFF07111F)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val horizonY = h * 0.34f
            val focal = min(w, h) * 1.18f
            val camHeight = 1.85f
            val camBack = 5.4f

            fun project(v: Vec3): Pair<Offset, Float> {
                val depth = max(1.2f, v.z + camBack)
                val scale = focal / depth
                val px = w * 0.5f + v.x * scale
                val py = horizonY + (camHeight - v.y) * scale
                return Offset(px, py) to scale
            }

            // 1. Night stadium sky + floodlight glow
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF050B18), Color(0xFF0E1E38), Color(0xFF132D3F)),
                    startY = 0f,
                    endY = horizonY,
                ),
                size = Size(w, horizonY),
            )
            // Twin floodlight halos
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55E0F7FA), Color(0x0000E5FF)),
                    center = Offset(w * 0.14f, h * 0.10f),
                    radius = w * 0.28f,
                ),
                center = Offset(w * 0.14f, h * 0.10f),
                radius = w * 0.28f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FFF8E1), Color(0x00FFB300)),
                    center = Offset(w * 0.86f, h * 0.10f),
                    radius = w * 0.28f,
                ),
                center = Offset(w * 0.86f, h * 0.10f),
                radius = w * 0.28f,
            )

            // Distant stadium crowd silhouette ribbon
            drawRect(
                color = Color(0xFF091322),
                topLeft = Offset(0f, horizonY - h * 0.08f),
                size = Size(w, h * 0.08f),
            )

            // 2. Perspective mowed-grass pitch
            val maxZ = params.distanceM + 8f
            val stripeCount = 8
            for (i in 0 until stripeCount) {
                val z1 = (i.toFloat() / stripeCount) * maxZ
                val z2 = ((i + 1).toFloat() / stripeCount) * maxZ
                val p1 = project(Vec3(-14f, 0f, z1)).first
                val p2 = project(Vec3(14f, 0f, z1)).first
                val p3 = project(Vec3(14f, 0f, z2)).first
                val p4 = project(Vec3(-14f, 0f, z2)).first
                val grassColor = if (i % 2 == 0) Color(0xFF0F4A33) else Color(0xFF0B3D2A)
                val stripePath = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    lineTo(p4.x, p4.y)
                    close()
                }
                drawPath(stripePath, color = grassColor)
            }

            // White penalty box markings projected in 3D
            val goalZ = params.distanceM
            val boxLineColor = Color(0xAAFFFFFF)
            drawLine3D(Vec3(-12f, 0f, goalZ), Vec3(12f, 0f, goalZ), boxLineColor, 2.5f, ::project)
            val boxDepth = max(4f, goalZ - 16.5f)
            drawLine3D(Vec3(-10f, 0f, goalZ), Vec3(-10f, 0f, boxDepth), boxLineColor, 2f, ::project)
            drawLine3D(Vec3(10f, 0f, goalZ), Vec3(10f, 0f, goalZ - min(16.5f, goalZ)), boxLineColor, 2f, ::project)
            if (goalZ > 17f) {
                drawLine3D(Vec3(-10f, 0f, boxDepth), Vec3(10f, 0f, boxDepth), boxLineColor, 2f, ::project)
            }

            // 3. 3D Goal frame, net grid (with ripple when scored), and glowing top-bins zones
            val hw = ShotPhysics3D.GOAL_HALF_WIDTH
            val gh = ShotPhysics3D.GOAL_HEIGHT
            val backDepth = 1.9f

            // Glowing top-bins target corners ("Góc chữ A")
            val topBinLeft = project(Vec3(-hw + 0.55f, gh - 0.52f, goalZ)).first
            val topBinRight = project(Vec3(hw - 0.55f, gh - 0.52f, goalZ)).first
            val binRadius = project(Vec3(0f, 0f, goalZ)).second * 0.55f
            drawCircle(CyberAmber.copy(alpha = 0.22f), radius = binRadius, center = topBinLeft)
            drawCircle(CyberAmber.copy(alpha = 0.22f), radius = binRadius, center = topBinRight)
            drawCircle(CyberAmber.copy(alpha = 0.65f), radius = binRadius, center = topBinLeft, style = Stroke(2f))
            drawCircle(CyberAmber.copy(alpha = 0.65f), radius = binRadius, center = topBinRight, style = Stroke(2f))

            // Rippling net grid
            val netBulge = if (isScoring && burstProgress > 0f) sin(burstProgress * PI.toFloat()) * 0.95f else 0f
            val gp = result.goalCrossPoint
            val netColor = Color(0x55FFFFFF)
            for (ix in 0..12) {
                val nx = -hw + (ix / 12f) * (hw * 2f)
                val bulge = if (gp != null && netBulge > 0f) {
                    netBulge * max(0f, 1f - kotlin.math.abs(nx - gp.x) / 1.8f)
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
                    netBulge * max(0f, 1f - kotlin.math.abs(ny - gp.y) / 1.3f)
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

            // Main goal posts & crossbar
            drawLine3D(Vec3(-hw, 0f, goalZ), Vec3(-hw, gh, goalZ), Color.White, 5.5f, ::project)
            drawLine3D(Vec3(hw, 0f, goalZ), Vec3(hw, gh, goalZ), Color.White, 5.5f, ::project)
            drawLine3D(Vec3(-hw, gh, goalZ), Vec3(hw, gh, goalZ), Color.White, 5.5f, ::project)

            // 4. Animated diving goalkeeper
            val diveT = if (animationProgress > 0f) animationProgress.coerceIn(0f, 1f) else 0f
            val keeperCurX = params.keeperX + (result.keeperTargetX - params.keeperX) * (diveT * diveT)
            val keeperDiveLean = (result.keeperTargetX - params.keeperX).coerceIn(-1.2f, 1.2f) * diveT
            val keeperBase = project(Vec3(keeperCurX, 0f, goalZ - 0.35f)).first
            val keeperScale = project(Vec3(keeperCurX, 0f, goalZ - 0.35f)).second
            val keeperHead = project(Vec3(keeperCurX + keeperDiveLean * 0.45f, 1.65f, goalZ - 0.35f)).first
            drawCircle(Color(0x55000000), radius = keeperScale * 0.42f, center = keeperBase)
            drawLine(
                color = Color(0xFF1E88E5),
                start = keeperBase,
                end = keeperHead,
                strokeWidth = (keeperScale * 0.34f).coerceIn(8f, 26f),
                cap = StrokeCap.Round,
            )
            // Keeper gloves stretched
            drawCircle(Color(0xFFFFEA00), radius = (keeperScale * 0.14f).coerceIn(4f, 10f), center = Offset(keeperHead.x + keeperDiveLean * keeperScale * 0.45f, keeperHead.y - keeperScale * 0.12f))
            drawCircle(Color(0xFFFFCCBC), radius = (keeperScale * 0.17f).coerceIn(5f, 12f), center = keeperHead)

            // 5. Defensive Wall (Free Kicks)
            if (params.hasWall) {
                val wallZ = min(9.15f, params.distanceM * 0.48f)
                val wallJump = if (animationProgress in 0.12f..0.65f) sin((animationProgress - 0.12f) / 0.53f * PI.toFloat()) * 0.35f else 0f
                val wallXs = listOf(-0.96f, -0.32f, 0.32f, 0.96f)
                for (dx in wallXs) {
                    val wx = params.wallCenterX + dx
                    val foot = project(Vec3(wx, wallJump, wallZ)).first
                    val top = project(Vec3(wx, 1.84f + wallJump, wallZ)).first
                    val s = project(Vec3(wx, 0f, wallZ)).second
                    drawCircle(Color(0x44000000), radius = s * 0.28f, center = project(Vec3(wx, 0f, wallZ)).first)
                    drawLine(
                        color = SignalCoral.copy(alpha = 0.90f),
                        start = foot,
                        end = top,
                        strokeWidth = (s * 0.28f).coerceIn(8f, 22f),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(Color(0xFF263238), radius = (s * 0.14f).coerceIn(4f, 11f), center = top)
                }
            }

            // 6. Real 3D shadow curve along the ground & full neon trajectory ribbon
            val pts = result.points
            if (pts.size >= 2) {
                val shadowPath = Path()
                val arcPath = Path()
                val activeCount = if (animationProgress > 0f) {
                    max(2, (pts.size * animationProgress).toInt().coerceAtMost(pts.size))
                } else {
                    pts.size
                }

                for (i in 0 until activeCount) {
                    val p3 = pts[i]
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

                // Faint full dashed preview while animating
                if (animationProgress in 0.01f..0.99f) {
                    val fullPath = Path()
                    pts.forEachIndexed { idx, p3 ->
                        val p = project(p3).first
                        if (idx == 0) fullPath.moveTo(p.x, p.y) else fullPath.lineTo(p.x, p.y)
                    }
                    drawPath(
                        fullPath,
                        color = Color.White.copy(alpha = 0.25f),
                        style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))),
                    )
                }

                drawPath(
                    shadowPath,
                    color = Color(0x66000000),
                    style = Stroke(width = 4f, cap = StrokeCap.Round),
                )
                drawPath(
                    arcPath,
                    color = outcomeAccent.copy(alpha = 0.35f),
                    style = Stroke(width = 12f, cap = StrokeCap.Round),
                )
                drawPath(
                    arcPath,
                    color = if (result.outcome == ShotOutcomeType.TOP_BINS_GOLAZO) CyberAmber else ElectricCyan,
                    style = Stroke(width = 5f, cap = StrokeCap.Round),
                )

                // Impact cross marker on goal plane
                gp?.let { gPoint ->
                    val (gOff, gScale) = project(gPoint)
                    val markerR = (gScale * 0.24f).coerceIn(7f, 16f)
                    drawCircle(outcomeAccent.copy(alpha = 0.30f), radius = markerR * 1.6f, center = gOff)
                    drawCircle(outcomeAccent, radius = markerR, center = gOff, style = Stroke(3f))
                }

                // 7. Animated 3D soccer ball scaled accurately by perspective depth!
                val ballIdx = if (animationProgress > 0f) {
                    ((pts.size - 1) * animationProgress).toInt().coerceIn(0, pts.lastIndex)
                } else {
                    0
                }
                val ball3 = pts[ballIdx]
                val (bPos, bScale) = project(ball3)
                val ballShadow = project(Vec3(ball3.x, 0.02f, ball3.z)).first
                val bRadius = (bScale * ShotPhysics3D.BALL_RADIUS * 1.9f).coerceIn(6f, 22f)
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

                // 8. Celebratory Goal Firework / Shockwave Burst!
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
        }

        // Top-left live telemetry HUD chip
        Surface(
            color = Color(0xBB091322),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
        ) {
            Text(
                text = "${params.distanceM.toInt()}m • ${result.speedKmh} km/h • Cong ${String.format("%.1f", result.curveMeters)}m",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // Top-right outcome + spectacle badge
        Surface(
            color = outcomeAccent.copy(alpha = 0.20f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .border(1.dp, outcomeAccent.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
        ) {
            Text(
                text = result.outcome.labelVi,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = outcomeAccent,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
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

