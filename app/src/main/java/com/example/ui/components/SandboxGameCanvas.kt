package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.EntityKind
import com.example.engine.GameSimulationEngine
import com.example.engine.SimulationState
import com.example.model.GameBlueprint
import com.example.model.GameGenre
import com.example.model.TestMode
import com.example.model.parseHexColor
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import kotlin.math.min

@Composable
fun SandboxGameCanvas(
    blueprint: GameBlueprint,
    simState: SimulationState,
    mode: TestMode,
    debugOverlayEnabled: Boolean,
    onManualDragTarget: (Float?, Float?) -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryColor = parseHexColor(blueprint.themePrimaryHex, ElectricCyan)
    val accentColor = parseHexColor(blueprint.themeAccentHex, CyberAmber)
    val hazardColor = parseHexColor(blueprint.themeHazardHex, SignalCoral)
    val genre = blueprint.genreEnum()

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF070C18))
            .border(
                width = 1.5.dp,
                color = if (debugOverlayEnabled) CyberAmber.copy(alpha = 0.65f) else OutlineSubtle,
                shape = RoundedCornerShape(22.dp),
            )
            .pointerInput(mode) {
                if (mode == TestMode.MANUAL) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            onManualDragTarget(
                                (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                            )
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            onManualDragTarget(
                                (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                            )
                        },
                        onDragEnd = { onManualDragTarget(null, null) },
                        onDragCancel = { onManualDragTarget(null, null) },
                    )
                }
            }
            .testTag("sandbox_game_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseDim = min(w, h)

            // Arena background gradient
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF070D1D), Color(0xFF0B1428), Color(0xFF080E1E))
                )
            )

            // Subtle arena grid
            val gridStep = baseDim / 8f
            var gx = gridStep
            while (gx < w) {
                drawLine(Color(0xFF162442), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = gridStep
            while (gy < h) {
                drawLine(Color(0xFF162442), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += gridStep
            }

            // Archetype landmarks
            if (genre == GameGenre.LANE_RUNNER) {
                val laneDividers = listOf(0.36f, 0.64f)
                laneDividers.forEach { rx ->
                    drawLine(
                        color = primaryColor.copy(alpha = 0.25f),
                        start = Offset(rx * w, 0f),
                        end = Offset(rx * w, h),
                        strokeWidth = 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 14f), 0f),
                    )
                }
            } else if (genre == GameGenre.PLATFORM_DODGER || blueprint.gravityEnabled) {
                val floorY = (GameSimulationEngine.FLOOR_Y + simState.playerRadius) * h
                drawLine(
                    color = primaryColor.copy(alpha = 0.65f),
                    start = Offset(0f, floorY),
                    end = Offset(w, floorY),
                    strokeWidth = 3f,
                )
                drawRect(
                    color = primaryColor.copy(alpha = 0.08f),
                    topLeft = Offset(0f, floorY),
                    size = Size(w, h - floorY),
                )
            }

            val px = simState.playerX * w
            val py = simState.playerY * h
            val pr = simState.playerRadius * baseDim

            // Debug Overlay: sensor radius & vector lines
            if (debugOverlayEnabled) {
                val sensorPx = blueprint.sensorRadius.toFloat() * baseDim
                drawCircle(
                    color = ElectricCyan.copy(alpha = 0.08f),
                    radius = sensorPx,
                    center = Offset(px, py),
                )
                drawCircle(
                    color = ElectricCyan.copy(alpha = 0.55f),
                    radius = sensorPx,
                    center = Offset(px, py),
                    style = Stroke(
                        width = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )
                // Target lock line to nearest collectible
                simState.nearestItemPos?.let { item ->
                    drawLine(
                        color = EmeraldMint.copy(alpha = 0.7f),
                        start = Offset(px, py),
                        end = Offset(item.x * w, item.y * h),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }
                // Danger line to nearest enemy
                simState.nearestEnemyPos?.let { enemy ->
                    drawLine(
                        color = hazardColor.copy(alpha = 0.85f),
                        start = Offset(px, py),
                        end = Offset(enemy.x * w, enemy.y * h),
                        strokeWidth = 2.5f,
                    )
                }
                // Avoidance vector arrow
                val av = simState.avoidVector
                if (av.x != 0f || av.y != 0f) {
                    val end = Offset(px + av.x * w, py + av.y * h)
                    drawLine(color = CyberAmber, start = Offset(px, py), end = end, strokeWidth = 4f)
                    drawCircle(color = CyberAmber, radius = 6f, center = end)
                }
            }

            // Entities
            simState.entities.forEach { e ->
                val ex = e.x * w
                val ey = e.y * h
                val er = e.radius * baseDim
                when (e.kind) {
                    EntityKind.ENEMY -> {
                        drawRoundRect(
                            color = hazardColor.copy(alpha = 0.22f),
                            topLeft = Offset(ex - er * 1.25f, ey - er * 1.25f),
                            size = Size(er * 2.5f, er * 2.5f),
                            cornerRadius = CornerRadius(er * 0.45f, er * 0.45f),
                        )
                        val diamond = Path().apply {
                            moveTo(ex, ey - er)
                            lineTo(ex + er, ey)
                            lineTo(ex, ey + er)
                            lineTo(ex - er, ey)
                            close()
                        }
                        drawPath(diamond, color = hazardColor)
                    }
                    EntityKind.COLLECTIBLE -> {
                        drawCircle(color = accentColor.copy(alpha = 0.22f), radius = er * 1.55f, center = Offset(ex, ey))
                        drawCircle(color = accentColor, radius = er, center = Offset(ex, ey))
                        drawCircle(color = Color.White.copy(alpha = 0.8f), radius = er * 0.35f, center = Offset(ex - er * 0.2f, ey - er * 0.2f))
                    }
                    EntityKind.POWERUP -> {
                        drawCircle(color = EmeraldMint.copy(alpha = 0.25f), radius = er * 1.6f, center = Offset(ex, ey))
                        drawCircle(color = EmeraldMint, radius = er, center = Offset(ex, ey), style = Stroke(width = 4f))
                        drawLine(EmeraldMint, Offset(ex - er * 0.45f, ey), Offset(ex + er * 0.45f, ey), strokeWidth = 3.5f)
                        drawLine(EmeraldMint, Offset(ex, ey - er * 0.45f), Offset(ex, ey + er * 0.45f), strokeWidth = 3.5f)
                    }
                    EntityKind.PROJECTILE -> {
                        drawCircle(color = primaryColor.copy(alpha = 0.35f), radius = er * 2.1f, center = Offset(ex, ey))
                        drawCircle(color = Color.White, radius = er, center = Offset(ex, ey))
                    }
                }

                if (debugOverlayEnabled) {
                    drawRect(
                        color = when (e.kind) {
                            EntityKind.ENEMY -> hazardColor
                            EntityKind.COLLECTIBLE -> accentColor
                            EntityKind.POWERUP -> EmeraldMint
                            EntityKind.PROJECTILE -> primaryColor
                        }.copy(alpha = 0.65f),
                        topLeft = Offset(ex - er, ey - er),
                        size = Size(er * 2f, er * 2f),
                        style = Stroke(width = 1.5f),
                    )
                }
            }

            // Particles
            simState.particles.forEach { p ->
                val pColor = when (p.colorRole) {
                    1 -> accentColor
                    2 -> hazardColor
                    else -> primaryColor
                }
                drawCircle(
                    color = pColor.copy(alpha = p.life.coerceIn(0f, 1f)),
                    radius = (baseDim * 0.014f) * p.life.coerceIn(0.2f, 1f),
                    center = Offset(p.x * w, p.y * h),
                )
            }

            // Player ship/character
            val blinkAlpha = if (simState.invulnRemainingMs > 0L && (simState.tickCount % 4L < 2L)) 0.45f else 1f
            if (simState.shieldRemainingMs > 0L) {
                drawCircle(
                    color = ElectricCyan.copy(alpha = 0.22f),
                    radius = pr * 1.65f,
                    center = Offset(px, py),
                )
                drawCircle(
                    color = ElectricCyan,
                    radius = pr * 1.65f,
                    center = Offset(px, py),
                    style = Stroke(width = 3.5f),
                )
            }
            if (simState.dashRemainingMs > 0L) {
                drawCircle(
                    color = CyberAmber.copy(alpha = 0.35f),
                    radius = pr * 1.9f,
                    center = Offset(px, py),
                )
            }
            val ship = Path().apply {
                if (genre == GameGenre.PLATFORM_DODGER) {
                    moveTo(px + pr * 1.15f, py)
                    lineTo(px - pr * 0.9f, py - pr * 0.95f)
                    lineTo(px - pr * 0.5f, py)
                    lineTo(px - pr * 0.9f, py + pr * 0.95f)
                } else {
                    moveTo(px, py - pr * 1.2f)
                    lineTo(px + pr, py + pr * 0.95f)
                    lineTo(px, py + pr * 0.5f)
                    lineTo(px - pr, py + pr * 0.95f)
                }
                close()
            }
            drawPath(ship, color = primaryColor.copy(alpha = blinkAlpha))
            drawPath(ship, color = Color.White.copy(alpha = 0.7f * blinkAlpha), style = Stroke(width = 2f))

            if (debugOverlayEnabled) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.75f),
                    radius = pr,
                    center = Offset(px, py),
                    style = Stroke(width = 1.5f),
                )
            }
        }

        // Top HUD Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudPill(text = "ĐIỂM ${simState.score}", accent = accentColor)
            HudPill(text = "HP ${simState.hp}%", accent = if (simState.hp > 40) EmeraldMint else hazardColor)
            HudPill(text = "WAVE ${simState.wave}", accent = primaryColor)
        }

        // Bottom Debug Telemetry HUD
        if (debugOverlayEnabled && !simState.gameOver) {
            Surface(
                color = MidnightBg.copy(alpha = 0.82f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .border(1.dp, CyberAmber.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
            ) {
                Text(
                    text = "FPS ${simState.fpsEstimate} | T#${simState.tickCount} | ${simState.activeRuleName} → ${simState.lastAction}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        }

        // Game Over Overlay
        if (simState.gameOver) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MidnightBg.copy(alpha = 0.80f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "KẾT THÚC LƯỢT THỬ",
                        style = MaterialTheme.typography.headlineSmall,
                        color = hazardColor,
                    )
                    Text(
                        text = "Điểm đạt được: ${simState.score} • Kỷ lục: ${maxOf(blueprint.bestScore, simState.score)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                    )
                    Button(
                        onClick = onRestart,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier.testTag("sandbox_restart_button"),
                    ) {
                        Text("Chơi lại ngay", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HudPill(text: String, accent: Color) {
    Surface(
        color = MidnightBg.copy(alpha = 0.78f),
        shape = RoundedCornerShape(50),
        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
