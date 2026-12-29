package com.example.autoplay

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import com.example.football.MatchSituationType
import com.example.football.ShotSolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AutoPlayMode(val labelVi: String, val descriptionVi: String) {
    VISION_HSV_BOT(
        "Bot Football Legacy (HSV)",
        "Tự chụp màn hình phân tích màu HSV: tự bấm PLAY MATCH, sút vòng đỏ + vuốt xoáy bóng giữa màn hình, rê/chuyền vòng vàng & qua thông báo",
    ),
    SMART_FULL(
        "Toàn phần (Node + Vuốt)",
        "Tự chạm nút tiếp tục/qua menu theo chữ và tự vuốt sút/rê theo kịch bản",
    ),
    SWIPE_ONLY(
        "Chỉ vuốt tình huống",
        "Liên tục thực hiện thao tác vuốt lực/góc/xoáy theo nhịp đã đặt",
    ),
    MENU_ONLY(
        "Chỉ chạm qua menu",
        "Chỉ tự bấm các nút Tiếp tục / Chơi / Xác nhận / Bỏ qua",
    ),
}

data class AutoPlayLogEntry(
    val timestamp: String,
    val label: String,
    val detail: String,
    val isGesture: Boolean,
)

data class AutoPlayConfig(
    val mode: AutoPlayMode = AutoPlayMode.VISION_HSV_BOT,
    val situation: MatchSituationType = MatchSituationType.AUTO_MIXED,
    val powerPercent: Int = 85,         // 40..100 (~135px pullback at 720x1280 for 85%)
    val curvePercent: Int = 55,         // -95..+95 (~40px spin swipe on giant ball center)
    val intervalMs: Long = 1100L,       // 600..5000 (vision scan rhythm)
    val ballOriginX: Float = 0.50f,     // normalized 360/720 control circle X
    val ballOriginY: Float = 0.773f,    // normalized 990/1280 control circle Y
    val targetX: Float = 0.535f,        // normalized offset aim
    val targetY: Float = 0.50f,         // normalized 640/1280 giant ball spin Y
    val alternateCorners: Boolean = true,
    val autoRestOnLowEnergyHint: Boolean = true,
    val jitterPxRef: Int = 10,          // random +/- jitter in 720x1280 reference pixels
    val enableSpinSwipe: Boolean = true, // 2-stage ball spin swipe after shoot pullback
    val autoOffPitchLife: Boolean = true, // fast rule-based off-pitch selection (no AI thinking delay)
    val autoFastForwardSim: Boolean = true, // tap sim speed button on purple SIMULATION screen
    val allowLuxurySpend: Boolean = false, // protect player money & coach trust by default
    val trophyHunterEnabled: Boolean = true, // prioritize 100% club, national & individual trophies
    val prioritizeTop1Club: Boolean = true, // always prioritize rank #1 (Top 1 OVR) club
    val targetClubName: String = "Real Madrid",
    val autoEntityVision: Boolean = true, // detect Ball, Opponents, Goalkeeper, and Goal
    val autoDribbleLongShotCombo: Boolean = true, // dribble past blockers before unleashing long shots
    val healthyLifestyleOnly: Boolean = true, // enforce healthy lifestyle & block harmful habits
    val autoStatUpgradeEnabled: Boolean = true, // automatically prioritize stat upgrades & matching drills
    val statUpgradeMode: StatUpgradeMode = StatUpgradeMode.BY_POSITION,
    val customStatPriorityOrder: List<PlayerStatAttribute> = StatBuildPreset.LONG_SHOT_SNIPER.order,
    val autoDistanceShotStyle: Boolean = true, // adapt shot style, power & spin to distance
    val balancePassShootEnabled: Boolean = true, // balance passes & shots to keep locker room happy
    val passShareTargetPercent: Int = 38, // ideal pass ratio (15..60%)
) {
    val isAllInOneEnabled: Boolean
        get() = autoEntityVision && autoDribbleLongShotCombo && autoDistanceShotStyle && balancePassShootEnabled
}

data class AutoPlayRuntimeState(
    val config: AutoPlayConfig = AutoPlayConfig(),
    val isAccessibilityConnected: Boolean = false,
    val isOverlayRunning: Boolean = false,
    val isAutoPlaying: Boolean = false,
    val isCalibratorVisible: Boolean = false,
    val actionsExecuted: Int = 0,
    val foregroundPackage: String = "",
    val lastActionLabel: String = "Sẵn sàng",
    val lastGestureSummary: String = "Chưa thực hiện thao tác nào",
    val visionMetrics: VisionMetrics = VisionMetrics(),
    val lifeProfile: LifeProfile = LifeProfile(),
    val lastDecision: BotDecision? = null,
    val lastAnalysis: FullScenarioAnalysis? = null,
    val lastComboPlan: ComboShotPlan? = null,
    val playerStats: PlayerStatProfile = PlayerStatProfile(),
    val matchBalance: BalanceSnapshot = BalanceSnapshot(),
    val logs: List<AutoPlayLogEntry> = emptyList(),
)

object AutoPlayController {
    private const val PREFS_NAME = "playforge_autoplay_prefs"
    private const val KEY_MODE = "mode"
    private const val KEY_SITUATION = "situation"
    private const val KEY_POWER = "power"
    private const val KEY_CURVE = "curve"
    private const val KEY_INTERVAL = "interval_ms"
    private const val KEY_BALL_X = "ball_x"
    private const val KEY_BALL_Y = "ball_y"
    private const val KEY_TARGET_X = "target_x"
    private const val KEY_TARGET_Y = "target_y"
    private const val KEY_ALT_CORNERS = "alt_corners"
    private const val KEY_AUTO_REST = "auto_rest"
    private const val KEY_JITTER = "jitter_px"
    private const val KEY_SPIN = "enable_spin"
    private const val KEY_AUTO_LIFE = "auto_life"
    private const val KEY_FAST_SIM = "fast_sim"
    private const val KEY_LUXURY = "allow_luxury"
    private const val KEY_TROPHY_HUNTER = "trophy_hunter"
    private const val KEY_TOP1_CLUB = "prioritize_top1_club"
    private const val KEY_TARGET_CLUB_NAME = "target_club_name"
    private const val KEY_ENTITY_VISION = "auto_entity_vision"
    private const val KEY_DRIBBLE_LONG_SHOT = "auto_dribble_long_shot"
    private const val KEY_HEALTHY_LIFESTYLE = "healthy_lifestyle_only"
    private const val KEY_AUTO_STAT_UPGRADE = "auto_stat_upgrade"
    private const val KEY_STAT_UPGRADE_MODE = "stat_upgrade_mode"
    private const val KEY_CUSTOM_STAT_ORDER = "custom_stat_order"
    private const val KEY_PLAYER_STATS = "player_stats_serialized"
    private const val KEY_PLAYER_POSITION = "player_position"
    private const val KEY_DISTANCE_SHOT = "auto_distance_shot"
    private const val KEY_BALANCE_PASS_SHOOT = "balance_pass_shoot"
    private const val KEY_PASS_TARGET_PCT = "pass_target_pct"
    private const val MAX_LOGS = 24
    private var appContextRef: Context? = null

    private val _state = MutableStateFlow(AutoPlayRuntimeState())
    val state: StateFlow<AutoPlayRuntimeState> = _state.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    @Volatile private var prefsLoaded = false

    suspend fun loadConfigAsync(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (prefsLoaded) return
        withContext(Dispatchers.IO) {
            loadConfigIfNeeded(appCtx)
        }
    }

    @Synchronized
    fun loadConfigIfNeeded(context: Context) {
        appContextRef = context.applicationContext
        if (prefsLoaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeName = prefs.getString(KEY_MODE, AutoPlayMode.VISION_HSV_BOT.name)
        val sitName = prefs.getString(KEY_SITUATION, MatchSituationType.AUTO_MIXED.name)
        val upgradeModeName = prefs.getString(KEY_STAT_UPGRADE_MODE, StatUpgradeMode.BY_POSITION.name)
        val savedPosName = prefs.getString(KEY_PLAYER_POSITION, com.example.football.FootballPosition.ST.name)
        val savedPos = com.example.football.FootballPosition.entries.firstOrNull { it.name == savedPosName }
            ?: com.example.football.FootballPosition.ST
        val savedOrder = prefs.getString(KEY_CUSTOM_STAT_ORDER, null)
            ?.split(",")
            ?.mapNotNull { token -> PlayerStatAttribute.entries.firstOrNull { it.name == token } }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: StatBuildPreset.LONG_SHOT_SNIPER.order
        val savedStats = PlayerStatProfile.deserialize(prefs.getString(KEY_PLAYER_STATS, null))

        val config = AutoPlayConfig(
            mode = AutoPlayMode.entries.firstOrNull { it.name == modeName } ?: AutoPlayMode.VISION_HSV_BOT,
            situation = MatchSituationType.entries.firstOrNull { it.name == sitName } ?: MatchSituationType.AUTO_MIXED,
            powerPercent = prefs.getInt(KEY_POWER, 85).coerceIn(40, 100),
            curvePercent = prefs.getInt(KEY_CURVE, 55).coerceIn(-95, 95),
            intervalMs = prefs.getLong(KEY_INTERVAL, 1100L).coerceIn(600L, 5000L),
            ballOriginX = prefs.getFloat(KEY_BALL_X, 0.50f).coerceIn(0.10f, 0.90f),
            ballOriginY = prefs.getFloat(KEY_BALL_Y, 0.773f).coerceIn(0.20f, 0.92f),
            targetX = prefs.getFloat(KEY_TARGET_X, 0.535f).coerceIn(0.12f, 0.88f),
            targetY = prefs.getFloat(KEY_TARGET_Y, 0.50f).coerceIn(0.08f, 0.65f),
            alternateCorners = prefs.getBoolean(KEY_ALT_CORNERS, true),
            autoRestOnLowEnergyHint = prefs.getBoolean(KEY_AUTO_REST, true),
            jitterPxRef = prefs.getInt(KEY_JITTER, 10).coerceIn(0, 24),
            enableSpinSwipe = prefs.getBoolean(KEY_SPIN, true),
            autoOffPitchLife = prefs.getBoolean(KEY_AUTO_LIFE, true),
            autoFastForwardSim = prefs.getBoolean(KEY_FAST_SIM, true),
            allowLuxurySpend = prefs.getBoolean(KEY_LUXURY, false),
            trophyHunterEnabled = prefs.getBoolean(KEY_TROPHY_HUNTER, true),
            prioritizeTop1Club = prefs.getBoolean(KEY_TOP1_CLUB, true),
            targetClubName = prefs.getString(KEY_TARGET_CLUB_NAME, "Real Madrid") ?: "Real Madrid",
            autoEntityVision = prefs.getBoolean(KEY_ENTITY_VISION, true),
            autoDribbleLongShotCombo = prefs.getBoolean(KEY_DRIBBLE_LONG_SHOT, true),
            healthyLifestyleOnly = prefs.getBoolean(KEY_HEALTHY_LIFESTYLE, true),
            autoStatUpgradeEnabled = prefs.getBoolean(KEY_AUTO_STAT_UPGRADE, true),
            statUpgradeMode = StatUpgradeMode.entries.firstOrNull { it.name == upgradeModeName } ?: StatUpgradeMode.BY_POSITION,
            customStatPriorityOrder = savedOrder,
            autoDistanceShotStyle = prefs.getBoolean(KEY_DISTANCE_SHOT, true),
            balancePassShootEnabled = prefs.getBoolean(KEY_BALANCE_PASS_SHOOT, true),
            passShareTargetPercent = prefs.getInt(KEY_PASS_TARGET_PCT, 38).coerceIn(15, 60),
        )
        _state.update {
            it.copy(
                config = config,
                playerStats = savedStats,
                lifeProfile = it.lifeProfile.copy(position = savedPos),
                matchBalance = it.matchBalance.copy(targetPassPercent = config.passShareTargetPercent),
            )
        }
        prefsLoaded = true
    }

    fun updateConfig(context: Context, transform: (AutoPlayConfig) -> AutoPlayConfig) {
        val updated = transform(_state.value.config).let { cfg ->
            cfg.copy(
                powerPercent = cfg.powerPercent.coerceIn(40, 100),
                curvePercent = cfg.curvePercent.coerceIn(-95, 95),
                intervalMs = cfg.intervalMs.coerceIn(600L, 5000L),
                ballOriginX = cfg.ballOriginX.coerceIn(0.10f, 0.90f),
                ballOriginY = cfg.ballOriginY.coerceIn(0.20f, 0.92f),
                targetX = cfg.targetX.coerceIn(0.12f, 0.88f),
                targetY = cfg.targetY.coerceIn(0.08f, 0.65f),
                jitterPxRef = cfg.jitterPxRef.coerceIn(0, 24),
                passShareTargetPercent = cfg.passShareTargetPercent.coerceIn(15, 60),
            )
        }
        _state.update {
            it.copy(
                config = updated,
                matchBalance = it.matchBalance.copy(targetPassPercent = updated.passShareTargetPercent),
            )
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_MODE, updated.mode.name)
            .putString(KEY_SITUATION, updated.situation.name)
            .putInt(KEY_POWER, updated.powerPercent)
            .putInt(KEY_CURVE, updated.curvePercent)
            .putLong(KEY_INTERVAL, updated.intervalMs)
            .putFloat(KEY_BALL_X, updated.ballOriginX)
            .putFloat(KEY_BALL_Y, updated.ballOriginY)
            .putFloat(KEY_TARGET_X, updated.targetX)
            .putFloat(KEY_TARGET_Y, updated.targetY)
            .putBoolean(KEY_ALT_CORNERS, updated.alternateCorners)
            .putBoolean(KEY_AUTO_REST, updated.autoRestOnLowEnergyHint)
            .putInt(KEY_JITTER, updated.jitterPxRef)
            .putBoolean(KEY_SPIN, updated.enableSpinSwipe)
            .putBoolean(KEY_AUTO_LIFE, updated.autoOffPitchLife)
            .putBoolean(KEY_FAST_SIM, updated.autoFastForwardSim)
            .putBoolean(KEY_LUXURY, updated.allowLuxurySpend)
            .putBoolean(KEY_TROPHY_HUNTER, updated.trophyHunterEnabled)
            .putBoolean(KEY_TOP1_CLUB, updated.prioritizeTop1Club)
            .putString(KEY_TARGET_CLUB_NAME, updated.targetClubName)
            .putBoolean(KEY_ENTITY_VISION, updated.autoEntityVision)
            .putBoolean(KEY_DRIBBLE_LONG_SHOT, updated.autoDribbleLongShotCombo)
            .putBoolean(KEY_HEALTHY_LIFESTYLE, updated.healthyLifestyleOnly)
            .putBoolean(KEY_AUTO_STAT_UPGRADE, updated.autoStatUpgradeEnabled)
            .putString(KEY_STAT_UPGRADE_MODE, updated.statUpgradeMode.name)
            .putString(KEY_CUSTOM_STAT_ORDER, updated.customStatPriorityOrder.joinToString(",") { it.name })
            .putBoolean(KEY_DISTANCE_SHOT, updated.autoDistanceShotStyle)
            .putBoolean(KEY_BALANCE_PASS_SHOOT, updated.balancePassShootEnabled)
            .putInt(KEY_PASS_TARGET_PCT, updated.passShareTargetPercent)
            .apply()
    }

    fun recordMatchShot(lockerImpact: Int = 0) {
        _state.update { cur ->
            val nextBal = cur.matchBalance.copy(
                shotsTaken = cur.matchBalance.shotsTaken + 1,
                consecutiveShots = cur.matchBalance.consecutiveShots + 1,
            )
            val nextBond = (cur.lifeProfile.teammateBond + lockerImpact).coerceIn(0, 100)
            cur.copy(
                matchBalance = nextBal,
                lifeProfile = cur.lifeProfile.copy(teammateBond = nextBond),
            )
        }
    }

    fun recordMatchPass(lockerImpact: Int = 2) {
        _state.update { cur ->
            val nextBal = cur.matchBalance.copy(
                passesMade = cur.matchBalance.passesMade + 1,
                consecutiveShots = 0,
            )
            val nextBond = (cur.lifeProfile.teammateBond + lockerImpact).coerceIn(0, 100)
            cur.copy(
                matchBalance = nextBal,
                lifeProfile = cur.lifeProfile.copy(teammateBond = nextBond),
            )
        }
    }

    fun resetMatchBalance() {
        _state.update { cur ->
            cur.copy(matchBalance = BalanceSnapshot(targetPassPercent = cur.config.passShareTargetPercent))
        }
        recordLog("Đặt lại cân bằng Chuyền/Sút", "Bắt đầu thống kê trận mới (giữ hòa khí phòng thay đồ)", false)
    }

    fun updatePlayerStats(context: Context? = null, transform: (PlayerStatProfile) -> PlayerStatProfile) {
        val next = transform(_state.value.playerStats)
        _state.update { it.copy(playerStats = next) }
        val ctx = context?.applicationContext ?: appContextRef ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYER_STATS, next.serialize())
            .apply()
    }

    fun updateVisionMetrics(metrics: VisionMetrics) {
        _state.update { it.copy(visionMetrics = metrics) }
    }

    fun recordComboPlan(plan: ComboShotPlan) {
        _state.update { it.copy(lastComboPlan = plan) }
    }

    fun updateLifeProfile(transform: (LifeProfile) -> LifeProfile) {
        val prevPos = _state.value.lifeProfile.position
        val updated = transform(_state.value.lifeProfile)
        _state.update { it.copy(lifeProfile = updated) }
        if (updated.position != prevPos) {
            appContextRef?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_PLAYER_POSITION, updated.position.name)
                ?.apply()
        }
    }

    fun setPlayerPosition(context: Context, position: com.example.football.FootballPosition) {
        appContextRef = context.applicationContext
        _state.update { it.copy(lifeProfile = it.lifeProfile.copy(position = position)) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYER_POSITION, position.name)
            .apply()
        recordLog("Đổi vị trí cầu thủ", "Chuyển sang ${position.code} (${position.labelVi}) • tự tối ưu chỉ số theo vị trí", false)
    }

    fun recordAnalysis(analysis: FullScenarioAnalysis) {
        val stamped = analysis.botDecision?.let { d ->
            if (d.timestamp.isBlank()) d.copy(timestamp = timeFormat.format(Date())) else d
        }
        _state.update {
            it.copy(
                lastAnalysis = analysis,
                lastDecision = stamped ?: it.lastDecision,
                lastActionLabel = stamped?.let { d -> "Chọn: ${d.chosenLabel}" } ?: it.lastActionLabel,
            )
        }
    }

    fun recordDecision(decision: BotDecision) {
        val stamped = if (decision.timestamp.isBlank()) {
            decision.copy(timestamp = timeFormat.format(Date()))
        } else {
            decision
        }
        _state.update {
            it.copy(
                lastDecision = stamped,
                lastActionLabel = "Chọn: ${stamped.chosenLabel}",
            )
        }
    }

    fun applyShotSolution(context: Context, situation: MatchSituationType, solution: ShotSolution) {
        updateConfig(context) { cfg ->
            cfg.copy(
                situation = situation,
                powerPercent = solution.powerPercent.coerceIn(40, 100),
                curvePercent = (solution.curveAmount * 100f).toInt().coerceIn(-95, 95),
                targetX = solution.targetX.coerceIn(0.15f, 0.85f),
                targetY = solution.targetY.coerceIn(0.10f, 0.55f),
            )
        }
        recordLog("Đồng bộ chiến thuật", "${situation.labelVi} • lực ${solution.powerPercent}% • xoáy ${(solution.curveAmount * 100).toInt()}%", false)
    }

    fun cycleSituation(context: Context): MatchSituationType {
        val all = MatchSituationType.entries
        val next = all[(all.indexOf(_state.value.config.situation) + 1) % all.size]
        updateConfig(context) { it.copy(situation = next) }
        recordLog("Đổi tình huống", "Chuyển sang ${next.labelVi}", false)
        return next
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _state.update {
            it.copy(
                isAccessibilityConnected = connected,
                isAutoPlaying = if (!connected) false else it.isAutoPlaying,
            )
        }
    }

    fun setOverlayRunning(running: Boolean) {
        _state.update {
            it.copy(
                isOverlayRunning = running,
                isCalibratorVisible = if (!running) false else it.isCalibratorVisible,
            )
        }
    }

    fun setCalibratorVisible(visible: Boolean) {
        _state.update { it.copy(isCalibratorVisible = visible) }
    }

    fun setForegroundPackage(pkg: String) {
        if (pkg.isBlank()) return
        _state.update { it.copy(foregroundPackage = pkg) }
    }

    fun setAutoPlaying(playing: Boolean, reason: String? = null) {
        _state.update {
            it.copy(
                isAutoPlaying = playing && it.isAccessibilityConnected,
                lastActionLabel = if (playing && it.isAccessibilityConnected) {
                    "Đang tự động chơi..."
                } else {
                    reason ?: "Đã tạm dừng"
                },
            )
        }
        recordLog(
            label = if (playing && _state.value.isAccessibilityConnected) "Bắt đầu tự chơi" else "Tạm dừng tự chơi",
            detail = reason ?: if (playing) "Đang chờ màn hình game để thao tác" else "Đã dừng vòng lặp tự động",
            isGesture = false,
        )
    }

    fun toggleAutoPlaying(): Boolean {
        val target = !_state.value.isAutoPlaying
        if (target && !_state.value.isAccessibilityConnected) {
            recordLog("Chưa bật Trợ năng", "Cần cấp quyền Dịch vụ Trợ năng để tự động vuốt/chạm", false)
            return false
        }
        setAutoPlaying(target)
        return _state.value.isAutoPlaying
    }

    fun triggerSingleActionNow() {
        val service = GameAccessibilityService.instance
        if (service == null) {
            recordLog("Không thể thao tác", "Dịch vụ Trợ năng chưa được kích hoạt", false)
            return
        }
        service.performSingleStepManual()
    }

    fun recordGestureExecuted(label: String, detail: String) {
        _state.update {
            it.copy(
                actionsExecuted = it.actionsExecuted + 1,
                lastActionLabel = label,
                lastGestureSummary = detail,
                logs = (listOf(AutoPlayLogEntry(timeFormat.format(Date()), label, detail, true)) + it.logs).take(MAX_LOGS),
            )
        }
    }

    fun recordLog(label: String, detail: String, isGesture: Boolean) {
        _state.update {
            it.copy(
                lastActionLabel = label,
                logs = (listOf(AutoPlayLogEntry(timeFormat.format(Date()), label, detail, isGesture)) + it.logs).take(MAX_LOGS),
            )
        }
    }

    fun clearLogs() {
        _state.update { it.copy(actionsExecuted = 0, logs = emptyList(), lastGestureSummary = "Đã xóa nhật ký") }
    }

    fun isOverlayPermissionGranted(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isAccessibilityPermissionEnabled(context: Context): Boolean {
        if (_state.value.isAccessibilityConnected) return true
        val expectedComponent = ComponentName(context, GameAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) return true
        }
        return false
    }
}
