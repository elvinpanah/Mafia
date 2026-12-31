package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val NoirColorScheme = darkColorScheme(
    primary = AntiqueGold,
    onPrimary = OnGold,
    primaryContainer = GoldContainer,
    onPrimaryContainer = WarmGoldSoft,
    secondary = VelvetCrimson,
    onSecondary = Color.White,
    secondaryContainer = CrimsonContainer,
    onSecondaryContainer = CrimsonBright,
    tertiary = CommissarBlue,
    onTertiary = Color.White,
    tertiaryContainer = CommissarContainer,
    onTertiaryContainer = CommissarBlue,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = MidnightCharcoal,
    onSurface = TextPrimary,
    surfaceVariant = SalonSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = MidnightCharcoal,
    surfaceContainer = SalonSurface,
    surfaceContainerHigh = ElevatedCard,
    surfaceContainerHighest = SurfaceStroke,
    outline = SurfaceStroke,
    outlineVariant = Color(0xFF222634),
    error = CrimsonBright,
    onError = Color.Black,
)

private val NoirShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MafiyaTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = NoirColorScheme,
        typography = AppTypography,
        shapes = NoirShapes,
        content = content,
    )
}
