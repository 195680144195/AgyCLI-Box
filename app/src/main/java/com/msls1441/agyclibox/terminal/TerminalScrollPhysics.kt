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

    /**
     * Computes how many pixels the fixed-size terminal viewport should pan upward when the soft
     * keyboard (and/or expanded extra-keys bar) occludes [occludedBottomPx] pixels at the bottom.
     *
     * - Returns `0` when the cursor (plus [comfortMarginRows]) already sits above the occluded zone.
     * - Pans smoothly by the exact deficit when the cursor is partially covered.
     * - Caps at [occludedBottomPx] when the cursor is at the bottom row (flush above extra keys).
     */
    fun computeCursorAwareImePanPx(
        cursorBottomPx: Int,
        lineHeightPx: Int,
        viewportHeightPx: Int,
        occludedBottomPx: Int,
        comfortMarginRows: Int = 2,
    ): Int {
        if (occludedBottomPx <= 0 || viewportHeightPx <= 0) return 0
        val safeLineHeight = lineHeightPx.coerceAtLeast(16)
        val marginPx = comfortMarginRows.coerceAtLeast(0) * safeLineHeight
        val visibleHeightPx = (viewportHeightPx - occludedBottomPx).coerceAtLeast(0)
        val neededPanPx = cursorBottomPx.coerceAtLeast(0) + marginPx - visibleHeightPx
        return neededPanPx.coerceIn(0, occludedBottomPx)
    }
}
