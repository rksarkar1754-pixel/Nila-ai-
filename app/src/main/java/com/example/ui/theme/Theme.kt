package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NilaDarkColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = MidnightVoid,
    primaryContainer = NavyPillBg,
    onPrimaryContainer = CyanBright,
    secondary = ElectricBlue,
    onSecondary = TextPrimary,
    secondaryContainer = NavySurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldActive,
    onTertiary = MidnightVoid,
    background = DeepNavyBg,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = NavyCardBorder,
    outlineVariant = CyanDim,
    error = CoralStop,
    onError = TextPrimary
)

val NilaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun NilaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NilaDarkColorScheme,
        typography = NilaTypography,
        shapes = NilaShapes,
        content = content
    )
}
