package com.example.autoplay

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import com.example.football.MatchSituationType
import com.example.football.ShotSolution
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    val autoOffPitchLife: Boolean = true, // automatically score & pick interviews/training/rest/lifestyle
    val useGeminiReasoning: Boolean = true, // text-only Gemini AI strategic reasoning on complex dialogs
    val autoFastForwardSim: Boolean = true, // tap sim speed button on purple SIMULATION screen
    val allowLuxurySpend: Boolean = false, // protect player money & coach trust by default
)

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
    val thoughtStream: List<BotDecision> = emptyList(),
    val isThinkingAi: Boolean = false,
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
    private const val KEY_USE_GEMINI = "use_gemini"
    private const val KEY_FAST_SIM = "fast_sim"
    private const val KEY_LUXURY = "allow_luxury"
    private const val MAX_LOGS = 24
    private const val MAX_THOUGHTS = 14

    private val _state = MutableStateFlow(AutoPlayRuntimeState())
    val state: StateFlow<AutoPlayRuntimeState> = _state.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    @Volatile private var prefsLoaded = false

    fun loadConfigIfNeeded(context: Context) {
        if (prefsLoaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeName = prefs.getString(KEY_MODE, AutoPlayMode.VISION_HSV_BOT.name)
        val sitName = prefs.getString(KEY_SITUATION, MatchSituationType.AUTO_MIXED.name)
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
            useGeminiReasoning = prefs.getBoolean(KEY_USE_GEMINI, true),
            autoFastForwardSim = prefs.getBoolean(KEY_FAST_SIM, true),
            allowLuxurySpend = prefs.getBoolean(KEY_LUXURY, false),
        )
        _state.update { it.copy(config = config) }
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
            )
        }
        _state.update { it.copy(config = updated) }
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
            .putBoolean(KEY_USE_GEMINI, updated.useGeminiReasoning)
            .putBoolean(KEY_FAST_SIM, updated.autoFastForwardSim)
            .putBoolean(KEY_LUXURY, updated.allowLuxurySpend)
            .apply()
    }

    fun updateVisionMetrics(metrics: VisionMetrics) {
        _state.update { it.copy(visionMetrics = metrics) }
    }

    fun updateLifeProfile(transform: (LifeProfile) -> LifeProfile) {
        _state.update { it.copy(lifeProfile = transform(it.lifeProfile)) }
    }

    fun setThinkingAi(thinking: Boolean) {
        _state.update { it.copy(isThinkingAi = thinking) }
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
                thoughtStream = (listOf(stamped) + it.thoughtStream).take(MAX_THOUGHTS),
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
