package com.msls1441.agyclibox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.msls1441.agyclibox.model.ThemeMode
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.LocalDisplayCutoutFixEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * Controls whether HyperOS 4 glass backdrop blur effects are enabled across Miuix Glass screens.
 */
val LocalGlassBlurEnabled = staticCompositionLocalOf { true }

/**
 * Creates a page-scoped [LayerBackdrop] using Miuix 0.9.5-rc06's `backgroundColor` API when
 * glass blur is enabled and RuntimeShader is supported on the device, or `null` for Miuix's
 * native opaque fallback.
 */
@Composable
fun rememberGlassBackdrop(
    backgroundColor: Color = MiuixTheme.colorScheme.surface,
): LayerBackdrop? {
    val blurEnabled = LocalGlassBlurEnabled.current && isRuntimeShaderSupported()
    return if (blurEnabled) {
        rememberLayerBackdrop(backgroundColor = backgroundColor)
    } else {
        null
    }
}

/**
 * Semantic accent tokens used by status badges, the restored container card, and terminal indicators.
 * Other Miuix HyperOS 4 screens use [MiuixTheme.colorScheme] strictly without custom color overrides.
 */
object AgySemanticColors {
    val RunningGreenLight = Color(0xFF15803D)
    val RunningGreenDark = Color(0xFF34C77B)

    val WarningAmberLight = Color(0xFFB45309)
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
    glassBlurEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorSchemeMode = when (themeMode) {
        ThemeMode.SYSTEM -> ColorSchemeMode.System
        ThemeMode.LIGHT -> ColorSchemeMode.Light
        ThemeMode.DARK -> ColorSchemeMode.Dark
    }
    val controller = remember(colorSchemeMode) {
        ThemeController(colorSchemeMode = colorSchemeMode)
    }
    CompositionLocalProvider(
        LocalGlassBlurEnabled provides (glassBlurEnabled && isRuntimeShaderSupported()),
        // Keep AndroidX edge-to-edge WindowInsets listener intact on Android 15 / HyperOS for WebView & IME.
        LocalDisplayCutoutFixEnabled provides false,
    ) {
        MiuixTheme(
            controller = controller,
            content = content,
        )
    }
}
