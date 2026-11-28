package com.msls1441.agyclibox.terminal

import androidx.compose.ui.graphics.Color
import com.msls1441.agyclibox.model.TerminalColorScheme
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalEmulator
import java.util.Properties

data class TerminalPalette(
    val scheme: TerminalColorScheme,
    val backgroundArgb: Int,
    val foregroundArgb: Int,
    val cursorArgb: Int,
    val ansi16Argb: IntArray,
    val isDark: Boolean,
) {
    val backgroundColor: Color get() = Color(backgroundArgb)
    val foregroundColor: Color get() = Color(foregroundArgb)
    val cursorColor: Color get() = Color(cursorArgb)

    fun toTermuxProperties(): Properties = Properties().apply {
        setProperty("background", toHexRgb(backgroundArgb))
        setProperty("foreground", toHexRgb(foregroundArgb))
        setProperty("cursor", toHexRgb(cursorArgb))
        ansi16Argb.forEachIndexed { index, argb ->
            setProperty("color$index", toHexRgb(argb))
        }
    }

    private fun toHexRgb(argb: Int): String = String.format("#%06X", argb and 0x00FFFFFF)
}

object TerminalColorSchemes {

    fun paletteFor(scheme: TerminalColorScheme): TerminalPalette = when (scheme) {
        TerminalColorScheme.HYPEROS_DARK -> TerminalPalette(
            scheme = scheme,
            backgroundArgb = 0xFF0E1015.toInt(),
            foregroundArgb = 0xFFECEFF4.toInt(),
            cursorArgb = 0xFF3482FF.toInt(),
            ansi16Argb = intArrayOf(
                0xFF1A1D24.toInt(), 0xFFFF5C57.toInt(), 0xFF5AF78E.toInt(), 0xFFF3F99D.toInt(),
                0xFF57C7FF.toInt(), 0xFFFF6AC1.toInt(), 0xFF9AEDFE.toInt(), 0xFFD8DEE9.toInt(),
                0xFF4C566A.toInt(), 0xFFFF7B76.toInt(), 0xFF7AFAA7.toInt(), 0xFFF7FBB6.toInt(),
                0xFF7AD2FF.toInt(), 0xFFFF8AD1.toInt(), 0xFFB4F3FE.toInt(), 0xFFFFFFFF.toInt(),
            ),
            isDark = true,
        )

        TerminalColorScheme.HYPEROS_LIGHT -> TerminalPalette(
            scheme = scheme,
            backgroundArgb = 0xFFF7F8FA.toInt(),
            foregroundArgb = 0xFF1A1C1E.toInt(),
            cursorArgb = 0xFF0D6EFD.toInt(),
            ansi16Argb = intArrayOf(
                0xFF1E2025.toInt(), 0xFFD32F2F.toInt(), 0xFF2E7D32.toInt(), 0xFFB7791F.toInt(),
                0xFF1565C0.toInt(), 0xFF8E24AA.toInt(), 0xFF00838F.toInt(), 0xFF5F6368.toInt(),
                0xFF757575.toInt(), 0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFFD69E2E.toInt(),
                0xFF1E88E5.toInt(), 0xFFAB47BC.toInt(), 0xFF00ACC1.toInt(), 0xFF111111.toInt(),
            ),
            isDark = false,
        )

        TerminalColorScheme.ONE_DARK -> TerminalPalette(
            scheme = scheme,
            backgroundArgb = 0xFF1E2127.toInt(),
            foregroundArgb = 0xFFABB2BF.toInt(),
            cursorArgb = 0xFF528BFF.toInt(),
            ansi16Argb = intArrayOf(
                0xFF282C34.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
                0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFABB2BF.toInt(),
                0xFF5C6370.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
                0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFFFFFFF.toInt(),
            ),
            isDark = true,
        )

        TerminalColorScheme.NORD -> TerminalPalette(
            scheme = scheme,
            backgroundArgb = 0xFF2E3440.toInt(),
            foregroundArgb = 0xFFD8DEE9.toInt(),
            cursorArgb = 0xFF88C0D0.toInt(),
            ansi16Argb = intArrayOf(
                0xFF3B4252.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
                0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF88C0D0.toInt(), 0xFFE5E9F0.toInt(),
                0xFF4C566A.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
                0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF8FBCBB.toInt(), 0xFFECEFF4.toInt(),
            ),
            isDark = true,
        )

        TerminalColorScheme.DRACULA -> TerminalPalette(
            scheme = scheme,
            backgroundArgb = 0xFF282A36.toInt(),
            foregroundArgb = 0xFFF8F8F2.toInt(),
            cursorArgb = 0xFFFF79C6.toInt(),
            ansi16Argb = intArrayOf(
                0xFF21222C.toInt(), 0xFFFF5555.toInt(), 0xFF50FA7B.toInt(), 0xFFF1FA8C.toInt(),
                0xFFBD93F9.toInt(), 0xFFFF79C6.toInt(), 0xFF8BE9FD.toInt(), 0xFFF8F8F2.toInt(),
                0xFF6272A4.toInt(), 0xFFFF6E6E.toInt(), 0xFF69FF94.toInt(), 0xFFFFFFA5.toInt(),
                0xFFD6ACFF.toInt(), 0xFFFF92DF.toInt(), 0xFFA4FFFF.toInt(), 0xFFFFFFFF.toInt(),
            ),
            isDark = true,
        )

        TerminalColorScheme.SOLARIZED_DARK -> TerminalPalette(
            scheme = scheme,
            backgroundArgb = 0xFF002B36.toInt(),
            foregroundArgb = 0xFF93A1A1.toInt(),
            cursorArgb = 0xFF268BD2.toInt(),
            ansi16Argb = intArrayOf(
                0xFF073642.toInt(), 0xFFDC322F.toInt(), 0xFF859900.toInt(), 0xFFB58900.toInt(),
                0xFF268BD2.toInt(), 0xFFD33682.toInt(), 0xFF2AA198.toInt(), 0xFFEEE8D5.toInt(),
                0xFF002B36.toInt(), 0xFFCB4B16.toInt(), 0xFF586E75.toInt(), 0xFF657B83.toInt(),
                0xFF839496.toInt(), 0xFF6C71C4.toInt(), 0xFF93A1A1.toInt(), 0xFFFDF6E3.toInt(),
            ),
            isDark = true,
        )
    }

    /**
     * Applies [scheme] to Termux's global color scheme and refreshes [emulator] colors if attached.
     */
    fun applyToEmulator(emulator: TerminalEmulator?, scheme: TerminalColorScheme): TerminalPalette {
        val palette = paletteFor(scheme)
        TerminalColors.COLOR_SCHEME.updateWith(palette.toTermuxProperties())
        emulator?.mColors?.reset()
        return palette
    }
}
