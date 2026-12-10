package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = AmberGoldPrimary,
    onPrimary = OnAmberGold,
    primaryContainer = AmberGoldContainer,
    onPrimaryContainer = OnAmberGoldContainer,
    secondary = CinemaTerracotta,
    onSecondary = OnCinemaTerracotta,
    secondaryContainer = CinemaTerracottaContainer,
    onSecondaryContainer = OnCinemaTerracottaContainer,
    tertiary = SilverScreenBlue,
    onTertiary = OnSilverScreenBlue,
    background = ObsidianBackground,
    onBackground = ParchmentIvory,
    surface = ObsidianSurface,
    onSurface = ParchmentIvory,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = WarmStoneVariant,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = BurnishedOchrePrimary,
    onPrimary = OnBurnishedOchre,
    primaryContainer = BurnishedOchreContainer,
    onPrimaryContainer = OnBurnishedOchreContainer,
    secondary = VermilionSecondary,
    onSecondary = OnVermilion,
    secondaryContainer = VermilionContainer,
    onSecondaryContainer = OnVermilionContainer,
    tertiary = EditorialSlateBlue,
    onTertiary = ArchivalSurface,
    background = ArchivalBackground,
    onBackground = CharcoalInk,
    surface = ArchivalSurface,
    onSurface = CharcoalInk,
    surfaceVariant = ArchivalSurfaceContainer,
    onSurfaceVariant = WarmTaupeVariant,
    surfaceContainerLowest = ArchivalSurface,
    surfaceContainerLow = ArchivalSurfaceLow,
    surfaceContainer = ArchivalSurfaceContainer,
    surfaceContainerHigh = ArchivalSurfaceHigh,
    surfaceContainerHighest = ArchivalSurfaceHigh,
    outline = ArchivalOutline,
    outlineVariant = ArchivalOutlineVariant,
)

private val CineVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CineVaultTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CineVaultShapes,
        content = content,
    )
}
