package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.example.football.ShotOutcomeType
import com.example.football.ShotParams3D
import com.example.football.ShotPhysics3D
import com.example.football.ShotStyle3D
import com.example.football.analyzeAllStyles
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class LabSliderTab(val labelVi: String) {
    ANGLE_POWER("Góc & Lực"),
    DISTANCE_WALL("Cự ly & Rào"),
}

private data class StrikePreset(val label: String, val x: Float, val y: Float)

private val STRIKE_PRESETS = listOf(
    StrikePreset("Tâm", 0f, 0f),
    StrikePreset("Cứa trái", 0.72f, 0.14f),
    StrikePreset("Cứa phải", -0.72f, 0.14f),
    StrikePreset("Chúi", 0.08f, 0.62f),
    StrikePreset("Bổng", 0f, -0.58f),
)

/**
 * Streamlined 3D Tactics & Shot Optimization Studio:
 * single-row scrollable style strip, broadcast 3D goal with tap-to-aim & curve radar,
 * compact action toolbar with corner flip, xG/spectacle bars, quick ball strike presets,
 * and 2-tab grouped sliders to cut scroll clutter.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShotLab3DPanel(
    onSyncToAutoPlay: (powerPercent: Int, curvePercent: Int, label: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var params by remember { mutableStateOf(ShotParams3D()) }
    var activeSliderTab by remember { mutableStateOf(LabSliderTab.ANGLE_POWER) }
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

    val outcomeColor = when (simResult.outcome) {
        ShotOutcomeType.TOP_BINS_GOLAZO -> CyberAmber
        ShotOutcomeType.GOAL -> EmeraldMint
        ShotOutcomeType.CROSSBAR_POST -> CyberAmber
        else -> SignalCoral
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Single-row horizontal style preset strip keeps the 3D goal high above the fold
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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

        // 2. Broadcast 3D Perspective Stadium Goal Simulator (tap anywhere to steer lateral angle)
        Goal3DSimulatorCanvas(
            params = params,
            result = simResult,
            animationProgress = flightProgress.value,
            burstProgress = burstProgress.value,
            onTapAimAngle = { newAngle ->
                params = params.copy(lateralAngleDeg = newAngle)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(258.dp),
        )

        // 3. Compact Action Toolbar: Shoot 3D | Optimize Top-Bins | Flip Left/Right
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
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
                Text("Tối ưu chữ A", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Surface(
                color = SurfaceSlate,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
            ) {
                IconButton(
                    onClick = {
                        params = params.copy(
                            lateralAngleDeg = -params.lateralAngleDeg,
                            impactX = -params.impactX,
                        )
                    },
                    modifier = Modifier.testTag("flip_corner_3d_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flip,
                        contentDescription = "Đảo góc trái / phải",
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 4. Unified KPI Telemetry + Advice + One-Tap Bot Sync
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, outcomeColor.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    LabMetricBox("xG Bàn thắng", "${simResult.xgPercent}%", simResult.xgPercent / 100f, EmeraldMint, Modifier.weight(1f))
                    LabMetricBox("Mãn nhãn", "${simResult.spectacleScore}", simResult.spectacleScore / 100f, CyberAmber, Modifier.weight(1f))
                    LabMetricBox("Tốc độ", "${simResult.speedKmh} km/h", (simResult.speedKmh / 140f).coerceIn(0f, 1f), ElectricCyan, Modifier.weight(1f))
                }
                Text(
                    text = simResult.adviceVi,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Button(
                    onClick = {
                        val curvePct = (-params.impactX * 92f).roundToInt().coerceIn(-95, 95)
                        onSyncToAutoPlay(params.powerPercent, curvePct, "${params.style.labelVi} (${simResult.xgPercent}% xG)")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color(0xFF042117)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_3d_to_bot_button"),
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Đồng bộ thông số sang Bot tự chơi", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        // 5. Strike-Point Ball Pad + Quick Presets + 2-Tab Grouped Sliders
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BallImpactPad(
                        impactX = params.impactX,
                        impactY = params.impactY,
                        onImpactChange = { nx, ny ->
                            params = params.copy(impactX = nx, impactY = ny)
                        },
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Điểm chạm bóng", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        val sideDesc = when {
                            params.impactX > 0.2f -> "Mép phải → xoáy sang trái"
                            params.impactX < -0.2f -> "Mép trái → xoáy sang phải"
                            else -> "Tâm bóng → căng / lắc"
                        }
                        val heightDesc = when {
                            params.impactY < -0.25f -> "Dưới tâm → bổng qua rào"
                            params.impactY > 0.25f -> "Trên tâm → chúi xuống"
                            else -> "Ngang tâm → quỹ đạo phẳng"
                        }
                        Text(sideDesc, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        Text(heightDesc, style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            STRIKE_PRESETS.forEach { preset ->
                                val isClose = kotlin.math.abs(params.impactX - preset.x) < 0.14f &&
                                    kotlin.math.abs(params.impactY - preset.y) < 0.14f
                                FilterChip(
                                    selected = isClose,
                                    onClick = { params = params.copy(impactX = preset.x, impactY = preset.y) },
                                    label = { Text(preset.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }
                }

                // 2-Tab Slider Switcher keeps tuning clean & compact
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LabSliderTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = activeSliderTab == tab,
                            onClick = { activeSliderTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(idx, LabSliderTab.entries.size),
                            modifier = Modifier.testTag("lab_slider_tab_${tab.name.lowercase()}"),
                        ) {
                            Text(tab.labelVi, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                when (activeSliderTab) {
                    LabSliderTab.ANGLE_POWER -> {
                        LabSlider("Góc sút ngang (hoặc chạm khung thành)", "${params.lateralAngleDeg.roundToInt()}°", params.lateralAngleDeg, -24f..24f, ElectricCyan) {
                            params = params.copy(lateralAngleDeg = it)
                        }
                        LabSlider("Góc nâng bóng", "${params.elevationDeg.roundToInt()}°", params.elevationDeg, 4f..38f, CyberAmber) {
                            params = params.copy(elevationDeg = it)
                        }
                        LabSlider("Lực sút", "${params.powerPercent}%", params.powerPercent.toFloat(), 40f..100f, EmeraldMint) {
                            params = params.copy(powerPercent = it.roundToInt())
                        }
                    }
                    LabSliderTab.DISTANCE_WALL -> {
                        LabSlider("Cự ly tới khung thành", "${params.distanceM.roundToInt()} m", params.distanceM, 11f..30f, ElectricCyan) {
                            params = params.copy(distanceM = it)
                        }
                        LabSlider("Vị trí thủ môn", String.format(Locale.getDefault(), "%.1f m", params.keeperX), params.keeperX, -2.8f..2.8f, CyberAmber) {
                            params = params.copy(keeperX = it)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceElevated)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hàng rào 4 người", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                Text("Mô phỏng chắn sút phạt nhảy lên 0.36m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = params.hasWall,
                                onCheckedChange = { params = params.copy(hasWall = it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = SignalCoral),
                            )
                        }
                    }
                }
            }
        }

        // 6. Auto-Compare All 5 Shot Styles (Highest Benefit / Lowest Risk)
        val styleRanking = remember(params.distanceM, params.keeperX, params.wallCenterX, params.hasWall) {
            ShotPhysics3D.analyzeAllStyles(params)
        }
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EmeraldMint.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tự phân tích 5 kiểu sút (Lợi nhiều nhất / Ít hại nhất)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                styleRanking.forEach { rank ->
                    val accent = if (rank.isBest) EmeraldMint else if (rank.netScore >= 40) CyberAmber else SignalCoral
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (rank.isBest) EmeraldMint.copy(alpha = 0.12f) else SurfaceElevated)
                            .border(1.dp, if (rank.isBest) EmeraldMint.copy(alpha = 0.7f) else OutlineSubtle.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .clickable {
                                params = rank.bestParams
                                triggerKickPlayback()
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = (if (rank.isBest) "★ " else "") + rank.style.labelVi,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rank.isBest) EmeraldMint else Color.White,
                                fontWeight = if (rank.isBest) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = "${rank.result.outcome.labelVi} • Lợi +${rank.benefitScore} / Rủi ro -${rank.harmScore}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "Ròng ${if (rank.netScore >= 0) "+" else ""}${rank.netScore}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabMetricBox(
    label: String,
    value: String,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = color,
                trackColor = OutlineSubtle.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
            )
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
    accent: Color,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = OutlineSubtle,
            ),
        )
    }
}
