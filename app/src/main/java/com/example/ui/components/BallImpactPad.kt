package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SignalCoral
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive 3D soccer ball strike-point selector with rim lighting, sweet-spot rings,
 * and a curved Magnus spin indicator showing expected bend direction in flight.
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
            .size(136.dp)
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
        val radius = min(cx, cy) * 0.88f

        // Subtle ambient halo behind the ball
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ElectricCyan.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius * 1.18f,
            ),
            radius = radius * 1.18f,
            center = Offset(cx, cy),
        )

        // 3D sphere shading with crisp stadium highlight
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFE4ECF4), Color(0xFF90A4AE), Color(0xFF455A64)),
                center = Offset(cx - radius * 0.28f, cy - radius * 0.30f),
                radius = radius * 1.32f,
            ),
            radius = radius,
            center = Offset(cx, cy),
        )

        // Classic pentagon soccer panel pattern
        val pentPath = Path()
        for (i in 0..4) {
            val angle = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / 5f)
            val px = cx + cos(angle) * radius * 0.32f
            val py = cy + sin(angle) * radius * 0.32f
            if (i == 0) pentPath.moveTo(px, py) else pentPath.lineTo(px, py)
            val outerX = cx + cos(angle) * radius * 0.97f
            val outerY = cy + sin(angle) * radius * 0.97f
            drawLine(Color(0x55263238), Offset(px, py), Offset(outerX, outerY), strokeWidth = 2f)
        }
        pentPath.close()
        drawPath(pentPath, Color(0xFF15202E))

        // Inner sweet-spot rings (power vs spin zones)
        drawCircle(
            color = ElectricCyan.copy(alpha = 0.30f),
            radius = radius * 0.56f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))),
        )
        drawCircle(
            color = CyberAmber.copy(alpha = 0.45f),
            radius = radius * 0.99f,
            center = Offset(cx, cy),
            style = Stroke(width = 2.4f),
        )

        // Dashed crosshair axes
        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
        drawLine(Color(0x6600E5FF), Offset(cx - radius * 0.94f, cy), Offset(cx + radius * 0.94f, cy), strokeWidth = 1.5f, pathEffect = dash)
        drawLine(Color(0x6600E5FF), Offset(cx, cy - radius * 0.94f), Offset(cx, cy + radius * 0.94f), strokeWidth = 1.5f, pathEffect = dash)

        // Curved Magnus spin arc cue
        if (abs(impactX) > 0.14f) {
            val sweep = if (impactX > 0f) -78f else 78f
            val startAngle = if (impactX > 0f) -15f else 195f
            val arcPad = radius * 0.22f
            drawArc(
                color = ElectricCyan,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(cx - radius - arcPad * 0.45f, cy - radius - arcPad * 0.45f),
                size = Size((radius + arcPad * 0.45f) * 2f, (radius + arcPad * 0.45f) * 2f),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round),
            )
        }

        // Active boot strike point marker with glowing ring
        val hitX = cx + impactX.coerceIn(-0.92f, 0.92f) * radius
        val hitY = cy + impactY.coerceIn(-0.92f, 0.92f) * radius
        drawCircle(SignalCoral.copy(alpha = 0.30f), radius = 21f, center = Offset(hitX, hitY))
        drawCircle(Color.White.copy(alpha = 0.9f), radius = 12f, center = Offset(hitX, hitY), style = Stroke(2.5f))
        drawCircle(SignalCoral, radius = 9.5f, center = Offset(hitX, hitY))
        drawCircle(CyberAmber, radius = 3.8f, center = Offset(hitX, hitY))

        // Vector arrow showing force kick deflection
        if (abs(impactX) > 0.10f || abs(impactY) > 0.10f) {
            val arrowEndX = cx - impactX * radius * 0.46f
            val arrowEndY = cy - impactY * radius * 0.34f
            drawLine(
                color = ElectricCyan,
                start = Offset(hitX, hitY),
                end = Offset(arrowEndX, arrowEndY),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )
        }
    }
}
