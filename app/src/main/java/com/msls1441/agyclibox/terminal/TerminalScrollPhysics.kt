package com.msls1441.agyclibox.terminal

import kotlin.math.roundToInt

/**
 * Pure-Kotlin pixel-to-row scroll accumulation and fling velocity clamping helpers
 * for [AgyTerminalView].
 */
object TerminalScrollPhysics {

    /**
     * Converts a pixel scroll delta [deltaPx] plus sub-line [remainderPx] into whole terminal rows
     * and the updated sub-line pixel remainder.
     */
    fun pixelsToRows(
        deltaPx: Float,
        remainderPx: Float,
        lineHeightPx: Float,
        speedMultiplier: Float = 1.0f,
    ): Pair<Int, Float> {
        val safeLineHeight = lineHeightPx.coerceAtLeast(1f)
        val totalPx = deltaPx * speedMultiplier + remainderPx
        val rows = (totalPx / safeLineHeight).toInt()
        val newRemainder = totalPx - rows * safeLineHeight
        return rows to newRemainder
    }

    /**
     * Clamps fling velocity in pixels/sec so normal scrollback stays brisk (`<= 42` rows/sec)
     * and TUI/alternate-screen wheel/arrow flings stay controllable (`<= 16` rows/sec).
     */
    fun clampFlingVelocityPxPerSec(
        velocityYPxPerSec: Float,
        lineHeightPx: Float,
        isTuiMode: Boolean,
        speedMultiplier: Float = 1.0f,
    ): Int {
        val safeLineHeight = lineHeightPx.coerceAtLeast(1f)
        val maxRowsPerSec = if (isTuiMode) 16f else 42f
        val maxPxPerSec = maxRowsPerSec * safeLineHeight
        val scaled = velocityYPxPerSec * speedMultiplier
        return scaled.coerceIn(-maxPxPerSec, maxPxPerSec).roundToInt()
    }
}
