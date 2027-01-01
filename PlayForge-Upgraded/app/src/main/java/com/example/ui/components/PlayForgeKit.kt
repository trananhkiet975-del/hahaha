package com.example.ui.components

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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.OnCyan
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Shared "Midnight Stadium" building blocks used by the PlayForge screens.
 * Keeping them in one place gives every card, button and badge the same
 * radius, contrast and motion language.
 */

val PlayForgeHeroShape = RoundedCornerShape(26.dp)
val PlayForgeCardShape = RoundedCornerShape(22.dp)

/** Full-screen dark backdrop with three soft accent glows (cyan / amber / mint). */
@Composable
fun PlayForgeBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1226), MidnightBg, Color(0xFF070C18)),
                ),
            )
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricCyan.copy(alpha = 0.16f), ElectricCyan.copy(alpha = 0f)),
                        center = Offset(size.width * 0.10f, 0f),
                        radius = size.width * 1.0f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(CyberAmber.copy(alpha = 0.08f), CyberAmber.copy(alpha = 0f)),
                        center = Offset(size.width * 0.95f, size.height * 0.28f),
                        radius = size.width * 0.85f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(EmeraldMint.copy(alpha = 0.07f), EmeraldMint.copy(alpha = 0f)),
                        center = Offset(size.width * 0.35f, size.height * 0.98f),
                        radius = size.width * 0.95f,
                    ),
                )
            },
        content = content,
    )
}

/** Decorative football-pitch line art for hero cards. Purely visual. */
@Composable
fun PitchLines(
    modifier: Modifier = Modifier,
    tint: Color = ElectricCyan,
    alpha: Float = 0.12f,
) {
    Canvas(modifier = modifier) {
        val line = tint.copy(alpha = alpha)
        val stroke = 1.25.dp.toPx()
        val centerX = size.width * 0.84f
        val centerY = size.height * 0.52f
        drawLine(
            color = line,
            start = Offset(centerX, -size.height * 0.2f),
            end = Offset(centerX, size.height * 1.2f),
            strokeWidth = stroke,
        )
        drawCircle(
            color = line,
            radius = size.height * 0.44f,
            center = Offset(centerX, centerY),
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = line,
            radius = 5.dp.toPx(),
            center = Offset(centerX, centerY),
            style = Stroke(width = stroke),
        )
        drawRect(
            color = line,
            topLeft = Offset(centerX - size.width * 0.42f, centerY - size.height * 0.2f),
            size = Size(size.width * 0.3f, size.height * 0.4f),
            style = Stroke(width = stroke),
        )
    }
}

/** Glass-style card with a vertical surface gradient and an accent-tinted border. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color = ElectricCyan,
    shape: Shape = PlayForgeCardShape,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accent.copy(alpha = 0.55f),
            OutlineSubtle.copy(alpha = 0.35f),
            accent.copy(alpha = 0.10f),
        ),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF17223B), SurfaceSlate)))
            .border(1.dp, borderBrush, shape)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** Icon badge + optional mono eyebrow + title (+ subtitle) with optional trailing slot. */
@Composable
fun SectionTitle(
    icon: ImageVector,
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.32f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            if (eyebrow != null) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

/** Small compact pill label (status, count, metric). */
@Composable
fun PillBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.13f))
            .border(1.dp, color.copy(alpha = 0.36f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Soft breathing dot used for live / active indicators. */
@Composable
fun PulseDot(
    color: Color,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val pulse by transition.animateFloat(
        initialValue = if (animated) 0.35f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )
    Box(
        modifier = modifier
            .size(10.dp)
            .drawBehind {
                drawCircle(
                    color = color.copy(alpha = pulse * 0.30f),
                    radius = size.minDimension / 2f,
                )
                drawCircle(
                    color = color.copy(alpha = pulse),
                    radius = size.minDimension / 4.2f,
                )
            },
    )
}

/** Primary CTA with a horizontal accent gradient. Minimum touch height 54dp. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    colors: List<Color> = listOf(ElectricCyan, EmeraldMint),
    contentColor: Color = OnCyan,
    enabled: Boolean = true,
    height: Dp = 54.dp,
) {
    val shape = RoundedCornerShape(16.dp)
    val brush = if (enabled) {
        Brush.horizontalGradient(colors)
    } else {
        Brush.horizontalGradient(listOf(SurfaceElevated, SurfaceElevated))
    }
    Row(
        modifier = modifier
            .heightIn(min = height)
            .clip(shape)
            .background(brush)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) contentColor else TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) contentColor else TextMuted,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Secondary action with a tinted surface and accent outline. Minimum touch height 48dp. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = ElectricCyan,
    enabled: Boolean = true,
    height: Dp = 48.dp,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .heightIn(min = height)
            .clip(shape)
            .background(accent.copy(alpha = if (enabled) 0.12f else 0.05f))
            .border(1.dp, accent.copy(alpha = if (enabled) 0.42f else 0.18f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) accent else TextMuted,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
