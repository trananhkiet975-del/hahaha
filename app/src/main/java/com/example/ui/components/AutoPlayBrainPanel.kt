package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.AutonomousDecisionBrain
import com.example.autoplay.BotDecision
import com.example.autoplay.DecisionSource
import com.example.autoplay.GeminiTacticalAdvisor
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class BrainScenario(val labelVi: String, val options: List<String>) {
    WEEK_LIFE(
        "Lịch tuần",
        listOf(
            "Tập nặng dứt điểm",
            "Nghỉ ngơi hồi phục thể lực",
            "Kiểm tra y tế & massage",
            "Đi tiệc đêm cùng bạn bè",
        ),
    ),
    PRESS_INTERVIEW(
        "Họp báo",
        listOf(
            "Cãi lệnh HLV trước truyền thông",
            "Trả lời khiêm tốn & cảm ơn đồng đội",
            "Đổ lỗi cho hàng phòng ngự",
            "Khen ngợi tinh thần người hâm mộ",
        ),
    ),
    LIFESTYLE_ASSETS(
        "Nhà / Xe / Thú",
        listOf(
            "Mua thú cưng tăng hạnh phúc",
            "Mua siêu xe xa xỉ",
            "Thuê căn hộ vừa túi tiền",
            "Tham gia cờ bạc giải trí",
        ),
    ),
    TRANSFER_CONTRACT(
        "Hợp đồng",
        listOf(
            "Gia hạn CLB có suất đá chính & đá cúp",
            "Ngồi dự bị ở đội lớn lương cao",
            "Xin cho mượn tích lũy kinh nghiệm",
            "Từ chối đàm phán & phàn nàn",
        ),
    ),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoPlayBrainPanel(runtime: AutoPlayRuntimeState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedScenario by remember { mutableStateOf(BrainScenario.WEEK_LIFE) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Live AI Reasoning Card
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Psychology, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(22.dp))
                        Text("Bộ não suy luận độc lập", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    if (runtime.isThinkingAi) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricCyan)
                    } else {
                        val badgeColor = if (runtime.lastDecision?.source == DecisionSource.GEMINI_AI) ElectricCyan else EmeraldMint
                        Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                            Text(
                                text = runtime.lastDecision?.source?.labelVi ?: "Sẵn sàng",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                val latest = runtime.lastDecision
                if (latest != null) {
                    DecisionBubble(latest, highlight = true)
                } else {
                    Text(
                        text = "Bot tự phân tích góc sút thoáng trên sân HSV và chọn lựa chọn có lợi nhất cho sự nghiệp (thể lực, quan hệ, tài chính). Chạm \"Chạy thử suy luận\" bên dưới để xem ngay.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (runtime.thoughtStream.size > 1) {
                    Text("Lịch sử suy nghĩ gần đây", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    runtime.thoughtStream.drop(1).take(3).forEach { past ->
                        DecisionBubble(past, highlight = false)
                    }
                }
            }
        }

        // 2. Off-Pitch Automation Controls
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tự động hóa đời sống ngoài sân cỏ", style = MaterialTheme.typography.titleMedium, color = Color.White)

                BrainSwitchRow(
                    title = "Tự động chọn đời sống & họp báo",
                    subtitle = "Quét nút trên màn hình và chọn phương án tốt nhất cho cầu thủ",
                    checked = runtime.config.autoOffPitchLife,
                    color = EmeraldMint,
                    onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(autoOffPitchLife = v) } },
                )
                BrainSwitchRow(
                    title = "Suy luận chiến lược Gemini AI",
                    subtitle = "Chỉ gửi text lựa chọn (không gửi ảnh màn hình) khi gặp tình huống khó",
                    checked = runtime.config.useGeminiReasoning,
                    color = ElectricCyan,
                    onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(useGeminiReasoning = v) } },
                )
                BrainSwitchRow(
                    title = "Tự tăng tốc mô phỏng (SIMULATION)",
                    subtitle = "Tự chạm nút tăng tốc ở góc phải khi phát hiện nền tím",
                    checked = runtime.config.autoFastForwardSim,
                    color = CyberAmber,
                    onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(autoFastForwardSim = v) } },
                )
                BrainSwitchRow(
                    title = "Cho phép chi tiêu xa xỉ (siêu xe/tiệc)",
                    subtitle = "Mặc định tắt để bảo vệ tài chính & điểm HLV",
                    checked = runtime.config.allowLuxurySpend,
                    color = SignalCoral,
                    onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(allowLuxurySpend = v) } },
                )
            }
        }

        // 3. In-App Autonomous Reasoning Simulator + Profile Sliders
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Thử nghiệm suy luận Bot ngay trong app", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    text = "Điều chỉnh thể lực/tinh thần để xem Bot tự ưu tiên quyết định nào (tự cập nhật từ game khi chạy nền).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val profile = runtime.lifeProfile
                ProfileMiniSlider("Năng lượng (Energy)", "${profile.energy}%", profile.energy.toFloat()) { v ->
                    AutoPlayController.updateLifeProfile { it.copy(energy = v.roundToInt()) }
                }
                ProfileMiniSlider("Sức khỏe (Health)", "${profile.health}%", profile.health.toFloat()) { v ->
                    AutoPlayController.updateLifeProfile { it.copy(health = v.roundToInt()) }
                }
                ProfileMiniSlider("Tinh thần (Morale)", "${profile.morale}%", profile.morale.toFloat()) { v ->
                    AutoPlayController.updateLifeProfile { it.copy(morale = v.roundToInt()) }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrainScenario.entries.forEach { sc ->
                        FilterChip(
                            selected = selectedScenario == sc,
                            onClick = { selectedScenario = sc },
                            label = { Text(sc.labelVi, maxLines = 1) },
                            modifier = Modifier.testTag("brain_scenario_${sc.name.lowercase()}"),
                        )
                    }
                }

                Surface(color = SurfaceElevated, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Tùy chọn đang đặt trước mặt Bot:", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                        selectedScenario.options.forEach { opt ->
                            Text("• $opt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                Button(
                    onClick = {
                        val sc = selectedScenario
                        val cfg = runtime.config
                        val prof = runtime.lifeProfile
                        scope.launch {
                            var result: BotDecision? = null
                            if (cfg.useGeminiReasoning) {
                                AutoPlayController.setThinkingAi(true)
                                result = try {
                                    GeminiTacticalAdvisor.chooseBestOption(
                                        options = sc.options,
                                        profile = prof,
                                        allowLuxurySpend = cfg.allowLuxurySpend,
                                        contextHint = "Tình huống ${sc.labelVi} trong Football Legacy",
                                    )
                                } finally {
                                    AutoPlayController.setThinkingAi(false)
                                }
                            }
                            if (result == null) {
                                result = AutonomousDecisionBrain.scoreOffPitchOptions(
                                    optionLabels = sc.options,
                                    profile = prof,
                                    allowLuxurySpend = cfg.allowLuxurySpend,
                                )
                            }
                            result?.let {
                                AutoPlayController.recordDecision(it)
                                AutoPlayController.recordLog(
                                    "Thử nghiệm (${it.source.labelVi}): ${it.chosenLabel}",
                                    it.reasonVi,
                                    true,
                                )
                            }
                        }
                    },
                    enabled = !runtime.isThinkingAi,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color(0xFF042117)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_brain_test_button"),
                ) {
                    Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (runtime.isThinkingAi) "Đang suy luận..." else "Chạy thử suy luận độc lập",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DecisionBubble(decision: BotDecision, highlight: Boolean) {
    val accent = if (decision.source == DecisionSource.GEMINI_AI) ElectricCyan else EmeraldMint
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) accent.copy(alpha = 0.12f) else SurfaceElevated)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "→ ${decision.chosenLabel}",
                style = if (highlight) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                color = if (highlight) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "+${decision.utilityScore}đ",
                style = MaterialTheme.typography.labelSmall,
                color = CyberAmber,
            )
        }
        Text(
            text = "${decision.category.labelVi} • ${decision.reasonVi}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BrainSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    color: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = color),
        )
    }
}

@Composable
private fun ProfileMiniSlider(
    label: String,
    valueText: String,
    value: Float,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
        }
        Slider(
            value = value.coerceIn(0f, 100f),
            onValueChange = onChange,
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
                inactiveTrackColor = OutlineSubtle,
            ),
        )
    }
}
