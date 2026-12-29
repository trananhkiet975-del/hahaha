package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SignalCoral
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive giant soccer ball strike-point selector inspired by Football Legacy's
 * ball-spin stage. Drag anywhere on the ball face to set lateral sidespin (impactX)
 * and topspin/backspin (impactY).
 */
@Composable
fun BallImpactPad(
    impactX: Float,
    impactY: Float,
    onImpactChange: (newX: Float, newY: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .size(132.dp)
            .semantics { contentDescription = "Chạm và kéo trên mặt bóng để chọn điểm sút xoáy" }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = min(cx, cy) * 0.88f
                    val dx = ((offset.x - cx) / r).coerceIn(-0.92f, 0.92f)
                    val dy = ((offset.y - cy) / r).coerceIn(-0.92f, 0.92f)
                    onImpactChange(dx, dy)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = min(cx, cy) * 0.88f
                    var nx = (change.position.x - cx) / r
                    var ny = (change.position.y - cy) / r
                    val dist = hypot(nx, ny)
                    if (dist > 0.92f) {
                        nx = nx / dist * 0.92f
                        ny = ny / dist * 0.92f
                    }
                    onImpactChange(nx, ny)
                }
            },
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(cx, cy) * 0.90f

        // 3D sphere shading
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFDCE4EC), Color(0xFF78909C)),
                center = Offset(cx - radius * 0.25f, cy - radius * 0.28f),
                radius = radius * 1.25f,
            ),
            radius = radius,
            center = Offset(cx, cy),
        )
        drawCircle(Color(0xFF37474F), radius = radius, center = Offset(cx, cy), style = Stroke(2.5f))

        // Classic pentagon soccer panel pattern
        val pentPath = Path()
        for (i in 0..4) {
            val angle = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / 5f)
            val px = cx + cos(angle) * radius * 0.34f
            val py = cy + sin(angle) * radius * 0.34f
            if (i == 0) pentPath.moveTo(px, py) else pentPath.lineTo(px, py)
            val outerX = cx + cos(angle) * radius * 0.96f
            val outerY = cy + sin(angle) * radius * 0.96f
            drawLine(Color(0x66263238), Offset(px, py), Offset(outerX, outerY), strokeWidth = 2.2f)
        }
        pentPath.close()
        drawPath(pentPath, Color(0xFF1B2735))

        // Crosshair axes
        drawLine(Color(0x5500E5FF), Offset(cx - radius, cy), Offset(cx + radius, cy), strokeWidth = 1.5f)
        drawLine(Color(0x5500E5FF), Offset(cx, cy - radius), Offset(cx, cy + radius), strokeWidth = 1.5f)

        // Active boot strike point marker
        val hitX = cx + impactX.coerceIn(-0.92f, 0.92f) * radius
        val hitY = cy + impactY.coerceIn(-0.92f, 0.92f) * radius
        drawCircle(SignalCoral.copy(alpha = 0.32f), radius = 18f, center = Offset(hitX, hitY))
        drawCircle(SignalCoral, radius = 10f, center = Offset(hitX, hitY))
        drawCircle(CyberAmber, radius = 4f, center = Offset(hitX, hitY))

        // Spin arrow cue on ball surface
        if (kotlin.math.abs(impactX) > 0.12f) {
            val arrowEndX = cx - impactX * radius * 0.55f
            drawLine(ElectricCyan, Offset(hitX, hitY), Offset(arrowEndX, hitY), strokeWidth = 3f)
        }
    }
}
