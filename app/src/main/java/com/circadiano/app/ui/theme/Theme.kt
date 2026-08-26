package com.circadiano.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.circadiano.app.data.ThemePreference

val Moss = Color(0xFF315447)
val MossSoft = Color(0xFF6C8976)
val Terracotta = Color(0xFFD68F4C)
val Sand = Color(0xFFF5EEDC)
val Paper = Color(0xFFFFFAF1)
val Ink = Color(0xFF26342D)
val Sky = Color(0xFF77A3B2)
val UvBlue = Color(0xFF5C79AA)
val Violet = Color(0xFF5B2A92)

/** Rhythm row tokens (Today's rhythms) */
val RhythmEating = Color(0xFF5FA86A)
val RhythmFocus = Color(0xFF3D8FB5)
val RhythmWorkout = Color(0xFF7B5EA7)
val RhythmWindDown = Color(0xFF2F5D45)
val RhythmSleep = Color(0xFF1E3A5F)
val RhythmVitD = Color(0xFFD4A017)

val Night = Color(0xFF0F1010)
val NightSurface = Color(0xFF171817)
val NightRaised = Color(0xFF22231F)
val MoonText = Color(0xFFF4EADB)
val NightMoss = Color(0xFF85AF91)
val NightGold = Color(0xFFE5B36E)

private val LightColors = lightColorScheme(
    primary = Moss,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9DE),
    onPrimaryContainer = Ink,
    secondary = Terracotta,
    onSecondary = Color.White,
    tertiary = Violet,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF0E7F7),
    onTertiaryContainer = Color(0xFF301351),
    background = Sand,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEAE2D1),
    onSurfaceVariant = Color(0xFF4B554E),
    outline = Color(0xFF9CA89D),
)

private val DarkColors = darkColorScheme(
    primary = NightMoss,
    onPrimary = Color(0xFF102016),
    primaryContainer = Color(0xFF2C4534),
    onPrimaryContainer = MoonText,
    secondary = NightGold,
    onSecondary = Color(0xFF2D1C0A),
    tertiary = Color(0xFFC895FF),
    onTertiary = Color(0xFF1E0A2E),
    tertiaryContainer = Color(0xFF33213F),
    onTertiaryContainer = Color(0xFFF1DCF9),
    background = Night,
    onBackground = MoonText,
    surface = NightSurface,
    onSurface = MoonText,
    surfaceVariant = NightRaised,
    onSurfaceVariant = Color(0xFFC4CFC5),
    outline = Color(0xFF6E8071),
)

@Composable
fun CircadianoTheme(preference: ThemePreference, content: @Composable () -> Unit) {
    val dark = when (preference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val colors = if (dark) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = colors, typography = CircadianoTypography, content = content)
}
