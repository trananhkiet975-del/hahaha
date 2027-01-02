package com.example.autoplay

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import com.example.data.CareerCloudProfile
import com.example.football.FootballPosition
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
    UNIFIED_AUTO(
        "Siêu Tự Động 1-trong-1",
        "Hợp nhất toàn bộ: HSV + nhận diện thực thể + rê né → sút theo cự ly + cân bằng chuyền/sút + họp báo tối ưu + tự chạm qua menu & tăng tốc mô phỏng",
    ),
}

enum class CalibrationPreset(
    val labelVi: String,
    val subtitleVi: String,
    val ballOriginX: Float,
    val ballOriginY: Float,
    val targetX: Float,
    val targetY: Float,
) {
    RATIO_16_9("16:9", "Màn chuẩn", 0.50f, 0.758f, 0.54f, 0.475f),
    RATIO_19_5_9("19.5:9", "Phổ thông", 0.50f, 0.768f, 0.535f, 0.492f),
    RATIO_20_9("20:9", "Màn dài", 0.50f, 0.773f, 0.535f, 0.50f),
    RATIO_21_9("21:9", "Siêu dài / Gập", 0.50f, 0.790f, 0.53f, 0.515f),
    CUSTOM("Tự chỉnh", "Kéo thả", 0.50f, 0.773f, 0.535f, 0.50f);

    companion object {
        fun fromName(name: String?): CalibrationPreset =
            entries.firstOrNull { it.name == name } ?: RATIO_20_9
    }
}

enum class MatchEventType(val labelVi: String) {
    SHOT("Sút"),
    PASS("Chuyền"),
    DRIBBLE("Rê bóng"),
}

data class MatchEventRecord(
    val timestamp: String,
    val type: MatchEventType,
    val distanceMeters: Int,
    val xGPercent: Int,
    val lockerImpact: Int,
    val label: String,
    val distanceBand: ShotDistanceBand? = null,
)

data class AutoPlayLogEntry(
    val timestamp: String,
    val label: String,
    val detail: String,
    val isGesture: Boolean,
)

data class AutoPlayConfig(
    val mode: AutoPlayMode = AutoPlayMode.UNIFIED_AUTO,
    val situation: MatchSituationType = MatchSituationType.AUTO_MIXED,
    val powerPercent: Int = 92,         // 40..100 (~146px pullback at 720x1280 for 92%)
    val curvePercent: Int = 62,         // -95..+95 (~45px spin swipe on giant ball center)
    val intervalMs: Long = 760L,        // 600..5000 (optimized fast scan rhythm)
    val ballOriginX: Float = 0.50f,     // normalized 360/720 control circle X
    val ballOriginY: Float = 0.773f,    // normalized 990/1280 control circle Y
    val targetX: Float = 0.535f,        // normalized offset aim
    val targetY: Float = 0.50f,         // normalized 640/1280 giant ball spin Y
    val calibrationPreset: String = CalibrationPreset.RATIO_20_9.name,
    val alternateCorners: Boolean = true,
    val autoRestOnLowEnergyHint: Boolean = true,
    val jitterPxRef: Int = 8,           // random +/- jitter in 720x1280 reference pixels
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
    val autoDistanceShotStyle: Boolean = true, // adapt shot style, power & spin to unified distance (7..36m)
    val autoCrossFromWide: Boolean = true, // góc hẹp lệch cánh -> tự tạt vào cấm địa thay vì sút góc hẹp
    val tapBallToFinish: Boolean = true, // "CHẠM BÓNG ĐỂ DỨT ĐIỂM": chạm bóng để sút thay vì vuốt kéo xuống
    val dribbleForwardSteer: Boolean = true, // "KÉO ĐỂ DI CHUYỂN": kéo rê chếch lên phía khung thành, né đối thủ gần nhất
    val balancePassShootEnabled: Boolean = true, // balance passes & shots to keep locker room happy
    val passShareTargetPercent: Int = 38, // ideal pass ratio (15..60%)
    val requireCertainGoalToShoot: Boolean = true, // strict 100% certainty gate: auto-pass unless 9/9 physics checks score cleanly
    val useGeminiReasoning: Boolean = false, // optional cloud Gemini tactical reasoning
) {
    val isAllInOneEnabled: Boolean
        get() = autoEntityVision && autoDribbleLongShotCombo && autoDistanceShotStyle && autoCrossFromWide &&
            tapBallToFinish && dribbleForwardSteer && balancePassShootEnabled && requireCertainGoalToShoot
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
    val matchHistory: List<MatchEventRecord> = emptyList(),
    val dribbleCombosCount: Int = 0,
    val bondHistory: List<Int> = listOf(74),
    val lastCloudSyncMs: Long = 0L,
    val cloudSyncStatus: String = "Chưa đồng bộ",
    val isCloudSyncing: Boolean = false,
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
    private const val KEY_CALIBRATION_PRESET = "calibration_preset"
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
    private const val KEY_AUTO_CROSS = "auto_cross_from_wide"
    private const val KEY_TAP_BALL_FINISH = "tap_ball_to_finish"
    private const val KEY_DRIBBLE_FORWARD = "dribble_forward_steer"
    private const val KEY_BALANCE_PASS_SHOOT = "balance_pass_shoot"
    private const val KEY_PASS_TARGET_PCT = "pass_target_pct"
    private const val KEY_REQUIRE_CERTAIN_GOAL = "require_certain_goal_to_shoot"
    private const val KEY_USE_GEMINI = "use_gemini_reasoning"
    private const val MAX_LOGS = 24
    private const val MAX_MATCH_HISTORY = 32
    private const val MAX_BOND_HISTORY = 20

    private var appContextRef: Context? = null
    @Volatile var onLocalCareerChanged: (() -> Unit)? = null
    @Volatile private var suppressCloudNotify = false

    private val _state = MutableStateFlow(AutoPlayRuntimeState())
    val state: StateFlow<AutoPlayRuntimeState> = _state.asStateFlow()

    private val timeFormatLocal = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    }
    private fun nowTime(): String = timeFormatLocal.get()?.format(Date()).orEmpty()
    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
    @Volatile private var prefsLoaded = false

    private fun notifyCareerChanged() {
        if (!suppressCloudNotify) {
            onLocalCareerChanged?.invoke()
        }
    }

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
        val modeName = prefs.getString(KEY_MODE, AutoPlayMode.UNIFIED_AUTO.name)
        val upgradeModeName = prefs.getString(KEY_STAT_UPGRADE_MODE, StatUpgradeMode.BY_POSITION.name)
        val savedPosName = prefs.getString(KEY_PLAYER_POSITION, FootballPosition.ST.name)
        val savedPos = FootballPosition.entries.firstOrNull { it.name == savedPosName }
            ?: FootballPosition.ST
        val savedOrder = prefs.getString(KEY_CUSTOM_STAT_ORDER, null)
            ?.split(",")
            ?.mapNotNull { token -> PlayerStatAttribute.entries.firstOrNull { it.name == token } }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: StatBuildPreset.LONG_SHOT_SNIPER.order
        val savedStats = PlayerStatProfile.deserialize(prefs.getString(KEY_PLAYER_STATS, null))

        val config = AutoPlayConfig(
            mode = AutoPlayMode.entries.firstOrNull { it.name == modeName } ?: AutoPlayMode.UNIFIED_AUTO,
            situation = MatchSituationType.AUTO_MIXED,
            powerPercent = prefs.getInt(KEY_POWER, 92).coerceIn(40, 100),
            curvePercent = prefs.getInt(KEY_CURVE, 62).coerceIn(-95, 95),
            intervalMs = prefs.getLong(KEY_INTERVAL, 760L).coerceIn(600L, 5000L),
            ballOriginX = prefs.getFloat(KEY_BALL_X, 0.50f).finiteOr(0.50f).coerceIn(0.10f, 0.90f),
            ballOriginY = prefs.getFloat(KEY_BALL_Y, 0.773f).finiteOr(0.773f).coerceIn(0.20f, 0.92f),
            targetX = prefs.getFloat(KEY_TARGET_X, 0.535f).finiteOr(0.535f).coerceIn(0.12f, 0.88f),
            targetY = prefs.getFloat(KEY_TARGET_Y, 0.50f).finiteOr(0.50f).coerceIn(0.08f, 0.65f),
            calibrationPreset = prefs.getString(KEY_CALIBRATION_PRESET, CalibrationPreset.RATIO_20_9.name)
                ?: CalibrationPreset.RATIO_20_9.name,
            alternateCorners = prefs.getBoolean(KEY_ALT_CORNERS, true),
            autoRestOnLowEnergyHint = prefs.getBoolean(KEY_AUTO_REST, true),
            jitterPxRef = prefs.getInt(KEY_JITTER, 8).coerceIn(0, 24),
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
            autoCrossFromWide = prefs.getBoolean(KEY_AUTO_CROSS, true),
            tapBallToFinish = prefs.getBoolean(KEY_TAP_BALL_FINISH, true),
            dribbleForwardSteer = prefs.getBoolean(KEY_DRIBBLE_FORWARD, true),
            balancePassShootEnabled = prefs.getBoolean(KEY_BALANCE_PASS_SHOOT, true),
            passShareTargetPercent = prefs.getInt(KEY_PASS_TARGET_PCT, 38).coerceIn(15, 60),
            requireCertainGoalToShoot = prefs.getBoolean(KEY_REQUIRE_CERTAIN_GOAL, true),
            useGeminiReasoning = false,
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
                ballOriginX = cfg.ballOriginX.finiteOr(0.50f).coerceIn(0.10f, 0.90f),
                ballOriginY = cfg.ballOriginY.finiteOr(0.773f).coerceIn(0.20f, 0.92f),
                targetX = cfg.targetX.finiteOr(0.535f).coerceIn(0.12f, 0.88f),
                targetY = cfg.targetY.finiteOr(0.50f).coerceIn(0.08f, 0.65f),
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
        persistConfig(context.applicationContext, updated)
        notifyCareerChanged()
    }

    private fun persistConfig(appCtx: Context, updated: AutoPlayConfig) {
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, updated.mode.name)
            .putString(KEY_SITUATION, updated.situation.name)
            .putInt(KEY_POWER, updated.powerPercent)
            .putInt(KEY_CURVE, updated.curvePercent)
            .putLong(KEY_INTERVAL, updated.intervalMs)
            .putFloat(KEY_BALL_X, updated.ballOriginX)
            .putFloat(KEY_BALL_Y, updated.ballOriginY)
            .putFloat(KEY_TARGET_X, updated.targetX)
            .putFloat(KEY_TARGET_Y, updated.targetY)
            .putString(KEY_CALIBRATION_PRESET, updated.calibrationPreset)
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
            .putBoolean(KEY_AUTO_CROSS, updated.autoCrossFromWide)
            .putBoolean(KEY_TAP_BALL_FINISH, updated.tapBallToFinish)
            .putBoolean(KEY_DRIBBLE_FORWARD, updated.dribbleForwardSteer)
            .putBoolean(KEY_BALANCE_PASS_SHOOT, updated.balancePassShootEnabled)
            .putInt(KEY_PASS_TARGET_PCT, updated.passShareTargetPercent)
            .putBoolean(KEY_REQUIRE_CERTAIN_GOAL, updated.requireCertainGoalToShoot)
            .putBoolean(KEY_USE_GEMINI, false)
            .apply()
    }

    fun applyCalibrationPreset(context: Context, preset: CalibrationPreset) {
        updateConfig(context) { cfg ->
            if (preset == CalibrationPreset.CUSTOM) {
                cfg.copy(calibrationPreset = preset.name)
            } else {
                cfg.copy(
                    calibrationPreset = preset.name,
                    ballOriginX = preset.ballOriginX,
                    ballOriginY = preset.ballOriginY,
                    targetX = preset.targetX,
                    targetY = preset.targetY,
                )
            }
        }
        recordLog("Căn chỉnh màn hình", "Áp dụng tỷ lệ ${preset.labelVi} (${preset.subtitleVi})", false)
    }

    fun exportCloudSnapshot(
        userId: String,
        conqueredTrophyIds: Set<String>,
        targetClubId: String,
    ): CareerCloudProfile {
        val cur = _state.value
        val cfg = cur.config
        return CareerCloudProfile(
            userId = userId,
            targetClubName = cfg.targetClubName.take(80).ifBlank { "Real Madrid" },
            targetClubId = targetClubId.take(40).ifBlank { "rma" },
            playerPosition = cur.lifeProfile.position.name,
            statUpgradeMode = cfg.statUpgradeMode.name,
            customStatPriorityOrder = cfg.customStatPriorityOrder.map { it.name }.take(8),
            playerStatsSerialized = cur.playerStats.serialize().take(240),
            conqueredTrophyIds = conqueredTrophyIds.toList().take(30),
            powerPercent = cfg.powerPercent.coerceIn(40, 100),
            curvePercent = cfg.curvePercent.coerceIn(-95, 95),
            intervalMs = cfg.intervalMs.coerceIn(600L, 5000L),
            ballOriginX = cfg.ballOriginX.finiteOr(0.50f).toDouble().coerceIn(0.10, 0.90),
            ballOriginY = cfg.ballOriginY.finiteOr(0.773f).toDouble().coerceIn(0.20, 0.92),
            targetX = cfg.targetX.finiteOr(0.535f).toDouble().coerceIn(0.12, 0.88),
            targetY = cfg.targetY.finiteOr(0.50f).toDouble().coerceIn(0.08, 0.65),
            calibrationPreset = cfg.calibrationPreset.take(32).ifBlank { CalibrationPreset.RATIO_20_9.name },
            passShareTargetPercent = cfg.passShareTargetPercent.coerceIn(15, 60),
            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
            autoStatUpgradeEnabled = cfg.autoStatUpgradeEnabled,
            autoEntityVision = cfg.autoEntityVision,
            autoDribbleLongShotCombo = cfg.autoDribbleLongShotCombo,
            autoDistanceShotStyle = cfg.autoDistanceShotStyle,
            balancePassShootEnabled = cfg.balancePassShootEnabled,
            trophyHunterEnabled = cfg.trophyHunterEnabled,
            prioritizeTop1Club = cfg.prioritizeTop1Club,
            useGeminiReasoning = false,
        )
    }

    fun applyCloudSnapshot(context: Context, profile: CareerCloudProfile) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        suppressCloudNotify = true
        try {
            val pos = FootballPosition.entries.firstOrNull { it.name == profile.playerPosition }
                ?: _state.value.lifeProfile.position
            val upgradeMode = StatUpgradeMode.entries.firstOrNull { it.name == profile.statUpgradeMode }
                ?: _state.value.config.statUpgradeMode
            val customOrder = profile.customStatPriorityOrder
                .mapNotNull { token -> PlayerStatAttribute.entries.firstOrNull { it.name == token } }
                .distinct()
                .takeIf { it.isNotEmpty() }
                ?: _state.value.config.customStatPriorityOrder
            val parsedStats = if (profile.playerStatsSerialized.isNotBlank()) {
                PlayerStatProfile.deserialize(profile.playerStatsSerialized)
            } else {
                _state.value.playerStats
            }

            val updatedCfg = _state.value.config.copy(
                targetClubName = profile.targetClubName.ifBlank { _state.value.config.targetClubName },
                powerPercent = profile.powerPercent.coerceIn(40, 100),
                curvePercent = profile.curvePercent.coerceIn(-95, 95),
                intervalMs = profile.intervalMs.coerceIn(600L, 5000L),
                ballOriginX = profile.ballOriginX.toFloat().finiteOr(0.50f).coerceIn(0.10f, 0.90f),
                ballOriginY = profile.ballOriginY.toFloat().finiteOr(0.773f).coerceIn(0.20f, 0.92f),
                targetX = profile.targetX.toFloat().finiteOr(0.535f).coerceIn(0.12f, 0.88f),
                targetY = profile.targetY.toFloat().finiteOr(0.50f).coerceIn(0.08f, 0.65f),
                calibrationPreset = CalibrationPreset.fromName(profile.calibrationPreset).name,
                passShareTargetPercent = profile.passShareTargetPercent.coerceIn(15, 60),
                healthyLifestyleOnly = profile.healthyLifestyleOnly,
                autoStatUpgradeEnabled = profile.autoStatUpgradeEnabled,
                statUpgradeMode = upgradeMode,
                customStatPriorityOrder = customOrder,
                autoEntityVision = profile.autoEntityVision,
                autoDribbleLongShotCombo = profile.autoDribbleLongShotCombo,
                autoDistanceShotStyle = profile.autoDistanceShotStyle,
                balancePassShootEnabled = profile.balancePassShootEnabled,
                trophyHunterEnabled = profile.trophyHunterEnabled,
                prioritizeTop1Club = profile.prioritizeTop1Club,
                useGeminiReasoning = false,
            )
            _state.update {
                it.copy(
                    config = updatedCfg,
                    playerStats = parsedStats,
                    lifeProfile = it.lifeProfile.copy(position = pos),
                    matchBalance = it.matchBalance.copy(targetPassPercent = updatedCfg.passShareTargetPercent),
                    lastCloudSyncMs = profile.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                    cloudSyncStatus = "Đã đồng bộ đám mây",
                    isCloudSyncing = false,
                )
            }
            persistConfig(appCtx, updatedCfg)
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_PLAYER_STATS, parsedStats.serialize())
                .putString(KEY_PLAYER_POSITION, pos.name)
                .apply()
        } finally {
            suppressCloudNotify = false
        }
    }

    fun setCloudSyncStatus(status: String, syncing: Boolean = false, syncTimeMs: Long? = null) {
        _state.update {
            it.copy(
                cloudSyncStatus = status,
                isCloudSyncing = syncing,
                lastCloudSyncMs = syncTimeMs ?: it.lastCloudSyncMs,
            )
        }
    }

    fun recordMatchShot(
        lockerImpact: Int = 0,
        distanceMeters: Int = 0,
        xGPercent: Int = 0,
        label: String = "Sút bóng",
        distanceBand: ShotDistanceBand? = null,
    ) {
        val ts = nowTime()
        _state.update { cur ->
            val nextBal = cur.matchBalance.copy(
                shotsTaken = cur.matchBalance.shotsTaken + 1,
                consecutiveShots = cur.matchBalance.consecutiveShots + 1,
            )
            val nextBond = (cur.lifeProfile.teammateBond + lockerImpact).coerceIn(0, 100)
            val record = MatchEventRecord(
                timestamp = ts,
                type = MatchEventType.SHOT,
                distanceMeters = distanceMeters,
                xGPercent = xGPercent,
                lockerImpact = lockerImpact,
                label = label,
                distanceBand = distanceBand,
            )
            cur.copy(
                matchBalance = nextBal,
                lifeProfile = cur.lifeProfile.copy(teammateBond = nextBond),
                matchHistory = (listOf(record) + cur.matchHistory).take(MAX_MATCH_HISTORY),
                bondHistory = (cur.bondHistory + nextBond).takeLast(MAX_BOND_HISTORY),
            )
        }
    }

    fun recordMatchPass(
        lockerImpact: Int = 2,
        distanceMeters: Int = 0,
        xGPercent: Int = 0,
        label: String = "Chuyền phối hợp",
    ) {
        val ts = nowTime()
        _state.update { cur ->
            val nextBal = cur.matchBalance.copy(
                passesMade = cur.matchBalance.passesMade + 1,
                consecutiveShots = 0,
            )
            val nextBond = (cur.lifeProfile.teammateBond + lockerImpact).coerceIn(0, 100)
            val record = MatchEventRecord(
                timestamp = ts,
                type = MatchEventType.PASS,
                distanceMeters = distanceMeters,
                xGPercent = xGPercent,
                lockerImpact = lockerImpact,
                label = label,
            )
            cur.copy(
                matchBalance = nextBal,
                lifeProfile = cur.lifeProfile.copy(teammateBond = nextBond),
                matchHistory = (listOf(record) + cur.matchHistory).take(MAX_MATCH_HISTORY),
                bondHistory = (cur.bondHistory + nextBond).takeLast(MAX_BOND_HISTORY),
            )
        }
    }

    fun recordMatchDribble(distanceMeters: Int = 0, label: String = "Rê né mở góc") {
        val ts = nowTime()
        _state.update { cur ->
            val record = MatchEventRecord(
                timestamp = ts,
                type = MatchEventType.DRIBBLE,
                distanceMeters = distanceMeters,
                xGPercent = 0,
                lockerImpact = 0,
                label = label,
            )
            cur.copy(
                dribbleCombosCount = cur.dribbleCombosCount + 1,
                matchHistory = (listOf(record) + cur.matchHistory).take(MAX_MATCH_HISTORY),
            )
        }
    }

    fun resetMatchBalance() {
        _state.update { cur ->
            cur.copy(
                matchBalance = BalanceSnapshot(targetPassPercent = cur.config.passShareTargetPercent),
                matchHistory = emptyList(),
                dribbleCombosCount = 0,
                bondHistory = listOf(cur.lifeProfile.teammateBond),
            )
        }
        recordLog("Đặt lại thống kê trận", "Bắt đầu theo dõi trận mới (giữ hòa khí phòng thay đồ)", false)
    }

    fun updatePlayerStats(context: Context? = null, transform: (PlayerStatProfile) -> PlayerStatProfile) {
        val next = transform(_state.value.playerStats)
        _state.update { it.copy(playerStats = next) }
        val ctx = context?.applicationContext ?: appContextRef
        ctx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_PLAYER_STATS, next.serialize())
            ?.apply()
        notifyCareerChanged()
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
            notifyCareerChanged()
        }
    }

    fun setPlayerPosition(context: Context, position: FootballPosition) {
        appContextRef = context.applicationContext
        _state.update { it.copy(lifeProfile = it.lifeProfile.copy(position = position)) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYER_POSITION, position.name)
            .apply()
        notifyCareerChanged()
        recordLog("Đổi vị trí cầu thủ", "Chuyển sang ${position.code} (${position.labelVi}) • tự tối ưu chỉ số theo vị trí", false)
    }

    fun recordAnalysis(analysis: FullScenarioAnalysis) {
        val stamped = analysis.botDecision?.let { d ->
            if (d.timestamp.isBlank()) d.copy(timestamp = nowTime()) else d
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
            decision.copy(timestamp = nowTime())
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
                mode = AutoPlayMode.UNIFIED_AUTO,
                situation = MatchSituationType.AUTO_MIXED,
                powerPercent = solution.powerPercent.coerceIn(40, 100),
                curvePercent = (solution.curveAmount * 100f).toInt().coerceIn(-95, 95),
                targetX = solution.targetX.coerceIn(0.15f, 0.85f),
                targetY = solution.targetY.coerceIn(0.10f, 0.55f),
                autoDistanceShotStyle = true,
                autoCrossFromWide = true,
                tapBallToFinish = true,
                dribbleForwardSteer = true,
                autoEntityVision = true,
                autoDribbleLongShotCombo = true,
                balancePassShootEnabled = true,
                enableSpinSwipe = true,
                calibrationPreset = CalibrationPreset.CUSTOM.name,
            )
        }
        recordLog("Đồng bộ Dứt điểm 1-trong-1", "Gốc: ${situation.labelVi} • lực ${solution.powerPercent}% • xoáy ${(solution.curveAmount * 100).toInt()}%", false)
    }

    fun enableUnifiedAllInOne(context: Context) {
        updateConfig(context) { cfg ->
            cfg.copy(
                mode = AutoPlayMode.UNIFIED_AUTO,
                situation = MatchSituationType.AUTO_MIXED,
                autoEntityVision = true,
                autoDribbleLongShotCombo = true,
                autoDistanceShotStyle = true,
                autoCrossFromWide = true,
                tapBallToFinish = true,
                dribbleForwardSteer = true,
                balancePassShootEnabled = true,
                autoOffPitchLife = true,
                autoFastForwardSim = true,
                enableSpinSwipe = true,
                healthyLifestyleOnly = true,
                autoStatUpgradeEnabled = true,
            )
        }
        recordLog("Bật Siêu Tự Động 1-trong-1", "Đã gộp toàn bộ chế độ tự chơi, dứt điểm & họp báo tối ưu", false)
    }

    fun cycleSituation(context: Context): MatchSituationType {
        enableUnifiedAllInOne(context)
        return MatchSituationType.AUTO_MIXED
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
                logs = (listOf(AutoPlayLogEntry(nowTime(), label, detail, true)) + it.logs).take(MAX_LOGS),
            )
        }
    }

    fun recordLog(label: String, detail: String, isGesture: Boolean) {
        _state.update {
            it.copy(
                lastActionLabel = label,
                logs = (listOf(AutoPlayLogEntry(nowTime(), label, detail, isGesture)) + it.logs).take(MAX_LOGS),
            )
        }
    }

    fun clearLogs() {
        _state.update {
            it.copy(
                actionsExecuted = 0,
                logs = emptyList(),
                lastGestureSummary = "Đã xóa nhật ký",
            )
        }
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
