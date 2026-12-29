package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.ComboShotPlan
import com.example.autoplay.FieldEntities
import com.example.autoplay.FieldEntityPresets
import com.example.autoplay.FieldTacticalPlanner
import com.example.autoplay.VisionDemoScenario
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val ALL_SCENARIOS = VisionDemoScenario.entries

@Composable
fun FieldVisionRadarCard(
    runtime: AutoPlayRuntimeState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasLive = runtime.visionMetrics.entities.anyDetected
    var scenarioIndex by remember { mutableIntStateOf(0) }
    var autoCycleEnabled by remember { mutableStateOf(true) }
    var showAdvanced by remember { mutableStateOf(false) }

    val selectedScenario = ALL_SCENARIOS[scenarioIndex % ALL_SCENARIOS.size]

    LaunchedEffect(hasLive, autoCycleEnabled) {
        if (!hasLive && autoCycleEnabled) {
            while (true) {
                delay(3200L)
                scenarioIndex = (scenarioIndex + 1) % ALL_SCENARIOS.size
            }
        }
    }

    val allInOneEnabled = runtime.config.isAllInOneEnabled

    val activeEntities = remember(selectedScenario, runtime.visionMetrics.entities, hasLive) {
        if (hasLive) {
            runtime.visionMetrics.entities
        } else {
            FieldEntityPresets.buildScenario(selectedScenario)
        }
    }

    val comboPlan = remember(activeEntities, runtime.lifeProfile, runtime.config, runtime.matchBalance) {
        FieldTacticalPlanner.planFromEntities(
            entities = activeEntities,
            profile = runtime.lifeProfile,
            config = runtime.config,
            isYellowDribbleSignal = false,
            lastCornerWasRight = null,
            balance = runtime.matchBalance,
        )
    }

    var animatePulse by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        animatePulse = true
    }
    val pulseProgress = if (animatePulse) {
        val pulseTransition = rememberInfiniteTransition(label = "radar_pulse")
        val value by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulse_progress",
        )
        value
    } else {
        0f
    }

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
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
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Radar Hợp Nhất 1-trong-1",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (hasLive) {
                                "Trực tiếp: ${activeEntities.detectedSummaryVi} • ~${comboPlan.distanceMeters}m"
                            } else {
                                "Tự quét: ${selectedScenario.labelVi} • ~${comboPlan.distanceMeters}m"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasLive) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val badgeColor = when {
                    comboPlan.shouldPassInstead -> EmeraldMint
                    comboPlan.shouldDribbleFirst -> ElectricCyan
                    else -> CyberAmber
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = comboPlan.action.shortBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            // Master All-in-One switch
            Surface(
                color = if (allInOneEnabled) EmeraldMint.copy(alpha = 0.10f) else SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (allInOneEnabled) EmeraldMint.copy(alpha = 0.45f) else OutlineSubtle,
                        shape = RoundedCornerShape(12.dp),
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    RadarSwitchRow(
                        title = "Tất cả trong 1 (Tự động hoàn toàn)",
                        subtitle = "Nhận diện • Rê né → Sút theo cự ly • Cân bằng Chuyền/Sút",
                        checked = allInOneEnabled,
                        accent = EmeraldMint,
                        testTag = "switch_all_in_one",
                        onCheckedChange = { enabled ->
                            AutoPlayController.updateConfig(context) { cfg ->
                                cfg.copy(
                                    autoEntityVision = enabled,
                                    autoDribbleLongShotCombo = enabled,
                                    autoDistanceShotStyle = enabled,
                                    balancePassShootEnabled = enabled,
                                    enableSpinSwipe = if (enabled) true else cfg.enableSpinSwipe,
                                )
                            }
                            AutoPlayController.recordLog(
                                if (enabled) "Bật Hợp nhất 1-trong-1" else "Tạm tắt Hợp nhất 1-trong-1",
                                if (enabled) "Gộp nhận diện + rê né + sút theo cự ly + cân bằng chuyền/sút" else "Người dùng tắt nhanh toàn bộ mô-đun tự động",
                                false,
                            )
                        },
                    )
                    TextButton(
                        onClick = { showAdvanced = !showAdvanced },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("toggle_advanced_radar_options"),
                    ) {
                        Text(
                            text = if (showAdvanced) "Ẩn tùy chỉnh chi tiết" else "Tùy chỉnh chi tiết từng mục",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showAdvanced) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    AnimatedVisibility(visible = showAdvanced) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                        ) {
                            RadarSwitchRow(
                                title = "Nhận diện Bóng, Địch, Thủ môn & Gôn",
                                subtitle = "Quét khung hình cục bộ trong RAM để khóa mục tiêu thực tế",
                                checked = runtime.config.autoEntityVision,
                                accent = ElectricCyan,
                                testTag = "switch_entity_vision",
                                onCheckedChange = { v ->
                                    AutoPlayController.updateConfig(context) { it.copy(autoEntityVision = v) }
                                },
                            )
                            RadarSwitchRow(
                                title = "Rê né địch → Sút xa siêu phẩm",
                                subtitle = "Tự rê thoát khi bị hậu vệ chắn, sau đó cứa lòng góc chữ A",
                                checked = runtime.config.autoDribbleLongShotCombo,
                                accent = EmeraldMint,
                                testTag = "switch_dribble_long_shot",
                                onCheckedChange = { v ->
                                    AutoPlayController.updateConfig(context) { it.copy(autoDribbleLongShotCombo = v) }
                                },
                            )
                            RadarSwitchRow(
                                title = "Tự đổi cách sút theo khoảng cách",
                                subtitle = "<11m đặt lòng • 11–17m cứa lòng • 17–24m chữ A • >24m đại bác",
                                checked = runtime.config.autoDistanceShotStyle,
                                accent = CyberAmber,
                                testTag = "switch_distance_shot_style",
                                onCheckedChange = { v ->
                                    AutoPlayController.updateConfig(context) { it.copy(autoDistanceShotStyle = v) }
                                },
                            )
                            RadarSwitchRow(
                                title = "Cân bằng Chuyền / Sút (giữ phòng thay đồ)",
                                subtitle = "Tự chuyển sang chuyền đồng đội khi sút nhiều",
                                checked = runtime.config.balancePassShootEnabled,
                                accent = EmeraldMint,
                                testTag = "switch_balance_pass_shoot",
                                onCheckedChange = { v ->
                                    AutoPlayController.updateConfig(context) { it.copy(balancePassShootEnabled = v) }
                                },
                            )
                        }
                    }
                }
            }

            // Unified Live + Auto-Scan Mode Bar (replaces the 6 separate scrolling chips)
            Surface(
                color = SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (hasLive) EmeraldMint.copy(alpha = 0.55f) else ElectricCyan.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (hasLive) EmeraldMint else ElectricCyan),
                            )
                            Column {
                                Text(
                                    text = if (hasLive) "TRỰC TIẾP • Tự xử lý mọi cự ly" else "TỰ ĐỘNG HỢP NHẤT • Chờ game",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasLive) EmeraldMint else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (hasLive) {
                                        "Đã tự gộp: <11m • 11–17m • 17–24m • >24m • Rê né"
                                    } else {
                                        "Đang mô phỏng ${scenarioIndex + 1}/${ALL_SCENARIOS.size}: ${selectedScenario.labelVi} (chạm radar để đổi)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!hasLive) {
                            IconButton(
                                onClick = { autoCycleEnabled = !autoCycleEnabled },
                                modifier = Modifier.testTag("btn_toggle_auto_cycle"),
                            ) {
                                Icon(
                                    imageVector = if (autoCycleEnabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (autoCycleEnabled) "Tạm dừng chuyển cảnh" else "Tiếp tục chuyển cảnh",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Slim progress indicator uniting all 5 tactical phases
                    val phaseProgress = if (hasLive) 1f else (scenarioIndex + 1).toFloat() / ALL_SCENARIOS.size.toFloat()
                    LinearProgressIndicator(
                        progress = { phaseProgress },
                        color = if (hasLive) EmeraldMint else ElectricCyan,
                        trackColor = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val labels = listOf("<11m", "11–17m", "17–24m", ">24m", "Rê né")
                        labels.forEachIndexed { idx, label ->
                            val isActive = hasLive || idx == scenarioIndex
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    hasLive -> EmeraldMint
                                    idx == scenarioIndex -> ElectricCyan
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Tactical Vision Radar Canvas (tap to preview next integrated phase when waiting for game)
            FieldVisionRadarCanvas(
                entities = activeEntities,
                plan = comboPlan,
                pulse = pulseProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable(enabled = !hasLive) {
                        scenarioIndex = (scenarioIndex + 1) % ALL_SCENARIOS.size
                    }
                    .testTag("radar_unified_canvas"),
            )

            // Locker Room Pass/Shoot Balance Panel
            LockerRoomBalancePanel(
                runtime = runtime,
                onTargetPassChange = { pct ->
                    AutoPlayController.updateConfig(context) { it.copy(passShareTargetPercent = pct) }
                },
                onSimulateShot = {
                    val impact = if (comboPlan.lockerRoomImpact < 0) comboPlan.lockerRoomImpact else -1
                    AutoPlayController.recordMatchShot(lockerImpact = impact)
                },
                onSimulatePass = {
                    AutoPlayController.recordMatchPass(lockerImpact = 3)
                },
                onResetBalance = {
                    AutoPlayController.resetMatchBalance()
                },
            )

            // Legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadarLegendDot(ElectricCyan, "Bóng")
                RadarLegendDot(SignalCoral, "Địch (${activeEntities.opponents.size})")
                RadarLegendDot(CyberAmber, "Thủ môn")
                RadarLegendDot(Color.White, "Gôn")
                RadarLegendDot(EmeraldMint, "Rê/Chuyền")
            }

            // Metrics strip
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadarKpiBox("Độ đẹp", "${comboPlan.spectacleScore}/99", CyberAmber, Modifier.weight(1f))
                RadarKpiBox("xG vào", "${comboPlan.xGPercent}%", EmeraldMint, Modifier.weight(1f))
                RadarKpiBox("Lực", "${comboPlan.powerPercent}%", ElectricCyan, Modifier.weight(1f))
                RadarKpiBox("Xoáy", "${comboPlan.spinPercent}%", SignalCoral, Modifier.weight(1f))
            }

            // Reasoning banner
            val impactColor = when {
                comboPlan.lockerRoomImpact > 0 -> EmeraldMint
                comboPlan.lockerRoomImpact < 0 -> SignalCoral
                else -> ElectricCyan
            }
            val impactLabel = if (comboPlan.lockerRoomImpact > 0) {
                "+${comboPlan.lockerRoomImpact}"
            } else {
                "${comboPlan.lockerRoomImpact}"
            }
            Surface(
                color = SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = comboPlan.action.labelVi,
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                comboPlan.shouldPassInstead -> EmeraldMint
                                comboPlan.shouldDribbleFirst -> ElectricCyan
                                else -> CyberAmber
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            color = impactColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = "${comboPlan.distanceMeters}m • P.thay đồ $impactLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = impactColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = comboPlan.reasonVi,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Apply optimal parameters to bot
            Button(
                onClick = {
                    val targetPower = when {
                        comboPlan.shouldPassInstead -> runtime.config.powerPercent
                        comboPlan.shouldDribbleFirst -> 86
                        else -> comboPlan.powerPercent
                    }
                    val targetSpin = when {
                        comboPlan.shouldPassInstead -> runtime.config.curvePercent
                        comboPlan.shouldDribbleFirst -> 76
                        else -> comboPlan.spinPercent
                    }
                    AutoPlayController.updateConfig(context) { cfg ->
                        cfg.copy(
                            autoEntityVision = true,
                            autoDribbleLongShotCombo = true,
                            autoDistanceShotStyle = true,
                            balancePassShootEnabled = true,
                            enableSpinSwipe = true,
                            powerPercent = targetPower.coerceIn(40, 100),
                            curvePercent = targetSpin.coerceIn(-95, 95),
                        )
                    }
                    AutoPlayController.recordComboPlan(comboPlan)
                    AutoPlayController.recordLog(
                        if (comboPlan.shouldPassInstead) "Áp dụng Chuyền phối hợp" else "Áp dụng Sút theo cự ly",
                        "${comboPlan.action.shortBadge} (~${comboPlan.distanceMeters}m) • Lực $targetPower% • Xoáy $targetSpin%",
                        false,
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (comboPlan.shouldPassInstead) EmeraldMint else ElectricCyan,
                    contentColor = Color(0xFF020617),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("apply_radar_combo_button"),
            ) {
                Icon(Icons.Filled.SportsSoccer, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (allInOneEnabled) {
                        "Đồng bộ Tất cả 1-trong-1 (${comboPlan.action.shortBadge} • ${comboPlan.distanceMeters}m)"
                    } else {
                        "Bật Hợp Nhất 1-trong-1 vào Bot"
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FieldVisionRadarCanvas(
    entities: FieldEntities,
    plan: ComboShotPlan,
    pulse: Float,
    modifier: Modifier = Modifier,
) {
    val turfBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF071D18), Color(0xFF0C3428), Color(0xFF08241C)),
        )
    }
    val corridorDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 8f)) }
    val dribbleDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) }
    val reusableShotPath = remember { Path() }
    val glowStroke = remember { Stroke(width = 11f, cap = StrokeCap.Round) }
    val mainCurveStroke = remember { Stroke(width = 4.5f, cap = StrokeCap.Round) }
    val dribbleCurveStroke = remember { Stroke(width = 5f, cap = StrokeCap.Round) }
    val thinLineStroke = remember { Stroke(width = 2f) }
    val goalFrameStroke = remember { Stroke(width = 4.5f) }
    val reticleStroke = remember { Stroke(width = 2.5f) }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep stadium turf gradient
        drawRect(brush = turfBrush)

        // Mown pitch stripes for crisp spatial depth
        val stripes = 7
        val stripeH = h / stripes
        for (i in 0 until stripes) {
            if (i % 2 == 0) {
                drawRect(
                    color = Color.White.copy(alpha = 0.035f),
                    topLeft = Offset(0f, i * stripeH),
                    size = Size(w, stripeH),
                )
            }
        }

        val goal = entities.goal
        val gk = entities.goalkeeper
        val ball = entities.ball

        // Penalty box & D-arc markings tied to detected goal position
        val goalLeftPx = goal.leftX * w
        val goalRightPx = goal.rightX * w
        val goalTopPx = goal.topY * h
        val goalBotPx = goal.bottomY * h
        val goalCenterPx = goal.centerX * w

        drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, goalBotPx), Offset(w, goalBotPx), strokeWidth = 2f)
        drawRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.14f, goalBotPx),
            size = Size(w * 0.72f, h * 0.28f),
            style = thinLineStroke,
        )
        drawArc(
            color = Color.White.copy(alpha = 0.20f),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(goalCenterPx - w * 0.14f, goalBotPx + h * 0.20f),
            size = Size(w * 0.28f, h * 0.16f),
            style = thinLineStroke,
        )

        // Goal Frame + subtle net grid
        drawRoundRect(
            color = Color.White.copy(alpha = 0.10f),
            topLeft = Offset(goalLeftPx, goalTopPx),
            size = Size(goalRightPx - goalLeftPx, goalBotPx - goalTopPx),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawRect(
            color = if (goal.detected) Color.White else Color.White.copy(alpha = 0.6f),
            topLeft = Offset(goalLeftPx, goalTopPx),
            size = Size(goalRightPx - goalLeftPx, goalBotPx - goalTopPx),
            style = goalFrameStroke,
        )

        // Highlight open corner top-bins reticle
        val openX = plan.followUpShotX * w
        val openY = plan.followUpShotY * h
        drawCircle(
            color = EmeraldMint.copy(alpha = 0.18f + 0.14f * (1f - pulse)),
            radius = 16f + 12f * pulse,
            center = Offset(openX, openY),
        )
        drawCircle(
            color = EmeraldMint,
            radius = 8f,
            center = Offset(openX, openY),
            style = reticleStroke,
        )

        // Subtle direct shooting corridor lines to both corners
        val ballPos = Offset(ball.x * w, ball.y * h)
        val leftCorner = Offset((goal.leftX + goal.width * 0.14f) * w, (goal.topY + goal.height * 0.24f) * h)
        val rightCorner = Offset((goal.rightX - goal.width * 0.14f) * w, (goal.topY + goal.height * 0.24f) * h)
        drawLine(
            color = (if (entities.leftLaneBlocked) SignalCoral else Color.White).copy(alpha = 0.18f),
            start = ballPos,
            end = leftCorner,
            strokeWidth = 2f,
            pathEffect = corridorDash,
        )
        drawLine(
            color = (if (entities.rightLaneBlocked) SignalCoral else Color.White).copy(alpha = 0.18f),
            start = ballPos,
            end = rightCorner,
            strokeWidth = 2f,
            pathEffect = corridorDash,
        )

        // Trajectory plan: Smart Pass Assist OR Dribble escape -> Curling Shot OR Direct Distance-Adaptive Shot
        if (plan.shouldPassInstead) {
            val teammatePos = Offset(plan.targetX * w, plan.targetY * h)
            // Step 1: Crisp Emerald pass arrow to open teammate
            drawLine(
                color = EmeraldMint,
                start = ballPos,
                end = teammatePos,
                strokeWidth = 5.5f,
                cap = StrokeCap.Round,
                pathEffect = dribbleDash,
            )
            drawArrowHead(ballPos, teammatePos, EmeraldMint, size = 15f)
            // Teammate node with glowing assist halo
            drawCircle(EmeraldMint.copy(alpha = 0.25f + 0.15f * (1f - pulse)), radius = 16f + 8f * pulse, center = teammatePos)
            drawCircle(EmeraldMint, radius = 10f, center = teammatePos)
            drawCircle(Color.White, radius = 6f, center = teammatePos, style = thinLineStroke)

            // Step 2: Subtle preview of the unlocked goal chance
            drawLine(
                color = ElectricCyan.copy(alpha = 0.42f),
                start = teammatePos,
                end = Offset(openX, openY),
                strokeWidth = 2.5f,
                pathEffect = corridorDash,
            )
        } else if (plan.shouldDribbleFirst) {
            val pocket = Offset(plan.targetX * w, plan.targetY * h)
            // Step 1: Emerald dashed dribble escape arrow
            drawLine(
                color = EmeraldMint,
                start = ballPos,
                end = pocket,
                strokeWidth = 5f,
                cap = StrokeCap.Round,
                pathEffect = dribbleDash,
            )
            drawArrowHead(ballPos, pocket, EmeraldMint, size = 14f)
            drawCircle(EmeraldMint.copy(alpha = 0.30f), radius = 14f, center = pocket)
            drawCircle(EmeraldMint, radius = 5.5f, center = pocket)

            // Step 2: Curved top-bins long shot from dribble pocket
            reusableShotPath.reset()
            reusableShotPath.moveTo(pocket.x, pocket.y)
            reusableShotPath.quadraticTo(plan.curveControlX * w, plan.curveControlY * h, openX, openY)
            drawPath(
                path = reusableShotPath,
                color = ElectricCyan.copy(alpha = 0.90f),
                style = dribbleCurveStroke,
            )
            drawArrowHead(Offset(plan.curveControlX * w, plan.curveControlY * h), Offset(openX, openY), ElectricCyan, size = 13f)
        } else {
            val ctrl = Offset(plan.curveControlX * w, plan.curveControlY * h)
            reusableShotPath.reset()
            reusableShotPath.moveTo(ballPos.x, ballPos.y)
            reusableShotPath.quadraticTo(ctrl.x, ctrl.y, openX, openY)
            // Outer glow
            drawPath(
                path = reusableShotPath,
                color = ElectricCyan.copy(alpha = 0.25f),
                style = glowStroke,
            )
            // Main crisp curve
            drawPath(
                path = reusableShotPath,
                color = ElectricCyan,
                style = mainCurveStroke,
            )
            drawArrowHead(ctrl, Offset(openX, openY), CyberAmber, size = 14f)
        }

        // Goalkeeper + reach zone
        val gkPos = Offset(gk.x * w, gk.y * h)
        drawCircle(
            color = CyberAmber.copy(alpha = 0.16f),
            radius = 28f,
            center = gkPos,
        )
        drawCircle(
            color = CyberAmber,
            radius = 10f,
            center = gkPos,
        )
        drawCircle(
            color = Color(0xFF0B1425),
            radius = 4f,
            center = gkPos,
        )

        // Detected Opponents / Defenders
        entities.opponents.forEach { opp ->
            val pos = Offset(opp.x * w, opp.y * h)
            val isBlocker = opp.blocksLeftLane || opp.blocksRightLane
            if (isBlocker) {
                drawCircle(
                    color = SignalCoral.copy(alpha = 0.22f),
                    radius = 22f,
                    center = pos,
                )
            }
            drawCircle(
                color = SignalCoral,
                radius = 9.5f,
                center = pos,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = 9.5f,
                center = pos,
                style = thinLineStroke,
            )
        }

        // Detected Ball with live radar pulse ring
        drawCircle(
            color = ElectricCyan.copy(alpha = 0.45f * (1f - pulse)),
            radius = 12f + 18f * pulse,
            center = ballPos,
            style = reticleStroke,
        )
        drawCircle(color = ElectricCyan, radius = 9.5f, center = ballPos)
        drawCircle(color = Color.White, radius = 5.5f, center = ballPos)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArrowHead(
    from: Offset,
    to: Offset,
    color: Color,
    size: Float,
) {
    val angle = atan2(to.y - from.y, to.x - from.x)
    val wingAngle = (26.0 * PI / 180.0).toFloat()
    val p1 = Offset(
        to.x - size * cos(angle - wingAngle),
        to.y - size * sin(angle - wingAngle),
    )
    val p2 = Offset(
        to.x - size * cos(angle + wingAngle),
        to.y - size * sin(angle + wingAngle),
    )
    drawLine(color = color, start = to, end = p1, strokeWidth = 4f, cap = StrokeCap.Round)
    drawLine(color = color, start = to, end = p2, strokeWidth = 4f, cap = StrokeCap.Round)
}

@Composable
private fun RadarLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun RadarKpiBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun RadarSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    testTag: String,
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
            colors = SwitchDefaults.colors(checkedTrackColor = accent),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun LockerRoomBalancePanel(
    runtime: AutoPlayRuntimeState,
    onTargetPassChange: (Int) -> Unit,
    onSimulateShot: () -> Unit,
    onSimulatePass: () -> Unit,
    onResetBalance: () -> Unit,
) {
    val bal = runtime.matchBalance
    val statusColor = if (bal.needsPassToProtectLockerRoom) SignalCoral else EmeraldMint
    val passWeight = bal.passPercent.coerceIn(8, 92).toFloat()
    val shootWeight = (100f - passWeight).coerceAtLeast(8f)

    Surface(
        color = SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle, RoundedCornerShape(12.dp)),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Cân bằng phòng thay đồ",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = bal.lockerRoomStatusVi,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Dual ratio bar: Pass (Emerald) vs Shoot (Cyan)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50)),
            ) {
                Box(modifier = Modifier.weight(passWeight).height(10.dp).background(EmeraldMint))
                Box(modifier = Modifier.weight(shootWeight).height(10.dp).background(ElectricCyan))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Chuyền ${bal.passPercent}% (${bal.passesMade})",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldMint,
                )
                Text(
                    text = "Sút liền: ${bal.consecutiveShots} • Đồng đội ${runtime.lifeProfile.teammateBond}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Sút ${bal.shootPercent}% (${bal.shotsTaken})",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Mục tiêu chuyền tối ưu",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${runtime.config.passShareTargetPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMint,
                    )
                }
                Slider(
                    value = runtime.config.passShareTargetPercent.toFloat(),
                    onValueChange = { onTargetPassChange(it.roundToInt().coerceIn(15, 60)) },
                    valueRange = 15f..60f,
                    colors = SliderDefaults.colors(
                        thumbColor = EmeraldMint,
                        activeTrackColor = EmeraldMint,
                    ),
                    modifier = Modifier.testTag("slider_pass_share_target"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSimulateShot,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_sim_shot"),
                ) {
                    Text("+1 Sút", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onSimulatePass,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_sim_pass"),
                ) {
                    Text("+1 Chuyền", color = EmeraldMint, maxLines = 1)
                }
                TextButton(
                    onClick = onResetBalance,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_reset_balance"),
                ) {
                    Text("Đặt lại", maxLines = 1)
                }
            }
        }
    }
}

