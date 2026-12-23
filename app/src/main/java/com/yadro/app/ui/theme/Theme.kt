package com.yadro.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.data.model.ThemeMode

/** True when the current theme is dark; used for status colors. */
val LocalDarkTheme = staticCompositionLocalOf { false }

private val YadroDarkColors = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = Color(0xFF1E3A2D),
    onPrimaryContainer = PrimaryDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = Color(0xFF1E2B44),
    onSecondaryContainer = SecondaryDark,
    background = DarkBackground,
    onBackground = TextDark,
    surface = DarkSurface,
    onSurface = TextDark,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB9C4BF),
    error = UnconfirmedDark,
    onError = Color(0xFF2E0E0A),
    outline = DarkOutline,
    outlineVariant = Color(0xFF2A3038)
)

private val YadroLightColors = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = Color(0xFFD9F2E5),
    onPrimaryContainer = Color(0xFF0E3A29),
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = Color(0xFFDDE7FA),
    onSecondaryContainer = Color(0xFF1B2E55),
    background = LightBackground,
    onBackground = TextLight,
    surface = LightSurface,
    onSurface = TextLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF4C5A53),
    error = UnconfirmedLight,
    onError = Color(0xFFFFFFFF),
    outline = LightOutline,
    outlineVariant = Color(0xFFDDE4E0)
)

val YadroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YadroTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) YadroDarkColors else YadroLightColors,
        typography = YadroTypography,
        shapes = YadroShapes,
        content = {
            CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
                content()
            }
        }
    )
}

/** Brand-consistent color for a dose status. */
@Composable
fun statusColor(status: DoseStatus): Color {
    val dark = LocalDarkTheme.current
    return when (status) {
        DoseStatus.SCHEDULED -> if (dark) ScheduledDark else ScheduledLight
        DoseStatus.TAKEN -> if (dark) TakenDark else TakenLight
        DoseStatus.SKIPPED -> if (dark) SkippedDark else SkippedLight
        DoseStatus.UNCONFIRMED -> if (dark) UnconfirmedDark else UnconfirmedLight
    }
}
