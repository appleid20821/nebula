package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NebulaDarkColorScheme = darkColorScheme(
    primary = PlasmaCyan,
    onPrimary = VoidBlack,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = PlasmaCyanGlow,
    secondary = WarpViolet,
    onSecondary = StarlightWhite,
    secondaryContainer = ColorTokens.VioletContainer,
    onSecondaryContainer = WarpVioletGlow,
    tertiary = SolarGold,
    onTertiary = VoidBlack,
    tertiaryContainer = DeepGoldContainer,
    onTertiaryContainer = SolarGoldGlow,
    error = LaserCrimson,
    onError = StarlightWhite,
    errorContainer = DeepCrimsonContainer,
    onErrorContainer = LaserCrimsonGlow,
    background = VoidBlack,
    onBackground = StarlightWhite,
    surface = DeepSpace,
    onSurface = StarlightWhite,
    surfaceVariant = DeckSurface,
    onSurfaceVariant = TelemetrySilver,
    surfaceContainerLow = DeckSurface,
    surfaceContainer = DeckElevated,
    outline = DeckBorder,
    outlineVariant = MutedSteel
)

private object ColorTokens {
    val VioletContainer = androidx.compose.ui.graphics.Color(0xFF231747)
}

val NebulaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun NebulaCoreTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NebulaDarkColorScheme,
        typography = NebulaTypography,
        shapes = NebulaShapes,
        content = content
    )
}
