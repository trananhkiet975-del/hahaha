package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.autoplay.AutoPlayConfig
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.CalibrationPreset
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

private enum class DragHandleTarget { BALL, TARGET }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenCalibrationCard(
    runtime: AutoPlayRuntimeState,
    onToggleOverlayCalibrator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cfg = runtime.config
    val activePreset = CalibrationPreset.fromName(cfg.calibrationPreset)

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.CropFree, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(22.dp))
                Column {
                    Text("Căn chỉnh màn hình & Tỷ lệ máy", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "Chọn tỷ lệ màn hình hoặc kéo chấm Bóng (xanh) / Góc (vàng) ngay bên dưới",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Aspect ratio presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CalibrationPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = { AutoPlayController.applyCalibrationPreset(context, preset) },
                        label = { Text("${preset.labelVi} • ${preset.subtitleVi}", maxLines = 1) },
                        modifier = Modifier.testTag("calibration_preset_${preset.name.lowercase()}"),
                    )
                }
            }

            // Interactive drag-to-calibrate preview canvas
            InteractiveCalibrationCanvas(
                config = cfg,
                onDragBall = { nx, ny ->
                    AutoPlayController.updateConfig(context) {
                        it.copy(
                            ballOriginX = nx.coerceIn(0.10f, 0.90f),
                            ballOriginY = ny.coerceIn(0.20f, 0.92f),
                            calibrationPreset = CalibrationPreset.CUSTOM.name,
                        )
                    }
                },
                onDragTarget = { nx, ny ->
                    AutoPlayController.updateConfig(context) {
                        it.copy(
                            targetX = nx.coerceIn(0.12f, 0.88f),
                            targetY = ny.coerceIn(0.08f, 0.65f),
                            calibrationPreset = CalibrationPreset.CUSTOM.name,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
            )

            // Numeric coordinate readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = String.format(Locale.getDefault(), "Bóng: (%.2f, %.2f)", cfg.ballOriginX, cfg.ballOriginY),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = String.format(Locale.getDefault(), "Góc xoáy: (%.2f, %.2f)", cfg.targetX, cfg.targetY),
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberAmber,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onToggleOverlayCalibrator,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (runtime.isCalibratorVisible) EmeraldMint else ElectricCyan,
                        contentColor = Color(0xFF020617),
                    ),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_overlay_calibrator_button"),
                ) {
                    Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (runtime.isCalibratorVisible) "Ẩn chấm đè game" else "Bật chấm đè game",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { AutoPlayController.applyCalibrationPreset(context, CalibrationPreset.RATIO_20_9) },
                    modifier = Modifier.height(48.dp).testTag("reset_calibration_button"),
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Đặt lại mặc định", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mặc định", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun InteractiveCalibrationCanvas(
    config: AutoPlayConfig,
    onDragBall: (Float, Float) -> Unit,
    onDragTarget: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf<DragHandleTarget?>(null) }
    val mainPath = remember { Path() }
    val mirrorPath = remember { Path() }
    val dashStroke = remember {
        Stroke(width = 5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
    }
    val mirrorStroke = remember {
        Stroke(width = 3.5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f)))
    }

    Canvas(
        modifier = modifier
            .background(Color(0xFF0A241E))
            .pointerInput(config.ballOriginX, config.ballOriginY, config.targetX, config.targetY) {
                detectDragGestures(
                    onDragStart = { start ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val ballDist = hypot(start.x - config.ballOriginX * w, start.y - config.ballOriginY * h)
                        val targetDist = hypot(start.x - config.targetX * w, start.y - config.targetY * h)
                        dragging = if (ballDist <= targetDist) DragHandleTarget.BALL else DragHandleTarget.TARGET
                    },
                    onDragEnd = { dragging = null },
                    onDragCancel = { dragging = null },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val nx = change.position.x / w
                        val ny = change.position.y / h
                        when (dragging) {
                            DragHandleTarget.BALL -> onDragBall(nx, ny)
                            DragHandleTarget.TARGET -> onDragTarget(nx, ny)
                            null -> Unit
                        }
                    },
                )
            },
    ) {
        val w = size.width
        val h = size.height

        // Pitch reference lines & goal frame
        drawLine(Color(0x66FFFFFF), Offset(w * 0.24f, h * 0.10f), Offset(w * 0.76f, h * 0.10f), strokeWidth = 4f)
        drawLine(Color(0x33FFFFFF), Offset(w * 0.24f, h * 0.10f), Offset(w * 0.24f, h * 0.18f), strokeWidth = 3f)
        drawLine(Color(0x33FFFFFF), Offset(w * 0.76f, h * 0.10f), Offset(w * 0.76f, h * 0.18f), strokeWidth = 3f)
        drawLine(Color(0x28FFFFFF), Offset(0f, h * 0.50f), Offset(w, h * 0.50f), strokeWidth = 2f)

        val sx = config.ballOriginX * w
        val sy = config.ballOriginY * h
        val tx = config.targetX * w
        val ty = config.targetY * h
        val powerScale = (config.powerPercent / 100f).coerceIn(0.40f, 1.0f)
        val ex = sx + (tx - sx) * powerScale
        val ey = sy + (ty - sy) * powerScale

        val pathLen = max(40f, hypot(ex - sx, ey - sy))
        val curveRatio = config.curvePercent / 100f
        val ctrlX = (sx + ex) / 2f + curveRatio * pathLen * 0.35f
        val ctrlY = (sy + ey) / 2f

        mainPath.reset()
        mainPath.moveTo(sx, sy)
        mainPath.quadraticTo(ctrlX, ctrlY, ex, ey)
        drawPath(mainPath, color = ElectricCyan, style = dashStroke)

        if (config.alternateCorners) {
            val mirOffset = abs(config.targetX - 0.5f)
            val mx = if (config.targetX >= 0.5f) (0.5f - mirOffset) * w else (0.5f + mirOffset) * w
            val mex = sx + (mx - sx) * powerScale
            val mCtrlX = (sx + mex) / 2f - curveRatio * pathLen * 0.35f
            mirrorPath.reset()
            mirrorPath.moveTo(sx, sy)
            mirrorPath.quadraticTo(mCtrlX, ctrlY, mex, ey)
            drawPath(mirrorPath, color = CyberAmber.copy(alpha = 0.45f), style = mirrorStroke)
        }

        // Draggable Target Handle (Amber)
        drawCircle(CyberAmber.copy(alpha = 0.25f), radius = if (dragging == DragHandleTarget.TARGET) 30f else 22f, center = Offset(tx, ty))
        drawCircle(CyberAmber, radius = 14f, center = Offset(tx, ty))
        drawCircle(Color.White, radius = 5f, center = Offset(tx, ty))

        // Draggable Ball Origin Handle (Cyan)
        drawCircle(ElectricCyan.copy(alpha = 0.25f), radius = if (dragging == DragHandleTarget.BALL) 32f else 24f, center = Offset(sx, sy))
        drawCircle(ElectricCyan, radius = 15f, center = Offset(sx, sy))
        drawCircle(Color.White, radius = 6f, center = Offset(sx, sy))

        // PLAY MATCH anchor hint
        drawCircle(Color(0x88FF8C00), radius = 6f, center = Offset(w * 0.50f, h * 0.89f))
    }
}
