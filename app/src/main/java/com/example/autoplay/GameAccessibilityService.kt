package com.example.autoplay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.football.MatchSituationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class GameAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loopJob: Job? = null
    private var shotStepIndex = 0
    private var lastCornerWasRight: Boolean? = null
    private var lastSimSpeedTapMs = 0L
    // Mốc thời gian lần "chạm bóng để dứt điểm" gần nhất; nếu khung sau vẫn còn vòng SÚT thì quay lại vuốt cổ điển
    private var lastTapShotAtMs = 0L
    private val safetyGate = BotSafetyGate()
    private val selfHealing = SelfHealingRecovery()
    private var pendingLearnKey: String? = null
    private var lastStableState: LegacyGameState? = null
    private var sameStateCount = 0
    @Volatile private var stepInFlight = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AutoPlayController.loadConfigIfNeeded(this)
        selfHealing.load(
            getSharedPreferences(SELF_HEAL_PREFS, Context.MODE_PRIVATE).getString(KEY_LEARNED_COMMANDS, null),
        )
        AutoPlayController.setAccessibilityConnected(true)
        AutoPlayController.recordLog("Trợ năng đã kết nối", "Sẵn sàng phân tích HSV và tự động chơi Football Legacy", false)

        serviceScope.launch {
            AutoPlayController.state
                .map { it.isAutoPlaying }
                .distinctUntilChanged()
                .collect { playing ->
                    if (playing) {
                        startAutoLoop()
                    } else {
                        stopAutoLoop()
                    }
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg.isNotBlank() && pkg != "android" && pkg != "com.android.systemui") {
            AutoPlayController.setForegroundPackage(pkg)
        }
    }

    override fun onInterrupt() {
        AutoPlayController.setAutoPlaying(false, "Hệ thống tạm ngắt Trợ năng")
        stopAutoLoop()
    }

    override fun onDestroy() {
        stopAutoLoop()
        serviceScope.cancel()
        instance = null
        AutoPlayController.setAccessibilityConnected(false)
        super.onDestroy()
    }

    private fun startAutoLoop() {
        stopAutoLoop()
        safetyGate.reset()
        selfHealing.reset()
        pendingLearnKey = null
        lastStableState = null
        sameStateCount = 0
        loopJob = serviceScope.launch {
            while (isActive && AutoPlayController.state.value.isAutoPlaying) {
                val nextDelayMs = try {
                    runSingleAutonomousStep(allowOwnAppSkip = true)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Auto step failed", e)
                    1500L
                }
                delay(nextDelayMs.coerceIn(220L, 5000L))
            }
        }
    }

    private fun stopAutoLoop() {
        loopJob?.cancel()
        loopJob = null
        safetyGate.reset()
        selfHealing.reset()
        pendingLearnKey = null
        lastStableState = null
        sameStateCount = 0
    }

    fun performSingleStepManual() {
        if (stepInFlight) return
        if (loopJob?.isActive != true) safetyGate.reset()
        serviceScope.launch {
            runSingleAutonomousStep(allowOwnAppSkip = true)
        }
    }

    private suspend fun runSingleAutonomousStep(allowOwnAppSkip: Boolean): Long {
        if (stepInFlight) return 260L
        stepInFlight = true
        try {
            val snapshot = AutoPlayController.state.value
            val activePkg = rootInActiveWindow?.packageName?.toString() ?: snapshot.foregroundPackage

            if (allowOwnAppSkip && activePkg == applicationContext.packageName) {
                AutoPlayController.recordLog("Đang ở PlayForge", "Chuyển sang Football Legacy để bot tự chạy", false)
                return 880L
            }
            if (allowOwnAppSkip && activePkg == "com.android.systemui") {
                return 420L
            }
            if (allowOwnAppSkip && !activePkg.isNullOrBlank() && isLauncherPackage(activePkg)) {
                return 600L
            }
            val locked = safetyGate.lockedPackage
            if (allowOwnAppSkip && locked != null && !activePkg.isNullOrBlank() && activePkg != locked) {
                AutoPlayController.recordLog("Tạm chờ quay lại game", "Đang ở $activePkg (mục tiêu: $locked)", false)
                return 650L
            }

            if (screenAsksForRealMoney()) {
                AutoPlayController.recordLog("Phát hiện hộp thoại thanh toán", "Bot không chạm gì, hãy tự xử lý", false)
                return 1200L
            }

            val cfg = snapshot.config
            return runUnifiedAutoStep(cfg, activePkg.orEmpty())
        } finally {
            stepInFlight = false
        }
    }

    /**
     * Unified 1-in-1 Auto-Play loop: combines HSV state detection, RAM entity vision,
     * distance-adaptive finishing + pass/shoot balance, smart press-conference/life selection,
     * safe node clicking, and calibrated gesture fallback with faster reaction timing.
     */
    private suspend fun runUnifiedAutoStep(cfg: AutoPlayConfig, activePkg: String): Long {
        // Bấm "1 bước" thủ công là chủ ý của người dùng nên không qua cổng khóa game.
        val autoRunning = AutoPlayController.state.value.isAutoPlaying
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // Fallback on Android 7-10 where AccessibilityService.takeScreenshot is unavailable
            if (autoRunning && !safetyGate.lockWithoutVision(activePkg)) return 700L
            if (cfg.autoOffPitchLife && handleAutonomousOffPitchLife(cfg)) return 720L
            val tapped = tryTapSafeMenuNode(cfg.autoRestOnLowEnergyHint)
            if (!tapped) dispatchCalibratedFootballGesture(cfg)
            return cfg.intervalMs.coerceAtMost(1100L)
        }

        val metrics = captureAndDetectHsv() ?: run {
            // When screenshot is throttled, still check fast off-pitch/menu nodes so bot stays responsive
            if (autoRunning && safetyGate.lockedPackage == null) return 480L
            if (cfg.autoOffPitchLife && handleAutonomousOffPitchLife(cfg)) return 620L
            if (tryTapSafeMenuNode(cfg.autoRestOnLowEnergyHint)) return 650L
            return max(420L, cfg.intervalMs.coerceAtMost(820L))
        }
        AutoPlayController.updateVisionMetrics(metrics)

        // Adaptive debounce: fast reaction on clear action/menu states, safer hold on transitions
        if (metrics.state == lastStableState) {
            sameStateCount++
        } else {
            lastStableState = metrics.state
            sameStateCount = 1
        }
        val requiredStableFrames = when (metrics.state) {
            LegacyGameState.ACTION_SHOOT,
            LegacyGameState.ACTION_DRIBBLE_OR_PASS,
            LegacyGameState.MENU_PLAY_MATCH,
            LegacyGameState.ACTION_BALL_SPIN_OR_CONTINUE -> 2
            LegacyGameState.SIMULATION -> 1
            LegacyGameState.UNKNOWN_TRANSITION -> 2
        }
        if (sameStateCount < requiredStableFrames && AutoPlayController.state.value.isAutoPlaying) {
            return 210L
        }

        if (autoRunning && metrics.state != LegacyGameState.UNKNOWN_TRANSITION &&
            !safetyGate.onRecognizedFrame(activePkg)
        ) {
            return 210L
        }
        if (metrics.state != LegacyGameState.UNKNOWN_TRANSITION) {
            confirmPendingLearn()
        }

        if (metrics.state != LegacyGameState.ACTION_SHOOT) {
            lastTapShotAtMs = 0L
        }
        val (w, h) = getScreenSizePx()
        val jitterRef = cfg.jitterPxRef

        lastStableState = null // mỗi thao tác cần khung hình mới

        return when (metrics.state) {
            LegacyGameState.MENU_PLAY_MATCH -> {
                val x = refX(360f, w)
                val y = refY(1140f, h)
                tapWithJitter(x, y, jitterRef, w, h, "[Menu] Bấm PLAY MATCH", "Vùng cam ${pct(metrics.orangePlayRatio)}%")
                1400L
            }
            LegacyGameState.SIMULATION -> {
                val now = System.currentTimeMillis()
                if (cfg.autoFastForwardSim && now - lastSimSpeedTapMs >= 3000L) {
                    lastSimSpeedTapMs = now
                    tapWithJitter(
                        refX(605f, w),
                        refY(1135f, h),
                        jitterRef,
                        w,
                        h,
                        "Tăng tốc mô phỏng (SIMULATION)",
                        "Chạm góc phải thanh điều khiển (Tím ${pct(metrics.purpleSimRatio)}%)",
                    )
                } else {
                    AutoPlayController.recordLog(
                        "Đang mô phỏng (SIMULATION)",
                        "Giữ nhịp quét nhanh (Tím ${pct(metrics.purpleSimRatio)}%)",
                        false,
                    )
                }
                280L
            }
            LegacyGameState.ACTION_SHOOT -> {
                handleShootTwoStage(cfg, metrics, w, h, jitterRef)
                1220L
            }
            LegacyGameState.ACTION_DRIBBLE_OR_PASS -> {
                handleDribbleOrPassTwoStage(cfg, w, h, jitterRef, metrics.yellowCircleRatio)
                930L
            }
            LegacyGameState.ACTION_BALL_SPIN_OR_CONTINUE -> {
                val x = refX(360f, w)
                val y = refY(640f, h)
                tapWithJitter(x, y, jitterRef, w, h, "Chạm xoáy bóng / Tiếp tục", "Sân xanh ${pct(metrics.greenPitchRatio)}%")
                320L
            }
            LegacyGameState.UNKNOWN_TRANSITION -> {
                if (autoRunning && safetyGate.lockedPackage == null) {
                    safetyGate.onUnknownFrame()
                    AutoPlayController.recordLog("Chờ nhận diện game", "Mở màn PLAY MATCH hoặc trận đấu để bot khóa đúng game", false)
                    return 680L
                }
                if (cfg.autoOffPitchLife && handleAutonomousOffPitchLife(cfg)) {
                    safetyGate.onProgress()
                    return 720L
                }
                if (tryTapSafeMenuNode(cfg.autoRestOnLowEnergyHint)) {
                    safetyGate.onProgress()
                    return 720L
                }
                if (autoRunning) {
                    when (safetyGate.onUnknownFrame()) {
                        BotSafetyGate.UnknownAction.WAIT -> return 360L
                        BotSafetyGate.UnknownAction.STOP -> {
                            AutoPlayController.setAutoPlaying(false, "Màn hình lạ quá lâu, bot tự dừng để an toàn")
                            return 800L
                        }
                        BotSafetyGate.UnknownAction.BLIND_TAP -> Unit
                    }
                }
                // Tự phục hồi: lệnh đã học → chuyển cảnh mặc định → chờ quét lại → dừng an toàn
                val screenKey = if (autoRunning) unknownScreenKey() else null
                val decision = screenKey?.let { selfHealing.nextDecision(it) }
                if (decision != null) {
                    if (decision.step == SelfHealingRecovery.Step.WAIT_AND_RESCAN) {
                        AutoPlayController.recordLog(
                            "Màn hình lạ: chờ quét lại",
                            "Lần thử ${decision.attempt}/${selfHealing.maxAttempts()} cho màn hình này",
                            false,
                        )
                        return decision.waitMs
                    }
                    if (decision.step == SelfHealingRecovery.Step.STOP) {
                        selfHealing.onRecognized()
                        AutoPlayController.setAutoPlaying(false, "Màn hình lạ quá lâu, bot tự dừng để an toàn")
                        return 800L
                    }
                }
                val learned = if (decision?.step == SelfHealingRecovery.Step.LEARNED_COMMAND) {
                    screenKey?.let { selfHealing.recall(it) }
                } else {
                    null
                }
                // Ported smart transition fallback (dùng lại cho cả lệnh đã học)
                tapWithJitter(
                    refX(360f, w),
                    refY(1120f, h),
                    jitterRef,
                    w,
                    h,
                    if (learned != null) "Lệnh đã học: chuyển cảnh" else "Chuyển cảnh: Second Half / Continue",
                    if (learned != null) "Đã dùng thành công ${learned.successCount} lần" else "Tọa độ (360, 1120) theo tỷ lệ",
                )
                delay(240L)
                tapWithJitter(
                    refX(360f, w),
                    refY(950f, h),
                    jitterRef,
                    w,
                    h,
                    "Chuyển cảnh: Phỏng vấn / Hội thoại",
                    "Tọa độ (360, 950) theo tỷ lệ",
                )
                if (screenKey != null && decision != null) {
                    pendingLearnKey = screenKey
                    AutoPlayController.recordLog(
                        if (learned != null) "Dùng lệnh đã học" else "Thử lệnh chuyển cảnh",
                        "Màn hình lạ • lần thử ${decision.attempt}/${selfHealing.maxAttempts()}",
                        false,
                    )
                }
                460L
            }
        }
    }

    /** Chữ ký màn hình lạ từ chữ đang hiển thị để nhận ra lần sau gặp lại. */
    private fun unknownScreenKey(): String {
        val root = rootInActiveWindow ?: return "blank"
        val texts = mutableListOf<String>()
        collectScreenContext(root, texts, mutableListOf())
        return SelfHealingRecovery.screenKey(texts)
    }

    /** Vừa thoát màn hình lạ: ghi nhớ lệnh chuyển cảnh vừa dùng nếu thành công. */
    private fun confirmPendingLearn() {
        selfHealing.onRecognized()
        val key = pendingLearnKey ?: return
        pendingLearnKey = null
        val changed = selfHealing.learn(
            screenKey = key,
            label = "Chuyển cảnh",
            firstRefX = 360f,
            firstRefY = 1120f,
            secondRefX = 360f,
            secondRefY = 950f,
        )
        if (changed) {
            getSharedPreferences(SELF_HEAL_PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_LEARNED_COMMANDS, selfHealing.encode())
                .apply()
            AutoPlayController.recordLog(
                "Đã học lệnh chuyển cảnh",
                "Lần sau gặp màn hình lạ này bot sẽ xử lý nhanh hơn",
                false,
            )
        }
    }

    /**
     * Independent off-pitch life brain:
     * 1) Infers player Energy/Health/Morale/Form from visible screen text
     * 2) Gathers all safe clickable choice cards/buttons
     * 3) Calls Gemini AI (text-only, cooldown-gated) or instant local utility scorer
     * 4) Records full Vietnamese rationale and executes the highest-career-benefit choice
     */
    private suspend fun handleAutonomousOffPitchLife(cfg: AutoPlayConfig): Boolean {
        val root = rootInActiveWindow ?: return false
        val allTexts = mutableListOf<String>()
        val candidates = mutableListOf<Pair<String, AccessibilityNodeInfo>>()
        collectScreenContext(root, allTexts, candidates)

        if (allTexts.isNotEmpty()) {
            val currentProfile = AutoPlayController.state.value.lifeProfile
            val updatedProfile = AutonomousDecisionBrain.inferProfileUpdates(allTexts, currentProfile)
            if (updatedProfile != currentProfile) {
                AutoPlayController.updateLifeProfile { updatedProfile }
            }
        }

        if (candidates.isEmpty()) return false
        val distinctOptions = candidates
            .distinctBy { it.first.lowercase().trim() }
            .take(8)
        val labels = distinctOptions.map { it.first }
        val profile = AutoPlayController.state.value.lifeProfile
        val rankedPriorities = StatUpgradeEngine.computeRankedPriorities(
            mode = cfg.statUpgradeMode,
            customOrder = cfg.customStatPriorityOrder,
            position = profile.position,
            age = profile.age,
            trophyHunterEnabled = cfg.trophyHunterEnabled,
            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
        )
        val analysis = AutonomousDecisionBrain.analyzeAllOptions(
            optionLabels = labels,
            profile = profile,
            allowLuxurySpend = cfg.allowLuxurySpend,
            trophyHunterMode = cfg.trophyHunterEnabled,
            targetClubName = cfg.targetClubName,
            prioritizeTop1Club = cfg.prioritizeTop1Club,
            healthyLifestyleOnly = cfg.healthyLifestyleOnly,
            autoStatUpgradeEnabled = cfg.autoStatUpgradeEnabled,
            rankedStatPriorities = rankedPriorities,
            screenContext = allTexts.joinToString(" | "),
        )
        val chosen = analysis.botDecision ?: return false
        val targetNode = distinctOptions.getOrNull(chosen.chosenIndex)?.second ?: return false

        AutoPlayController.recordAnalysis(analysis)
        val bounds = Rect()
        targetNode.getBoundsInScreen(bounds)
        val clicked = targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clicked) {
            AutoPlayController.recordGestureExecuted(
                "Chọn \"${chosen.chosenLabel.take(28)}\" (${chosen.source.labelVi})",
                chosen.reasonVi,
            )
            return true
        }
        if (bounds.width() > 4 && bounds.height() > 4) {
            dispatchTapAsyncFireForget(
                bounds.exactCenterX(),
                bounds.exactCenterY(),
                "Chọn \"${chosen.chosenLabel.take(28)}\" (${chosen.source.labelVi})",
                chosen.reasonVi,
            )
            return true
        }
        return false
    }

    private fun collectScreenContext(
        root: AccessibilityNodeInfo,
        textsOut: MutableList<String>,
        optionsOut: MutableList<Pair<String, AccessibilityNodeInfo>>,
    ) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 180) {
            visited++
            val node = queue.removeFirst()
            val rawText = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
                .joinToString(" ")
                .trim()

            if (rawText.isNotEmpty() && rawText.length <= 170) {
                if (textsOut.size < 60) textsOut.add(rawText)
                val clickable = findClickableAncestor(node)
                if (clickable != null && clickable.isEnabled && clickable.isVisibleToUser && !isUnsafeKeyword(rawText.lowercase())) {
                    val rect = Rect()
                    clickable.getBoundsInScreen(rect)
                    if (rect.width() >= 28 && rect.height() >= 24 && rawText.length >= 2) {
                        // Giữ trọn câu trả lời phỏng vấn (có thể dài) để không mất từ khóa quan hệ
                        optionsOut.add(rawText.take(140) to clickable)
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
    }

    /**
     * Intelligent two-stage shoot powered by AutonomousDecisionBrain:
     * 1) Inspects left vs right pitch openness (goalLeftGreenRatio vs goalRightGreenRatio) + fatigue
     * 2) Pulls DOWN from control circle (360, 990) with adaptive power & corner offset
     * 3) Waits 600ms and swipes giant pixel ball at screen center (360, 640) for opposite finesse curve
     */
    private suspend fun handleShootTwoStage(
        cfg: AutoPlayConfig,
        metrics: VisionMetrics,
        w: Float,
        h: Float,
        jitterRef: Int,
    ) {
        val profile = AutoPlayController.state.value.lifeProfile
        val useEntityCombo = cfg.autoEntityVision && metrics.entities.anyDetected

        if (useEntityCombo) {
            val balance = AutoPlayController.state.value.matchBalance
            val combo = FieldTacticalPlanner.planFromEntities(
                entities = metrics.entities,
                profile = profile,
                config = cfg,
                isYellowDribbleSignal = false,
                lastCornerWasRight = lastCornerWasRight,
                balance = balance,
            )
            AutoPlayController.recordComboPlan(combo)
            lastCornerWasRight = combo.aimOffsetRefX > 0

            AutoPlayController.recordDecision(
                BotDecision(
                    chosenIndex = if (combo.aimOffsetRefX > 0) 1 else 0,
                    chosenLabel = "${combo.action.shortBadge} ${combo.cornerLabelVi} (${combo.distanceMeters}m • ${combo.powerPercent}%)",
                    category = OptionCategory.CONTINUE_NEUTRAL,
                    utilityScore = combo.spectacleScore,
                    reasonVi = combo.reasonVi,
                    source = DecisionSource.LOCAL_BRAIN,
                ),
            )

            val startX = gestureOriginX(metrics, w)
            val startY = gestureOriginY(cfg, metrics, h)
            val endX = (startX + refX(combo.aimOffsetRefX.toFloat(), w)).coerceIn(16f, w - 16f)
            val endY = (startY + refY(combo.pullDownRefY, h)).coerceIn(16f, h - 16f)

            val isShotAction = !combo.shouldPassInstead && !combo.shouldDribbleFirst
            val tapShotFailedRecently = lastTapShotAtMs > 0L && System.currentTimeMillis() - lastTapShotAtMs < 3000L
            if (cfg.tapBallToFinish && isShotAction && !tapShotFailedRecently) {
                // "CHẠM BÓNG ĐỂ DỨT ĐIỂM": chạm đúng tâm vòng (bóng) để sút; xa >= 18m thì giữ lâu tích lực rồi thả
                lastTapShotAtMs = System.currentTimeMillis()
                val holdMs = if (combo.distanceMeters >= 18) (combo.swipeDurationMs * 2L).coerceIn(420L, 720L) else 0L
                val okTap = if (holdMs > 0L) {
                    holdAtAsync(
                        startX,
                        startY,
                        holdMs,
                        label = "Giữ tích lực dứt điểm ${combo.distanceMeters}m: ${combo.cornerLabelVi} • ${combo.powerPercent}%",
                        detail = "${metrics.entities.detectedSummaryVi} • ${combo.reasonVi}",
                    )
                } else {
                    tapWithJitter(
                        startX,
                        startY,
                        jitterRef,
                        w,
                        h,
                        "Chạm bóng dứt điểm ${combo.distanceMeters}m: ${combo.cornerLabelVi}",
                        "${combo.action.shortBadge} • chắc ${combo.certaintyPercent}% • ${combo.reasonVi}",
                    )
                }
                if (!okTap) return
                AutoPlayController.recordMatchShot(
                    lockerImpact = combo.lockerRoomImpact,
                    distanceMeters = combo.distanceMeters,
                    xGPercent = combo.xGPercent,
                    label = "${combo.action.shortBadge} (${combo.distanceMeters}m • chạm bóng)",
                    distanceBand = combo.distanceBand,
                )
                return
            }

            val ok1 = swipeLinearAsync(
                startX = startX,
                startY = startY,
                endX = endX,
                endY = endY,
                durationMs = combo.swipeDurationMs,
                label = "${combo.action.shortBadge} (~${combo.distanceMeters}m): ${combo.cornerLabelVi} • lực ${combo.powerPercent}%",
                detail = "${metrics.entities.detectedSummaryVi} • ${combo.reasonVi}",
            )
            if (!ok1) return

            if (combo.shouldPassInstead) {
                AutoPlayController.recordMatchPass(
                    lockerImpact = combo.lockerRoomImpact.coerceAtLeast(1),
                    distanceMeters = combo.distanceMeters,
                    xGPercent = combo.xGPercent,
                    label = "${combo.action.shortBadge} • ${combo.cornerLabelVi}",
                )
            } else if (!combo.shouldDribbleFirst) {
                AutoPlayController.recordMatchShot(
                    lockerImpact = combo.lockerRoomImpact,
                    distanceMeters = combo.distanceMeters,
                    xGPercent = combo.xGPercent,
                    label = "${combo.action.shortBadge} (${combo.distanceMeters}m)",
                    distanceBand = combo.distanceBand,
                )
            } else {
                AutoPlayController.recordMatchDribble(
                    distanceMeters = combo.distanceMeters,
                    label = "${combo.action.shortBadge} (${combo.distanceMeters}m)",
                )
            }

            delay(if (combo.shouldDribbleFirst || combo.shouldPassInstead) 320L else 390L)
            if ((!AutoPlayController.state.value.isAutoPlaying && loopJob?.isActive == true) || !isOnTarget()) return

            val ballCenterX = refX(360f, w)
            val ballCenterY = refY(640f, h)

            if (combo.needsSpinSwipe && !combo.shouldDribbleFirst && !combo.shouldPassInstead) {
                val spinEndX = (ballCenterX + refX(combo.curveRefPx, w)).coerceIn(16f, w - 16f)
                swipeLinearAsync(
                    startX = ballCenterX,
                    startY = ballCenterY,
                    endX = spinEndX,
                    endY = ballCenterY,
                    durationMs = 110L,
                    label = "${combo.action.shortBadge} (B2): Vuốt xoáy ${combo.distanceMeters}m • chắc ${combo.certaintyPercent}%",
                    detail = "Xoáy ${combo.spinPercent}% • Độ đẹp ${combo.spectacleScore}/99 • xG ${combo.xGPercent}%",
                )
            } else {
                tapWithJitter(
                    ballCenterX,
                    ballCenterY,
                    jitterRef,
                    w,
                    h,
                    "${combo.action.shortBadge} (B2): Xác nhận giữa sân",
                    when {
                        combo.action == ComboActionType.CROSS_INTO_BOX -> "Tạt bóng vào vòng cấm xa thủ môn"
                        combo.shouldPassInstead -> "Chuyền phối hợp giữ hòa khí phòng thay đồ"
                        combo.shouldDribbleFirst -> "Mở góc cho cú sút xa tiếp theo"
                        else -> "Chạm (360, 640)"
                    },
                )
            }
            return
        }

        val plan = AutonomousDecisionBrain.planSmartShot(
            metrics = metrics,
            profile = profile,
            config = cfg,
            lastCornerWasRight = lastCornerWasRight,
        )
        lastCornerWasRight = plan.aimOffsetRefX > 0

        AutoPlayController.recordDecision(
            BotDecision(
                chosenIndex = if (plan.aimOffsetRefX > 0) 1 else 0,
                chosenLabel = "${plan.effectiveSituation.labelVi} ${plan.cornerLabelVi} (${plan.effectivePowerPercent}%)",
                category = OptionCategory.CONTINUE_NEUTRAL,
                utilityScore = 95,
                reasonVi = plan.reasonVi,
                source = DecisionSource.LOCAL_BRAIN,
            ),
        )

        val startX = gestureOriginX(metrics, w)
        val startY = gestureOriginY(cfg, metrics, h)
        val endX = (startX + refX(plan.aimOffsetRefX.toFloat(), w)).coerceIn(16f, w - 16f)
        val endY = (startY + refY(plan.pullDownRefY, h)).coerceIn(16f, h - 16f)

        val ok1 = swipeLinearAsync(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = plan.swipeDurationMs,
            label = "${plan.effectiveSituation.labelVi} (B1): ${plan.cornerLabelVi} • lực ${plan.effectivePowerPercent}%",
            detail = plan.reasonVi,
        )
        if (!ok1) return
        if (plan.effectiveSituation != MatchSituationType.DRIBBLE) {
            AutoPlayController.recordMatchShot(0)
        }

        delay(if (plan.effectiveSituation == MatchSituationType.DRIBBLE) 360L else 450L)
        if ((!AutoPlayController.state.value.isAutoPlaying && loopJob?.isActive == true) || !isOnTarget()) return

        val ballCenterX = refX(360f, w)
        val ballCenterY = refY(640f, h)

        if (plan.needsSpinSwipe) {
            val spinEndX = (ballCenterX + refX(plan.curveRefPx, w)).coerceIn(16f, w - 16f)
            swipeLinearAsync(
                startX = ballCenterX,
                startY = ballCenterY,
                endX = spinEndX,
                endY = ballCenterY,
                durationMs = 110L,
                label = "${plan.effectiveSituation.labelVi} (B2): Vuốt xoáy giữa màn hình",
                detail = "Xoáy ${if (plan.curveRefPx < 0) "trái" else "phải"} (${plan.curveRefPx.toInt()}px)",
            )
        } else {
            tapWithJitter(
                ballCenterX,
                ballCenterY,
                jitterRef,
                w,
                h,
                "${plan.effectiveSituation.labelVi} (B2): Xác nhận giữa màn hình",
                "Chạm (360, 640) theo tỷ lệ",
            )
        }
    }

    /**
     * Port of Python handle_dribble_or_pass():
     * 1) Pull down from (360, 990) by ~95px with random X in [-30..30]
     * 2) Wait 500ms
     * 3) Tap center (360, 640)
     */
    private suspend fun handleDribbleOrPassTwoStage(
        cfg: AutoPlayConfig,
        w: Float,
        h: Float,
        jitterRef: Int,
        yellowRatio: Float,
    ) {
        val metrics = AutoPlayController.state.value.visionMetrics
        val profile = AutoPlayController.state.value.lifeProfile

        if (cfg.autoEntityVision && metrics.entities.anyDetected) {
            val balance = AutoPlayController.state.value.matchBalance
            val combo = FieldTacticalPlanner.planFromEntities(
                entities = metrics.entities,
                profile = profile,
                config = cfg,
                isYellowDribbleSignal = true,
                lastCornerWasRight = lastCornerWasRight,
                balance = balance,
            )
            AutoPlayController.recordComboPlan(combo)
            lastCornerWasRight = combo.aimOffsetRefX > 0

            val startX = gestureOriginX(metrics, w)
            val startY = gestureOriginY(cfg, metrics, h)
            val endX = (startX + refX(combo.aimOffsetRefX.toFloat(), w)).coerceIn(16f, w - 16f)
            val endY = (startY + refY(combo.pullDownRefY, h)).coerceIn(16f, h - 16f)

            val ok = swipeLinearAsync(
                startX = startX,
                startY = startY,
                endX = endX,
                endY = endY,
                durationMs = combo.swipeDurationMs,
                label = when {
                    combo.action == ComboActionType.CROSS_INTO_BOX -> "Tạt bóng vào cấm địa (Vòng vàng)"
                    combo.shouldPassInstead -> "${combo.action.shortBadge} (Vòng vàng): Chuyền cân bằng"
                    else -> "${combo.action.shortBadge} (Vòng vàng): Né địch mở góc"
                },
                detail = "${metrics.entities.detectedSummaryVi} • ${combo.reasonVi}",
            )
            if (!ok) return

            if (combo.shouldPassInstead) {
                AutoPlayController.recordMatchPass(
                    lockerImpact = combo.lockerRoomImpact.coerceAtLeast(1),
                    distanceMeters = combo.distanceMeters,
                    xGPercent = combo.xGPercent,
                    label = "${combo.action.shortBadge} (Vòng vàng)",
                )
            } else {
                AutoPlayController.recordMatchDribble(
                    distanceMeters = combo.distanceMeters,
                    label = "${combo.action.shortBadge} (Vòng vàng)",
                )
            }

            if (combo.shouldDribbleFirst && !combo.shouldPassInstead && cfg.dribbleForwardSteer) {
                // "KÉO ĐỂ DI CHUYỂN": thêm nhịp kéo thứ 2 cùng hướng để rê xa hơn;
                // bỏ chạm giữa màn hình vì "CHẠM BÓNG ĐỂ DỨT ĐIỂM" có thể vô tình sút mất bóng
                delay(140L)
                if ((!AutoPlayController.state.value.isAutoPlaying && loopJob?.isActive == true) || !isOnTarget()) return
                val pulseEndX = (startX + refX(combo.aimOffsetRefX * 0.6f, w)).coerceIn(16f, w - 16f)
                val pulseEndY = (startY + refY(combo.pullDownRefY * 0.8f, h)).coerceIn(16f, h - 16f)
                swipeLinearAsync(
                    startX = startX,
                    startY = startY,
                    endX = pulseEndX,
                    endY = pulseEndY,
                    durationMs = 190L,
                    label = "${combo.action.shortBadge} (Nhịp 2): Rê tiếp về phía khung thành",
                    detail = "Kéo chếch lên • né ${if (combo.aimOffsetRefX > 0) "phải" else "trái"} • ${combo.reasonVi}",
                )
                return
            }

            delay(340L)
            if ((!AutoPlayController.state.value.isAutoPlaying && loopJob?.isActive == true) || !isOnTarget()) return
            tapWithJitter(
                refX(360f, w),
                refY(640f, h),
                jitterRef,
                w,
                h,
                "${combo.action.shortBadge} (B2): Chốt hướng",
                when {
                    combo.action == ComboActionType.CROSS_INTO_BOX -> "Bóng tạt vào vòng cấm xa thủ môn"
                    combo.shouldPassInstead -> "Giữ hòa khí phòng thay đồ"
                    else -> "Sẵn sàng sút xa khi vào vùng thoáng"
                },
            )
            return
        }

        val plan = AutonomousDecisionBrain.planSmartShot(
            metrics = metrics,
            profile = profile,
            config = cfg,
            lastCornerWasRight = lastCornerWasRight,
            isYellowDribbleSignal = true,
        )
        lastCornerWasRight = plan.aimOffsetRefX > 0

        val startX = gestureOriginX(metrics, w)
        val startY = gestureOriginY(cfg, metrics, h)
        val endX = (startX + refX(plan.aimOffsetRefX.toFloat(), w)).coerceIn(16f, w - 16f)
        val endY = (startY + refY(plan.pullDownRefY, h)).coerceIn(16f, h - 16f)

        val ok = swipeLinearAsync(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = plan.swipeDurationMs,
            label = "${plan.effectiveSituation.labelVi} (B1): Lực ${plan.effectivePowerPercent}%",
            detail = "Vòng vàng ${pct(yellowRatio)}% • ${plan.reasonVi}",
        )
        if (!ok) return

        delay(360L)
        if ((!AutoPlayController.state.value.isAutoPlaying && loopJob?.isActive == true) || !isOnTarget()) return
        tapWithJitter(
            refX(360f, w),
            refY(640f, h),
            jitterRef,
            w,
            h,
            "${plan.effectiveSituation.labelVi} (B2): Xác nhận giữa màn hình",
            "Chạm (360, 640) theo tỷ lệ",
        )
    }

    private suspend fun captureAndDetectHsv(): VisionMetrics? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val screenshotResult = withTimeoutOrNull(1800L) { suspendCancellableCoroutine<ScreenshotResult?> { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            if (cont.isActive) cont.resume(screenshot)
                            else screenshot.hardwareBuffer.close()
                        }

                        override fun onFailure(errorCode: Int) {
                            if (errorCode != ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                                Log.w(TAG, "takeScreenshot failed: code=$errorCode")
                            }
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            } catch (e: Exception) {
                Log.w(TAG, "takeScreenshot threw", e)
                if (cont.isActive) cont.resume(null)
            }
        } } ?: return null

        return withContext(Dispatchers.Default) {
            val buffer = screenshotResult.hardwareBuffer
            var hwBitmap: Bitmap? = null
            var softBitmap: Bitmap? = null
            try {
                hwBitmap = Bitmap.wrapHardwareBuffer(buffer, screenshotResult.colorSpace)
                if (hwBitmap == null) return@withContext null
                softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                FootballLegacyVisionDetector.detect(softBitmap)
            } catch (e: Exception) {
                Log.w(TAG, "HSV bitmap analysis failed", e)
                null
            } finally {
                softBitmap?.recycle()
                hwBitmap?.recycle()
                buffer.close()
            }
        }
    }

    private fun tryTapSafeMenuNode(preferRestWhenLowEnergy: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val lowEnergyDetected = if (preferRestWhenLowEnergy) containsLowEnergyHint(root) else false

        val keywords = buildList {
            if (lowEnergyDetected) {
                addAll(listOf("nghỉ", "rest", "recover", "hồi phục", "sleep"))
            }
            addAll(
                listOf(
                    "play match", "tiếp tục", "continue", "next", "play", "bắt đầu", "start",
                    "xác nhận", "confirm", "đồng ý", "bỏ qua", "skip", "ok",
                    "ra sân", "trận đấu", "kick off", "second half", "claim", "nhận",
                ),
            )
        }

        val targetNode = findMatchingClickableNode(root, keywords) ?: return false
        val bounds = Rect()
        targetNode.getBoundsInScreen(bounds)
        val label = (targetNode.text?.toString() ?: targetNode.contentDescription?.toString() ?: "Nút game")
            .trim()
            .take(36)

        val clickedDirect = targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clickedDirect) {
            AutoPlayController.recordGestureExecuted("Chạm nút \"$label\"", "Tự động chuyển bước ($label)")
            return true
        }

        if (bounds.width() > 4 && bounds.height() > 4) {
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            dispatchTapAsyncFireForget(cx, cy, "Chạm nút \"$label\"", "Tọa độ (${cx.toInt()}, ${cy.toInt()})")
            return true
        }
        return false
    }

    private fun containsLowEnergyHint(node: AccessibilityNodeInfo, depth: Int = 0): Boolean {
        if (depth > 12) return false
        val text = (node.text?.toString() ?: "").lowercase()
        if (text.contains("energy") || text.contains("năng lượng") || text.contains("thể lực") || text.contains("mệt")) {
            val match = Regex("""\b([1-2]?[0-9]|3[0-4])\s*%""").find(text)
            if (match != null) return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (containsLowEnergyHint(child, depth + 1)) return true
        }
        return false
    }

    private fun findMatchingClickableNode(
        root: AccessibilityNodeInfo,
        keywords: List<String>,
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = Int.MAX_VALUE

        while (queue.isNotEmpty() && visited < 180) {
            visited++
            val node = queue.removeFirst()
            val rawText = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
                .joinToString(" ")
                .lowercase()
                .trim()

            if (rawText.isNotEmpty() && rawText.length <= 40 && !isUnsafeKeyword(rawText)) {
                val matchIdx = keywords.indexOfFirst { kw -> rawText == kw || hasWord(rawText, kw) }
                if (matchIdx >= 0) {
                    val clickable = findClickableAncestor(node)
                    if (clickable != null && clickable.isEnabled && clickable.isVisibleToUser) {
                        val rect = Rect()
                        clickable.getBoundsInScreen(rect)
                        if (rect.width() >= 24 && rect.height() >= 24 && matchIdx < bestScore) {
                            bestScore = matchIdx
                            bestNode = clickable
                        }
                    }
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return bestNode
    }

    private fun isUnsafeKeyword(text: String): Boolean {
        return hasWord(text, "buy") ||
            hasWord(text, "mua") ||
            hasWord(text, "pay") ||
            text.contains("thanh toán") ||
            hasWord(text, "purchase") ||
            hasWord(text, "subscribe") ||
            hasWord(text, "install") ||
            text.contains("watch ad") ||
            text.contains("quảng cáo") ||
            hasWord(text, "nạp") ||
            hasWord(text, "delete") ||
            hasWord(text, "xóa") ||
            hasWord(text, "uninstall") ||
            text.contains("gỡ cài đặt") ||
            hasWord(text, "retire") ||
            text.contains("giải nghệ")
    }

    private fun hasWord(text: String, keyword: String): Boolean {
        val escaped = Regex.escape(keyword)
        return Regex("""(?:^|[^\p{L}\p{N}])$escaped(?:$|[^\p{L}\p{N}])""").containsMatchIn(text)
    }

    private fun isLauncherPackage(pkg: String): Boolean {
        if (pkg.contains("launcher", ignoreCase = true)) return true
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching { packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName }.getOrNull()
        return resolved != null && resolved == pkg
    }

    private fun screenAsksForRealMoney(): Boolean {
        val root = rootInActiveWindow ?: return false
        val texts = mutableListOf<String>()
        collectScreenContext(root, texts, mutableListOf())
        return BotSafetyGate.looksLikeRealMoneyPrompt(texts)
    }

    private fun isOnTarget(): Boolean {
        val locked = safetyGate.lockedPackage ?: return true
        val activePkg = rootInActiveWindow?.packageName?.toString()
            ?: AutoPlayController.state.value.foregroundPackage
        return activePkg.isBlank() || activePkg == locked
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 4) {
            if (cur.isClickable) return cur
            cur = cur.parent
            depth++
        }
        return null
    }

    private suspend fun dispatchCalibratedFootballGesture(cfg: AutoPlayConfig) {
        val (screenW, screenH) = getScreenSizePx()
        val startX = cfg.ballOriginX * screenW
        val startY = cfg.ballOriginY * screenH

        val alternateRight = if (cfg.alternateCorners) (shotStepIndex % 2 == 0) else (cfg.targetX >= 0.5f)
        shotStepIndex++

        val resolvedTargetXNorm = if (cfg.alternateCorners) {
            val offsetFromCenter = max(0.12f, abs(cfg.targetX - 0.50f))
            if (alternateRight) (0.50f + offsetFromCenter).coerceAtMost(0.86f) else (0.50f - offsetFromCenter).coerceAtLeast(0.14f)
        } else {
            cfg.targetX
        }
        val targetX = resolvedTargetXNorm * screenW
        val targetY = cfg.targetY * screenH

        val powerScale = (cfg.powerPercent / 100f).coerceIn(0.40f, 1.0f)
        val rawDx = targetX - startX
        val rawDy = targetY - startY
        val endX = (startX + rawDx * powerScale).coerceIn(20f, screenW - 20f)
        val endY = (startY + rawDy * powerScale).coerceIn(20f, screenH - 20f)

        val curveSign = if (cfg.alternateCorners) {
            if (alternateRight) 1f else -1f
        } else {
            if (cfg.curvePercent >= 0) 1f else -1f
        }
        val curveMagnitude = abs(cfg.curvePercent) / 100f
        val pathLen = max(120f, hypot(endX - startX, endY - startY))

        val path = Path()
        val durationMs: Long
        val actionLabel: String
        val cornerText = if (alternateRight) "phải" else "trái"

        val effectiveSit = if (cfg.situation == MatchSituationType.AUTO_MIXED) {
            val cycle = listOf(
                MatchSituationType.OPEN_PLAY_SHOT,
                MatchSituationType.FREE_KICK,
                MatchSituationType.PENALTY,
                MatchSituationType.VOLLEY,
                MatchSituationType.DRIBBLE,
            )
            cycle[shotStepIndex % cycle.size]
        } else {
            cfg.situation
        }

        when (effectiveSit) {
            MatchSituationType.AUTO_MIXED, MatchSituationType.OPEN_PLAY_SHOT -> {
                val ctrlX = ((startX + endX) / 2f + curveSign * curveMagnitude * pathLen * 0.16f)
                    .coerceIn(16f, screenW - 16f)
                val ctrlY = (startY + endY) / 2f
                path.moveTo(startX, startY)
                path.quadTo(ctrlX, ctrlY, endX, endY)
                durationMs = (330L - (powerScale * 110L)).toLong().coerceIn(180L, 340L)
                actionLabel = "Sút chính diện góc $cornerText"
            }
            MatchSituationType.FREE_KICK -> {
                val ctrlX = ((startX + endX) / 2f + curveSign * curveMagnitude * pathLen * 0.42f)
                    .coerceIn(16f, screenW - 16f)
                val ctrlY = (startY + endY) / 2f
                path.moveTo(startX, startY)
                path.quadTo(ctrlX, ctrlY, endX, endY)
                durationMs = (480L - (powerScale * 170L)).toLong().coerceIn(240L, 480L)
                actionLabel = "Sút phạt xoáy góc $cornerText"
            }
            MatchSituationType.PENALTY -> {
                val ctrlX = ((startX + endX) / 2f + curveSign * curveMagnitude * pathLen * 0.14f)
                    .coerceIn(16f, screenW - 16f)
                val ctrlY = (startY + endY) / 2f
                path.moveTo(startX, startY)
                path.quadTo(ctrlX, ctrlY, endX, endY)
                durationMs = (340L - (powerScale * 120L)).toLong().coerceIn(180L, 360L)
                actionLabel = "Penalty góc cao $cornerText"
            }
            MatchSituationType.VOLLEY -> {
                val ctrlX = ((startX + endX) / 2f + curveSign * curveMagnitude * pathLen * 0.22f)
                    .coerceIn(16f, screenW - 16f)
                val ctrlY = (startY + endY) / 2f
                path.moveTo(startX, startY)
                path.quadTo(ctrlX, ctrlY, endX, endY)
                durationMs = (300L - (powerScale * 100L)).toLong().coerceIn(170L, 320L)
                actionLabel = "Vô lê góc $cornerText"
            }
            MatchSituationType.DRIBBLE -> {
                val weaveEndX = (startX + curveSign * min(screenW * 0.28f, pathLen * 0.55f))
                    .coerceIn(20f, screenW - 20f)
                val weaveEndY = (startY - min(screenH * 0.22f, pathLen * 0.45f))
                    .coerceIn(20f, screenH - 20f)
                val midX = ((startX + weaveEndX) / 2f - curveSign * screenW * 0.08f)
                    .coerceIn(16f, screenW - 16f)
                val midY = (startY + weaveEndY) / 2f
                path.moveTo(startX, startY)
                path.quadTo(midX, midY, weaveEndX, weaveEndY)
                durationMs = 380L
                actionLabel = "Rê bóng đổi hướng $cornerText"
            }
        }

        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val detail = "Lực ${cfg.powerPercent}% • Xoáy ${(curveSign * curveMagnitude * 100).toInt()}% • ${durationMs}ms"
        dispatchGestureAwait(gesture, actionLabel, detail)
    }

    private suspend fun tapWithJitter(
        baseX: Float,
        baseY: Float,
        jitterRef: Int,
        screenW: Float,
        screenH: Float,
        label: String,
        detail: String,
    ): Boolean {
        val jx = if (jitterRef > 0) Random.nextInt(-jitterRef, jitterRef + 1) * (screenW / REF_W) else 0f
        val jy = if (jitterRef > 0) Random.nextInt(-jitterRef, jitterRef + 1) * (screenH / REF_H) else 0f
        val rx = (baseX + jx).coerceIn(10f, screenW - 10f)
        val ry = (baseY + jy).coerceIn(10f, screenH - 10f)
        val path = Path().apply { moveTo(rx, ry) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 65L))
            .build()
        return dispatchGestureAwait(gesture, label, detail)
    }

    private suspend fun swipeLinearAsync(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        label: String,
        detail: String,
    ): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(80L)))
            .build()
        return dispatchGestureAwait(gesture, label, detail)
    }

    /** Giữ một điểm (press-hold-release) để tích lực sút rồi thả — "SEGURA PARA CARREGAR · SOLTE PARA CHUTAR". */
    private suspend fun holdAtAsync(
        x: Float,
        y: Float,
        durationMs: Long,
        label: String,
        detail: String,
    ): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(120L, 1500L)))
            .build()
        return dispatchGestureAwait(gesture, label, detail)
    }

    private suspend fun dispatchGestureAwait(
        gesture: GestureDescription,
        label: String,
        detail: String,
    ): Boolean = withTimeoutOrNull(4000L) { suspendCancellableCoroutine<Boolean> { cont ->
        if (!isOnTarget()) {
            if (cont.isActive) cont.resume(false)
            return@suspendCancellableCoroutine
        }
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    AutoPlayController.recordGestureExecuted(label, detail)
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    AutoPlayController.recordLog("Thao tác bị hủy", "Có thể người dùng vừa chạm màn hình", false)
                    if (cont.isActive) cont.resume(false)
                }
            },
            null,
        )
        if (!accepted) {
            Log.w(TAG, "dispatchGesture rejected by system")
            if (cont.isActive) cont.resume(false)
        }
    } } ?: false

    private fun dispatchTapAsyncFireForget(x: Float, y: Float, label: String, detail: String) {
        if (!isOnTarget()) return
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 65L))
            .build()
        dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    AutoPlayController.recordGestureExecuted(label, detail)
                }
            },
            null,
        )
    }

    /** Tự định vị: ưu tiên tâm vòng điều khiển (đỏ/vàng) thật trên màn hình, thiếu thì dùng tỷ lệ mặc định. */
    private fun gestureOriginX(metrics: VisionMetrics, w: Float): Float =
        if (metrics.controlCenterDetected) {
            (metrics.controlCenterX * w).coerceIn(w * 0.30f, w * 0.70f)
        } else {
            refX(360f, w)
        }

    private fun gestureOriginY(cfg: AutoPlayConfig, metrics: VisionMetrics, h: Float): Float =
        if (metrics.controlCenterDetected) {
            (metrics.controlCenterY * h).coerceIn(h * 0.66f, h * 0.88f)
        } else {
            cfg.ballOriginY.coerceIn(0.60f, 0.88f) * h
        }

    private fun refX(x720: Float, screenW: Float): Float = (x720 / REF_W) * screenW
    private fun refY(y1280: Float, screenH: Float): Float = (y1280 / REF_H) * screenH
    private fun pct(ratio: Float): Int = (ratio * 100f).toInt().coerceIn(0, 100)

    private fun getScreenSizePx(): Pair<Float, Float> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            val dm = DisplayMetrics()
            val display = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            @Suppress("DEPRECATION")
            display?.getRealMetrics(dm)
            val w = if (dm.widthPixels > 0) dm.widthPixels.toFloat() else 720f
            val h = if (dm.heightPixels > 0) dm.heightPixels.toFloat() else 1280f
            w to h
        }
    }

    companion object {
        private const val TAG = "GameA11yService"
        private const val REF_W = 720f
        private const val REF_H = 1280f
        private const val SELF_HEAL_PREFS = "playforge_self_heal"
        private const val KEY_LEARNED_COMMANDS = "learned_commands_v1"
        @Volatile var instance: GameAccessibilityService? = null
    }
}
