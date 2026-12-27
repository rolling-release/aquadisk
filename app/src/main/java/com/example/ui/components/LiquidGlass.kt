package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidGlassTokens

/**
 * Atmospheric refractive canvas rendered behind all Liquid Glass surfaces.
 * Uses subtle drifting radial caustic light orbs with optional hardware blur on Android 12+.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalLiquidGlassTokens.current
    val infiniteTransition = rememberInfiniteTransition(label = "caustic_orbs")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(tokens.backdropStart, tokens.backdropEnd)
                )
            )
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.fillMaxSize().blur(48.dp)
        } else {
            Modifier.fillMaxSize()
        }

        Canvas(modifier = blurModifier) {
            val w = size.width
            val h = size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.orbPrimary, Color.Transparent),
                    center = Offset(w * (0.2f + drift * 0.14f), h * (0.14f + drift * 0.05f)),
                    radius = w * 0.72f
                ),
                center = Offset(w * (0.2f + drift * 0.14f), h * (0.14f + drift * 0.05f)),
                radius = w * 0.72f
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.orbSecondary, Color.Transparent),
                    center = Offset(w * (0.85f - drift * 0.12f), h * (0.44f + drift * 0.06f)),
                    radius = w * 0.65f
                ),
                center = Offset(w * (0.85f - drift * 0.12f), h * (0.44f + drift * 0.06f)),
                radius = w * 0.65f
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tokens.orbTertiary, Color.Transparent),
                    center = Offset(w * (0.3f + drift * 0.1f), h * (0.82f - drift * 0.05f)),
                    radius = w * 0.6f
                ),
                center = Offset(w * (0.3f + drift * 0.1f), h * (0.82f - drift * 0.05f)),
                radius = w * 0.6f
            )
        }

        content()
    }
}

/**
 * Core Liquid Glass Material 3 container with specular rim lighting,
 * top-edge liquid sheen highlight, and refractive translucent body.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    elevated: Boolean = false,
    accentTint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalLiquidGlassTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.7f),
        label = "glass_press"
    )

    val fillColor = when {
        accentTint != null -> accentTint.copy(alpha = if (tokens.isDark) 0.14f else 0.12f)
        elevated -> tokens.glassFillElevated
        else -> tokens.glassFill
    }

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accentTint?.copy(alpha = 0.55f) ?: tokens.glassBorderTop,
            accentTint?.copy(alpha = 0.25f) ?: tokens.glassBorderMid,
            tokens.glassBorderBottom
        )
    )

    Surface(
        modifier = modifier
            .scale(pressScale)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = fillColor,
        tonalElevation = if (elevated) 4.dp else 1.dp,
        border = BorderStroke(1.1.dp, borderBrush)
    ) {
        Box(
            modifier = Modifier.drawBehind {
                // Subtle top-edge liquid specular reflection band
                val sheenBrush = Brush.verticalGradient(
                    colors = listOf(
                        tokens.glassInnerSheen,
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.35f
                )
                drawRoundRect(
                    brush = sheenBrush,
                    cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx())
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

@Composable
fun LiquidGlassPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    leadingDotColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val tokens = LocalLiquidGlassTokens.current
    val shape = RoundedCornerShape(50)
    val baseModifier = if (onClick != null) {
        modifier.minimumInteractiveComponentSize()
    } else {
        modifier
    }

    Surface(
        modifier = baseModifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = tint.copy(alpha = if (tokens.isDark) 0.16f else 0.12f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.15f))
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor)
                )
                Spacer(modifier = Modifier.width(7.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (tokens.isDark) tint.copy(alpha = 0.95f) else tint
            )
        }
    }
}

@Composable
fun GlassSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        trailing?.invoke()
    }
}

@Composable
fun MonoTelemetryBadge(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 10.dp
) {
    val tokens = LocalLiquidGlassTokens.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (tokens.isDark) {
            Color.Black.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        border = BorderStroke(0.75.dp, tokens.glassBorderBottom)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 7.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MaterialTheme.typography.labelSmall.fontFamily
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
