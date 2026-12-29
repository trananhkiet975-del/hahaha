package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.autoplay.AutoPlayConfig
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayLogEntry
import com.example.autoplay.AutoPlayMode
import com.example.autoplay.GameOverlayService
import com.example.autoplay.VisionMetrics
import com.example.football.MatchSituationType
import com.example.football.PackClub
import com.example.football.TrophyPackRepository
import com.example.model.GameBlueprint
import com.example.ui.components.FieldVisionRadarCard
import com.example.ui.components.LifestyleAndStatUpgradeCard
import com.example.ui.components.ScenarioAutoAnalyzerCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private enum class AutoPlaySubMode(val labelVi: String) {
    BOT_AUTO("Bot Tự chơi"),
    TACTICS_MODE("Chiến thuật & 3D"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoPlayScreen(
    onLoadPresetToSandbox: (GameBlueprint) -> Unit,
    onAnalyzeFootballVideo: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val runtime by AutoPlayController.state.collectAsStateWithLifecycle()
    var activeSubMode by remember { mutableStateOf(AutoPlaySubMode.BOT_AUTO) }

    BackHandler(enabled = activeSubMode != AutoPlaySubMode.BOT_AUTO) {
        activeSubMode = AutoPlaySubMode.BOT_AUTO
    }

    var hasOverlayPermission by remember { mutableStateOf(false) }
    var hasAccessibilityPermission by remember { mutableStateOf(runtime.isAccessibilityConnected) }
    var topClubs by remember { mutableStateOf<List<PackClub>>(TrophyPackRepository.getCachedPackData()?.topClubs.orEmpty()) }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    LaunchedEffect(context) {
        AutoPlayController.loadConfigAsync(context)
        val (overlayOk, a11yOk, loadedClubs) = withContext(Dispatchers.IO) {
            val ov = AutoPlayController.isOverlayPermissionGranted(context)
            val ac = AutoPlayController.isAccessibilityPermissionEnabled(context)
            val clubs = TrophyPackRepository.loadPackData(context).topClubs
            Triple(ov, ac, clubs)
        }
        hasOverlayPermission = overlayOk
        hasAccessibilityPermission = a11yOk
        topClubs = loadedClubs
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = AutoPlayController.isOverlayPermissionGranted(context)
                hasAccessibilityPermission = AutoPlayController.isAccessibilityPermissionEnabled(context)
                hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            title = { Text("Kích hoạt Dịch vụ Trợ năng") },
            text = {
                Text(
                    "PlayForge sử dụng Android AccessibilityService để:\n" +
                        "• Chụp khung hình cục bộ trong RAM (Android 11+) nhằm phân tích vùng màu HSV và nhận diện Bóng, Đối thủ, Thủ môn, Gôn trên sân Football Legacy để tự rê bóng và sút xa.\n" +
                        "• Thực hiện cử chỉ vuốt kéo lực ngược, vuốt xoáy quả bóng ở giữa màn hình và chạm qua thông báo thay bạn.\n\n" +
                        "Ứng dụng không gửi ảnh chụp màn hình lên máy chủ, bỏ qua các nút mua sắm/xóa dữ liệu/giải nghệ và chỉ chạy khi bạn bấm Bắt đầu.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier.testTag("confirm_accessibility_settings"),
                ) {
                    Text("Mở Cài đặt Trợ năng")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text("Để sau")
                }
            },
        )
    }

    val allCoreReady = hasOverlayPermission && (hasAccessibilityPermission || runtime.isAccessibilityConnected)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Tự chơi & Tối ưu",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (activeSubMode == AutoPlaySubMode.BOT_AUTO) {
                            "Chạy đè lên Football Legacy, tự động chạm nút & vuốt cong theo lực/góc/xoáy tối ưu."
                        } else {
                            "Gộp trọn bộ Lab Sút 3D, Danh hiệu 100%, Sa bàn, Lịch tuần & Quan hệ trong một chế độ riêng."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AutoPlaySubMode.entries.forEachIndexed { idx, sub ->
                        SegmentedButton(
                            selected = activeSubMode == sub,
                            onClick = { activeSubMode = sub },
                            shape = SegmentedButtonDefaults.itemShape(idx, AutoPlaySubMode.entries.size),
                            modifier = Modifier.testTag("autoplay_submode_${sub.name.lowercase()}"),
                        ) {
                            Text(sub.labelVi, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (activeSubMode == AutoPlaySubMode.TACTICS_MODE) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    FootballCoachScreen(
                        isEmbedded = true,
                        onLoadPresetToSandbox = onLoadPresetToSandbox,
                        onAnalyzeFootballVideo = onAnalyzeFootballVideo,
                        onApplyToAutoPlay = { situation, solution ->
                            AutoPlayController.applyShotSolution(context, situation, solution)
                            activeSubMode = AutoPlaySubMode.BOT_AUTO
                        },
                        onSync3DToAutoPlay = { powerPct, curvePct, label ->
                            AutoPlayController.updateConfig(context) { cfg ->
                                cfg.copy(powerPercent = powerPct, curvePercent = curvePct, enableSpinSwipe = true)
                            }
                            AutoPlayController.recordLog("Đồng bộ từ Lab 3D", "$label • Lực $powerPct% • Xoáy $curvePct%", false)
                            activeSubMode = AutoPlaySubMode.BOT_AUTO
                        },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {

            // Status Banner
            item {
                val accent = when {
                    runtime.isAutoPlaying -> EmeraldMint
                    allCoreReady -> ElectricCyan
                    else -> CyberAmber
                }
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(18.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AutoMode, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (runtime.isAutoPlaying) "ĐANG TỰ ĐỘNG CHƠI" else if (allCoreReady) "SẴN SÀNG TỰ CHƠI" else "CẦN CẤP QUYỀN ĐỂ TỰ CHƠI",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
                                )
                                Text(
                                    text = "${runtime.lastActionLabel} • Đã thực hiện: ${runtime.actionsExecuted} lượt",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (runtime.isOverlayRunning) {
                                        GameOverlayService.stop(context)
                                    } else if (!hasOverlayPermission) {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                        context.startActivity(intent)
                                    } else {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        GameOverlayService.start(context)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (runtime.isOverlayRunning) SignalCoral else ElectricCyan,
                                    contentColor = if (runtime.isOverlayRunning) Color.White else MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_overlay_button"),
                            ) {
                                Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (runtime.isOverlayRunning) "Tắt nút nổi" else "Bật nút nổi",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }

                            Button(
                                onClick = {
                                    if (!runtime.isAccessibilityConnected) {
                                        showAccessibilityDisclosure = true
                                    } else {
                                        AutoPlayController.toggleAutoPlaying()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (runtime.isAutoPlaying) CyberAmber else EmeraldMint,
                                    contentColor = Color(0xFF042117),
                                ),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_autoplay_button"),
                            ) {
                                Icon(
                                    if (runtime.isAutoPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (runtime.isAutoPlaying) "Tạm dừng" else "Bắt đầu",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }

                        if (runtime.isOverlayRunning) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { AutoPlayController.setCalibratorVisible(!runtime.isCalibratorVisible) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Text(if (runtime.isCalibratorVisible) "Ẩn chấm căn" else "Căn điểm bóng", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { AutoPlayController.triggerSingleActionNow() },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Text("Chạy thử 1 lượt", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Direct Trophy Hunter & Top-1 Club Priority Card (replaces removed independent thinking mode)
            item {
                val top1Club = topClubs.firstOrNull()
                val currentIdx = topClubs.indexOfFirst { it.name == runtime.config.targetClubName }
                val currentClub = topClubs.getOrNull(currentIdx)
                val rankLabel = if (currentIdx >= 0) "#${currentIdx + 1} " else ""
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mục tiêu Danh hiệu & CLB Top 1", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text(
                                    text = "CLB mục tiêu: $rankLabel${runtime.config.targetClubName}" + (currentClub?.let { " (OVR ${it.avgTop11})" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyberAmber,
                                )
                            }
                            if (top1Club != null && runtime.config.targetClubName != top1Club.name) {
                                OutlinedButton(
                                    onClick = {
                                        TrophyPackRepository.setTargetClubId(context, top1Club.id)
                                        AutoPlayController.updateConfig(context) {
                                            it.copy(targetClubName = top1Club.name, prioritizeTop1Club = true)
                                        }
                                    },
                                    modifier = Modifier.height(40.dp),
                                ) {
                                    Text("Chọn #1", maxLines = 1)
                                }
                            } else {
                                Surface(color = CyberAmber.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                                    Text(
                                        text = "TOP 1",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberAmber,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        DirectSwitchRow(
                            title = "Ưu tiên CLB xếp hạng 1 (Top 1)",
                            subtitle = "Tự ưu tiên chuyển nhượng & gia hạn đội #1 (${top1Club?.name ?: "Real Madrid"})",
                            checked = runtime.config.prioritizeTop1Club,
                            color = CyberAmber,
                            onCheckedChange = { v ->
                                if (v && top1Club != null) {
                                    TrophyPackRepository.setTargetClubId(context, top1Club.id)
                                }
                                AutoPlayController.updateConfig(context) { cfg ->
                                    if (v && top1Club != null) {
                                        cfg.copy(prioritizeTop1Club = true, targetClubName = top1Club.name)
                                    } else {
                                        cfg.copy(prioritizeTop1Club = v)
                                    }
                                }
                            },
                        )
                        DirectSwitchRow(
                            title = "Chế độ Săn 100% Danh hiệu",
                            subtitle = "Ưu tiên C1, giải quốc nội, ĐTQG, QBV, Vua phá lưới & MVP",
                            checked = runtime.config.trophyHunterEnabled,
                            color = EmeraldMint,
                            onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(trophyHunterEnabled = v) } },
                        )
                        DirectSwitchRow(
                            title = "Tự động chọn họp báo & lịch tuần",
                            subtitle = "Chọn nhanh theo quy tắc cố định (không chờ AI suy luận)",
                            checked = runtime.config.autoOffPitchLife,
                            color = ElectricCyan,
                            onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(autoOffPitchLife = v) } },
                        )
                        DirectSwitchRow(
                            title = "Tự tăng tốc mô phỏng (SIMULATION)",
                            subtitle = "Tự chạm nút tăng tốc ở góc phải khi phát hiện nền tím",
                            checked = runtime.config.autoFastForwardSim,
                            color = CyberAmber,
                            onCheckedChange = { v -> AutoPlayController.updateConfig(context) { it.copy(autoFastForwardSim = v) } },
                        )
                    }
                }
            }

            // Multi-entity Vision Radar (Ball, Opponents, GK, Goal) + Dribble-to-Long-Shot Combo
            item {
                FieldVisionRadarCard(runtime = runtime)
            }

            // Healthy Lifestyle & Auto/Custom Player Stat Upgrade
            item {
                LifestyleAndStatUpgradeCard(runtime = runtime)
            }

            // Automatic Benefit vs Harm Analyzer for every scenario
            item {
                ScenarioAutoAnalyzerCard(runtime = runtime)
            }

            // Live HSV Vision Detector Telemetry
            if (runtime.config.mode == AutoPlayMode.VISION_HSV_BOT) {
                item {
                    VisionTelemetryCard(metrics = runtime.visionMetrics)
                }
            }

            // Permissions checklist
            item {
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Quyền hệ thống bắt buộc", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        PermissionRow(
                            icon = Icons.Filled.Layers,
                            title = "Cửa sổ nổi (SYSTEM_ALERT_WINDOW)",
                            subtitle = "Hiển thị bảng điều khiển nhỏ đè trên Football Legacy",
                            granted = hasOverlayPermission,
                            buttonLabel = "Cấp quyền",
                            testTag = "grant_overlay_button",
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                            },
                        )
                        PermissionRow(
                            icon = Icons.Filled.AccessibilityNew,
                            title = "Dịch vụ Trợ năng (Tự vuốt & chạm)",
                            subtitle = "Cho phép app gửi cử chỉ vuốt cong & chạm nút tiếp theo",
                            granted = hasAccessibilityPermission || runtime.isAccessibilityConnected,
                            buttonLabel = "Bật ngay",
                            testTag = "grant_accessibility_button",
                            onClick = { showAccessibilityDisclosure = true },
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            PermissionRow(
                                icon = Icons.Filled.NotificationsActive,
                                title = "Thông báo điều khiển",
                                subtitle = "Nút dừng khẩn cấp ngay trên thanh thông báo",
                                granted = hasNotificationPermission,
                                buttonLabel = "Cho phép",
                                testTag = "grant_notification_button",
                                onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            )
                        }
                    }
                }
            }

            // Mode & Football Legacy Situation
            item {
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Chế độ tự động", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AutoPlayMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = runtime.config.mode == mode,
                                    onClick = { AutoPlayController.updateConfig(context) { it.copy(mode = mode) } },
                                    label = { Text(mode.labelVi, maxLines = 1) },
                                    modifier = Modifier.testTag("autoplay_mode_${mode.name.lowercase()}"),
                                )
                            }
                        }
                        Text(
                            text = runtime.config.mode.descriptionVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Text("Chế độ tự động dứt điểm (6 kiểu)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatchSituationType.entries.forEach { sit ->
                                FilterChip(
                                    selected = runtime.config.situation == sit,
                                    onClick = { AutoPlayController.updateConfig(context) { it.copy(situation = sit) } },
                                    label = { Text(sit.labelVi, maxLines = 1) },
                                    modifier = Modifier.testTag("finish_mode_${sit.name.lowercase()}"),
                                )
                            }
                        }
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val activeSit = runtime.config.situation
                                Text(
                                    text = "${activeSit.labelVi} • Lực ${activeSit.basePowerMin}–${activeSit.basePowerMax}% • Nhịp ${activeSit.swipeDurationMs}ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberAmber,
                                )
                                Text(
                                    text = activeSit.descriptionVi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Visual Gesture Preview & Sliders
            item {
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Mô phỏng quỹ đạo vuốt trên màn hình", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            TextButton(onClick = { activeSubMode = AutoPlaySubMode.TACTICS_MODE }) {
                                Text("Mở Sút 3D & Chiến thuật")
                            }
                        }

                        SwipeTrajectoryPreview(
                            config = runtime.config,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, OutlineSubtle.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                        )

                        AutoSlider(
                            label = "Lực vuốt",
                            valueText = "${runtime.config.powerPercent}%",
                            value = runtime.config.powerPercent.toFloat(),
                            range = 40f..100f,
                            onChange = { v -> AutoPlayController.updateConfig(context) { it.copy(powerPercent = v.roundToInt()) } },
                        )
                        AutoSlider(
                            label = "Độ xoáy (âm = trái, dương = phải)",
                            valueText = "${runtime.config.curvePercent}%",
                            value = runtime.config.curvePercent.toFloat(),
                            range = -95f..95f,
                            onChange = { v -> AutoPlayController.updateConfig(context) { it.copy(curvePercent = v.roundToInt()) } },
                        )
                        AutoSlider(
                            label = "Chu kỳ thao tác",
                            valueText = String.format("%.1f giây", runtime.config.intervalMs / 1000f),
                            value = runtime.config.intervalMs.toFloat(),
                            range = 800f..5000f,
                            onChange = { v -> AutoPlayController.updateConfig(context) { it.copy(intervalMs = v.toLong()) } },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Vuốt xoáy bóng giữa màn hình (Bước 2)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                Text("Sau khi kéo lực vòng đỏ 0.6s, tự vuốt ngang quả bóng tạo cứa lòng", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = runtime.config.enableSpinSwipe,
                                onCheckedChange = { checked ->
                                    AutoPlayController.updateConfig(context) { it.copy(enableSpinSwipe = checked) }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = CyberAmber),
                            )
                        }

                        AutoSlider(
                            label = "Độ lệch chạm ngẫu nhiên (Jitter chống lặp)",
                            valueText = "±${runtime.config.jitterPxRef} px",
                            value = runtime.config.jitterPxRef.toFloat(),
                            range = 0f..24f,
                            onChange = { v -> AutoPlayController.updateConfig(context) { it.copy(jitterPxRef = v.roundToInt()) } },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tự đổi góc sút Trái / Phải", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                Text("Khó bị thủ môn bắt bài khi sút phạt/penalty", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = runtime.config.alternateCorners,
                                onCheckedChange = { checked ->
                                    AutoPlayController.updateConfig(context) { it.copy(alternateCorners = checked) }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ưu tiên nghỉ khi thể lực thấp", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                Text("Tự tìm nút Nghỉ / Hồi phục khi thấy mức < 35%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = runtime.config.autoRestOnLowEnergyHint,
                                onCheckedChange = { checked ->
                                    AutoPlayController.updateConfig(context) { it.copy(autoRestOnLowEnergyHint = checked) }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = EmeraldMint),
                            )
                        }
                    }
                }
            }

            // Logs Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Nhật ký tương tác trực tiếp", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    IconButton(onClick = { AutoPlayController.clearLogs() }) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Xóa nhật ký", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (runtime.logs.isEmpty()) {
                item {
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "Chưa có thao tác nào. Bật nút nổi, chuyển sang Football Legacy và nhấn Bắt đầu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(runtime.logs) { log ->
                    LogRow(log)
                }
            }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonLabel: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else icon,
            contentDescription = null,
            tint = if (granted) EmeraldMint else CyberAmber,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) {
            Text("Đã bật", style = MaterialTheme.typography.labelMedium, color = EmeraldMint)
        } else {
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.height(48.dp).testTag(testTag),
            ) {
                Text(buttonLabel, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SwipeTrajectoryPreview(config: AutoPlayConfig, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.background(Color(0xFF0A241E))) {
        val w = size.width
        val h = size.height

        // Pitch goal frame hint
        drawLine(Color(0x66FFFFFF), Offset(w * 0.25f, h * 0.14f), Offset(w * 0.75f, h * 0.14f), strokeWidth = 4f)
        drawLine(Color(0x28FFFFFF), Offset(0f, h * 0.50f), Offset(w, h * 0.50f), strokeWidth = 2f)

        if (config.mode == AutoPlayMode.VISION_HSV_BOT) {
            // Exact Football Legacy 720x1280 2-stage preview:
            // Stage 1: Pull DOWN from control circle (360, 990)
            val startX = w * 0.50f
            val startY = h * config.ballOriginY.coerceIn(0.60f, 0.85f)
            val pullRatio = (config.powerPercent / 85f).coerceIn(0.55f, 1.25f)
            val endX = startX + w * (25f / 720f)
            val endY = (startY + h * (135f / 1280f) * pullRatio).coerceAtMost(h * 0.94f)

            drawLine(
                color = SignalCoral,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawCircle(SignalCoral, radius = 14f, center = Offset(startX, startY))
            drawCircle(Color.White, radius = 5f, center = Offset(startX, startY))
            drawCircle(ElectricCyan, radius = 8f, center = Offset(endX, endY))

            // Stage 2: Giant pixel ball spin swipe at screen center (360, 640)
            if (config.enableSpinSwipe) {
                val cx = w * 0.50f
                val cy = h * 0.50f
                val spinLen = w * (40f / 720f) * (abs(config.curvePercent) / 55f).coerceIn(0.4f, 1.8f) * 2.2f
                drawCircle(Color(0x44FFFFFF), radius = 22f, center = Offset(cx, cy))
                drawLine(
                    color = CyberAmber,
                    start = Offset(cx, cy),
                    end = Offset((cx - spinLen).coerceAtLeast(16f), cy),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round,
                )
                drawCircle(CyberAmber, radius = 7f, center = Offset((cx - spinLen).coerceAtLeast(16f), cy))
            }

            // Orange PLAY MATCH anchor hint (360, 1140)
            drawCircle(Color(0xFFFF8C00), radius = 6f, center = Offset(w * 0.50f, h * (1140f / 1280f)))
            return@Canvas
        }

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

        val path = Path().apply {
            moveTo(sx, sy)
            quadraticTo(ctrlX, ctrlY, ex, ey)
        }
        drawPath(
            path = path,
            color = ElectricCyan,
            style = Stroke(width = 6f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
        )
        // Secondary mirrored corner hint when alternate corners enabled
        if (config.alternateCorners) {
            val mirOffset = abs(config.targetX - 0.5f)
            val mx = if (config.targetX >= 0.5f) (0.5f - mirOffset) * w else (0.5f + mirOffset) * w
            val mex = sx + (mx - sx) * powerScale
            val mCtrlX = (sx + mex) / 2f - curveRatio * pathLen * 0.35f
            val mPath = Path().apply {
                moveTo(sx, sy)
                quadraticTo(mCtrlX, ctrlY, mex, ey)
            }
            drawPath(
                path = mPath,
                color = CyberAmber.copy(alpha = 0.45f),
                style = Stroke(width = 4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f))),
            )
        }

        drawCircle(ElectricCyan, radius = 12f, center = Offset(sx, sy))
        drawCircle(Color.White, radius = 6f, center = Offset(sx, sy))
        drawCircle(CyberAmber, radius = 10f, center = Offset(ex, ey))
    }
}

@Composable
private fun AutoSlider(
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

@Composable
private fun VisionTelemetryCard(metrics: VisionMetrics) {
    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nhận diện HSV thời gian thực", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Surface(color = ElectricCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                    Text(
                        text = metrics.state.code,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Text(
                text = "Trạng thái hiện tại: ${metrics.state.labelVi}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HsvBarRow("Cam PLAY MATCH (>28%)", metrics.orangePlayRatio, Color(0xFFFF8C00))
            HsvBarRow("Tím SIMULATION (>55%)", metrics.purpleSimRatio, Color(0xFFB388FF))
            HsvBarRow("Xanh sân cỏ (>30%)", metrics.greenPitchRatio, EmeraldMint)
            HsvBarRow("Vòng đỏ SÚT (>1.7%)", metrics.redCircleRatio, SignalCoral)
            HsvBarRow("Vòng vàng CHUYỀN (>1.7%)", metrics.yellowCircleRatio, CyberAmber)
            HsvBarRow("Góc trái thoáng (Aim)", metrics.goalLeftGreenRatio, ElectricCyan)
            HsvBarRow("Góc phải thoáng (Aim)", metrics.goalRightGreenRatio, EmeraldMint)
            val e = metrics.entities
            Text(
                text = "Thực thể sân: ${e.detectedSummaryVi} • Cự ly: ${if (e.isLongShotRange) "Sút xa" else "Gần"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (e.anyDetected) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Hướng sút ưu tiên: ${metrics.openGoalSide.labelVi}",
                style = MaterialTheme.typography.labelSmall,
                color = CyberAmber,
            )
        }
    }
}

@Composable
private fun HsvBarRow(label: String, ratio: Float, color: Color) {
    val pct = (ratio * 100f).roundToInt().coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$pct%", style = MaterialTheme.typography.labelSmall, color = color)
        }
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            color = color,
            trackColor = OutlineSubtle.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun LogRow(log: AutoPlayLogEntry) {
    Surface(
        color = SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (log.isGesture) Icons.Filled.TouchApp else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (log.isGesture) EmeraldMint else CyberAmber,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(log.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                Text(log.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(log.timestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DirectSwitchRow(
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
