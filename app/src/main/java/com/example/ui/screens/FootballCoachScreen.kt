package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.football.FootballLegacyOptimizer
import com.example.football.FootballMoment
import com.example.football.FootballPosition
import com.example.football.MatchSituationType
import com.example.football.OptimalAdvice
import com.example.football.PitchScenario
import com.example.football.PlayerCareerState
import com.example.football.ShotSolution
import com.example.model.GameBlueprint
import com.example.ui.components.FootballPitchOptimizerCanvas
import com.example.ui.components.ShotLab3DPanel
import com.example.ui.components.TrophyConquestPanel
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FootballCoachScreen(
    onLoadPresetToSandbox: (GameBlueprint) -> Unit,
    onAnalyzeFootballVideo: () -> Unit,
    onApplyToAutoPlay: (MatchSituationType, ShotSolution) -> Unit,
    onSync3DToAutoPlay: (powerPercent: Int, curvePercent: Int, label: String) -> Unit,
    isEmbedded: Boolean = false,
) {
    var activeMoment by remember { mutableStateOf(FootballMoment.SHOT_LAB_3D) }
    var careerState by remember { mutableStateOf(PlayerCareerState()) }
    var pitchScenario by remember { mutableStateOf(PitchScenario()) }
    var debugOverlay by remember { mutableStateOf(true) }

    val shotSolution = remember(pitchScenario, careerState) {
        FootballLegacyOptimizer.solvePitchMoment(pitchScenario, careerState)
    }
    val weeklyAdvice = remember(careerState) {
        FootballLegacyOptimizer.evaluateCareerWeek(careerState)
    }
    val contractAdvice = remember(careerState) {
        FootballLegacyOptimizer.evaluateContractAndMedia(careerState)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(
                horizontal = 16.dp,
                vertical = if (isEmbedded) 8.dp else 14.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!isEmbedded) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Trợ lý Football Legacy",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Tối ưu lối chơi, đường vuốt sút/chuyền, thể lực & hợp đồng theo thời gian thực.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilterChip(
                            selected = debugOverlay,
                            onClick = { debugOverlay = !debugOverlay },
                            label = { Text("Debug", maxLines = 1) },
                            leadingIcon = { Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }

            // Active Auto-Play status banner (compact when embedded; skip verbose box on 3D Lab so viewport leads)
            if (!isEmbedded || activeMoment == FootballMoment.MATCH_PLAY) {
                item {
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldMint.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.SportsSoccer, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isEmbedded) {
                                    "Kéo bóng, thủ môn hoặc hậu vệ trên sa bàn rồi bấm Áp dụng."
                                } else {
                                    "Đã liên kết với Bộ tự chơi (Nút nổi & Trợ năng). Tính góc/lực/xoáy tại đây rồi bấm Áp dụng để bot tự vuốt trên Football Legacy."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (isEmbedded) {
                                Spacer(Modifier.width(6.dp))
                                FilterChip(
                                    selected = debugOverlay,
                                    onClick = { debugOverlay = !debugOverlay },
                                    label = { Text("Debug", maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                )
                            }
                        }
                    }
                }
            }

            // Mode selector
            item {
                val tabScroll = rememberScrollState()
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(tabScroll),
                ) {
                    val items = listOf(
                        FootballMoment.SHOT_LAB_3D to "3D",
                        FootballMoment.TROPHY_CONQUEST to "Danh hiệu",
                        FootballMoment.MATCH_PLAY to "Sa bàn",
                        FootballMoment.CAREER_WEEK to "Tuần",
                        FootballMoment.CONTRACT_MEDIA to "Quan hệ",
                    )
                    items.forEachIndexed { idx, (moment, label) ->
                        SegmentedButton(
                            selected = activeMoment == moment,
                            onClick = { activeMoment = moment },
                            shape = SegmentedButtonDefaults.itemShape(idx, items.size),
                            modifier = Modifier.testTag("coach_tab_${moment.name.lowercase()}"),
                        ) {
                            Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Position Chips (only shown where position affects calculations)
            if (activeMoment != FootballMoment.SHOT_LAB_3D && activeMoment != FootballMoment.TROPHY_CONQUEST) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FootballPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = careerState.position == pos,
                                onClick = { careerState = careerState.copy(position = pos) },
                                label = { Text("${pos.code} • ${pos.labelVi}", maxLines = 1) },
                            )
                        }
                    }
                }
            }

            when (activeMoment) {
                FootballMoment.SHOT_LAB_3D -> {
                    item {
                        ShotLab3DPanel(
                            onSyncToAutoPlay = onSync3DToAutoPlay,
                        )
                    }
                }
                FootballMoment.TROPHY_CONQUEST -> {
                    item {
                        TrophyConquestPanel()
                    }
                }
                FootballMoment.MATCH_PLAY -> {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.example.football.MatchSituationType.entries.forEach { sit ->
                                FilterChip(
                                    selected = careerState.situation == sit,
                                    onClick = { careerState = careerState.copy(situation = sit) },
                                    label = { Text(sit.labelVi, maxLines = 1) },
                                    modifier = Modifier.testTag("situation_chip_${sit.name.lowercase()}"),
                                )
                            }
                        }
                    }
                    item {
                        FootballPitchOptimizerCanvas(
                            scenario = pitchScenario,
                            solution = shotSolution,
                            showDebugOverlay = debugOverlay,
                            onScenarioChange = { pitchScenario = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp),
                        )
                    }
                    item {
                        Surface(
                            color = SurfaceSlate,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, if (shotSolution.recommendPass) EmeraldMint else ElectricCyan, RoundedCornerShape(20.dp)),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "QUYẾT ĐỊNH TỐI ƯU",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (shotSolution.recommendPass) EmeraldMint else ElectricCyan,
                                )
                                Text(
                                    text = shotSolution.actionLabel,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                )
                                Text(
                                    text = shotSolution.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MetricPill("Lực vuốt: ${shotSolution.powerPercent}%", CyberAmber)
                                    MetricPill("Độ xoáy: ${(shotSolution.curveAmount * 100).roundToInt()}%", ElectricCyan)
                                    MetricPill("Tỷ lệ: ${shotSolution.expectedSuccessPct}%", EmeraldMint)
                                }
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { onApplyToAutoPlay(careerState.situation, shotSolution) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldMint,
                                        contentColor = Color(0xFF042117),
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("apply_to_autoplay_button"),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Áp dụng thông số sang Bộ tự chơi", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                    item {
                        Surface(
                            color = SurfaceSlate,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CoachSlider("Năng lượng (Energy)", "${careerState.energy}%", careerState.energy.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(energy = it.roundToInt())
                                }
                                CoachSlider("Phong độ (Form)", "${careerState.form}%", careerState.form.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(form = it.roundToInt())
                                }
                                CoachSlider("Phút thi đấu", "${careerState.matchMinute}'", careerState.matchMinute.toFloat(), 0f..90f) {
                                    careerState = careerState.copy(matchMinute = it.roundToInt())
                                }
                            }
                        }
                    }
                }
                FootballMoment.CAREER_WEEK -> {
                    item { AdviceCard(advice = weeklyAdvice) }
                    item {
                        Surface(
                            color = SurfaceSlate,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CoachSlider("Năng lượng (Energy)", "${careerState.energy}%", careerState.energy.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(energy = it.roundToInt())
                                }
                                CoachSlider("Sức khỏe (Health)", "${careerState.health}%", careerState.health.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(health = it.roundToInt())
                                }
                                CoachSlider("Phong độ (Form)", "${careerState.form}%", careerState.form.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(form = it.roundToInt())
                                }
                                CoachSlider("Tinh thần (Morale)", "${careerState.morale}%", careerState.morale.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(morale = it.roundToInt())
                                }
                                CoachSlider("Tuổi cầu thủ", "${careerState.age} tuổi", careerState.age.toFloat(), 16f..40f) {
                                    careerState = careerState.copy(age = it.roundToInt())
                                }
                            }
                        }
                    }
                }
                FootballMoment.CONTRACT_MEDIA -> {
                    item { AdviceCard(advice = contractAdvice) }
                    item {
                        Surface(
                            color = SurfaceSlate,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                CoachSlider("Số năm hợp đồng còn lại", "${careerState.contractYearsLeft} năm", careerState.contractYearsLeft.toFloat(), 0f..5f) {
                                    careerState = careerState.copy(contractYearsLeft = it.roundToInt())
                                }
                                CoachSlider("Quan hệ với HLV", "${careerState.coachTrust}%", careerState.coachTrust.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(coachTrust = it.roundToInt())
                                }
                                CoachSlider("Quan hệ với Đồng đội", "${careerState.teammateBond}%", careerState.teammateBond.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(teammateBond = it.roundToInt())
                                }
                                CoachSlider("Quan hệ với Truyền thông", "${careerState.mediaRating}%", careerState.mediaRating.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(mediaRating = it.roundToInt())
                                }
                                CoachSlider("Quan hệ với Người đại diện", "${careerState.agentBond}%", careerState.agentBond.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(agentBond = it.roundToInt())
                                }
                                CoachSlider("Tình cảm Người hâm mộ", "${careerState.fanLove}%", careerState.fanLove.toFloat(), 0f..100f) {
                                    careerState = careerState.copy(fanLove = it.roundToInt())
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = careerState.hasStarterPromise,
                                        onClick = { careerState = careerState.copy(hasStarterPromise = true) },
                                        label = { Text("Được đá chính") },
                                    )
                                    FilterChip(
                                        selected = !careerState.hasStarterPromise,
                                        onClick = { careerState = careerState.copy(hasStarterPromise = false) },
                                        label = { Text("Dự bị nhiều") },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Strategy Presets into Rule Debugger / Sandbox
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nạp nhanh bộ quy tắc Football Legacy vào trình gỡ lỗi",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onLoadPresetToSandbox(FootballLegacyOptimizer.buildFootballLegacyPreset("striker")) },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("preset_striker_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Săn bàn ST", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onLoadPresetToSandbox(FootballLegacyOptimizer.buildFootballLegacyPreset("zero_injury")) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("preset_zero_injury_button"),
                        ) {
                            Text("Tránh chấn thương", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = onAnalyzeFootballVideo,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Phân tích video Football Legacy bằng AI")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdviceCard(advice: OptimalAdvice) {
    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(advice.priorityLabel, style = MaterialTheme.typography.labelMedium, color = CyberAmber)
            Text(advice.primaryAction, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(advice.secondaryAction, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Rủi ro chấn thương: ${advice.injuryRiskPct}%", style = MaterialTheme.typography.labelSmall, color = SignalCoral)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { advice.injuryRiskPct / 100f },
                        color = if (advice.injuryRiskPct > 50) SignalCoral else CyberAmber,
                        trackColor = OutlineSubtle.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hiệu quả phát triển: ${advice.growthScorePct}%", style = MaterialTheme.typography.labelSmall, color = EmeraldMint)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { advice.growthScorePct / 100f },
                        color = EmeraldMint,
                        trackColor = OutlineSubtle.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    )
                }
            }

            advice.reasons.forEach { r ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .padding(10.dp),
                ) {
                    Text("• $r", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun MetricPill(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CoachSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
                inactiveTrackColor = OutlineSubtle,
            ),
        )
    }
}
