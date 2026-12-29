package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.engine.SimulationState
import com.example.model.AutomationRule
import com.example.model.DebugLogEntry
import com.example.model.GameBlueprint
import com.example.model.LogSeverity
import com.example.model.RuleAction
import com.example.model.RuleTrigger
import com.example.model.parseHexColor
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlin.math.roundToInt

@Composable
fun RuleDebuggerPanel(
    blueprint: GameBlueprint,
    simState: SimulationState,
    isSaving: Boolean,
    onBlueprintChange: (GameBlueprint) -> Unit,
    onSaveTuning: () -> Unit,
    onResetToOriginal: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    val tabs = listOf("Quy tắc (${blueprint.rules.size})", "Thông số", "Nhật ký", "Phân tích")

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = SurfaceSlate,
                contentColor = ElectricCyan,
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier.testTag("debugger_tab_$index"),
                    )
                }
            }

            // Action strip: Save + Reset + Add Rule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onSaveTuning,
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_tuning_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSaving) "Đang lưu..." else "Lưu quy tắc", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onResetToOriginal,
                    modifier = Modifier.testTag("reset_rules_button"),
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = "Khôi phục", modifier = Modifier.size(18.dp))
                }
                if (selectedTab == 0) {
                    OutlinedButton(
                        onClick = { showAddRuleDialog = true },
                        modifier = Modifier.testTag("add_rule_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Thêm quy tắc", modifier = Modifier.size(18.dp))
                    }
                }
            }

            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.45f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (selectedTab) {
                    0 -> RulesEditorContent(
                        blueprint = blueprint,
                        simState = simState,
                        onBlueprintChange = onBlueprintChange,
                    )
                    1 -> PhysicsTuningContent(
                        blueprint = blueprint,
                        onBlueprintChange = onBlueprintChange,
                    )
                    2 -> TraceLogContent(
                        logs = simState.logs,
                        onClear = onClearLogs,
                    )
                    3 -> VideoInsightsContent(blueprint = blueprint)
                }
            }
        }
    }

    if (showAddRuleDialog) {
        AddRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onAdd = { newRule ->
                onBlueprintChange(blueprint.copy(rules = blueprint.rules + newRule))
                showAddRuleDialog = false
            },
        )
    }
}

@Composable
private fun RulesEditorContent(
    blueprint: GameBlueprint,
    simState: SimulationState,
    onBlueprintChange: (GameBlueprint) -> Unit,
) {
    val sorted = blueprint.rules.sortedByDescending { it.priority }
    if (sorted.isEmpty()) {
        Text(
            text = "Chưa có quy tắc nào. Nhấn nút + để thêm quy tắc tự động cho Bot.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
        )
        return
    }

    sorted.forEach { rule ->
        val isActiveNow = simState.activeRuleId == rule.id
        val hitCount = simState.ruleHitCounts[rule.id] ?: 0
        Surface(
            color = if (isActiveNow) CyberAmber.copy(alpha = 0.14f) else SurfaceElevated,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (isActiveNow) 1.5.dp else 1.dp,
                    color = if (isActiveNow) CyberAmber else OutlineSubtle.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = rule.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (rule.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (hitCount > 0) {
                                Surface(
                                    color = EmeraldMint.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Text(
                                        text = "${hitCount}×",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldMint,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = "KHI ${rule.triggerEnum().labelVi} → ${rule.actionEnum().labelVi}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                        )
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { checked ->
                            updateRule(blueprint, rule.id, { it.copy(enabled = checked) }, onBlueprintChange)
                        },
                        modifier = Modifier.testTag("rule_toggle_${rule.id}"),
                    )
                }

                if (rule.rationale.isNotBlank()) {
                    Text(
                        text = rule.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Priority stepper + delete
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Ưu tiên: P${rule.priority}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberAmber,
                        )
                        IconButton(
                            onClick = {
                                updateRule(blueprint, rule.id, { it.copy(priority = (it.priority - 10L).coerceAtLeast(1L)) }, onBlueprintChange)
                            },
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Giảm ưu tiên", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                updateRule(blueprint, rule.id, { it.copy(priority = (it.priority + 10L).coerceAtMost(100L)) }, onBlueprintChange)
                            },
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Tăng ưu tiên", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            onBlueprintChange(blueprint.copy(rules = blueprint.rules.filterNot { it.id == rule.id }))
                        },
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Xóa quy tắc",
                            tint = SignalCoral,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Threshold & Cooldown Sliders
                LabeledSlider(
                    label = "Ngưỡng kích hoạt",
                    valueText = "${(rule.conditionValue * 100).roundToInt()}%",
                    value = rule.conditionValue.toFloat(),
                    range = 0.05f..0.95f,
                    onValueChange = { v ->
                        updateRule(blueprint, rule.id, { it.copy(conditionValue = v.toDouble()) }, onBlueprintChange)
                    },
                )
                LabeledSlider(
                    label = "Hồi chiêu (Cooldown)",
                    valueText = "${rule.cooldownMs} ms",
                    value = rule.cooldownMs.toFloat(),
                    range = 0f..1500f,
                    onValueChange = { v ->
                        updateRule(blueprint, rule.id, { it.copy(cooldownMs = v.toLong()) }, onBlueprintChange)
                    },
                )
            }
        }
    }
}

private fun updateRule(
    blueprint: GameBlueprint,
    ruleId: String,
    transform: (AutomationRule) -> AutomationRule,
    onBlueprintChange: (GameBlueprint) -> Unit,
) {
    onBlueprintChange(
        blueprint.copy(
            rules = blueprint.rules.map { if (it.id == ruleId) transform(it) else it }
        )
    )
}

@Composable
private fun PhysicsTuningContent(
    blueprint: GameBlueprint,
    onBlueprintChange: (GameBlueprint) -> Unit,
) {
    LabeledSlider(
        label = "Tốc độ người chơi",
        valueText = "${"%.2f".format(blueprint.playerSpeed)}×",
        value = blueprint.playerSpeed.toFloat(),
        range = 0.3f..2.6f,
        onValueChange = { onBlueprintChange(blueprint.copy(playerSpeed = it.toDouble())) },
    )
    LabeledSlider(
        label = "Tốc độ kẻ địch / chướng ngại",
        valueText = "${"%.2f".format(blueprint.enemySpeed)}×",
        value = blueprint.enemySpeed.toFloat(),
        range = 0.3f..2.6f,
        onValueChange = { onBlueprintChange(blueprint.copy(enemySpeed = it.toDouble())) },
    )
    LabeledSlider(
        label = "Tần suất xuất hiện (Spawn)",
        valueText = "${"%.2f".format(blueprint.spawnRate)}×",
        value = blueprint.spawnRate.toFloat(),
        range = 0.3f..3.5f,
        onValueChange = { onBlueprintChange(blueprint.copy(spawnRate = it.toDouble())) },
    )
    LabeledSlider(
        label = "Bán kính cảm biến Bot",
        valueText = "${(blueprint.sensorRadius * 100).roundToInt()}%",
        value = blueprint.sensorRadius.toFloat(),
        range = 0.10f..0.55f,
        onValueChange = { onBlueprintChange(blueprint.copy(sensorRadius = it.toDouble())) },
    )
    LabeledSlider(
        label = "Độ trễ phản xạ Bot",
        valueText = "${blueprint.botReactionMs} ms",
        value = blueprint.botReactionMs.toFloat(),
        range = 0f..600f,
        onValueChange = { onBlueprintChange(blueprint.copy(botReactionMs = it.toLong())) },
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Áp dụng trọng lực (Nhảy)", style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = blueprint.gravityEnabled,
            onCheckedChange = { onBlueprintChange(blueprint.copy(gravityEnabled = it)) },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Cho phép bắn đạn", style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = blueprint.hasProjectiles,
            onCheckedChange = { onBlueprintChange(blueprint.copy(hasProjectiles = it)) },
        )
    }
}

@Composable
private fun TraceLogContent(
    logs: List<DebugLogEntry>,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Nhật ký đánh giá quy tắc (${logs.size})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onClear) {
            Text("Xóa log")
        }
    }
    if (logs.isEmpty()) {
        Text(
            text = "Chưa có sự kiện nào. Nhấn Chạy để xem quy tắc kích hoạt trực tiếp.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            logs.take(18).forEach { entry ->
                val badgeColor = when (entry.severity) {
                    LogSeverity.RULE -> ElectricCyan
                    LogSeverity.ACTION -> CyberAmber
                    LogSeverity.SCORE -> EmeraldMint
                    LogSeverity.HIT -> SignalCoral
                    LogSeverity.WARN -> SignalCoral
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "[T${entry.tick}] ${entry.tag}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.width(86.dp),
                    )
                    Text(
                        text = entry.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoInsightsContent(blueprint: GameBlueprint) {
    Text("Mục tiêu: ${blueprint.objective}", style = MaterialTheme.typography.bodyMedium)
    Text("Thắng: ${blueprint.winCondition}", style = MaterialTheme.typography.bodySmall, color = EmeraldMint)
    Text("Thua: ${blueprint.loseCondition}", style = MaterialTheme.typography.bodySmall, color = SignalCoral)

    Spacer(Modifier.height(4.dp))
    Text("Phần tử hình ảnh trích xuất (${blueprint.visualElements.size})", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
    blueprint.visualElements.forEach { el ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceElevated)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(parseHexColor(el.colorHex, ElectricCyan)),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${el.label} (${el.categoryEnum().labelVi})",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (el.description.isNotBlank()) {
                    Text(el.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = "${(el.confidence * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = CyberAmber,
            )
        }
    }

    Spacer(Modifier.height(4.dp))
    Text("Hành động người chơi phát hiện (${blueprint.detectedActions.size})", style = MaterialTheme.typography.titleSmall, color = CyberAmber)
    blueprint.detectedActions.forEach { act ->
        Surface(
            color = SurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "${act.actionName} • Tần suất: ${act.frequencyEnum().labelVi}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Dấu hiệu: ${act.triggerHint}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRuleDialog(
    onDismiss: () -> Unit,
    onAdd: (AutomationRule) -> Unit,
) {
    var name by remember { mutableStateOf("Quy tắc mới") }
    var trigger by remember { mutableStateOf(RuleTrigger.ENEMY_NEAR) }
    var action by remember { mutableStateOf(RuleAction.DODGE) }
    var priority by remember { mutableIntStateOf(75) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm quy tắc tự động") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    label = { Text("Tên quy tắc") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Khi (Điều kiện):", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RuleTrigger.entries.forEach { t ->
                        FilterChip(
                            selected = trigger == t,
                            onClick = { trigger = t },
                            label = { Text(t.labelVi, maxLines = 1) },
                        )
                    }
                }
                Text("Thực hiện (Hành động):", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RuleAction.entries.forEach { a ->
                        FilterChip(
                            selected = action == a,
                            onClick = { action = a },
                            label = { Text(a.labelVi, maxLines = 1) },
                        )
                    }
                }
                LabeledSlider(
                    label = "Mức ưu tiên",
                    valueText = "P$priority",
                    value = priority.toFloat(),
                    range = 10f..100f,
                    onValueChange = { priority = it.roundToInt() },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAdd(
                        AutomationRule(
                            id = "rule_custom_${System.nanoTime() % 100_000}",
                            name = name.ifBlank { "Quy tắc tùy chỉnh" },
                            trigger = trigger.name,
                            conditionValue = 0.28,
                            action = action.name,
                            priority = priority.toLong(),
                            cooldownMs = 200L,
                            enabled = true,
                            rationale = "Tạo thủ công trong chế độ gỡ lỗi",
                        )
                    )
                },
            ) { Text("Thêm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}
