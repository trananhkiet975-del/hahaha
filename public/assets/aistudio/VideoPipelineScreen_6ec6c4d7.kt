package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.GameBlueprint
import com.example.model.PipelineStage
import com.example.model.parseHexColor
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import com.example.ui.viewmodel.PipelineUiState
import kotlin.math.roundToInt

@Composable
fun VideoPipelineScreen(
    state: PipelineUiState,
    onVideoPicked: (android.net.Uri) -> Unit,
    onPromptChange: (String) -> Unit,
    onStartAnalysis: () -> Unit,
    onOpenGeneratedInSandbox: (GameBlueprint) -> Unit,
    onReset: () -> Unit,
) {
    // Zero-permission Android Photo Picker (VideoOnly) per Google Play policy
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onVideoPicked(uri)
            }
        },
    )

    val isBusy = state.stage == PipelineStage.EXTRACTING_FRAMES ||
        state.stage == PipelineStage.ANALYZING_AI ||
        state.stage == PipelineStage.BUILDING_RULES

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pipeline Phân tích Video",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Trích xuất hình ảnh, hành động người chơi và tự động sinh quy tắc game.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.frames.isNotEmpty() || state.generatedBlueprint != null) {
                        OutlinedButton(onClick = onReset, enabled = !isBusy) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Đặt lại", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // 4-Stage Pipeline Progress Stepper
            item {
                PipelineStepperCard(stage = state.stage)
            }

            // Video Selector Card
            item {
                Surface(
                    color = SurfaceSlate,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(ElectricCyan.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.VideoFile, contentDescription = null, tint = ElectricCyan)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = state.metadata?.displayName ?: "Chọn video gameplay",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = state.metadata?.let {
                                            "${it.width}×${it.height} • ${it.durationMs / 1000}s • Chuyển động TB ${(state.averageMotion * 100).roundToInt()}%"
                                        } ?: "Hỗ trợ MP4 / WebM qua trình chọn phương tiện hệ thống",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.frames.isEmpty()) ElectricCyan else SurfaceElevated,
                                contentColor = if (state.frames.isEmpty()) MaterialTheme.colorScheme.onPrimary else ElectricCyan,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pick_video_button"),
                        ) {
                            Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.frames.isEmpty()) "Chọn video từ thiết bị" else "Chọn video khác", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Extracted Keyframes Strip + Motion Delta Telemetry
            if (state.frames.isNotEmpty()) {
                item {
                    Surface(
                        color = SurfaceSlate,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OutlineSubtle.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Khung hình trích xuất (${state.frames.size} frame)",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(state.frames, key = { it.index }) { frame ->
                                    Column(
                                        modifier = Modifier.width(118.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Image(
                                            bitmap = frame.bitmap.asImageBitmap(),
                                            contentDescription = "Khung hình ${frame.index + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(72.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.dp, OutlineSubtle, RoundedCornerShape(10.dp)),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "${frame.timestampMs / 1000.0}s",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = "${(frame.motionScore * 100).roundToInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CyberAmber,
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { frame.motionScore.coerceIn(0f, 1f) },
                                            color = CyberAmber,
                                            trackColor = OutlineSubtle.copy(alpha = 0.4f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(50)),
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = state.userPrompt,
                                onValueChange = onPromptChange,
                                label = { Text("Ghi chú bổ sung (tùy chọn)") },
                                placeholder = { Text("VD: Ưu tiên né chướng ngại, tăng tốc độ bắn...") },
                                minLines = 2,
                                maxLines = 3,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pipeline_prompt_input"),
                            )

                            Button(
                                onClick = onStartAnalysis,
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("analyze_video_button"),
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(state.stage.labelVi)
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Phân tích & Sinh trò chơi tự động", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Streaming Preview during AI synthesis
            item {
                AnimatedVisibility(visible = isBusy && state.streamingSnippet.isNotBlank()) {
                    Surface(
                        color = Color(0xFF070C18),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("LUỒNG DỮ LIỆU AI (JSON TRỰC TIẾP)", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = state.streamingSnippet,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldMint,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Error Card
            if (state.errorMessage != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            // Generated Blueprint Summary Card
            val generated = state.generatedBlueprint
            if (generated != null) {
                item {
                    Surface(
                        color = SurfaceSlate,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, EmeraldMint.copy(alpha = 0.7f), RoundedCornerShape(22.dp)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldMint)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Đã tạo: ${generated.title}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = EmeraldMint,
                                )
                            }
                            Text(generated.sourceSummary, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillBadge(generated.genreEnum().labelVi, ElectricCyan)
                                PillBadge("${generated.rules.size} quy tắc", CyberAmber)
                                PillBadge("${generated.visualElements.size} phần tử", EmeraldMint)
                            }
                            if (state.modelUsed.isNotBlank()) {
                                Text(
                                    text = "Mô hình xử lý: ${state.modelUsed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            // Quick extracted elements preview
                            generated.visualElements.take(4).forEach { el ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceElevated)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(el.colorHex, ElectricCyan)),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${el.label} (${el.categoryEnum().labelVi})",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${(el.confidence * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberAmber,
                                    )
                                }
                            }

                            Button(
                                onClick = { onOpenGeneratedInSandbox(generated) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldMint,
                                    contentColor = MaterialTheme.colorScheme.onTertiary,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("launch_generated_sandbox_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Chơi thử & Gỡ lỗi ngay", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineStepperCard(stage: PipelineStage) {
    val steps = listOf(
        1 to "Trích xuất frame",
        2 to "Phân tích AI",
        3 to "Sinh quy tắc",
        4 to "Sẵn sàng",
    )
    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OutlineSubtle.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            steps.forEach { (idx, label) ->
                val done = stage.stepIndex >= idx
                val active = stage.stepIndex == idx && stage != PipelineStage.READY
                val color = when {
                    stage == PipelineStage.ERROR && idx == 1 -> SignalCoral
                    done -> ElectricCyan
                    else -> OutlineSubtle
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (done) color.copy(alpha = 0.2f) else SurfaceElevated)
                            .border(1.5.dp, if (active) CyberAmber else color, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = idx.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) CyberAmber else color,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PillBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
