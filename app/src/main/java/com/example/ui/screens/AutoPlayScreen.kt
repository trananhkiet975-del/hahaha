package com.example.ui.screens

import kotlinx.coroutines.CoroutineScope
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.example.auth.signOutUser
import com.example.auth.onGoogleSignInClicked
import androidx.credentials.CredentialManager
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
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
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayLogEntry
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.GameOverlayService
import com.example.autoplay.VisionMetrics
import com.example.football.PackClub
import com.example.football.TrophyPackRepository
import com.example.ui.components.FieldVisionRadarCard
import com.example.ui.components.LifestyleAndStatUpgradeCard
import com.example.ui.components.MatchAnalyticsCard
import com.example.ui.components.ScenarioAutoAnalyzerCard
import com.example.ui.components.ScreenCalibrationCard
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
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

@OptIn(ExperimentalLayoutApi::class)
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
                        runCatching {
                            context.startActivity(intent)
                        }.onFailure {
                            AutoPlayController.recordLog("Không mở được Cài đặt", "Vui lòng bật Dịch vụ Trợ năng thủ công trong Cài đặt hệ thống", false)
                        }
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

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
        ) {
            // Compact Hub Header + Scrollable Sub-Tabs
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PlayForge • Football Legacy",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = when (activeTab) {
                                AutoPlaySubTab.CONTROL -> "Điều khiển Bot, Radar hợp nhất & chế độ Offline/Đám mây."
                                AutoPlaySubTab.GROWTH -> "Mục tiêu CLB Top 1, lối sống lành mạnh & nâng chỉ số."
                                AutoPlaySubTab.ANALYZER -> "Phân tích nhanh Lợi ích / Rủi ro & Họp báo tối ưu."
                                AutoPlaySubTab.ANALYTICS -> "Thống kê trận, căn chỉnh tỷ lệ máy & nhật ký sống."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        color = (if (runtime.isAutoPlaying) EmeraldMint else ElectricCyan).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsSoccer,
                                contentDescription = null,
                                tint = if (runtime.isAutoPlaying) EmeraldMint else ElectricCyan,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (runtime.isAutoPlaying) "Đang chạy" else "${runtime.actionsExecuted} lượt",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (runtime.isAutoPlaying) EmeraldMint else ElectricCyan,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Crisp sub-tab strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AutoPlaySubTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        FilterChip(
                            selected = selected,
                            onClick = { activeTab = tab },
                            leadingIcon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(tab.labelVi, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan,
                                selectedLeadingIconColor = ElectricCyan,
                            ),
                            modifier = Modifier.testTag("autoplay_subtab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            when (activeTab) {
                AutoPlaySubTab.CONTROL -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                }

                AutoPlaySubTab.ANALYZER -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item { ScenarioAutoAnalyzerCard(runtime = runtime) }
                    }
                }

                AutoPlaySubTab.GROWTH -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            GoalAndTopClubCard(
                                runtime = runtime,
                                topClubs = topClubs,
                            )
                        }
                        item { LifestyleAndStatUpgradeCard(runtime = runtime) }
                    }
                }

                AutoPlaySubTab.ANALYTICS -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Nhật ký tương tác trực tiếp", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                IconButton(
                                    onClick = { AutoPlayController.clearLogs() },
                                    modifier = Modifier.testTag("clear_logs_button"),
                                ) {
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
                    onClick = onToggleOverlay,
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
                    onClick = onToggleAutoPlay,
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
                        onClick = onToggleCalibrator,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(if (runtime.isCalibratorVisible) "Ẩn chấm căn" else "Căn điểm bóng", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSingleStep,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Chạy thử 1 lượt", maxLines = 1)
                    }
                }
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
    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val showSignIn = auth != null && user == null
            if (runtime.isCloudSyncing) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(18.dp))
            } else {
                Icon(
                    imageVector = if (accent == EmeraldMint) Icons.Filled.CloudDone else Icons.Filled.CloudSync,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = runtime.cloudSyncStatus + if (!isOffline && timeLabel.isNotBlank()) " ($timeLabel)" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (isOffline) {
                        "Dùng đầy đủ không cần đăng nhập • tự lưu trên máy"
                    } else {
                        user?.email ?: "Lưu tự động CLB, cúp, chỉ số, vị trí & cấu hình bot"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showSignIn) {
                OutlinedButton(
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
                    enabled = !signingIn,
                    modifier = Modifier.height(48.dp).testTag("google_sign_in_button"),
                ) {
                    Text("Đăng nhập", maxLines = 1)
                }
            } else if (isOffline) {
                Surface(color = EmeraldMint.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                    Text(
                        text = "Lưu máy",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onSyncNow,
                    enabled = !runtime.isCloudSyncing,
                    modifier = Modifier.height(48.dp).testTag("sync_cloud_now_button"),
                ) {
                    Text("Đồng bộ", maxLines = 1)
                }
                TextButton(
                    onClick = { signOutUser(credentialManager, scope) },
                    modifier = Modifier.testTag("sign_out_button"),
                ) {
                    Text("Thoát", maxLines = 1)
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
    if (allCoreReady && hasNotificationPermission) {
        Surface(
            color = EmeraldMint.copy(alpha = 0.1f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EmeraldMint.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(18.dp))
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

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Quyền hệ thống bắt buộc", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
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
                    Text("Mục tiêu Danh hiệu & CLB Top 1", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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
                        modifier = Modifier.height(48.dp),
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
    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, (if (allReady) EmeraldMint else CyberAmber).copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Siêu Tự Động & Dứt Điểm 1-trong-1",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Text(
                        text = "Gộp toàn bộ chế độ tự chơi & 6 kiểu dứt điểm vào 1 bộ duy nhất",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    color = (if (allReady) EmeraldMint else CyberAmber).copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = if (allReady) "ĐÃ GỘP" else "THIẾU MỤC",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allReady) EmeraldMint else CyberAmber,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(50)),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (!allReady) {
                Button(
                    onClick = onActivateAll,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = Color(0xFF042117)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("enable_unified_all_button"),
                ) {
                    Text("Kích hoạt lại trọn bộ 1-trong-1", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SwipeTuningSlidersCard(
    runtime: AutoPlayRuntimeState,
    onOpen3DTactics: () -> Unit,
) {
    val context = LocalContext.current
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
                Text("Tinh chỉnh lực, xoáy & nhịp vuốt", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = onOpen3DTactics) {
                    Text("Mở Lab 3D")
                }
            }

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
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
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
                Text("Nhận diện HSV thời gian thực", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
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
                Text(log.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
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
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = color),
        )
    }
}
