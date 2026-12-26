package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun buildColorScheme(accent: String) = when (accent) {
    "aurora_purple" -> darkColorScheme(
        primary = AuroraPurple,
        onPrimary = ObsidianVoid,
        primaryContainer = Color(0xFF2B1854),
        onPrimaryContainer = StarlightWhite,
        secondary = SoftRoseGlow,
        onSecondary = ObsidianVoid,
        secondaryContainer = Color(0xFF31163D),
        onSecondaryContainer = StarlightWhite,
        tertiary = ElectricCyan,
        background = ObsidianVoid,
        onBackground = StarlightWhite,
        surface = DeepNavy,
        onSurface = StarlightWhite,
        surfaceVariant = GlassNavy,
        onSurfaceVariant = CoolSilver,
        outline = AuroraPurple.copy(alpha = 0.28f),
        outlineVariant = Color(0xFF253059),
        error = ErrorCoral,
        onError = ObsidianVoid
    )
    "emerald_pulse" -> darkColorScheme(
        primary = EmeraldOnline,
        onPrimary = ObsidianVoid,
        primaryContainer = Color(0xFF0E2F2E),
        onPrimaryContainer = StarlightWhite,
        secondary = ElectricCyan,
        onSecondary = ObsidianVoid,
        secondaryContainer = Color(0xFF102845),
        onSecondaryContainer = StarlightWhite,
        tertiary = HologramViolet,
        background = ObsidianVoid,
        onBackground = StarlightWhite,
        surface = DeepNavy,
        onSurface = StarlightWhite,
        surfaceVariant = GlassNavy,
        onSurfaceVariant = CoolSilver,
        outline = EmeraldOnline.copy(alpha = 0.26f),
        outlineVariant = Color(0xFF1E324B),
        error = ErrorCoral,
        onError = ObsidianVoid
    )
    else -> darkColorScheme(
        primary = PlasmaBlue,
        onPrimary = ObsidianVoid,
        primaryContainer = Color(0xFF0F2A4D),
        onPrimaryContainer = StarlightWhite,
        secondary = HologramViolet,
        onSecondary = StarlightWhite,
        secondaryContainer = Color(0xFF23194B),
        onSecondaryContainer = StarlightWhite,
        tertiary = AuroraPurple,
        background = ObsidianVoid,
        onBackground = StarlightWhite,
        surface = DeepNavy,
        onSurface = StarlightWhite,
        surfaceVariant = GlassNavy,
        onSurfaceVariant = CoolSilver,
        outline = ElectricCyan.copy(alpha = 0.26f),
        outlineVariant = Color(0xFF202D54),
        error = ErrorCoral,
        onError = ObsidianVoid
    )
}

val VirgoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VIRGOTheme(
    themeAccent: String = "cyan_violet",
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = buildColorScheme(themeAccent),
        typography = VirgoTypography,
        shapes = VirgoShapes,
        content = content
    )
}
