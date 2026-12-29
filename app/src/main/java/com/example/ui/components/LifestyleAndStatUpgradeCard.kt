package com.example.ui.components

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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.PlayerStatAttribute
import com.example.autoplay.StatBuildPreset
import com.example.autoplay.StatUpgradeEngine
import com.example.autoplay.StatUpgradeMode
import com.example.football.FootballPosition
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LifestyleAndStatUpgradeCard(
    runtime: AutoPlayRuntimeState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cfg = runtime.config
    val stats = runtime.playerStats
    val profile = runtime.lifeProfile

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

    val nextRec = remember(
        stats,
        cfg.statUpgradeMode,
        cfg.customStatPriorityOrder,
        profile.position,
        profile.age,
        cfg.trophyHunterEnabled,
        cfg.healthyLifestyleOnly,
    ) {
        StatUpgradeEngine.recommendNextUpgrade(
            stats = stats,
            mode = cfg.statUpgradeMode,
            customOrder = cfg.customStatPriorityOrder,
            position = profile.position,
            age = profile.age,
            trophyHunterEnabled = cfg.trophyHunterEnabled,
            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
        )
    }

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, EmeraldMint.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Section 1: Healthy Lifestyle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Favorite, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "Lối sống lành mạnh",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = "Chặn thói quen hại thể trạng & ưu tiên phục hồi bền vững",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = cfg.healthyLifestyleOnly,
                    onCheckedChange = { checked ->
                        AutoPlayController.updateConfig(context) { it.copy(healthyLifestyleOnly = checked) }
                        AutoPlayController.recordLog(
                            "Lối sống lành mạnh",
                            if (checked) "Đã bật: chặn rượu bia/tiệc đêm/cờ bạc/đồ ăn nhanh" else "Đã tắt lọc lối sống lành mạnh",
                            false,
                        )
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = EmeraldMint),
                    modifier = Modifier.testTag("switch_healthy_lifestyle"),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TinyRuleBadge("Ưu tiên: Ngủ • Dinh dưỡng • Y tế • Gym", EmeraldMint)
                if (cfg.healthyLifestyleOnly) {
                    TinyRuleBadge("Chặn: Tiệc đêm • Rượu bia • Cờ bạc • Đồ ăn nhanh", SignalCoral)
                }
            }

            HorizontalDivider(color = OutlineSubtle.copy(alpha = 0.4f))

            // Section 2: Player Stat Auto-Upgrade
            val activeBlueprint = remember(profile.position) {
                StatUpgradeEngine.blueprintFor(profile.position)
            }
            val posOvr = remember(stats, profile.position) {
                stats.positionOverall(profile.position)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "Tự nâng chỉ số theo vị trí",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = "OVR ${profile.position.code}: $posOvr • Điểm còn: ${stats.availablePoints}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyberAmber,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Switch(
                    checked = cfg.autoStatUpgradeEnabled,
                    onCheckedChange = { checked ->
                        AutoPlayController.updateConfig(context) { it.copy(autoStatUpgradeEnabled = checked) }
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan),
                    modifier = Modifier.testTag("switch_auto_stat_upgrade"),
                )
            }

            // Position Selector (ST / CAM / LW-RW / CM / CB)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.SportsSoccer, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Vị trí cầu thủ (tự đồng bộ khi mở hồ sơ trong game)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FootballPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = profile.position == pos,
                            onClick = { AutoPlayController.setPlayerPosition(context, pos) },
                            label = { Text("${pos.code} (${pos.labelVi})", maxLines = 1) },
                            modifier = Modifier.testTag("position_chip_${pos.name.lowercase()}"),
                        )
                    }
                }
                Surface(
                    color = SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = activeBlueprint.roleTitleVi,
                            style = MaterialTheme.typography.labelLarge,
                            color = CyberAmber,
                        )
                        Text(
                            text = activeBlueprint.descriptionVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                StatUpgradeMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = cfg.statUpgradeMode == mode,
                        onClick = {
                            AutoPlayController.updateConfig(context) { it.copy(statUpgradeMode = mode) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, StatUpgradeMode.entries.size),
                        modifier = Modifier.testTag("stat_upgrade_mode_${mode.name.lowercase()}"),
                    ) {
                        Text(mode.labelVi, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Text(
                text = cfg.statUpgradeMode.descriptionVi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Quick presets in custom mode
            if (cfg.statUpgradeMode == StatUpgradeMode.CUSTOM_PRIORITY) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatBuildPreset.entries.forEach { preset ->
                        val isMatch = cfg.customStatPriorityOrder.take(3) == preset.order.take(3)
                        FilterChip(
                            selected = isMatch,
                            onClick = {
                                AutoPlayController.updateConfig(context) {
                                    it.copy(customStatPriorityOrder = preset.order)
                                }
                            },
                            label = { Text(preset.labelVi, maxLines = 1) },
                            modifier = Modifier.testTag("stat_preset_${preset.name.lowercase()}"),
                        )
                    }
                }
            }

            // Ranked recommendation banner
            if (nextRec != null) {
                Surface(
                    color = ElectricCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Text(
                            text = nextRec.reasonVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
                    }
                }
            }

            // Stat priority rows (interactive up/down reordering in CUSTOM_PRIORITY mode)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rankedPriorities.forEachIndexed { idx, attr ->
                    val level = stats.getLevel(attr)
                    val isNextTarget = nextRec?.attribute == attr
                    val targetCap = if (cfg.statUpgradeMode == StatUpgradeMode.BY_POSITION) {
                        StatUpgradeEngine.targetCapFor(profile.position, attr)
                    } else {
                        99
                    }
                    StatPriorityRow(
                        rank = idx + 1,
                        attr = attr,
                        level = level,
                        targetCap = targetCap,
                        isNextTarget = isNextTarget,
                        canReorder = cfg.statUpgradeMode == StatUpgradeMode.CUSTOM_PRIORITY,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < rankedPriorities.lastIndex,
                        onMoveUp = {
                            val list = rankedPriorities.toMutableList()
                            if (idx > 0) {
                                val tmp = list[idx - 1]
                                list[idx - 1] = list[idx]
                                list[idx] = tmp
                                AutoPlayController.updateConfig(context) { it.copy(customStatPriorityOrder = list) }
                            }
                        },
                        onMoveDown = {
                            val list = rankedPriorities.toMutableList()
                            if (idx < list.lastIndex) {
                                val tmp = list[idx + 1]
                                list[idx + 1] = list[idx]
                                list[idx] = tmp
                                AutoPlayController.updateConfig(context) { it.copy(customStatPriorityOrder = list) }
                            }
                        },
                    )
                }
            }

            // Add points quick controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Thêm điểm:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        AutoPlayController.updatePlayerStats(context) { it.copy(availablePoints = (it.availablePoints + 1).coerceAtMost(99)) }
                    },
                    modifier = Modifier.height(48.dp).testTag("add_1_stat_point"),
                ) {
                    Text("+1", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        AutoPlayController.updatePlayerStats(context) { it.copy(availablePoints = (it.availablePoints + 5).coerceAtMost(99)) }
                    },
                    modifier = Modifier.height(48.dp).testTag("add_5_stat_points"),
                ) {
                    Text("+5", maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Còn ${stats.availablePoints} điểm",
                    style = MaterialTheme.typography.labelLarge,
                    color = CyberAmber,
                )
            }

            // Apply single / allocate all skill points
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val rec = nextRec ?: return@OutlinedButton
                        if (stats.availablePoints <= 0) return@OutlinedButton
                        AutoPlayController.updatePlayerStats(context) {
                            it.withIncrement(rec.attribute, delta = 1, consumePoint = true)
                        }
                        AutoPlayController.recordLog(
                            "Nâng ${rec.attribute.labelVi}",
                            "${rec.currentLevel} → ${rec.nextLevel} (${cfg.statUpgradeMode.labelVi})",
                            false,
                        )
                    },
                    enabled = stats.availablePoints > 0 && nextRec != null,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("upgrade_single_stat_button"),
                ) {
                    Text("Nâng 1 lần", maxLines = 1)
                }
                Button(
                    onClick = {
                        if (stats.availablePoints <= 0) return@Button
                        val (updated, gains) = StatUpgradeEngine.autoAllocateAllPoints(
                            stats = stats,
                            mode = cfg.statUpgradeMode,
                            customOrder = cfg.customStatPriorityOrder,
                            position = profile.position,
                            age = profile.age,
                            trophyHunterEnabled = cfg.trophyHunterEnabled,
                            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
                        )
                        AutoPlayController.updatePlayerStats(context) { updated }
                        val summary = gains.entries.joinToString(", ") { "${it.key.shortCode} +${it.value}" }
                        val prevPosOvr = stats.positionOverall(profile.position)
                        val nextPosOvr = updated.positionOverall(profile.position)
                        AutoPlayController.recordLog(
                            "Auto nâng theo ${profile.position.code}",
                            "OVR ${profile.position.code}: $prevPosOvr → $nextPosOvr • $summary",
                            false,
                        )
                    },
                    enabled = stats.availablePoints > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color(0xFF042117)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("upgrade_all_stats_button"),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Auto nâng hết", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StatPriorityRow(
    rank: Int,
    attr: PlayerStatAttribute,
    level: Int,
    targetCap: Int,
    isNextTarget: Boolean,
    canReorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val reachedCap = level >= targetCap
    val accent = when {
        reachedCap && targetCap < 99 -> EmeraldMint
        rank == 1 -> CyberAmber
        rank <= 3 -> ElectricCyan
        else -> EmeraldMint
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isNextTarget) accent.copy(alpha = 0.11f) else SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (isNextTarget) accent.copy(alpha = 0.65f) else OutlineSubtle.copy(alpha = 0.25f),
                shape = RoundedCornerShape(12.dp),
            )
            .padding(start = 10.dp, end = if (canReorder) 2.dp else 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(color = accent.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = attr.labelVi,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isNextTarget) FontWeight.Bold else FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (targetCap < 99) "$level / $targetCap" else "$level",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            LinearProgressIndicator(
                progress = { ((level - 40f) / 59f).coerceIn(0f, 1f) },
                color = accent,
                trackColor = OutlineSubtle.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
            )
        }
        if (canReorder) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        imageVector = Icons.Filled.ArrowUpward,
                        contentDescription = "Tăng ưu tiên ${attr.labelVi}",
                        tint = if (canMoveUp) ElectricCyan else OutlineSubtle.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDownward,
                        contentDescription = "Giảm ưu tiên ${attr.labelVi}",
                        tint = if (canMoveDown) ElectricCyan else OutlineSubtle.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TinyRuleBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}
