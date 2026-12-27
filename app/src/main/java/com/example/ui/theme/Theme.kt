package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class LiquidGlassTokens(
    val isDark: Boolean,
    val backdropStart: Color,
    val backdropEnd: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val orbTertiary: Color,
    val glassFill: Color,
    val glassFillElevated: Color,
    val glassBorderTop: Color,
    val glassBorderMid: Color,
    val glassBorderBottom: Color,
    val glassInnerSheen: Color,
    val statusReady: Color,
    val statusCaution: Color
)

private val DarkLiquidGlassTokens = LiquidGlassTokens(
    isDark = true,
    backdropStart = ObsidianVoid,
    backdropEnd = ObsidianDeep,
    orbPrimary = CyanElectric.copy(alpha = 0.22f),
    orbSecondary = AquaMint.copy(alpha = 0.16f),
    orbTertiary = IndigoPrism.copy(alpha = 0.15f),
    glassFill = ObsidianSurface.copy(alpha = 0.62f),
    glassFillElevated = ObsidianSurfaceElevated.copy(alpha = 0.76f),
    glassBorderTop = Color.White.copy(alpha = 0.34f),
    glassBorderMid = CyanElectric.copy(alpha = 0.24f),
    glassBorderBottom = Color.White.copy(alpha = 0.06f),
    glassInnerSheen = Color.White.copy(alpha = 0.09f),
    statusReady = EmeraldReady,
    statusCaution = AmberCaution
)

private val LightLiquidGlassTokens = LiquidGlassTokens(
    isDark = false,
    backdropStart = CrystalMist,
    backdropEnd = CrystalSurface,
    orbPrimary = SkyPrimaryLight.copy(alpha = 0.16f),
    orbSecondary = TealSecondaryLight.copy(alpha = 0.13f),
    orbTertiary = IndigoTertiaryLight.copy(alpha = 0.11f),
    glassFill = Color.White.copy(alpha = 0.70f),
    glassFillElevated = Color.White.copy(alpha = 0.86f),
    glassBorderTop = Color.White.copy(alpha = 0.95f),
    glassBorderMid = SkyPrimaryLight.copy(alpha = 0.24f),
    glassBorderBottom = Color.White.copy(alpha = 0.45f),
    glassInnerSheen = Color.White.copy(alpha = 0.55f),
    statusReady = TealSecondaryLight,
    statusCaution = Color(0xFFD97706)
)

val LocalLiquidGlassTokens = staticCompositionLocalOf { DarkLiquidGlassTokens }

private val DarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = CyanOnPrimary,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = CyanOnContainerDark,
    secondary = AquaMint,
    onSecondary = AquaOnSecondary,
    secondaryContainer = AquaContainerDark,
    onSecondaryContainer = AquaOnContainerDark,
    tertiary = IndigoPrism,
    onTertiary = IndigoOnTertiary,
    tertiaryContainer = IndigoContainerDark,
    onTertiaryContainer = IndigoOnContainerDark,
    error = CoralAlert,
    onError = CoralOnError,
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralOnContainerDark,
    background = ObsidianVoid,
    onBackground = IceTextPrimary,
    surface = ObsidianSurface,
    onSurface = IceTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = IceTextSecondary,
    outline = IceOutline,
    outlineVariant = IceOutline.copy(alpha = 0.5f)
)

private val LightColorScheme = lightColorScheme(
    primary = SkyPrimaryLight,
    onPrimary = SkyOnPrimaryLight,
    primaryContainer = SkyContainerLight,
    onPrimaryContainer = SkyOnContainerLight,
    secondary = TealSecondaryLight,
    onSecondary = TealOnSecondaryLight,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = TealOnContainerLight,
    tertiary = IndigoTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = IndigoContainerLight,
    onTertiaryContainer = IndigoOnContainerLight,
    error = RoseErrorLight,
    onError = Color.White,
    errorContainer = RoseContainerLight,
    onErrorContainer = RoseOnContainerLight,
    background = CrystalMist,
    onBackground = SlateTextPrimary,
    surface = CrystalSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = CrystalContainer,
    onSurfaceVariant = SlateTextSecondary,
    outline = SlateOutline,
    outlineVariant = SlateOutline.copy(alpha = 0.6f)
)

val AquaDiskShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AquaDiskTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val glassTokens = if (darkTheme) DarkLiquidGlassTokens else LightLiquidGlassTokens

    CompositionLocalProvider(LocalLiquidGlassTokens provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AquaDiskShapes,
            content = content
        )
    }
}
