package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PillBadge
import com.example.ui.components.PitchLines
import com.example.ui.components.PlayForgeBackdrop
import com.example.ui.components.PlayForgeHeroShape
import com.example.ui.components.TrophyConquestPanel
import com.example.ui.theme.AmberEmber
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.OnAmber
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Trophy Conquest Bot hub: focused exclusively on 100% trophy checklist,
 * stage-by-stage optimal career roadmap, and Top Clubs & Stars rankings.
 * (3D Shot Lab is integrated directly inside Radar Hợp Nhất 1-trong-1.)
 */
@Composable
fun FootballCoachScreen(
    isEmbedded: Boolean = false,
) {
    PlayForgeBackdrop {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (isEmbedded) 8.dp else 10.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!isEmbedded) {
                    item { CoachHeroHeader() }
                }
                item { TrophyConquestPanel() }
            }
        }
    }
}

@Composable
private fun CoachHeroHeader() {
    val shape = PlayForgeHeroShape
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(CyberAmber.copy(alpha = 0.24f), SurfaceSlate, Color(0xFF121D36)),
                ),
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        CyberAmber.copy(alpha = 0.85f),
                        CyberAmber.copy(alpha = 0.15f),
                        OutlineSubtle.copy(alpha = 0.35f),
                    ),
                ),
                shape,
            ),
    ) {
        PitchLines(modifier = Modifier.matchParentSize(), tint = CyberAmber, alpha = 0.10f)
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(CyberAmber, AmberEmber)))
                        .border(1.dp, CyberAmber.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = OnAmber,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "TROPHY CONQUEST",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberAmber,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                    Text(
                        text = "Bot Danh hiệu",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = "Checklist 100% cúp, lộ trình tối ưu theo tuổi & bảng xếp hạng CLB / Ngôi sao — tất cả trong một màn hình.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PillBadge(text = "Checklist 100%", color = EmeraldMint, modifier = Modifier.weight(1f))
                PillBadge(text = "Lộ trình tuổi", color = ElectricCyan, modifier = Modifier.weight(1f))
                PillBadge(text = "CLB & Sao", color = CyberAmber, modifier = Modifier.weight(1f))
            }
        }
    }
}
