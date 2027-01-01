package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.football.PitchScenario
import com.example.football.ShotSolution
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import kotlin.math.hypot

@Composable
fun FootballPitchOptimizerCanvas(
    scenario: PitchScenario,
    solution: ShotSolution,
    showDebugOverlay: Boolean,
    onScenarioChange: (PitchScenario) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0 = none, 1 = ball, 2 = keeper, 3 = def1, 4 = def2, 5 = teammate
    var draggedHandle by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0A261B))
            .border(1.5.dp, if (showDebugOverlay) CyberAmber.copy(alpha = 0.65f) else OutlineSubtle, RoundedCornerShape(22.dp))
            .pointerInput(scenario) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val nx = pos.x / size.width.coerceAtLeast(1)
                        val ny = pos.y / size.height.coerceAtLeast(1)
                        val candidates = listOf(
                            1 to hypot(nx - scenario.ballX, ny - scenario.ballY),
                            2 to hypot(nx - scenario.keeperX, ny - 0.11f),
                            3 to hypot(nx - scenario.defender1X, ny - scenario.defender1Y),
                            4 to hypot(nx - scenario.defender2X, ny - scenario.defender2Y),
                            5 to hypot(nx - scenario.teammateX, ny - scenario.teammateY),
                        )
                        val closest = candidates.minByOrNull { it.second }
                        draggedHandle = if (closest != null && closest.second < 0.13f) closest.first else 1
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                        val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0.14f, 0.88f)
                        val updated = when (draggedHandle) {
                            1 -> scenario.copy(ballX = nx, ballY = ny.coerceIn(0.22f, 0.85f))
                            2 -> scenario.copy(keeperX = nx.coerceIn(0.32f, 0.68f))
                            3 -> scenario.copy(defender1X = nx, defender1Y = ny.coerceIn(0.16f, 0.68f))
                            4 -> scenario.copy(defender2X = nx, defender2Y = ny.coerceIn(0.16f, 0.68f))
                            5 -> scenario.copy(teammateX = nx, teammateY = ny.coerceIn(0.14f, 0.65f))
                            else -> scenario
                        }
                        onScenarioChange(updated)
                    },
                    onDragEnd = { draggedHandle = 0 },
                    onDragCancel = { draggedHandle = 0 },
                )
            }
            .testTag("football_pitch_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Rich pitch turf stripes
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF0D3A2A), Color(0xFF0A2D21), Color(0xFF09251C))
                )
            )
            val stripeCount = 6
            val stripeH = h / stripeCount
            for (i in 0 until stripeCount step 2) {
                drawRect(
                    color = Color.White.copy(alpha = 0.03f),
                    topLeft = Offset(0f, i * stripeH),
                    size = Size(w, stripeH),
                )
            }

            // Pitch lines
            val lineColor = Color.White.copy(alpha = 0.35f)
            // Outer pitch boundary
            drawRect(lineColor, Offset(w * 0.05f, h * 0.08f), Size(w * 0.90f, h * 0.86f), style = Stroke(2.5f))
            // Penalty box
            drawRect(lineColor, Offset(w * 0.18f, h * 0.08f), Size(w * 0.64f, h * 0.34f), style = Stroke(2.5f))
            // 6-yard box
            drawRect(lineColor, Offset(w * 0.32f, h * 0.08f), Size(w * 0.36f, h * 0.14f), style = Stroke(2f))
            // Goal frame
            drawRect(
                color = ElectricCyan.copy(alpha = 0.18f),
                topLeft = Offset(w * 0.30f, h * 0.02f),
                size = Size(w * 0.40f, h * 0.06f),
            )
            drawRect(
                color = ElectricCyan,
                topLeft = Offset(w * 0.30f, h * 0.02f),
                size = Size(w * 0.40f, h * 0.06f),
                style = Stroke(3.5f),
            )
            // Penalty spot
            drawCircle(lineColor, radius = 4f, center = Offset(w * 0.5f, h * 0.28f))

            val ball = Offset(scenario.ballX * w, scenario.ballY * h)
            val target = Offset(solution.targetX * w, solution.targetY * h)
            val keeper = Offset(scenario.keeperX * w, 0.11f * h)
            val d1 = Offset(scenario.defender1X * w, scenario.defender1Y * h)
            val d2 = Offset(scenario.defender2X * w, scenario.defender2Y * h)
            val mate = Offset(scenario.teammateX * w, scenario.teammateY * h)

            // Debug blocker cones
            if (showDebugOverlay) {
                listOf(d1, d2).forEach { def ->
                    drawCircle(
                        color = SignalCoral.copy(alpha = 0.15f),
                        radius = w * 0.068f,
                        center = def,
                    )
                    drawCircle(
                        color = SignalCoral.copy(alpha = 0.55f),
                        radius = w * 0.068f,
                        center = def,
                        style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)),
                    )
                }
                // Secondary pass line preview
                drawLine(
                    color = EmeraldMint.copy(alpha = 0.45f),
                    start = ball,
                    end = mate,
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                )
            }

            // Curved optimal trajectory arc (Slingshot result!)
            val mid = Offset((ball.x + target.x) / 2f, (ball.y + target.y) / 2f)
            val control = Offset(
                (mid.x + solution.curveAmount * w * 0.16f).coerceIn(w * 0.08f, w * 0.92f),
                mid.y,
            )
            val trajColor = if (solution.recommendPass) EmeraldMint else ElectricCyan
            val curvePath = Path().apply {
                moveTo(ball.x, ball.y)
                quadraticTo(control.x, control.y, target.x, target.y)
            }
            drawPath(
                path = curvePath,
                color = trajColor.copy(alpha = 0.30f),
                style = Stroke(width = 12f),
            )
            drawPath(
                path = curvePath,
                color = trajColor,
                style = Stroke(
                    width = 4.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f),
                ),
            )

            // Target reticle
            drawCircle(color = trajColor.copy(alpha = 0.25f), radius = 18f, center = target)
            drawCircle(color = trajColor, radius = 11f, center = target, style = Stroke(3f))
            drawCircle(color = Color.White, radius = 4f, center = target)

            // Slingshot pullback handle (shows exact swipe direction for Football Legacy!)
            val pullDir = Offset(ball.x - control.x, ball.y - control.y)
            val pullLen = hypot(pullDir.x, pullDir.y).coerceAtLeast(1f)
            val pullScale = (solution.powerPercent / 100f) * (h * 0.17f)
            val pullEnd = Offset(
                (ball.x + (pullDir.x / pullLen) * pullScale).coerceIn(w * 0.08f, w * 0.92f),
                (ball.y + (pullDir.y / pullLen) * pullScale).coerceIn(h * 0.12f, h * 0.93f),
            )
            drawLine(color = CyberAmber, start = ball, end = pullEnd, strokeWidth = 5f)
            drawCircle(color = CyberAmber, radius = 10f, center = pullEnd)
            drawCircle(color = Color.White, radius = 4f, center = pullEnd)

            // Teammate marker
            drawCircle(color = EmeraldMint.copy(alpha = 0.25f), radius = 22f, center = mate)
            drawCircle(color = EmeraldMint, radius = 14f, center = mate)

            // Defenders & Goalkeeper
            listOf(d1, d2).forEach { def ->
                drawCircle(color = SignalCoral, radius = 14f, center = def)
                drawCircle(color = Color.White.copy(alpha = 0.7f), radius = 14f, center = def, style = Stroke(2f))
            }
            drawCircle(color = CyberAmber, radius = 15f, center = keeper)
            drawCircle(color = MidnightBg, radius = 6f, center = keeper)

            // Ball
            drawCircle(color = Color.White, radius = 14f, center = ball)
            drawCircle(color = ElectricCyan, radius = 14f, center = ball, style = Stroke(3f))
        }

        // Top compact legend strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PitchChip("xG / TỶ LỆ ${solution.expectedSuccessPct}%", if (solution.recommendPass) EmeraldMint else ElectricCyan)
            PitchChip("LỰC ${solution.powerPercent}%", CyberAmber)
            PitchChip("GÓC ${solution.angleDeg}°", Color.White)
        }

        // Drag tip
        Surface(
            color = MidnightBg.copy(alpha = 0.78f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(8.dp),
        ) {
            Text(
                text = "Kéo bóng, hậu vệ, thủ môn hoặc đồng đội để tính đường vuốt tối ưu",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun PitchChip(text: String, color: Color) {
    Surface(
        color = MidnightBg.copy(alpha = 0.80f),
        shape = RoundedCornerShape(50),
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
