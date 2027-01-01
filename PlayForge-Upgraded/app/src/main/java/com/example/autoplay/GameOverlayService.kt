package com.example.autoplay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class GameOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    private var hudContainer: LinearLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var expandedPanel: LinearLayout? = null
    private var bubbleText: TextView? = null
    private var bubbleContainer: LinearLayout? = null
    private var statusText: TextView? = null
    private var togglePlayBtn: TextView? = null
    private var situationBtn: TextView? = null
    private var calibratorBtn: TextView? = null
    private var isExpanded = false

    private var ballDot: TextView? = null
    private var ballDotParams: WindowManager.LayoutParams? = null
    private var targetDot: TextView? = null
    private var targetDotParams: WindowManager.LayoutParams? = null
    private var isDraggingDot = false
    private var lastNotificationStatus: String = ""

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        AutoPlayController.loadConfigIfNeeded(this)
        ensureNotificationChannel()
        startAsForeground()

        if (!Settings.canDrawOverlays(this)) {
            AutoPlayController.recordLog("Thiếu quyền nổi", "Hãy cấp quyền hiển thị trên ứng dụng khác", false)
            stopSelf()
            return
        }

        attachHudOverlay()
        AutoPlayController.setOverlayRunning(true)

        serviceScope.launch {
            AutoPlayController.state.collect { state ->
                refreshHud(state)
                updateNotification(state)
                if (state.isCalibratorVisible) {
                    showCalibratorDots(state.config)
                } else {
                    hideCalibratorDots()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                AutoPlayController.setAutoPlaying(false, "Đã dừng nút nổi")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY -> {
                AutoPlayController.toggleAutoPlaying()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        AutoPlayController.setAutoPlaying(false, "Nút nổi đã tắt")
        AutoPlayController.setOverlayRunning(false)
        hideCalibratorDots()
        removeHudOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val notification = buildNotification(AutoPlayController.state.value)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PlayForge Tự chơi",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Hiển thị trạng thái nút nổi tự động chơi Football Legacy"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: AutoPlayRuntimeState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, GameOverlayService::class.java).setAction(ACTION_TOGGLE_PLAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, GameOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val trophyTag = if (state.config.trophyHunterEnabled) " • 🏆 Săn cúp" else ""
        val status = if (state.isAutoPlaying) {
            "Đang tự chơi • Hợp nhất 1-trong-1$trophyTag (${state.actionsExecuted} lượt)"
        } else {
            "Đang chờ$trophyTag • ${state.lastActionLabel}"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("PlayForge Auto-Play")
            .setContentText(status)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (state.isAutoPlaying) "Tạm dừng" else "Bắt đầu",
                toggleIntent,
            )
            .addAction(0, "Tắt nút nổi", stopIntent)
            .build()
    }

    private fun updateNotification(state: AutoPlayRuntimeState) {
        val statusKey = "${state.isAutoPlaying}|${state.config.situation.name}|${state.config.trophyHunterEnabled}|${state.actionsExecuted}|${state.lastActionLabel}"
        if (statusKey == lastNotificationStatus) return
        lastNotificationStatus = statusKey
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHudOverlay() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            minimumHeight = dp(48)
            minimumWidth = dp(48)
            background = roundedBg(Color.parseColor("#E60F172A"), Color.parseColor("#00E5FF"), 28f, 2f)
            elevation = dp(8).toFloat()
        }
        val bText = TextView(this).apply {
            text = "▶ 0"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            contentDescription = "Nút nổi PlayForge Tự chơi"
        }
        bubble.addView(bText)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = roundedBg(Color.parseColor("#F00F172A"), Color.parseColor("#334155"), 18f, 1.5f)
            layoutParams = LinearLayout.LayoutParams(dp(230), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            elevation = dp(10).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "PlayForge Auto"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val collapseBtn = TextView(this).apply {
            text = "Thu gọn"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setOnClickListener { toggleExpanded() }
        }
        header.addView(title)
        header.addView(collapseBtn)

        val sText = TextView(this).apply {
            text = "Sẵn sàng"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(4), 0, dp(8))
            maxLines = 2
        }

        val playBtn = makePanelButton("▶ BẮT ĐẦU TỰ CHƠI", "#00E5FF", "#020617").apply {
            setOnClickListener {
                val started = AutoPlayController.toggleAutoPlaying()
                if (started) {
                    // Collapse slightly so the player gets a clear view of the game field
                    isExpanded = false
                    expandedPanel?.visibility = View.GONE
                }
            }
        }
        val singleBtn = makePanelButton("⚡ Chạy 1 lượt ngay", "#1E293B", "#F8FAFC").apply {
            setOnClickListener { AutoPlayController.triggerSingleActionNow() }
        }
        val sitBtn = makePanelButton("⚡ Hợp nhất 1-trong-1: BẬT", "#1E293B", "#FFB300").apply {
            setOnClickListener { AutoPlayController.enableUnifiedAllInOne(this@GameOverlayService) }
        }
        val calBtn = makePanelButton("Đặt điểm bóng / góc", "#1E293B", "#2EE59D").apply {
            setOnClickListener {
                val cur = AutoPlayController.state.value.isCalibratorVisible
                AutoPlayController.setCalibratorVisible(!cur)
            }
        }
        val closeBtn = makePanelButton("Tắt nút nổi", "#3F1D24", "#FF8A80").apply {
            setOnClickListener { stopSelf() }
        }

        panel.addView(header)
        panel.addView(sText)
        panel.addView(playBtn, spacedLp())
        panel.addView(singleBtn, spacedLp())
        panel.addView(sitBtn, spacedLp())
        panel.addView(calBtn, spacedLp())
        panel.addView(closeBtn, spacedLp())

        root.addView(bubble)
        root.addView(panel)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isDragging = true
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    safeUpdateLayout(root, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        toggleExpanded()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(root, params)
        hudContainer = root
        hudParams = params
        bubbleContainer = bubble
        bubbleText = bText
        expandedPanel = panel
        statusText = sText
        togglePlayBtn = playBtn
        situationBtn = sitBtn
        calibratorBtn = calBtn
    }

    private fun toggleExpanded() {
        isExpanded = !isExpanded
        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
    }

    private fun refreshHud(state: AutoPlayRuntimeState) {
        val accent = when {
            state.isAutoPlaying -> Color.parseColor("#2EE59D")
            !state.isAccessibilityConnected -> Color.parseColor("#FFB300")
            else -> Color.parseColor("#00E5FF")
        }
        bubbleContainer?.background = roundedBg(Color.parseColor("#EB0B1425"), accent, 28f, 2f)
        bubbleText?.text = if (state.isAutoPlaying) {
            "⏸ ${state.actionsExecuted}"
        } else {
            "▶ ${state.actionsExecuted}"
        }
        val trophyPrefix = if (state.config.trophyHunterEnabled) "🏆 " else ""
        val healthyPrefix = if (state.config.healthyLifestyleOnly) "🌿 " else ""
        val topStatTag = if (state.config.autoStatUpgradeEnabled) {
            val topAttr = StatUpgradeEngine.computeRankedPriorities(
                mode = state.config.statUpgradeMode,
                customOrder = state.config.customStatPriorityOrder,
                position = state.lifeProfile.position,
                age = state.lifeProfile.age,
                trophyHunterEnabled = state.config.trophyHunterEnabled,
                healthyLifestyleOnly = state.config.healthyLifestyleOnly,
            ).firstOrNull()
            topAttr?.let { " • ${state.lifeProfile.position.code}:⬆${it.shortCode}" } ?: ""
        } else {
            ""
        }
        val entityTag = if (state.config.autoEntityVision && state.visionMetrics.entities.anyDetected) {
            "\n${state.visionMetrics.entities.detectedSummaryVi}"
        } else {
            ""
        }
        val comboTag = state.lastComboPlan?.let { " • ${it.action.shortBadge}(${it.distanceMeters}m)" } ?: ""
        val balanceTag = if (state.config.balancePassShootEnabled) {
            val bal = state.matchBalance
            if (bal.needsPassToProtectLockerRoom) " • ⚠C:${bal.passPercent}%" else " • 🤝C:${bal.passPercent}%"
        } else {
            ""
        }
        statusText?.text = when {
            !state.isAccessibilityConnected -> "Chưa bật Dịch vụ Trợ năng!"
            state.lastDecision != null -> "$trophyPrefix$healthyPrefix[${state.visionMetrics.state.labelVi}]$comboTag$topStatTag$balanceTag$entityTag\n${state.lastDecision.chosenLabel}"
            else -> "$trophyPrefix$healthyPrefix[${state.visionMetrics.state.labelVi}]$comboTag$topStatTag$balanceTag$entityTag\n${state.lastActionLabel} • ${state.actionsExecuted} lượt"
        }
        togglePlayBtn?.apply {
            if (state.isAutoPlaying) {
                text = "⏸ TẠM DỪNG TỰ CHƠI"
                background = roundedBg(Color.parseColor("#2EE59D"), Color.parseColor("#2EE59D"), 12f, 0f)
                setTextColor(Color.parseColor("#022C22"))
            } else {
                text = "▶ BẮT ĐẦU TỰ CHƠI"
                background = roundedBg(Color.parseColor("#00E5FF"), Color.parseColor("#00E5FF"), 12f, 0f)
                setTextColor(Color.parseColor("#020617"))
            }
        }
        val unifiedReady = state.config.isAllInOneEnabled && state.config.autoOffPitchLife && state.config.autoFastForwardSim
        situationBtn?.text = if (unifiedReady) "⚡ Hợp nhất 1-trong-1: ĐANG BẬT" else "⚡ Bật lại Hợp nhất 1-trong-1"
        calibratorBtn?.text = if (state.isCalibratorVisible) "Ẩn điểm căn bóng/góc" else "Đặt điểm bóng / góc"
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showCalibratorDots(cfg: AutoPlayConfig) {
        val (w, h) = getScreenSizePx()
        if (ballDot == null) {
            val dotSize = dp(48)
            val dot = TextView(this).apply {
                text = "Bóng"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#020617"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Color.parseColor("#CC00E5FF"), Color.WHITE, 24f, 2f)
            }
            val p = WindowManager.LayoutParams(
                dotSize,
                dotSize,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (cfg.ballOriginX * w - dotSize / 2f).toInt()
                y = (cfg.ballOriginY * h - dotSize / 2f).toInt()
            }
            attachDotDragListener(dot, p, dotSize, w, h) { cx, cy ->
                AutoPlayController.updateConfig(this) { c ->
                    c.copy(
                        ballOriginX = cx / w,
                        ballOriginY = cy / h,
                        calibrationPreset = CalibrationPreset.CUSTOM.name,
                    )
                }
            }
            windowManager.addView(dot, p)
            ballDot = dot
            ballDotParams = p
        } else if (!isDraggingDot) {
            val dot = ballDot
            val p = ballDotParams
            if (dot != null && p != null) {
                val dotSize = dp(48)
                val nx = (cfg.ballOriginX * w - dotSize / 2f).toInt().coerceIn(0, (w - dotSize).toInt().coerceAtLeast(0))
                val ny = (cfg.ballOriginY * h - dotSize / 2f).toInt().coerceIn(0, (h - dotSize).toInt().coerceAtLeast(0))
                if (p.x != nx || p.y != ny) {
                    p.x = nx
                    p.y = ny
                    safeUpdateLayout(dot, p)
                }
            }
        }
        if (targetDot == null) {
            val dotSize = dp(48)
            val dot = TextView(this).apply {
                text = "Góc"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#020617"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBg(Color.parseColor("#CCFFB300"), Color.WHITE, 24f, 2f)
            }
            val p = WindowManager.LayoutParams(
                dotSize,
                dotSize,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (cfg.targetX * w - dotSize / 2f).toInt().coerceIn(0, (w - dotSize).toInt().coerceAtLeast(0))
                y = (cfg.targetY * h - dotSize / 2f).toInt().coerceIn(0, (h - dotSize).toInt().coerceAtLeast(0))
            }
            attachDotDragListener(dot, p, dotSize, w, h) { cx, cy ->
                AutoPlayController.updateConfig(this) { c ->
                    c.copy(
                        targetX = cx / w,
                        targetY = cy / h,
                        calibrationPreset = CalibrationPreset.CUSTOM.name,
                    )
                }
            }
            windowManager.addView(dot, p)
            targetDot = dot
            targetDotParams = p
        } else if (!isDraggingDot) {
            val dot = targetDot
            val p = targetDotParams
            if (dot != null && p != null) {
                val dotSize = dp(48)
                val nx = (cfg.targetX * w - dotSize / 2f).toInt().coerceIn(0, (w - dotSize).toInt().coerceAtLeast(0))
                val ny = (cfg.targetY * h - dotSize / 2f).toInt().coerceIn(0, (h - dotSize).toInt().coerceAtLeast(0))
                if (p.x != nx || p.y != ny) {
                    p.x = nx
                    p.y = ny
                    safeUpdateLayout(dot, p)
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDotDragListener(
        view: View,
        params: WindowManager.LayoutParams,
        dotSize: Int,
        screenW: Float,
        screenH: Float,
        onMoved: (centerX: Float, centerY: Float) -> Unit,
    ) {
        var initX = 0
        var initY = 0
        var rawStartX = 0f
        var rawStartY = 0f
        val maxX = (screenW - dotSize).toInt().coerceAtLeast(0)
        val maxY = (screenH - dotSize).toInt().coerceAtLeast(0)
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isDraggingDot = true
                    initX = params.x
                    initY = params.y
                    rawStartX = event.rawX
                    rawStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (initX + (event.rawX - rawStartX).toInt()).coerceIn(0, maxX)
                    params.y = (initY + (event.rawY - rawStartY).toInt()).coerceIn(0, maxY)
                    safeUpdateLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDraggingDot = false
                    onMoved(params.x + dotSize / 2f, params.y + dotSize / 2f)
                    true
                }
                else -> false
            }
        }
    }

    private fun hideCalibratorDots() {
        ballDot?.let { runCatching { windowManager.removeView(it) } }
        targetDot?.let { runCatching { windowManager.removeView(it) } }
        ballDot = null
        ballDotParams = null
        targetDot = null
        targetDotParams = null
    }

    private fun removeHudOverlay() {
        hudContainer?.let { runCatching { windowManager.removeView(it) } }
        hudContainer = null
        hudParams = null
    }

    private fun safeUpdateLayout(view: View, params: WindowManager.LayoutParams) {
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun makePanelButton(label: String, bgHex: String, fgHex: String): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(fgHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            minimumHeight = dp(48)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = roundedBg(Color.parseColor(bgHex), Color.parseColor("#334155"), 12f, 1f)
        }
    }

    private fun spacedLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(6) }
    }

    private fun roundedBg(fillColor: Int, strokeColor: Int, radiusDp: Float, strokeDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dpFloat(radiusDp)
            if (strokeDp > 0f) {
                setStroke(dpFloat(strokeDp).toInt().coerceAtLeast(1), strokeColor)
            }
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    ).toInt()

    private fun dpFloat(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        resources.displayMetrics,
    )

    private fun getScreenSizePx(): Pair<Float, Float> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            val dm = DisplayMetrics()
            val display = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            @Suppress("DEPRECATION")
            display?.getRealMetrics(dm)
            val w = if (dm.widthPixels > 0) dm.widthPixels.toFloat() else 1080f
            val h = if (dm.heightPixels > 0) dm.heightPixels.toFloat() else 2400f
            w to h
        }
    }

    companion object {
        private const val CHANNEL_ID = "playforge_overlay_channel"
        private const val NOTIFICATION_ID = 7041
        const val ACTION_TOGGLE_PLAY = "com.example.autoplay.ACTION_TOGGLE_PLAY"
        const val ACTION_STOP = "com.example.autoplay.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, GameOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GameOverlayService::class.java))
        }
    }
}
