package com.msls1441.agyclibox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.msls1441.agyclibox.model.ThemeMode
import top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.LocalDisplayCutoutFixEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * Semantic status & HyperOS accent tokens used across AgyCLI Box screens.
 */
object AgySemanticColors {
    val RunningGreenLight = Color(0xFF1E9E5A)
    val RunningGreenDark = Color(0xFF34C77B)

    val WarningAmberLight = Color(0xFFD97706)
    val WarningAmberDark = Color(0xFFF59E0B)

    val ErrorRedLight = Color(0xFFDC2626)
    val ErrorRedDark = Color(0xFFF87171)

    val AccentBlueLight = Color(0xFF2563EB)
    val AccentBlueDark = Color(0xFF60A5FA)

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = MiuixTheme.colorScheme.background.luminance() < 0.5f

    @Composable
    @ReadOnlyComposable
    fun runningColor(): Color = if (isDark) RunningGreenDark else RunningGreenLight

    @Composable
    @ReadOnlyComposable
    fun warningColor(): Color = if (isDark) WarningAmberDark else WarningAmberLight

    @Composable
    @ReadOnlyComposable
    fun errorColor(): Color = if (isDark) ErrorRedDark else ErrorRedLight

    @Composable
    @ReadOnlyComposable
    fun accentColor(): Color = if (isDark) AccentBlueDark else AccentBlueLight
}

@Composable
fun isDarkThemeActive(themeMode: ThemeMode): Boolean {
    val systemDark = isSystemInDarkTheme()
    return when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

@Composable
fun AgyCliBoxTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val colorSchemeMode = when (themeMode) {
        ThemeMode.SYSTEM -> ColorSchemeMode.System
        ThemeMode.LIGHT -> ColorSchemeMode.Light
        ThemeMode.DARK -> ColorSchemeMode.Dark
    }
    val controller = remember(colorSchemeMode, systemDark) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            lightColors = lightColorScheme(),
            darkColors = darkColorScheme(),
            isDark = systemDark,
        )
    }
    CompositionLocalProvider(
        // Disable Miuix shader-backed squircle & window cutout hook to prevent Vulkan/GraphicsLayer
        // and OnApplyWindowInsetsListener crashes on HyperOS / Android 15 devices.
        LocalSquircleEnabled provides false,
        LocalDisplayCutoutFixEnabled provides false,
    ) {
        MiuixTheme(
            controller = controller,
            content = content,
        )
    }
}
