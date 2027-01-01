package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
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
    val id: String,
    val ageMin: Int,
    val ageMax: Int,
    val ageRange: String,
    val title: String,
    val goals: String,
    val botConfigTip: String,
    val trophyIds: List<String>,
    val passTargetPct: Int,
    val prioritizeTop1: Boolean,
    val accent: Color,
)

private val ROADMAP_STAGES = listOf(
    RoadmapStage(
        id = "youth",
        ageMin = 16,
        ageMax = 19,
        ageRange = "16–19 tuổi",
        title = "Khởi đầu & Săn danh hiệu trẻ",
        goals = "Suất đá chính, Conference League, Huy chương Vàng Olympic & Golden Boy.",
        botConfigTip = "Ưu tiên xin cho mượn (Loan) nếu dự bị, bật tập Dứt điểm khi Energy ≥ 60%.",
        trophyIds = listOf("conference", "olimpicos", "golden_boy"),
        passTargetPct = 36,
        prioritizeTop1 = false,
        accent = ElectricCyan,
    ),
    RoadmapStage(
        id = "breakout",
        ageMin = 20,
        ageMax = 23,
        ageRange = "20–23 tuổi",
        title = "Gia nhập CLB Top 10 OVR",
        goals = "Chuyển sang CLB mạnh, cày bàn thắng & hoàn thiện bộ cúp Quốc nội + Europa League.",
        botConfigTip = "Bật Tự động hợp nhất 1-trong-1 + giữ 5 nhóm quan hệ phòng thay đồ ≥ 70%.",
        trophyIds = listOf("europa", "liga", "copa", "copaliga", "supercopa"),
        passTargetPct = 32,
        prioritizeTop1 = true,
        accent = EmeraldMint,
    ),
    RoadmapStage(
        id = "prime",
        ageMin = 24,
        ageMax = 30,
        ageRange = "24–30 tuổi",
        title = "Đỉnh cao Cú ăn ba & ĐTQG",
        goals = "Thâu tóm Champions League, Siêu cúp, Club World Cup, Euro/Copa, World Cup, QBV & MVP.",
        botConfigTip = "Khóa mục tiêu CLB #1, tăng tốc Simulation trận yếu, giữ Health ≥ 70%.",
        trophyIds = listOf(
            "champions",
            "supereuropa",
            "mundialito",
            "intercontinental",
            "mundial",
            "continental_nt",
            "ballon_dor",
            "golden_boot",
            "mvp_season",
            "assist_king",
        ),
        passTargetPct = 30,
        prioritizeTop1 = true,
        accent = CyberAmber,
    ),
    RoadmapStage(
        id = "legend",
        ageMin = 31,
        ageMax = 45,
        ageRange = "31–40 tuổi",
        title = "Phá kỷ lục & Huyền thoại bất tử",
        goals = "Hoàn thiện bộ cúp còn thiếu, phá kỷ lục ghi bàn mọi thời đại CLB & ĐTQG.",
        botConfigTip = "Nghỉ ngơi chủ động khi Energy < 40% để kéo dài phong độ đỉnh cao tới tuổi 40.",
        trophyIds = listOf("all_time_scorer"),
        passTargetPct = 38,
        prioritizeTop1 = true,
        accent = Color(0xFFA78BFA),
    ),
)

private val PLAYER_POS_FILTERS = listOf(
    "ALL" to "Tất cả",
    "ST" to "ST",
    "CAM" to "CAM",
    "WINGER" to "LW/RW",
    "CM" to "CM",
    "CB" to "CB",
)

private fun matchesPosFilter(playerPosRaw: String, filter: String): Boolean {
    if (filter == "ALL") return true
    val p = playerPosRaw.uppercase()
    return when (filter) {
        "ST" -> p.contains("ST") || p.contains("CF") || p.contains("DC") || p.contains("FW")
        "CAM" -> p.contains("CAM") || p.contains("AM") || p.contains("MCO")
        "WINGER" -> p.contains("LW") || p.contains("RW") || p.contains("EI") || p.contains("ED") || p.contains("LM") || p.contains("RM")
        "CM" -> p.contains("CM") || p.contains("MC") || p.contains("CDM") || p.contains("MCD")
        "CB" -> p.contains("CB") || p.contains("DFC") || p.contains("LB") || p.contains("RB") || p.contains("DEF")
        else -> p.contains(filter)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrophyConquestPanel() {
    val context = LocalContext.current
    val runtime by AutoPlayController.state.collectAsStateWithLifecycle()
    var packDataState by remember { mutableStateOf(TrophyPackRepository.getCachedPackData()) }
    var conqueredIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var targetClubId by remember { mutableStateOf("rma") }
    var activeSubTab by remember { mutableStateOf(PackSubTab.CHECKLIST) }
    var searchQuery by remember { mutableStateOf("") }
    var showAllClubs by remember { mutableStateOf(false) }
    var playerPosFilter by remember { mutableStateOf("ALL") }
    var showCoachesAndLegends by remember { mutableStateOf(false) }
    var appliedStageBanner by remember { mutableStateOf<String?>(null) }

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
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo danh hiệu (.txt)"))
                        }.onFailure {
                            AutoPlayController.recordLog("Không thể chia sẻ", "Thiết bị chưa có ứng dụng hỗ trợ chia sẻ văn bản", false)
                        }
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

        // 2. Segmented sub-tab bar (matches the AutoPlay hub)
        Surface(
            color = SurfaceSlate.copy(alpha = 0.92f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, OutlineSubtle.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PackSubTab.entries.forEach { tab ->
                    val selected = activeSubTab == tab
                    val tabBg by animateColorAsState(
                        targetValue = if (selected) CyberAmber.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(200),
                        label = "trophyTabBg",
                    )
                    val tabFg by animateColorAsState(
                        targetValue = if (selected) CyberAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(200),
                        label = "trophyTabFg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tabBg)
                            .then(
                                if (selected) {
                                    Modifier.border(1.dp, CyberAmber.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(role = Role.Tab) { activeSubTab = tab }
                            .padding(horizontal = 8.dp, vertical = 15.dp)
                            .testTag("trophy_subtab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.labelVi,
                            style = MaterialTheme.typography.labelLarge,
                            color = tabFg,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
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
                val playerAge = runtime.lifeProfile.age
                val trophyTitleById = remember {
                    TrophyPackRepository.ALL_TROPHIES.associate { it.id to it.titleVi }
                }
                val top1Club = packData.topClubs.firstOrNull()

                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EmeraldMint.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.Timeline, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(20.dp))
                                Text("Lộ trình tối ưu 16 → 40 tuổi", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }
                            StatBadge("Hiện tại: ${playerAge}t", ElectricCyan)
                        }

                        if (appliedStageBanner != null) {
                            Surface(
                                color = EmeraldMint.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = appliedStageBanner.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldMint,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }

                        ROADMAP_STAGES.forEach { stage ->
                            val isCurrent = playerAge in stage.ageMin..stage.ageMax
                            val doneCount = stage.trophyIds.count { it in conqueredIds }
                            val totalCount = stage.trophyIds.size.coerceAtLeast(1)
                            val stagePct = doneCount.toFloat() / totalCount
                            val remainingNames = stage.trophyIds
                                .filterNot { it in conqueredIds }
                                .mapNotNull { trophyTitleById[it] }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCurrent) stage.accent.copy(alpha = 0.10f) else SurfaceElevated)
                                    .border(
                                        width = if (isCurrent) 1.5.dp else 1.dp,
                                        color = if (isCurrent) stage.accent else stage.accent.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stage.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (isCurrent) {
                                            StatBadge("HIỆN TẠI", stage.accent)
                                        }
                                        Text(stage.ageRange, style = MaterialTheme.typography.labelSmall, color = stage.accent)
                                    }
                                }

                                // Real progress per stage
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Tiến độ: $doneCount/${stage.trophyIds.size} cúp",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (doneCount == stage.trophyIds.size) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${(stagePct * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (doneCount == stage.trophyIds.size) EmeraldMint else stage.accent,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { stagePct },
                                    color = if (doneCount == stage.trophyIds.size) EmeraldMint else stage.accent,
                                    trackColor = OutlineSubtle.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                )

                                Text("Mục tiêu: ${stage.goals}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                if (remainingNames.isNotEmpty()) {
                                    Text(
                                        text = "Còn thiếu: ${remainingNames.take(3).joinToString(", ")}${if (remainingNames.size > 3) " (+${remainingNames.size - 3})" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberAmber,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text("✓ Đã hoàn thành toàn bộ cúp của giai đoạn này!", style = MaterialTheme.typography.labelSmall, color = EmeraldMint)
                                }
                                Text("Mẹo Bot: ${stage.botConfigTip}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                OutlinedButton(
                                    onClick = {
                                        if (stage.prioritizeTop1 && top1Club != null) {
                                            targetClubId = top1Club.id
                                            TrophyPackRepository.setTargetClubId(context, top1Club.id)
                                        }
                                        AutoPlayController.updateConfig(context) { cfg ->
                                            cfg.copy(
                                                trophyHunterEnabled = true,
                                                healthyLifestyleOnly = true,
                                                autoOffPitchLife = true,
                                                autoFastForwardSim = true,
                                                prioritizeTop1Club = stage.prioritizeTop1,
                                                passShareTargetPercent = stage.passTargetPct,
                                                targetClubName = if (stage.prioritizeTop1 && top1Club != null) top1Club.name else cfg.targetClubName,
                                            )
                                        }
                                        appliedStageBanner = "Đã áp dụng cấu hình \"${stage.title}\" (Chuyền ${stage.passTargetPct}% • Lối sống lành mạnh)."
                                        AutoPlayController.recordLog(
                                            "Áp dụng giai đoạn ${stage.ageRange}",
                                            "Chuyền ${stage.passTargetPct}% • Top1=${stage.prioritizeTop1}",
                                            false,
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("apply_roadmap_${stage.id}"),
                                ) {
                                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = stage.accent)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Áp dụng cấu hình giai đoạn",
                                        color = stage.accent,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Split World & Continental Competitions quick reference
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Hệ thống giải đấu trong Pack", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        if (packData.worldComps.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Giải Thế giới (${packData.worldComps.size})", style = MaterialTheme.typography.labelSmall, color = CyberAmber, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    packData.worldComps.take(10).forEach { comp ->
                                        StatBadge(comp.name.ifBlank { comp.key }, CyberAmber)
                                    }
                                }
                            }
                        }
                        if (packData.continentalComps.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Giải Châu lục (${packData.continentalComps.size})", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    packData.continentalComps.take(12).forEach { comp ->
                                        StatBadge(comp.name.ifBlank { comp.key }, ElectricCyan)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PackSubTab.RANKINGS -> {
                val query = searchQuery.trim().lowercase()
                val top1 = packData.topClubs.firstOrNull()
                val myPosCode = runtime.lifeProfile.position.code

                // Top 1 Club Spotlight Hero Card
                if (top1 != null) {
                    val isTop1Selected = targetClubId == top1.id
                    Surface(
                        color = SurfaceSlate,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, CyberAmber.copy(alpha = if (isTop1Selected) 0.9f else 0.5f), RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                color = CyberAmber.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = "#1",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CyberAmber,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = top1.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "OVR Top 11: ${top1.avgTop11} • ${top1.squadSize} cầu thủ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isTop1Selected) {
                                StatBadge("ĐANG KHÓA TOP 1", EmeraldMint)
                            } else {
                                Button(
                                    onClick = {
                                        targetClubId = top1.id
                                        TrophyPackRepository.setTargetClubId(context, top1.id)
                                        AutoPlayController.updateConfig(context) {
                                            it.copy(targetClubName = top1.name, prioritizeTop1Club = true)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = Color(0xFF020617)),
                                    modifier = Modifier.height(48.dp).testTag("lock_top1_club_button"),
                                ) {
                                    Text("Khóa #1", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Unified Search Bar for both Clubs & Players
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text("Tìm CLB, cầu thủ hoặc vị trí (VD: Real, ST...)") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricCyan) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Xóa tìm kiếm")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("rankings_search_input"),
                )

                // Clubs Ranked List with visual OVR bar
                val filteredClubs = packData.topClubs
                    .mapIndexed { idx, club -> idx to club }
                    .filter { (_, club) ->
                        query.isEmpty() ||
                            club.name.lowercase().contains(query) ||
                            club.abbrev.lowercase().contains(query)
                    }
                val displayedClubs = if (showAllClubs || query.isNotEmpty()) filteredClubs.take(20) else filteredClubs.take(10)

                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Groups, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                                Text("Bảng xếp hạng CLB (${displayedClubs.size}/${filteredClubs.size})", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (displayedClubs.isEmpty()) {
                            Text("Không tìm thấy CLB phù hợp.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            displayedClubs.forEach { (rankIdx, club) ->
                                val selected = targetClubId == club.id
                                val ovrNorm = ((club.avgTop11 - 76f) / 14f).coerceIn(0.15f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) ElectricCyan.copy(alpha = 0.14f) else SurfaceElevated)
                                        .border(
                                            width = if (selected) 1.5.dp else 0.dp,
                                            color = if (selected) ElectricCyan else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .clickable {
                                            targetClubId = club.id
                                            TrophyPackRepository.setTargetClubId(context, club.id)
                                            AutoPlayController.updateConfig(context) {
                                                it.copy(targetClubName = club.name, prioritizeTop1Club = (rankIdx == 0))
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("club_rank_${club.id}"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = if (rankIdx == 0) "★#1" else "#${rankIdx + 1}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (rankIdx == 0) CyberAmber else ElectricCyan,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = club.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = "${club.avgTop11}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) ElectricCyan else EmeraldMint,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { ovrNorm },
                                        color = if (rankIdx == 0) CyberAmber else ElectricCyan,
                                        trackColor = OutlineSubtle.copy(alpha = 0.35f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50)),
                                    )
                                }
                            }
                        }
                        if (query.isEmpty() && filteredClubs.size > 10) {
                            TextButton(
                                onClick = { showAllClubs = !showAllClubs },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("toggle_show_all_clubs"),
                            ) {
                                Text(if (showAllClubs) "Thu gọn Top 10 CLB" else "Xem thêm Top 20 CLB", color = ElectricCyan)
                            }
                        }
                    }
                }

                // Top Players with Position Filters
                val filteredPlayers = packData.topPlayers
                    .filter { p ->
                        matchesPosFilter(p.pos, playerPosFilter) &&
                            (query.isEmpty() ||
                                p.name.lowercase().contains(query) ||
                                p.club.lowercase().contains(query) ||
                                p.pos.lowercase().contains(query))
                    }
                    .take(15)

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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = CyberAmber, modifier = Modifier.size(18.dp))
                                Text("Top Cầu thủ (${filteredPlayers.size})", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = {
                                    playerPosFilter = when (myPosCode) {
                                        "LW/RW" -> "WINGER"
                                        else -> myPosCode
                                    }
                                },
                                modifier = Modifier.height(48.dp).testTag("filter_my_position_button"),
                            ) {
                                Text("Vị trí tôi ($myPosCode)", style = MaterialTheme.typography.labelSmall, color = EmeraldMint)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            PLAYER_POS_FILTERS.forEach { (key, label) ->
                                FilterChip(
                                    selected = playerPosFilter == key,
                                    onClick = { playerPosFilter = key },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("player_pos_filter_${key.lowercase()}"),
                                )
                            }
                        }
                        if (filteredPlayers.isEmpty()) {
                            Text("Không tìm thấy cầu thủ phù hợp bộ lọc.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            filteredPlayers.forEachIndexed { idx, p ->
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
                                    Surface(
                                        color = EmeraldMint.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = "${p.ovr}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldMint,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Collapsible Top Coaches & Legends section
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showCoachesAndLegends = !showCoachesAndLegends }
                                .testTag("toggle_coaches_legends"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Top HLV & Huyền thoại (${packData.topCoaches.size} / ${packData.legends.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = CyberAmber,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = if (showCoachesAndLegends) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showCoachesAndLegends) "Thu gọn" else "Mở rộng",
                                tint = CyberAmber,
                            )
                        }
                        AnimatedVisibility(visible = showCoachesAndLegends) {
                            Column(
                                modifier = Modifier.padding(bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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
    }
}

@Composable
private fun TrophyRow(trophy: TrophyTarget, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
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
