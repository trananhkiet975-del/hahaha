package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.football.ShotOutcomeType
import com.example.football.ShotParams3D
import com.example.football.ShotPhysics3D
import com.example.football.ShotStyle3D
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive 3D Shot Optimization Lab: lets players tune launch angle, elevation,
 * power, ball strike spot (spin), wall & keeper positions, trigger explosive 3D
 * goal replays, auto-solve top-bins bangers, and sync parameters straight to the auto-play bot.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShotLab3DPanel(
    onSyncToAutoPlay: (powerPercent: Int, curvePercent: Int, label: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var params by remember { mutableStateOf(ShotParams3D()) }
    val simResult = remember(params) { ShotPhysics3D.simulate(params) }

    val flightProgress = remember { Animatable(0f) }
    val burstProgress = remember { Animatable(0f) }

    fun triggerKickPlayback() {
        scope.launch {
            flightProgress.snapTo(0.01f)
            burstProgress.snapTo(0f)
            val animMs = (simResult.flightTimeSec * 850f).toInt().coerceIn(480, 1250)
            flightProgress.animateTo(1f, animationSpec = tween(animMs, easing = FastOutSlowInEasing))
            if (simResult.outcome == ShotOutcomeType.TOP_BINS_GOLAZO || simResult.outcome == ShotOutcomeType.GOAL) {
                burstProgress.animateTo(1f, animationSpec = tween(750, easing = LinearEasing))
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Style preset chips
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShotStyle3D.entries.forEach { style ->
                FilterChip(
                    selected = params.style == style,
                    onClick = {
                        params = params.copy(
                            style = style,
                            powerPercent = style.defaultPower,
                            elevationDeg = style.defaultElevationDeg,
                            impactX = style.defaultImpactX,
                            impactY = style.defaultImpactY,
                            hasWall = style != ShotStyle3D.PANENKA_CHIP,
                            distanceM = if (style == ShotStyle3D.PANENKA_CHIP) 11f else maxOf(18f, params.distanceM),
                        )
                        scope.launch { flightProgress.snapTo(0f); burstProgress.snapTo(0f) }
                    },
                    label = { Text(style.labelVi, maxLines = 1) },
                    modifier = Modifier.testTag("style3d_${style.name.lowercase()}"),
                )
            }
        }

        // 3D Perspective Stadium Goal Simulator
        Goal3DSimulatorCanvas(
            params = params,
            result = simResult,
            animationProgress = flightProgress.value,
            burstProgress = burstProgress.value,
            modifier = Modifier
                .fillMaxWidth()
                .height(275.dp),
        )

        // Action Buttons: Launch 3D Kick & Auto-Solve Top-Bins Golazo
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { triggerKickPlayback() },
                colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = Color(0xFF1A1200)),
                modifier = Modifier.weight(1f).height(48.dp).testTag("launch_3d_kick_button"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sút thử 3D", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Button(
                onClick = {
                    val best = ShotPhysics3D.solveOptimalShot(params)
                    params = best
                    triggerKickPlayback()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF021117)),
                modifier = Modifier.weight(1f).height(48.dp).testTag("solve_top_bins_button"),
            ) {
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Tối ưu góc chữ A", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        // Result & Spectacle Breakdown Card
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, if (simResult.outcome == ShotOutcomeType.TOP_BINS_GOLAZO) CyberAmber else EmeraldMint.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    LabMetricBox("xG Bàn thắng", "${simResult.xgPercent}%", EmeraldMint, Modifier.weight(1f))
                    LabMetricBox("Độ mãn nhãn", "${simResult.spectacleScore}/100", CyberAmber, Modifier.weight(1f))
                    LabMetricBox("Tốc độ", "${simResult.speedKmh} km/h", ElectricCyan, Modifier.weight(1f))
                }
                Text(
                    text = simResult.adviceVi,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        val curvePct = (-params.impactX * 92f).roundToInt().coerceIn(-95, 95)
                        onSyncToAutoPlay(params.powerPercent, curvePct, "${params.style.labelVi} (${simResult.xgPercent}% xG)")
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_3d_to_bot_button"),
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gửi thông số 3D này sang Bot tự chơi", maxLines = 1)
                }
            }
        }

        // Interactive Ball Strike-Point Pad + Key Sliders
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BallImpactPad(
                        impactX = params.impactX,
                        impactY = params.impactY,
                        onImpactChange = { nx, ny ->
                            params = params.copy(impactX = nx, impactY = ny)
                        },
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Điểm chạm bóng (Kéo trực tiếp)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        val sideDesc = when {
                            params.impactX > 0.2f -> "Mép phải → xoáy sang trái"
                            params.impactX < -0.2f -> "Mép trái → xoáy sang phải"
                            else -> "Tâm bóng → đi thẳng / lắc"
                        }
                        val heightDesc = when {
                            params.impactY < -0.25f -> "Dưới bóng → bổng cao"
                            params.impactY > 0.25f -> "Trên bóng → xoáy chúi xuống"
                            else -> "Ngang tâm → căng mạnh"
                        }
                        Text(sideDesc, style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                        Text(heightDesc, style = MaterialTheme.typography.bodySmall, color = CyberAmber)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Hàng rào 4 người", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Switch(
                                checked = params.hasWall,
                                onCheckedChange = { params = params.copy(hasWall = it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = SignalCoral),
                            )
                        }
                    }
                }

                LabSlider("Góc sút ngang", "${params.lateralAngleDeg.roundToInt()}°", params.lateralAngleDeg, -24f..24f) {
                    params = params.copy(lateralAngleDeg = it)
                }
                LabSlider("Góc nâng bóng", "${params.elevationDeg.roundToInt()}°", params.elevationDeg, 4f..38f) {
                    params = params.copy(elevationDeg = it)
                }
                LabSlider("Lực sút", "${params.powerPercent}%", params.powerPercent.toFloat(), 40f..100f) {
                    params = params.copy(powerPercent = it.roundToInt())
                }
                LabSlider("Cự ly tới khung thành", "${params.distanceM.roundToInt()} m", params.distanceM, 11f..30f) {
                    params = params.copy(distanceM = it)
                }
                LabSlider("Vị trí thủ môn", String.format("%.1f m", params.keeperX), params.keeperX, -2.8f..2.8f) {
                    params = params.copy(keeperX = it)
                }
            }
        }
    }
}

@Composable
private fun LabMetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(color = SurfaceElevated, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun LabSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
                inactiveTrackColor = OutlineSubtle,
            ),
        )
    }
}
