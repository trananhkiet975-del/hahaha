package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.AutonomousDecisionBrain
import com.example.autoplay.ScenarioAnalysisItem
import com.example.autoplay.StatUpgradeEngine
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlin.math.roundToInt

private enum class AnalysisCase(val labelVi: String, val options: List<String>) {
    WEEK_SCHEDULE(
        "Lịch tuần",
        listOf(
            "Tập nặng dứt điểm",
            "Nghỉ ngơi hồi phục thể lực",
            "Kiểm tra y tế & massage",
            "Đi tiệc đêm cùng bạn bè",
            "Bỏ tập đi chơi",
        ),
    ),
    PRESS_CONFERENCE(
        "Họp báo",
        listOf(
            "Khiêm tốn, cảm ơn đồng đội & tin tưởng HLV",
            "Khen ngợi tinh thần người hâm mộ",
            "Không bình luận",
            "Chỉ trích trọng tài không công bằng",
            "Cãi lệnh HLV trước truyền thông",
            "Đổ lỗi cho hàng phòng ngự",
        ),
    ),
    CONTRACT_TOP1(
        "Hợp đồng & Top 1",
        listOf(
            "Chuyển sang CLB Top 1 Real Madrid (đá chính)",
            "Ngồi dự bị ở đội lớn lương cao",
            "Xin cho mượn tích lũy kinh nghiệm",
            "Phá hợp đồng & phàn nàn",
        ),
    ),
    LIFESTYLE_MONEY(
        "Đời sống & Tiền",
        listOf(
            "Dinh dưỡng lành mạnh & ngủ đủ giấc",
            "Mua thú cưng tăng hạnh phúc",
            "Thuê căn hộ vừa túi tiền",
            "Mua siêu xe xa xỉ",
            "Uống rượu bia & tiệc đêm",
            "Tham gia cờ bạc giải trí",
            "Nạp tiền mua gói ngoài",
        ),
    ),
    STAT_UPGRADE(
        "Nâng chỉ số",
        listOf(
            "Nâng cấp +1 Dứt điểm (Finishing)",
            "Nâng cấp +1 Lực sút xa (Shot Power)",
            "Nâng cấp +1 Xoáy & Sút phạt (Curve)",
            "Nâng cấp +1 Rê bóng (Dribbling)",
            "Nâng cấp +1 Thể lực bền bỉ (Stamina)",
        ),
    ),
}

/**
 * Transparent automatic Benefit vs Harm analyzer card.
 * Instantly compares every option in each game scenario (or live screen options)
 * and picks the option maximizing Net Value = Benefit - Harm with lowest risk.
 */
@Composable
fun ScenarioAutoAnalyzerCard(runtime: AutoPlayRuntimeState) {
    var activeCase by remember { mutableStateOf(AnalysisCase.WEEK_SCHEDULE) }
    val profile = runtime.lifeProfile
    val cfg = runtime.config

    val rankedPriorities = remember(
        cfg.statUpgradeMode,
        cfg.customStatPriorityOrder,
        profile.position,
        profile.age,
        cfg.trophyHunterEnabled,
        cfg.healthyLifestyleOnly,
    ) {
        StatUpgradeEngine.computeRankedPriorities(
            mode = cfg.statUpgradeMode,
            customOrder = cfg.customStatPriorityOrder,
            position = profile.position,
            age = profile.age,
            trophyHunterEnabled = cfg.trophyHunterEnabled,
            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
        )
    }

    val previewAnalysis = remember(
        activeCase,
        profile,
        cfg.allowLuxurySpend,
        cfg.trophyHunterEnabled,
        cfg.targetClubName,
        cfg.prioritizeTop1Club,
        cfg.healthyLifestyleOnly,
        cfg.autoStatUpgradeEnabled,
        rankedPriorities,
    ) {
        AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = activeCase.options,
            profile = profile,
            allowLuxurySpend = cfg.allowLuxurySpend,
            trophyHunterMode = cfg.trophyHunterEnabled,
            targetClubName = cfg.targetClubName,
            prioritizeTop1Club = cfg.prioritizeTop1Club,
            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
            autoStatUpgradeEnabled = cfg.autoStatUpgradeEnabled,
            rankedStatPriorities = rankedPriorities,
            screenContext = if (activeCase == AnalysisCase.PRESS_CONFERENCE) "Họp báo sau trận đấu • Press conference" else "",
        )
    }

    val liveAnalysis = runtime.lastAnalysis

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, EmeraldMint.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Tự phân tích Lợi ích / Tác hại", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            text = "Tự động chọn phương án Điểm ròng = Lợi ích − Rủi ro cao nhất",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Live game analysis summary (when bot runs on Football Legacy)
            if (liveAnalysis?.best != null) {
                val liveBest = liveAnalysis.best
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldMint.copy(alpha = 0.14f))
                        .border(1.dp, EmeraldMint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vừa chọn trong game: ${liveBest.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Lợi +${liveBest.benefitScore} • Hại -${liveBest.harmScore} • Ròng ${if (liveBest.netScore >= 0) "+" else ""}${liveBest.netScore}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMint,
                        )
                    }
                }
            }

            // Case selector pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalysisCase.entries.forEach { c ->
                    FilterChip(
                        selected = activeCase == c,
                        onClick = { activeCase = c },
                        label = { Text(c.labelVi, maxLines = 1) },
                        modifier = Modifier.testTag("analyzer_case_${c.name.lowercase()}"),
                    )
                }
            }

            // Quick player state sliders to verify real-time risk adaptation
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                MiniStatSlider("Energy", profile.energy, ElectricCyan, Modifier.weight(1f)) { v ->
                    AutoPlayController.updateLifeProfile { it.copy(energy = v) }
                }
                MiniStatSlider("Health", profile.health, EmeraldMint, Modifier.weight(1f)) { v ->
                    AutoPlayController.updateLifeProfile { it.copy(health = v) }
                }
            }

            // Ranked Benefit vs Harm breakdown for every option
            previewAnalysis.items.forEach { item ->
                AnalysisOptionRow(item)
            }

            // Apply best decision to live bot log
            previewAnalysis.best?.let { winner ->
                Button(
                    onClick = {
                        AutoPlayController.recordAnalysis(previewAnalysis)
                        AutoPlayController.recordLog(
                            "Ưu tiên ${activeCase.labelVi}: ${winner.label}",
                            "Lợi +${winner.benefitScore} / Hại -${winner.harmScore} (Ròng ${winner.netScore})",
                            false,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color(0xFF042117)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("apply_best_analysis_button"),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lưu lựa chọn tối ưu: ${winner.label.take(24)}", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AnalysisOptionRow(item: ScenarioAnalysisItem) {
    val borderColor = when {
        item.isSelectedBest -> EmeraldMint.copy(alpha = 0.85f)
        item.isBlockedUnsafe -> SignalCoral.copy(alpha = 0.65f)
        else -> OutlineSubtle.copy(alpha = 0.35f)
    }
    val bgColor = when {
        item.isSelectedBest -> EmeraldMint.copy(alpha = 0.11f)
        item.isBlockedUnsafe -> SignalCoral.copy(alpha = 0.08f)
        else -> SurfaceElevated
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    item.isSelectedBest -> Icon(Icons.Filled.CheckCircle, contentDescription = "Tối ưu nhất", tint = EmeraldMint, modifier = Modifier.size(16.dp))
                    item.isBlockedUnsafe -> Icon(Icons.Filled.Block, contentDescription = "Chặn an toàn", tint = SignalCoral, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.isSelectedBest) Color.White else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (item.isSelectedBest) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val netColor = when {
                item.isBlockedUnsafe -> SignalCoral
                item.netScore >= 70 -> EmeraldMint
                item.netScore >= 20 -> CyberAmber
                else -> SignalCoral
            }
            Text(
                text = if (item.isBlockedUnsafe) "CHẶN" else "Ròng ${if (item.netScore >= 0) "+" else ""}${item.netScore}",
                style = MaterialTheme.typography.labelSmall,
                color = netColor,
                fontWeight = FontWeight.Bold,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Lợi +${item.benefitScore}", style = MaterialTheme.typography.labelSmall, color = EmeraldMint)
                LinearProgressIndicator(
                    progress = { (item.benefitScore / 150f).coerceIn(0f, 1f) },
                    color = EmeraldMint,
                    trackColor = OutlineSubtle.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Rủi ro -${item.harmScore}", style = MaterialTheme.typography.labelSmall, color = SignalCoral)
                LinearProgressIndicator(
                    progress = { (item.harmScore / 150f).coerceIn(0f, 1f) },
                    color = SignalCoral,
                    trackColor = OutlineSubtle.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                )
            }
        }
        Text(
            text = item.reasonVi,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniStatSlider(
    label: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit,
) {
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$value%", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.toFloat().coerceIn(0f, 100f),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = OutlineSubtle,
            ),
        )
    }
}
