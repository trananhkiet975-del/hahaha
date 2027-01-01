package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayLogEntry
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.GameOverlayService
import com.example.autoplay.VisionMetrics
import com.example.football.PackClub
import com.example.football.TrophyPackRepository
import com.example.ui.components.FieldVisionRadarCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientButton
import com.example.ui.components.LifestyleAndStatUpgradeCard
import com.example.ui.components.MatchAnalyticsCard
import com.example.ui.components.PillBadge
import com.example.ui.components.PitchLines
import com.example.ui.components.PlayForgeBackdrop
import com.example.ui.components.PlayForgeHeroShape
import com.example.ui.components.PulseDot
import com.example.ui.components.ScenarioAutoAnalyzerCard
import com.example.ui.components.ScreenCalibrationCard
import com.example.ui.components.SectionTitle
import com.example.ui.components.TonalButton
import com.example.ui.theme.AmberEmber
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OnAmber
import com.example.ui.theme.OnCyan
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHighest
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class AutoPlaySubTab(val labelVi: String, val icon: ImageVector) {
    CONTROL("Điều khiển", Icons.Filled.AutoMode),
    GROWTH("Phát triển", Icons.Filled.TrendingUp),
    ANALYZER("Lợi / Hại", Icons.Filled.FactCheck),
    ANALYTICS("Thống kê", Icons.Filled.Analytics),
}

@Composable
fun AutoPlayScreen(
    onOpenCoach: () -> Unit = {},
    onSyncCloudNow: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val runtime by AutoPlayController.state.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(AutoPlaySubTab.CONTROL) }
    val authScope = rememberCoroutineScope()

    BackHandler(enabled = activeTab != AutoPlaySubTab.CONTROL) {
        activeTab = AutoPlaySubTab.CONTROL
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
            containerColor = SurfaceElevated,
            title = {
                Text(
                    text = "Kích hoạt Dịch vụ Trợ năng",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = "PlayForge sử dụng Android AccessibilityService để:\n" +
                        "• Chụp khung hình cục bộ trong RAM (Android 11+) nhằm phân tích vùng màu HSV và nhận diện Bóng, Đối thủ, Thủ môn, Gôn trên sân Football Legacy để tự rê bóng và sút xa.\n" +
                        "• Thực hiện cử chỉ vuốt kéo lực ngược, vuốt xoáy quả bóng ở giữa màn hình và chạm qua thông báo thay bạn.\n\n" +
                        "Ứng dụng không gửi ảnh chụp màn hình lên máy chủ, bỏ qua các nút mua sắm/xóa dữ liệu/giải nghệ và chỉ chạy khi bạn bấm Bắt đầu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching {
                            context.startActivity(intent)
                        }.onFailure {
                            AutoPlayController.recordLog("Không mở được Cài đặt", "Vui lòng bật Dịch vụ Trợ năng thủ công trong Cài đặt hệ thống", false)
                        }
                    },
                    modifier = Modifier.testTag("confirm_accessibility_settings"),
                ) {
                    Text("Mở Cài đặt Trợ năng", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text("Để sau", color = TextSecondary)
                }
            },
        )
    }

    val allCoreReady = hasOverlayPermission && (hasAccessibilityPermission || runtime.isAccessibilityConnected)
    val statusAccent = when {
        runtime.isAutoPlaying -> EmeraldMint
        allCoreReady -> ElectricCyan
        else -> CyberAmber
    }

    fun toggleOverlayOrRequestPermission() {
        if (runtime.isOverlayRunning) {
            GameOverlayService.stop(context)
        } else if (!hasOverlayPermission) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            runCatching {
                context.startActivity(intent)
            }.onFailure {
                AutoPlayController.recordLog("Không mở được Cài đặt", "Vui lòng cấp quyền Cửa sổ nổi thủ công trong Cài đặt ứng dụng", false)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            GameOverlayService.start(context)
        }
    }

    PlayForgeBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .align(Alignment.TopCenter),
        ) {
            // Brand header + live status
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Brush.linearGradient(listOf(ElectricCyan, EmeraldMint))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsSoccer,
                            contentDescription = null,
                            tint = OnCyan,
                            modifier = Modifier.size(27.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PLAYFORGE",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                        )
                        Text(
                            text = "Football Legacy Auto Coach",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        color = statusAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.38f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PulseDot(color = statusAccent, animated = runtime.isAutoPlaying)
                            Text(
                                text = if (runtime.isAutoPlaying) "LIVE" else "${runtime.actionsExecuted} lượt",
                                style = MaterialTheme.typography.labelSmall,
                                color = statusAccent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Text(
                    text = when (activeTab) {
                        AutoPlaySubTab.CONTROL -> "Điều khiển Bot, Radar hợp nhất & chế độ Offline/Đám mây."
                        AutoPlaySubTab.GROWTH -> "Mục tiêu CLB Top 1, lối sống lành mạnh & nâng chỉ số."
                        AutoPlaySubTab.ANALYZER -> "Phân tích nhanh Lợi ích / Rủi ro & Họp báo tối ưu."
                        AutoPlaySubTab.ANALYTICS -> "Thống kê trận, căn chỉnh tỷ lệ máy & nhật ký sống."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )

                // Segmented sub-tab bar — all four sections visible at once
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
                        AutoPlaySubTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val tabBg by animateColorAsState(
                                targetValue = if (selected) ElectricCyan.copy(alpha = 0.16f) else Color.Transparent,
                                animationSpec = tween(200),
                                label = "subTabBg",
                            )
                            val tabFg by animateColorAsState(
                                targetValue = if (selected) ElectricCyan else TextSecondary,
                                animationSpec = tween(200),
                                label = "subTabFg",
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tabBg)
                                    .then(
                                        if (selected) {
                                            Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(role = Role.Tab) { activeTab = tab }
                                    .padding(vertical = 8.dp, horizontal = 2.dp)
                                    .testTag("autoplay_subtab_${tab.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = tabFg,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = tab.labelVi,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tabFg,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Crossfade(
                targetState = activeTab,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "autoplayTabContent",
            ) { tab ->
                when (tab) {
                    AutoPlaySubTab.CONTROL -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item {
                            BotStatusHeroCard(
                                runtime = runtime,
                                allCoreReady = allCoreReady,
                                onToggleOverlay = { toggleOverlayOrRequestPermission() },
                                onToggleAutoPlay = {
                                    if (!runtime.isAccessibilityConnected) {
                                        showAccessibilityDisclosure = true
                                    } else {
                                        AutoPlayController.toggleAutoPlaying()
                                    }
                                },
                                onToggleCalibrator = {
                                    AutoPlayController.setCalibratorVisible(!runtime.isCalibratorVisible)
                                },
                                onSingleStep = { AutoPlayController.triggerSingleActionNow() },
                            )
                        }

                        item {
                            CloudSyncStatusBar(
                                runtime = runtime,
                                scope = authScope,
                                onSyncNow = onSyncCloudNow,
                            )
                        }

                        item {
                            PermissionsCard(
                                allCoreReady = allCoreReady,
                                hasOverlayPermission = hasOverlayPermission,
                                hasAccessibilityPermission = hasAccessibilityPermission || runtime.isAccessibilityConnected,
                                hasNotificationPermission = hasNotificationPermission,
                                onRequestOverlay = {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        AutoPlayController.recordLog("Không mở được Cài đặt", "Vui lòng cấp quyền Cửa sổ nổi thủ công", false)
                                    }
                                },
                                onRequestAccessibility = { showAccessibilityDisclosure = true },
                                onRequestNotifications = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            )
                        }

                        item {
                            FieldVisionRadarCard(runtime = runtime)
                        }

                        item {
                            UnifiedAutoModeCard(
                                runtime = runtime,
                                onActivateAll = { AutoPlayController.enableUnifiedAllInOne(context) },
                            )
                        }
                    }

                    AutoPlaySubTab.GROWTH -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item {
                            GoalAndTopClubCard(
                                runtime = runtime,
                                topClubs = topClubs,
                            )
                        }
                        item { LifestyleAndStatUpgradeCard(runtime = runtime) }
                    }

                    AutoPlaySubTab.ANALYZER -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item { ScenarioAutoAnalyzerCard(runtime = runtime) }
                    }

                    AutoPlaySubTab.ANALYTICS -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item { MatchAnalyticsCard(runtime = runtime) }

                        item {
                            ScreenCalibrationCard(
                                runtime = runtime,
                                onToggleOverlayCalibrator = {
                                    if (!runtime.isOverlayRunning) {
                                        toggleOverlayOrRequestPermission()
                                        if (hasOverlayPermission) {
                                            AutoPlayController.setCalibratorVisible(true)
                                        }
                                    } else {
                                        AutoPlayController.setCalibratorVisible(!runtime.isCalibratorVisible)
                                    }
                                },
                            )
                        }

                        item {
                            SwipeTuningSlidersCard(
                                runtime = runtime,
                                onOpen3DTactics = onOpenCoach,
                            )
                        }

                        item { VisionTelemetryCard(metrics = runtime.visionMetrics) }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SectionTitle(
                                    icon = Icons.Filled.TouchApp,
                                    eyebrow = "NHẬT KÝ",
                                    title = "Tương tác trực tiếp",
                                    accent = EmeraldMint,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { AutoPlayController.clearLogs() },
                                    modifier = Modifier.testTag("clear_logs_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteSweep,
                                        contentDescription = "Xóa nhật ký",
                                        tint = TextSecondary,
                                    )
                                }
                            }
                        }

                        if (runtime.logs.isEmpty()) {
                            item {
                                GlassCard(
                                    accent = EmeraldMint,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(EmeraldMint.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.TouchApp,
                                                contentDescription = null,
                                                tint = EmeraldMint,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Chưa có thao tác nào",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "Bật nút nổi, chuyển sang Football Legacy và nhấn Bắt đầu.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            items(runtime.logs) { log -> LogRow(log) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotStatusHeroCard(
    runtime: AutoPlayRuntimeState,
    allCoreReady: Boolean,
    onToggleOverlay: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onToggleCalibrator: () -> Unit,
    onSingleStep: () -> Unit,
) {
    val accent = when {
        runtime.isAutoPlaying -> EmeraldMint
        allCoreReady -> ElectricCyan
        else -> CyberAmber
    }
    val shape = PlayForgeHeroShape
    val statusEyebrow = when {
        runtime.isAutoPlaying -> "BOT ĐANG CHIẾN"
        allCoreReady -> "HỆ THỐNG SẴN SÀNG"
        else -> "THIẾU QUYỀN HỆ THỐNG"
    }
    val statusTitle = when {
        runtime.isAutoPlaying -> "Đang tự động chơi"
        allCoreReady -> "Sẵn sàng tự chơi"
        else -> "Cần cấp quyền để bắt đầu"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.24f), Color(0xFF14203A), SurfaceSlate),
                ),
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.85f),
                        accent.copy(alpha = 0.18f),
                        OutlineSubtle.copy(alpha = 0.35f),
                    ),
                ),
                shape,
            ),
    ) {
        PitchLines(modifier = Modifier.matchParentSize(), tint = accent, alpha = 0.10f)
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoMode,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = statusEyebrow,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                    )
                    Text(
                        text = "${runtime.lastActionLabel} • ${runtime.actionsExecuted} lượt",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            GradientButton(
                text = if (runtime.isAutoPlaying) "Tạm dừng tự chơi" else "Bắt đầu tự chơi",
                icon = if (runtime.isAutoPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                onClick = onToggleAutoPlay,
                colors = if (runtime.isAutoPlaying) {
                    listOf(CyberAmber, AmberEmber)
                } else {
                    listOf(ElectricCyan, EmeraldMint)
                },
                contentColor = if (runtime.isAutoPlaying) OnAmber else OnCyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle_autoplay_button"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TonalButton(
                    text = if (runtime.isOverlayRunning) "Tắt nút nổi" else "Bật nút nổi",
                    icon = Icons.Filled.Layers,
                    accent = if (runtime.isOverlayRunning) SignalCoral else ElectricCyan,
                    onClick = onToggleOverlay,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("toggle_overlay_button"),
                )
                if (runtime.isOverlayRunning) {
                    TonalButton(
                        text = if (runtime.isCalibratorVisible) "Ẩn chấm căn" else "Căn điểm bóng",
                        icon = Icons.Filled.TouchApp,
                        accent = EmeraldMint,
                        onClick = onToggleCalibrator,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (runtime.isOverlayRunning) {
                TonalButton(
                    text = "Chạy thử 1 lượt",
                    icon = Icons.Filled.PlayArrow,
                    accent = CyberAmber,
                    onClick = onSingleStep,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CloudSyncStatusBar(
    runtime: AutoPlayRuntimeState,
    scope: CoroutineScope,
    onSyncNow: () -> Unit,
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { runCatching { Firebase.auth }.getOrNull() }
    // MainActivity dựng lại cây giao diện theo uid nên đọc trực tiếp là đủ.
    val user = auth?.currentUser
    var signingIn by remember { mutableStateOf(false) }
    val timeLabel = remember(runtime.lastCloudSyncMs) {
        if (runtime.lastCloudSyncMs <= 0L) ""
        else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(runtime.lastCloudSyncMs))
    }
    val isOffline = runtime.cloudSyncStatus.contains("Offline", ignoreCase = true)
    val accent = when {
        runtime.isCloudSyncing -> ElectricCyan
        isOffline -> EmeraldMint
        runtime.cloudSyncStatus.contains("Đã đồng bộ") -> EmeraldMint
        runtime.cloudSyncStatus.contains("Lỗi") || runtime.cloudSyncStatus.contains("thất bại") -> SignalCoral
        else -> CyberAmber
    }
    GlassCard(
        accent = accent,
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val showSignIn = auth != null && user == null
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (runtime.isCloudSyncing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = accent,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (accent == EmeraldMint) Icons.Filled.CloudDone else Icons.Filled.CloudSync,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = runtime.cloudSyncStatus + if (!isOffline && timeLabel.isNotBlank()) " ($timeLabel)" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isOffline) {
                        "Dùng đầy đủ không cần đăng nhập • tự lưu trên máy"
                    } else {
                        user?.email ?: "Lưu tự động CLB, cúp, chỉ số, vị trí & cấu hình bot"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showSignIn) {
                TonalButton(
                    text = "Đăng nhập",
                    onClick = {
                        signingIn = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = { signingIn = false },
                            onAuthError = { message ->
                                signingIn = false
                                AutoPlayController.recordLog("Đăng nhập thất bại", message, false)
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            },
                            scope = scope,
                            onAuthCancelled = { signingIn = false },
                        )
                    },
                    accent = ElectricCyan,
                    enabled = !signingIn,
                    height = 44.dp,
                    modifier = Modifier.testTag("google_sign_in_button"),
                )
            } else if (isOffline) {
                PillBadge(text = "Lưu máy", color = EmeraldMint)
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TonalButton(
                        text = "Đồng bộ",
                        onClick = onSyncNow,
                        accent = ElectricCyan,
                        enabled = !runtime.isCloudSyncing,
                        height = 44.dp,
                        modifier = Modifier.testTag("sync_cloud_now_button"),
                    )
                    TextButton(
                        onClick = { signOutUser(credentialManager, scope) },
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Text("Thoát", color = TextSecondary, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsCard(
    allCoreReady: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestNotifications: () -> Unit,
) {
    val notificationsRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (allCoreReady && (!notificationsRequired || hasNotificationPermission)) {
        GlassCard(
            accent = EmeraldMint,
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = EmeraldMint,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Đã cấp đủ quyền Cửa sổ nổi, Trợ năng & Thông báo",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldMint,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        return
    }

    val required = if (notificationsRequired) 3 else 2
    val grantedCount = listOf(hasOverlayPermission, hasAccessibilityPermission).count { it } +
        if (notificationsRequired && hasNotificationPermission) 1 else 0
    val progressColor = if (grantedCount >= required) EmeraldMint else CyberAmber

    GlassCard(accent = CyberAmber) {
        SectionTitle(
            icon = Icons.Filled.AccessibilityNew,
            eyebrow = "THIẾT LẬP",
            title = "Quyền hệ thống",
            subtitle = "Cần đủ quyền để bot điều khiển game an toàn",
            accent = CyberAmber,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Tiến độ cấp quyền",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Text(
                    text = "$grantedCount/$required",
                    style = MaterialTheme.typography.labelMedium,
                    color = progressColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            LinearProgressIndicator(
                progress = { grantedCount.toFloat() / required.toFloat() },
                color = progressColor,
                trackColor = OutlineSubtle.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
            )
        }
        PermissionRow(
            icon = Icons.Filled.Layers,
            title = "Cửa sổ nổi (SYSTEM_ALERT_WINDOW)",
            subtitle = "Hiển thị bảng điều khiển nhỏ đè trên Football Legacy",
            granted = hasOverlayPermission,
            buttonLabel = "Cấp quyền",
            testTag = "grant_overlay_button",
            onClick = onRequestOverlay,
        )
        PermissionRow(
            icon = Icons.Filled.AccessibilityNew,
            title = "Dịch vụ Trợ năng (Tự vuốt & chạm)",
            subtitle = "Cho phép app gửi cử chỉ vuốt cong & chạm nút tiếp theo",
            granted = hasAccessibilityPermission,
            buttonLabel = "Bật ngay",
            testTag = "grant_accessibility_button",
            onClick = onRequestAccessibility,
        )
        if (notificationsRequired) {
            PermissionRow(
                icon = Icons.Filled.NotificationsActive,
                title = "Thông báo điều khiển",
                subtitle = "Nút dừng khẩn cấp ngay trên thanh thông báo",
                granted = hasNotificationPermission,
                buttonLabel = "Cho phép",
                testTag = "grant_notification_button",
                onClick = onRequestNotifications,
            )
        }
    }
}

@Composable
private fun GoalAndTopClubCard(
    runtime: AutoPlayRuntimeState,
    topClubs: List<PackClub>,
) {
    val context = LocalContext.current
    val top1Club = topClubs.firstOrNull()
    val currentIdx = topClubs.indexOfFirst { it.name == runtime.config.targetClubName }
    val currentClub = topClubs.getOrNull(currentIdx)
    val rankLabel = if (currentIdx >= 0) "#${currentIdx + 1} " else ""

    GlassCard(accent = CyberAmber) {
        SectionTitle(
            icon = Icons.Filled.EmojiEvents,
            eyebrow = "MỤC TIÊU SỰ NGHIỆP",
            title = "Danh hiệu & CLB Top 1",
            subtitle = "CLB mục tiêu: $rankLabel${runtime.config.targetClubName}" + (currentClub?.let { " (OVR ${it.avgTop11})" } ?: ""),
            accent = CyberAmber,
            trailing = {
                if (top1Club != null && runtime.config.targetClubName != top1Club.name) {
                    TonalButton(
                        text = "Chọn #1",
                        onClick = {
                            TrophyPackRepository.setTargetClubId(context, top1Club.id)
                            AutoPlayController.updateConfig(context) {
                                it.copy(targetClubName = top1Club.name, prioritizeTop1Club = true)
                            }
                        },
                        accent = CyberAmber,
                        height = 44.dp,
                    )
                } else {
                    PillBadge(text = "TOP 1", color = CyberAmber)
                }
            },
        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedAutoModeCard(
    runtime: AutoPlayRuntimeState,
    onActivateAll: () -> Unit,
) {
    val allReady = runtime.config.isAllInOneEnabled &&
        runtime.config.autoOffPitchLife &&
        runtime.config.autoFastForwardSim &&
        runtime.config.enableSpinSwipe
    val readyColor = if (allReady) EmeraldMint else CyberAmber
    GlassCard(accent = readyColor) {
        SectionTitle(
            icon = Icons.Filled.AutoAwesome,
            eyebrow = "CHẾ ĐỘ GỘP",
            title = "Siêu Tự Động 1-trong-1",
            subtitle = "Gộp toàn bộ chế độ tự chơi & 6 kiểu dứt điểm vào 1 bộ duy nhất",
            accent = readyColor,
            trailing = {
                PillBadge(
                    text = if (allReady) "ĐÃ GỘP" else "THIẾU MỤC",
                    color = readyColor,
                )
            },
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val badges = listOf(
                "HSV + Thực thể sân",
                "Sút <11m / 11–17m / 17–24m / >24m",
                "Penalty • Sút phạt • Vô lê",
                "Rê né → Sút xa",
                "Cân bằng Chuyền / Sút",
                "Họp báo tối ưu nhất",
                "Tự qua menu & tăng tốc mô phỏng",
            )
            badges.forEach { badge ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceElevated)
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                }
            }
        }

        if (!allReady) {
            GradientButton(
                text = "Kích hoạt lại trọn bộ 1-trong-1",
                onClick = onActivateAll,
                colors = listOf(EmeraldMint, ElectricCyan),
                contentColor = OnCyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("enable_unified_all_button"),
            )
        }
    }
}

@Composable
private fun SwipeTuningSlidersCard(
    runtime: AutoPlayRuntimeState,
    onOpen3DTactics: () -> Unit,
) {
    val context = LocalContext.current
    GlassCard(accent = ElectricCyan) {
        SectionTitle(
            icon = Icons.Filled.Tune,
            eyebrow = "TINH CHỈNH",
            title = "Lực, xoáy & nhịp vuốt",
            accent = ElectricCyan,
            trailing = {
                TonalButton(
                    text = "Lab 3D",
                    onClick = onOpen3DTactics,
                    accent = ElectricCyan,
                    height = 44.dp,
                )
            },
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
            valueText = String.format(Locale.getDefault(), "%.1f giây", runtime.config.intervalMs / 1000f),
            value = runtime.config.intervalMs.toFloat(),
            range = 800f..5000f,
            onChange = { v -> AutoPlayController.updateConfig(context) { it.copy(intervalMs = v.toLong()) } },
        )
        AutoSlider(
            label = "Độ lệch chạm ngẫu nhiên (Jitter chống lặp)",
            valueText = "±${runtime.config.jitterPxRef} px",
            value = runtime.config.jitterPxRef.toFloat(),
            range = 0f..24f,
            onChange = { v -> AutoPlayController.updateConfig(context) { it.copy(jitterPxRef = v.roundToInt()) } },
        )
        DirectSwitchRow(
            title = "Vuốt xoáy bóng giữa màn hình (Bước 2)",
            subtitle = "Sau khi kéo lực vòng đỏ 0.6s, tự vuốt ngang quả bóng tạo cứa lòng",
            checked = runtime.config.enableSpinSwipe,
            color = CyberAmber,
            onCheckedChange = { checked -> AutoPlayController.updateConfig(context) { it.copy(enableSpinSwipe = checked) } },
        )
        DirectSwitchRow(
            title = "Tự đổi góc sút Trái / Phải",
            subtitle = "Khó bị thủ môn bắt bài khi sút phạt/penalty",
            checked = runtime.config.alternateCorners,
            color = ElectricCyan,
            onCheckedChange = { checked -> AutoPlayController.updateConfig(context) { it.copy(alternateCorners = checked) } },
        )
        DirectSwitchRow(
            title = "Ưu tiên nghỉ khi thể lực thấp",
            subtitle = "Tự tìm nút Nghỉ / Hồi phục khi thấy mức < 35%",
            checked = runtime.config.autoRestOnLowEnergyHint,
            color = EmeraldMint,
            onCheckedChange = { checked -> AutoPlayController.updateConfig(context) { it.copy(autoRestOnLowEnergyHint = checked) } },
        )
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
    val shape = RoundedCornerShape(14.dp)
    val accent = if (granted) EmeraldMint else CyberAmber
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SurfaceElevated.copy(alpha = 0.85f))
            .border(1.dp, accent.copy(alpha = if (granted) 0.35f else 0.22f), shape)
            .then(
                if (!granted) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        if (granted) {
            PillBadge(text = "Đã bật", color = EmeraldMint)
        } else {
            TonalButton(
                text = buttonLabel,
                onClick = onClick,
                accent = CyberAmber,
                height = 48.dp,
                modifier = Modifier.testTag(testTag),
            )
        }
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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
            )
            PillBadge(text = valueText, color = ElectricCyan)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
                inactiveTrackColor = OutlineSubtle.copy(alpha = 0.55f),
            ),
        )
    }
}

@Composable
private fun VisionTelemetryCard(metrics: VisionMetrics) {
    GlassCard(accent = ElectricCyan) {
        SectionTitle(
            icon = Icons.Filled.Analytics,
            eyebrow = "THỊ GIÁC MÁY TÍNH",
            title = "Nhận diện HSV thời gian thực",
            accent = ElectricCyan,
            trailing = {
                PillBadge(text = metrics.state.code, color = ElectricCyan)
            },
        )
        Text(
            text = "Trạng thái hiện tại: ${metrics.state.labelVi}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        HsvBarRow("Cam PLAY MATCH (>28%)", metrics.orangePlayRatio, Color(0xFFFF8C00))
        HsvBarRow("Tím SIMULATION (>55%)", metrics.purpleSimRatio, Color(0xFFB388FF))
        HsvBarRow("Xanh sân cỏ (>30%)", metrics.greenPitchRatio, EmeraldMint)
        HsvBarRow("Vòng đỏ SÚT (>1.7%)", metrics.redCircleRatio, SignalCoral)
        HsvBarRow("Vòng vàng CHUYỀN (>1.7%)", metrics.yellowCircleRatio, CyberAmber)
        HsvBarRow("Góc trái thoáng (Aim)", metrics.goalLeftGreenRatio, ElectricCyan)
        HsvBarRow("Góc phải thoáng (Aim)", metrics.goalRightGreenRatio, EmeraldMint)
        val e = metrics.entities
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceElevated.copy(alpha = 0.7f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "Thực thể sân: ${e.detectedSummaryVi} • Cự ly: ${if (e.isLongShotRange) "Sút xa" else "Gần"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (e.anyDetected) EmeraldMint else TextSecondary,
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
    val animated by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f),
        animationSpec = tween(350),
        label = "hsvBar",
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("$pct%", style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { animated },
            color = color,
            trackColor = OutlineSubtle.copy(alpha = 0.35f),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun LogRow(log: AutoPlayLogEntry) {
    val accent = if (log.isGesture) EmeraldMint else CyberAmber
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SurfaceElevated.copy(alpha = 0.85f))
            .border(1.dp, OutlineSubtle.copy(alpha = 0.4f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (log.isGesture) Icons.Filled.TouchApp else Icons.Filled.Warning,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = log.label,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = log.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Text(
            text = log.timestamp,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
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
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceElevated.copy(alpha = 0.6f))
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnCyan,
                checkedTrackColor = color,
                checkedBorderColor = color,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceHighest,
                uncheckedBorderColor = OutlineSubtle,
            ),
        )
    }
}
