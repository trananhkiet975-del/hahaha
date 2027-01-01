package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.autoplay.AutoPlayController
import com.example.autoplay.AutoPlayRuntimeState
import com.example.autoplay.MatchEventRecord
import com.example.autoplay.MatchEventType
import com.example.autoplay.ShotDistanceBand
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchAnalyticsCard(
    runtime: AutoPlayRuntimeState,
    modifier: Modifier = Modifier,
) {
    val bal = runtime.matchBalance
    val history = runtime.matchHistory
    val bondHistory = runtime.bondHistory
    val shotEvents = remember(history) { history.filter { it.type == MatchEventType.SHOT } }
    val avgXg = remember(shotEvents) {
        val withXg = shotEvents.filter { it.xGPercent > 0 }
        if (withXg.isEmpty()) 0 else withXg.map { it.xGPercent }.average().toInt()
    }
    val bandCounts = remember(shotEvents) {
        ShotDistanceBand.entries.associateWith { band ->
            shotEvents.count { it.distanceBand == band }
        }
    }

    Surface(
        color = SurfaceSlate,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, CyberAmber.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = CyberAmber, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Thống kê trận đấu thời gian thực", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = bal.lockerRoomStatusVi,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bal.needsPassToProtectLockerRoom) SignalCoral else EmeraldMint,
                        )
                    }
                }
                IconButton(
                    onClick = { AutoPlayController.resetMatchBalance() },
                    modifier = Modifier.testTag("reset_match_analytics_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = "Đặt lại thống kê trận đấu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // KPI row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiMiniTile("Cú sút", "${bal.shotsTaken}", SignalCoral, Modifier.weight(1f))
                KpiMiniTile("Chuyền", "${bal.passesMade}", ElectricCyan, Modifier.weight(1f))
                KpiMiniTile("Rê né", "${runtime.dribbleCombosCount}", CyberAmber, Modifier.weight(1f))
                KpiMiniTile("xG TB", if (avgXg > 0) "$avgXg%" else "--", EmeraldMint, Modifier.weight(1f))
            }

            // Pass / Shoot Balance Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Tỷ lệ Chuyền ${bal.passPercent}% / Sút ${bal.shootPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Mục tiêu chuyền: ${bal.targetPassPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                }
                LinearProgressIndicator(
                    progress = { (bal.passPercent / 100f).coerceIn(0f, 1f) },
                    color = if (bal.needsPassToProtectLockerRoom) SignalCoral else EmeraldMint,
                    trackColor = SignalCoral.copy(alpha = 0.25f),
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                )
            }

            // Locker Room Bond Sparkline
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Xu hướng điểm Phòng thay đồ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${runtime.lifeProfile.teammateBond}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint,
                        fontWeight = FontWeight.Bold,
                    )
                }
                BondSparkline(
                    points = bondHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }

            // Distance Band Breakdown
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Phân bố cự ly dứt điểm",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ShotDistanceBand.entries.forEach { band ->
                        val count = bandCounts[band] ?: 0
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.border(1.dp, OutlineSubtle.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                        ) {
                            Text(
                                text = "${band.rangeMetersVi}: $count",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (count > 0) CyberAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // Recent Match Event Log
            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .padding(12.dp),
                ) {
                    Text(
                        text = "Chưa có dữ liệu trận đấu. Khi Bot hoạt động (hoặc mô phỏng trong Radar), biểu đồ & nhật ký sẽ cập nhật trực tiếp tại đây.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = "Diễn biến gần nhất (${history.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    history.take(6).forEach { event ->
                        MatchEventRow(event)
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun BondSparkline(points: List<Int>, modifier: Modifier = Modifier) {
    val linePath = remember { Path() }
    val stroke = remember { Stroke(width = 4f, cap = StrokeCap.Round) }
    val lineColor = EmeraldMint
    val gridColor = OutlineSubtle.copy(alpha = 0.35f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Horizontal reference lines (50%, 80%)
        drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(0f, h * 0.2f), Offset(w, h * 0.2f), strokeWidth = 1.5f)

        val safePoints = if (points.size >= 2) points else listOf(points.firstOrNull() ?: 74, points.firstOrNull() ?: 74)
        linePath.reset()
        val stepX = w / (safePoints.size - 1).coerceAtLeast(1)
        safePoints.forEachIndexed { idx, value ->
            val norm = (value.coerceIn(0, 100)) / 100f
            val x = idx * stepX
            val y = h - norm * h
            if (idx == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        drawPath(linePath, color = lineColor, style = stroke)

        val lastVal = safePoints.last().coerceIn(0, 100) / 100f
        drawCircle(color = lineColor, radius = 6f, center = Offset(w, h - lastVal * h))
    }
}

@Composable
private fun MatchEventRow(event: MatchEventRecord) {
    val color = when (event.type) {
        MatchEventType.SHOT -> SignalCoral
        MatchEventType.PASS -> ElectricCyan
        MatchEventType.DRIBBLE -> CyberAmber
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
            Text(
                text = event.type.labelVi,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            text = buildString {
                append(event.label)
                if (event.xGPercent > 0) append(" • xG ${event.xGPercent}%")
                if (event.lockerImpact != 0) {
                    append(" • PTD ${if (event.lockerImpact > 0) "+" else ""}${event.lockerImpact}")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = event.timestamp,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
