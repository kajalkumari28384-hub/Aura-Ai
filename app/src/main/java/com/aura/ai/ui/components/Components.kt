package com.aura.ai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.ai.ui.theme.AuraColors
import kotlin.math.sin

// ---------------------------------------------------------------- scaffolding

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AuraTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    // Capture before TopAppBar: its `actions` slot shadows the parameter name.
    val trailingActions: @Composable () -> Unit = actions
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = AuraColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = AuraColors.Cyan,
                    )
                }
            }
        },
        actions = { trailingActions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = AuraColors.Background,
        ),
    )
}

// ---------------------------------------------------------------- glass cards

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accent: Color = AuraColors.Cyan,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val border by animateColorAsState(
        targetValue = if (onClick != null) accent.copy(alpha = 0.55f) else AuraColors.GlassBorder,
        label = "cardBorder",
    )
    Column(
        modifier = modifier
            .shadow(12.dp, shape, spotColor = accent.copy(alpha = 0.25f))
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0x1FFFFFFF),
                        Color(0x0AFFFFFF),
                        AuraColors.Surface.copy(alpha = 0.85f),
                    ),
                ),
            )
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = AuraColors.Cyan,
        letterSpacing = 1.5.sp,
        modifier = modifier.padding(vertical = 6.dp),
    )
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
fun AuraButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accent: Color = AuraColors.Cyan,
    danger: Boolean = false,
) {
    val base = if (danger) AuraColors.Danger else accent
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) base.copy(alpha = 0.16f) else Color(0x10FFFFFF))
            .border(
                1.dp,
                if (enabled) base.copy(alpha = 0.7f) else Color(0x22FFFFFF),
                RoundedCornerShape(14.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (enabled) base else AuraColors.TextMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) AuraColors.TextPrimary else AuraColors.TextMuted,
        )
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = AuraColors.TextPrimary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AuraColors.TextSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

// ---------------------------------------------------------------- energy orb

/** Animated AI energy orb. [amplitude] 0..1 drives the pulse when listening. */
@Composable
fun EnergyOrb(
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    amplitude: Float = 0f,
    active: Boolean = true,
    accent: Color = AuraColors.Cyan,
    secondary: Color = AuraColors.Purple,
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "orbPhase",
    )
    val breath by animateFloatAsState(
        targetValue = if (active) 1f else 0.75f,
        animationSpec = tween(600),
        label = "orbBreath",
    )
    val amp = amplitude.coerceIn(0f, 1f)

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseRadius = this.size.minDimension / 2f

        // Outer rotating arc
        drawArc(
            color = accent.copy(alpha = 0.85f),
            startAngle = (phase * 57.29f) % 360f,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = baseRadius * 0.07f, cap = StrokeCap.Round),
            topLeft = Offset(baseRadius * 0.08f, baseRadius * 0.08f),
            size = androidx.compose.ui.geometry.Size(
                baseRadius * 1.84f,
                baseRadius * 1.84f,
            ),
        )
        drawArc(
            color = secondary.copy(alpha = 0.8f),
            startAngle = ((phase * 57.29f) + 150f) % 360f,
            sweepAngle = 90f,
            useCenter = false,
            style = Stroke(width = baseRadius * 0.055f, cap = StrokeCap.Round),
            topLeft = Offset(baseRadius * 0.18f, baseRadius * 0.18f),
            size = androidx.compose.ui.geometry.Size(
                baseRadius * 1.64f,
                baseRadius * 1.64f,
            ),
        )

        // Glow halo
        val haloRadius = baseRadius * (0.72f + 0.06f * sin(phase) + 0.18f * amp) * breath
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondary.copy(alpha = 0.55f + 0.3f * amp),
                    accent.copy(alpha = 0.25f),
                    Color.Transparent,
                ),
            ),
            radius = haloRadius * 1.7f,
            center = Offset(cx, cy),
        )

        // Core
        val coreRadius = baseRadius * (0.44f + 0.10f * amp) * breath
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE9FBFF),
                    accent.copy(alpha = 0.95f),
                    secondary.copy(alpha = 0.9f),
                ),
                center = Offset(cx - coreRadius * 0.3f, cy - coreRadius * 0.3f),
                radius = coreRadius * 1.4f,
            ),
            radius = coreRadius,
            center = Offset(cx, cy),
        )

        // Orbiting dot
        val dotAngle = phase
        val orbitR = baseRadius * 0.86f
        drawCircle(
            color = Color(0xFFBDF6FF),
            radius = baseRadius * 0.075f,
            center = Offset(cx + orbitR * kotlin.math.cos(dotAngle), cy + orbitR * kotlin.math.sin(dotAngle)),
        )
    }
}

/** Real-time voice visualisation driven by recogniser RMS values. */
@Composable
fun VoiceWave(
    modifier: Modifier = Modifier,
    amplitude: Float,
    active: Boolean,
    bars: Int = 28,
) {
    val smoothed by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "waveAmp",
    )
    val transition = rememberInfiniteTransition(label = "wave")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
        label = "waveDrift",
    )

    Canvas(modifier = modifier.fillMaxWidth().height(56.dp)) {
        val w = size.width
        val h = size.height
        val gap = w / bars
        for (i in 0 until bars) {
            val centerBias = 1f - kotlin.math.abs(i - bars / 2f) / (bars / 2f)
            val idle = (sin((i * 0.6f) + drift * 0.1f) * 0.5f + 0.5f) * 0.22f
            val level = if (active) {
                (idle + smoothed * centerBias * 1.25f).coerceIn(0.06f, 1f)
            } else {
                idle * 0.6f + 0.06f
            }
            val barH = h * level
            val x = i * gap + gap / 2f
            val color = if (i % 3 == 0) AuraColors.Purple else AuraColors.Cyan
            drawLine(
                color = color.copy(alpha = 0.35f + 0.65f * level),
                start = Offset(x, h / 2f - barH / 2f),
                end = Offset(x, h / 2f + barH / 2f),
                strokeWidth = gap * 0.42f,
                cap = StrokeCap.Round,
            )
        }
    }
}

// ---------------------------------------------------------------- dialog

@Composable
fun ConfirmDialog(
    question: String,
    detail: String?,
    onConfirm: () -> Unit,
    onDecline: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDecline,
        containerColor = AuraColors.SurfaceHigh,
        title = { Text("Confirmation required", color = AuraColors.Warning, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(question, color = AuraColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(detail, color = AuraColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Manual control always wins — Decline se action cancel ho jayega.",
                    color = AuraColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onConfirm) {
                Text("Allow", color = AuraColors.Success, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDecline) {
                Text("Decline", color = AuraColors.Danger)
            }
        },
    )
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(AuraColors.Cyan.copy(alpha = 0.10f))
                .border(1.dp, AuraColors.Cyan.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = AuraColors.Cyan, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = AuraColors.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = AuraColors.TextSecondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
