package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.autoplay.AutoPlayController
import com.example.football.TrophyCategory
import com.example.football.TrophyPackRepository
import com.example.football.TrophyTarget
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate

private enum class PackSubTab(val labelVi: String) {
    CHECKLIST("Checklist"),
    ROADMAP("Lộ trình"),
    RANKINGS("CLB & Sao"),
}

private data class RoadmapStage(
    val ageRange: String,
    val title: String,
    val goals: String,
    val botConfigTip: String,
    val accent: Color,
)

private val ROADMAP_STAGES = listOf(
    RoadmapStage(
        ageRange = "16–19 tuổi",
        title = "Khởi đầu & Săn danh hiệu trẻ",
        goals = "Suất đá chính, Conference/Europa League, Huy chương Vàng Olympic & Golden Boy.",
        botConfigTip = "Ưu tiên xin cho mượn (Loan) nếu dự bị, bật tập Dứt điểm khi Energy ≥ 60%.",
        accent = ElectricCyan,
    ),
    RoadmapStage(
        ageRange = "20–23 tuổi",
        title = "Gia nhập CLB Top 10 OVR",
        goals = "Chuyển nhượng sang CLB mục tiêu (OVR Top 11 ≥ 84.4), cày bàn thắng & lần đầu vô địch Quốc gia/Cúp Quốc gia.",
        botConfigTip = "Bật chế độ Tự động dứt điểm Tổng hợp + giữ 5 nhóm quan hệ ≥ 70%.",
        accent = EmeraldMint,
    ),
    RoadmapStage(
        ageRange = "24–30 tuổi",
        title = "Đỉnh cao Cú ăn ba & ĐTQG",
        goals = "Thâu tóm Champions League, Siêu cúp, Club World Cup, Euro/Copa/AFC, World Cup, Quả Bóng Vàng & Vua phá lưới.",
        botConfigTip = "Tự động tăng tốc Simulation trận yếu, giữ Health ≥ 70% trước vòng knock-out.",
        accent = CyberAmber,
    ),
    RoadmapStage(
        ageRange = "31–40 tuổi",
        title = "Phá kỷ lục & Huyền thoại bất tử",
        goals = "Hoàn thiện bộ cúp còn thiếu, phá kỷ lục ghi bàn mọi thời đại CLB & ĐTQG trước khi giải nghệ.",
        botConfigTip = "Nghỉ ngơi chủ động khi Energy < 40% để kéo dài phong độ đỉnh cao tới tuổi 40.",
        accent = Color(0xFFA78BFA),
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrophyConquestPanel() {
    val context = LocalContext.current
    val runtime by AutoPlayController.state.collectAsStateWithLifecycle()
    var packDataState by remember { mutableStateOf(TrophyPackRepository.getCachedPackData()) }
    var conqueredIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var targetClubId by remember { mutableStateOf("rma") }
    var activeSubTab by remember { mutableStateOf(PackSubTab.CHECKLIST) }

    LaunchedEffect(context) {
        val (loadedPack, loadedConquered, loadedTarget) = withContext(Dispatchers.IO) {
            Triple(
                TrophyPackRepository.loadPackData(context),
                TrophyPackRepository.getConqueredIds(context),
                TrophyPackRepository.getTargetClubId(context),
            )
        }
        packDataState = loadedPack
        conqueredIds = loadedConquered
        targetClubId = loadedTarget
    }

    val packData = packDataState
    if (packData == null) {
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(
                text = "Đang nạp dữ liệu 100% danh hiệu...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    val totalTrophies = TrophyPackRepository.ALL_TROPHIES.size
    val progress = if (totalTrophies > 0) conqueredIds.size.toFloat() / totalTrophies else 0f
    val selectedClubName = packData.topClubs.firstOrNull { it.id == targetClubId }?.name ?: runtime.config.targetClubName

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Pack stats + Trophy Hunter toggle
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, CyberAmber.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = CyberAmber, modifier = Modifier.size(22.dp))
                        Column {
                            Text("Chinh phục 100% Danh hiệu", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                text = "Dữ liệu thật: ${packData.packName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(color = CyberAmber.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                        Text(
                            text = "${conqueredIds.size}/$totalTrophies",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberAmber,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // Compact world stats grid
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatBadge("${packData.clubsCount} CLB", ElectricCyan)
                    StatBadge("${packData.leaguesCount} Giải đấu", EmeraldMint)
                    StatBadge("${packData.competitionsCount} Cúp", CyberAmber)
                    StatBadge("${packData.realPlayers} Cầu thủ thật", Color(0xFFA78BFA))
                    StatBadge("${packData.nationalTeamsCount} ĐTQG", ElectricCyan)
                    StatBadge("${packData.legendsCount} Huyền thoại", CyberAmber)
                }

                // Progress bar
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tiến độ thâu tóm danh hiệu", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = EmeraldMint)
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (progress >= 1f) EmeraldMint else CyberAmber,
                        trackColor = OutlineSubtle.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                }

                // Bot Trophy Hunter mode toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Bot Săn 100% Danh hiệu", style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                        val rankIdx = packData.topClubs.indexOfFirst { it.id == targetClubId }
                        val rankLabel = if (rankIdx >= 0) "#${rankIdx + 1} " else ""
                        Text(
                            text = "CLB mục tiêu: $rankLabel$selectedClubName • Ưu tiên Top 1, C1, QBV & MVP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = runtime.config.trophyHunterEnabled,
                        onCheckedChange = { enabled ->
                            AutoPlayController.updateConfig(context) { it.copy(trophyHunterEnabled = enabled) }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = CyberAmber),
                        modifier = Modifier.testTag("trophy_hunter_toggle"),
                    )
                }

                // Share report button
                Button(
                    onClick = {
                        val reportText = TrophyPackRepository.buildExportableReportText(packData, conqueredIds, selectedClubName)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Báo cáo Football Legacy 100% Danh hiệu")
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo danh hiệu (.txt)"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF020617)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_trophy_report_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Chia sẻ báo cáo .txt", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        // 2. Sub-tab chips
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PackSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    label = { Text(tab.labelVi, maxLines = 1) },
                    modifier = Modifier.testTag("trophy_subtab_${tab.name.lowercase()}"),
                )
            }
        }

        when (activeSubTab) {
            PackSubTab.CHECKLIST -> {
                TrophyCategory.entries.forEach { cat ->
                    val items = TrophyPackRepository.ALL_TROPHIES.filter { it.category == cat }
                    val doneCount = items.count { it.id in conqueredIds }
                    Surface(
                        color = SurfaceSlate,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(cat.labelVi, style = MaterialTheme.typography.titleSmall, color = CyberAmber, fontWeight = FontWeight.Bold)
                                Text("$doneCount/${items.size}", style = MaterialTheme.typography.labelSmall, color = EmeraldMint)
                            }
                            items.forEach { trophy ->
                                TrophyRow(
                                    trophy = trophy,
                                    checked = trophy.id in conqueredIds,
                                    onToggle = { conqueredIds = TrophyPackRepository.toggleConquered(context, trophy.id) },
                                )
                            }
                        }
                    }
                }
            }

            PackSubTab.ROADMAP -> {
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EmeraldMint.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Timeline, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(20.dp))
                            Text("Lộ trình tối ưu tuổi 16 → 40", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        ROADMAP_STAGES.forEach { stage ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceElevated)
                                    .border(1.dp, stage.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(stage.title, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text(stage.ageRange, style = MaterialTheme.typography.labelSmall, color = stage.accent)
                                }
                                Text("Mục tiêu: ${stage.goals}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                Text("Chiến thuật Bot: ${stage.botConfigTip}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // World & Continental Competitions quick reference
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Giải đấu lớn có trong Pack", style = MaterialTheme.typography.titleSmall, color = ElectricCyan, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            (packData.worldComps + packData.continentalComps).take(16).forEach { comp ->
                                StatBadge(comp.name.ifBlank { comp.key }, ElectricCyan)
                            }
                        }
                    }
                }
            }

            PackSubTab.RANKINGS -> {
                // Target club picker (Top 20)
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Groups, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                                Text("Chọn CLB mục tiêu (Ưu tiên Top 1)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            packData.topClubs.firstOrNull()?.let { top1 ->
                                if (targetClubId != top1.id) {
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            targetClubId = top1.id
                                            TrophyPackRepository.setTargetClubId(context, top1.id)
                                            AutoPlayController.updateConfig(context) {
                                                it.copy(targetClubName = top1.name, prioritizeTop1Club = true)
                                            }
                                        },
                                        label = { Text("Chọn #1", maxLines = 1) },
                                    )
                                } else {
                                    StatBadge("ĐANG CHỌN TOP 1", CyberAmber)
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            packData.topClubs.take(20).forEachIndexed { idx, club ->
                                val badge = if (idx == 0) "★#1" else "#${idx + 1}"
                                FilterChip(
                                    selected = targetClubId == club.id,
                                    onClick = {
                                        targetClubId = club.id
                                        TrophyPackRepository.setTargetClubId(context, club.id)
                                        AutoPlayController.updateConfig(context) {
                                            it.copy(targetClubName = club.name, prioritizeTop1Club = (idx == 0))
                                        }
                                    },
                                    label = { Text("$badge ${club.abbrev.ifBlank { club.name.take(3) }} ${club.avgTop11}", maxLines = 1) },
                                )
                            }
                        }
                    }
                }

                // Top 15 Players
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = CyberAmber, modifier = Modifier.size(18.dp))
                            Text("Top 15 Cầu thủ chỉ số cao nhất", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        packData.topPlayers.take(15).forEachIndexed { idx, p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceElevated)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "${idx + 1}. ${p.name} (${p.pos})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${p.club} • ${p.age}t • Sút ${p.shoot} / Ngắm ${p.aim} / Xoáy ${p.curve} / Pen ${p.penal}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${p.ovr}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldMint,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                // Top Coaches & Legends
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Top HLV giàu danh hiệu nhất", style = MaterialTheme.typography.titleSmall, color = CyberAmber, fontWeight = FontWeight.Bold)
                        packData.topCoaches.take(8).forEachIndexed { idx, c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${idx + 1}. ${c.name} (${c.club})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text("${c.total} cúp", style = MaterialTheme.typography.labelSmall, color = CyberAmber)
                            }
                        }
                        if (packData.legends.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Huyền thoại (${packData.legends.size})", style = MaterialTheme.typography.titleSmall, color = Color(0xFFA78BFA), fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                packData.legends.forEach { legend ->
                                    StatBadge(legend, Color(0xFFA78BFA))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrophyRow(trophy: TrophyTarget, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) EmeraldMint.copy(alpha = 0.12f) else SurfaceElevated)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("trophy_item_${trophy.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = if (checked) "Đã chinh phục" else "Chưa chinh phục",
                tint = if (checked) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = trophy.titleVi,
                style = MaterialTheme.typography.bodyMedium,
                color = if (checked) EmeraldMint else Color.White,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = trophy.strategyTipVi,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}
