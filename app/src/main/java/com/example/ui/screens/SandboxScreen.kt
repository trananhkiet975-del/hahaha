package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.engine.GameSimulationEngine
import com.example.engine.ManualInput
import com.example.model.GameBlueprint
import com.example.model.TestMode
import com.example.ui.components.RuleDebuggerPanel
import com.example.ui.components.SandboxGameCanvas
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate

@Composable
fun SandboxScreen(
    blueprint: GameBlueprint?,
    isSaving: Boolean,
    onBlueprintChange: (GameBlueprint) -> Unit,
    onSaveTuning: () -> Unit,
    onResetToOriginal: () -> Unit,
    onRunEnded: (blueprintId: String, score: Long, mode: TestMode) -> Unit,
    onGoToPipeline: () -> Unit,
) {
    if (blueprint == null) {
        EmptySandboxPrompt(onGoToPipeline = onGoToPipeline)
        return
    }

    val engine = remember(blueprint.id.ifBlank { blueprint.title }) {
        GameSimulationEngine().also { it.reset(blueprint) }
    }
    var simState by remember(engine) { mutableStateOf(engine.state) }
    var testMode by remember(engine) { mutableStateOf(blueprint.lastTestModeEnum()) }
    var isRunning by remember(engine) { mutableStateOf(true) }
    var debugOverlayEnabled by remember { mutableStateOf(true) }
    var scoreReportedForRun by remember(engine) { mutableStateOf(false) }

    // Manual input state
    var moveX by remember { mutableFloatStateOf(0f) }
    var dragX by remember { mutableStateOf<Float?>(null) }
    var dragY by remember { mutableStateOf<Float?>(null) }
    var pendingJump by remember { mutableStateOf(false) }
    var pendingShoot by remember { mutableStateOf(false) }
    var pendingDash by remember { mutableStateOf(false) }
    var pendingShield by remember { mutableStateOf(false) }

    val latestBlueprint by rememberUpdatedState(blueprint)
    val latestMode by rememberUpdatedState(testMode)
    val latestOnRunEnded by rememberUpdatedState(onRunEnded)

    // Real-time 60fps simulation loop
    LaunchedEffect(engine, isRunning, testMode) {
        if (!isRunning || testMode == TestMode.STEP) return@LaunchedEffect
        var lastFrameNs = withFrameNanos { it }
        while (true) {
            val nowNs = withFrameNanos { it }
            val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.008f, 0.05f)
            lastFrameNs = nowNs

            val input = ManualInput(
                moveX = moveX,
                dragTargetX = dragX,
                dragTargetY = dragY,
                jumpPressed = pendingJump,
                shootPressed = pendingShoot,
                dashPressed = pendingDash,
                shieldPressed = pendingShield,
            )
            pendingJump = false
            pendingShoot = false
            pendingDash = false
            pendingShield = false

            val next = engine.step(dt, latestBlueprint, latestMode, input)
            simState = next
            if (next.gameOver && !scoreReportedForRun) {
                scoreReportedForRun = true
                latestOnRunEnded(latestBlueprint.id, next.score, latestMode)
            }
        }
    }

    fun restartRun() {
        engine.reset(blueprint)
        simState = engine.state
        scoreReportedForRun = false
        isRunning = true
    }

    fun stepOnce() {
        val next = engine.step(0.05f, blueprint, TestMode.STEP, ManualInput())
        simState = next
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 820.dp

        if (isWide) {
            // Canonical Tablet/Expanded Side-by-Side Layout: Game Arena | Live Debugger
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SandboxHeader(blueprint = blueprint, debugOverlayEnabled = debugOverlayEnabled, onToggleDebug = { debugOverlayEnabled = !debugOverlayEnabled })
                    ModeSelector(mode = testMode, onSelectMode = {
                        testMode = it
                        if (it == TestMode.STEP) isRunning = false else isRunning = true
                    })
                    SandboxGameCanvas(
                        blueprint = blueprint,
                        simState = simState,
                        mode = testMode,
                        debugOverlayEnabled = debugOverlayEnabled,
                        onManualDragTarget = { x, y -> dragX = x; dragY = y },
                        onRestart = ::restartRun,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3.6f),
                    )
                    TransportControls(
                        isRunning = isRunning,
                        testMode = testMode,
                        onToggleRun = { isRunning = !isRunning },
                        onStep = ::stepOnce,
                        onRestart = ::restartRun,
                    )
                    if (testMode == TestMode.MANUAL) {
                        ManualControlDeck(
                            onMoveLeft = { moveX = -1f },
                            onMoveRight = { moveX = 1f },
                            onStopMove = { moveX = 0f },
                            onJump = { pendingJump = true },
                            onShoot = { pendingShoot = true },
                            onDash = { pendingDash = true },
                            onShield = { pendingShield = true },
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    RuleDebuggerPanel(
                        blueprint = blueprint,
                        simState = simState,
                        isSaving = isSaving,
                        onBlueprintChange = onBlueprintChange,
                        onSaveTuning = onSaveTuning,
                        onResetToOriginal = onResetToOriginal,
                        onClearLogs = {
                            engine.clearLogs()
                            simState = engine.state
                        },
                    )
                }
            }
        } else {
            // Compact Phone Vertical Flow: Arena + Controls + Live Debugger
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SandboxHeader(
                    blueprint = blueprint,
                    debugOverlayEnabled = debugOverlayEnabled,
                    onToggleDebug = { debugOverlayEnabled = !debugOverlayEnabled },
                )

                ModeSelector(
                    mode = testMode,
                    onSelectMode = {
                        testMode = it
                        isRunning = it != TestMode.STEP
                    },
                )

                SandboxGameCanvas(
                    blueprint = blueprint,
                    simState = simState,
                    mode = testMode,
                    debugOverlayEnabled = debugOverlayEnabled,
                    onManualDragTarget = { x, y -> dragX = x; dragY = y },
                    onRestart = ::restartRun,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp),
                )

                TransportControls(
                    isRunning = isRunning,
                    testMode = testMode,
                    onToggleRun = { isRunning = !isRunning },
                    onStep = ::stepOnce,
                    onRestart = ::restartRun,
                )

                if (testMode == TestMode.MANUAL) {
                    ManualControlDeck(
                        onMoveLeft = { moveX = -1f },
                        onMoveRight = { moveX = 1f },
                        onStopMove = { moveX = 0f },
                        onJump = { pendingJump = true },
                        onShoot = { pendingShoot = true },
                        onDash = { pendingDash = true },
                        onShield = { pendingShield = true },
                    )
                }

                RuleDebuggerPanel(
                    blueprint = blueprint,
                    simState = simState,
                    isSaving = isSaving,
                    onBlueprintChange = onBlueprintChange,
                    onSaveTuning = onSaveTuning,
                    onResetToOriginal = onResetToOriginal,
                    onClearLogs = {
                        engine.clearLogs()
                        simState = engine.state
                    },
                )

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SandboxHeader(
    blueprint: GameBlueprint,
    debugOverlayEnabled: Boolean,
    onToggleDebug: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = blueprint.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${blueprint.genreEnum().labelVi} • ${blueprint.rules.count { it.enabled }}/${blueprint.rules.size} quy tắc đang bật",
                style = MaterialTheme.typography.bodySmall,
                color = ElectricCyan,
            )
        }
        FilterChip(
            selected = debugOverlayEnabled,
            onClick = onToggleDebug,
            label = { Text("Debug", maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("toggle_debug_overlay_chip"),
        )
    }
}

@Composable
private fun ModeSelector(
    mode: TestMode,
    onSelectMode: (TestMode) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        TestMode.entries.forEachIndexed { index, m ->
            SegmentedButton(
                selected = mode == m,
                onClick = { onSelectMode(m) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = TestMode.entries.size),
                modifier = Modifier.testTag("sandbox_mode_${m.name.lowercase()}"),
            ) {
                Text(m.labelVi, maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun TransportControls(
    isRunning: Boolean,
    testMode: TestMode,
    onToggleRun: () -> Unit,
    onStep: () -> Unit,
    onRestart: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onToggleRun,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) CyberAmber else EmeraldMint,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("sandbox_play_pause_button"),
        ) {
            Icon(if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(if (isRunning) "Tạm dừng" else "Chạy tiếp", fontWeight = FontWeight.Bold)
        }
        if (testMode == TestMode.STEP || !isRunning) {
            Button(
                onClick = onStep,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceElevated,
                    contentColor = ElectricCyan,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("sandbox_step_button"),
            ) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Bước tiếp")
                Spacer(Modifier.width(4.dp))
                Text("+1 Tick")
            }
        }
        FilledTonalIconButton(
            onClick = onRestart,
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = SurfaceElevated),
            modifier = Modifier
                .size(48.dp)
                .testTag("sandbox_reset_run_button"),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Chạy lại từ đầu", tint = ElectricCyan)
        }
    }
}

@Composable
private fun ManualControlDeck(
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onStopMove: () -> Unit,
    onJump: () -> Unit,
    onShoot: () -> Unit,
    onDash: () -> Unit,
    onShield: () -> Unit,
) {
    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Điều khiển trực tiếp (hoặc kéo ngón tay trên màn hình game)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onMoveLeft() },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("manual_left"),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = ElectricCyan),
                    contentPadding = PaddingValues(0.dp),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Sang trái") }
                Button(
                    onClick = onStopMove,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = MaterialTheme.colorScheme.onSurface),
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Dừng", style = MaterialTheme.typography.labelLarge) }
                Button(
                    onClick = { onMoveRight() },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("manual_right"),
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = ElectricCyan),
                    contentPadding = PaddingValues(0.dp),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Sang phải") }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onShoot, modifier = Modifier.weight(1f).height(48.dp).testTag("manual_shoot"), contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Filled.GpsFixed, contentDescription = "Bắn", modifier = Modifier.size(18.dp))
                }
                Button(onClick = onJump, modifier = Modifier.weight(1f).height(48.dp).testTag("manual_jump"), colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint, contentColor = MaterialTheme.colorScheme.onTertiary), contentPadding = PaddingValues(0.dp)) {
                    Text("Nhảy", fontWeight = FontWeight.Bold)
                }
                Button(onClick = onDash, modifier = Modifier.weight(1f).height(48.dp).testTag("manual_dash"), colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = MaterialTheme.colorScheme.onSecondary), contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Filled.Bolt, contentDescription = "Lướt", modifier = Modifier.size(18.dp))
                }
                Button(onClick = onShield, modifier = Modifier.weight(1f).height(48.dp).testTag("manual_shield"), colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = ElectricCyan), contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Filled.Shield, contentDescription = "Khiên", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptySandboxPrompt(onGoToPipeline: () -> Unit) {
    val preview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_sandbox_1798471004288)
    } else null
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = SurfaceSlate,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = R.drawable.img_empty_sandbox_1798471004288,
                    contentDescription = "Chưa chọn trò chơi để thử nghiệm",
                    placeholder = preview,
                    error = preview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Text("Chưa có trò chơi đang mở", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Hãy phân tích một video gameplay hoặc chọn một bản thiết kế trong Kho game để chơi thử và gỡ lỗi quy tắc.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onGoToPipeline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.height(50.dp),
                ) {
                    Icon(Icons.Filled.VideoLibrary, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Tạo game từ video", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
