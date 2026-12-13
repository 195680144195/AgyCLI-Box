package com.msls1441.agyclibox.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalScrollPhysicsTest {

    @Test
    fun `pixelsToRows accumulates positive and negative sub-line remainders accurately`() {
        val lineHeight = 40f

        // 25px < 40px -> 0 rows, 25px remainder
        val (r1, rem1) = TerminalScrollPhysics.pixelsToRows(25f, 0f, lineHeight, speedMultiplier = 1.0f)
        assertEquals(0, r1)
        assertEquals(25f, rem1, 0.001f)

        // +35px => 60px total -> 1 row, 20px remainder
        val (r2, rem2) = TerminalScrollPhysics.pixelsToRows(35f, rem1, lineHeight, speedMultiplier = 1.0f)
        assertEquals(1, r2)
        assertEquals(20f, rem2, 0.001f)

        // Negative drag: -50px + 0 remainder -> -1 row, -10px remainder
        val (r3, rem3) = TerminalScrollPhysics.pixelsToRows(-50f, 0f, lineHeight, speedMultiplier = 1.0f)
        assertEquals(-1, r3)
        assertEquals(-10f, rem3, 0.001f)

        // Subsequent -35px + (-10px) = -45px -> -1 row, -5px remainder
        val (r4, rem4) = TerminalScrollPhysics.pixelsToRows(-35f, rem3, lineHeight, speedMultiplier = 1.0f)
        assertEquals(-1, r4)
        assertEquals(-5f, rem4, 0.001f)
    }

    @Test
    fun `pixelsToRows applies speedMultiplier cleanly`() {
        val (rows, rem) = TerminalScrollPhysics.pixelsToRows(
            deltaPx = 30f,
            remainderPx = 0f,
            lineHeightPx = 40f,
            speedMultiplier = 1.5f,
        )
        assertEquals(1, rows)
        assertEquals(5f, rem, 0.001f)
    }

    @Test
    fun `clampFlingVelocityPxPerSec enforces normal and TUI caps`() {
        val lineHeight = 30f
        // Normal cap: 42 * 30 = 1260 px/s
        assertEquals(1260, TerminalScrollPhysics.clampFlingVelocityPxPerSec(9000f, lineHeight, isTuiMode = false))
        assertEquals(-1260, TerminalScrollPhysics.clampFlingVelocityPxPerSec(-9000f, lineHeight, isTuiMode = false))

        // TUI cap: 16 * 30 = 480 px/s
        assertEquals(480, TerminalScrollPhysics.clampFlingVelocityPxPerSec(9000f, lineHeight, isTuiMode = true))
        assertEquals(-480, TerminalScrollPhysics.clampFlingVelocityPxPerSec(-9000f, lineHeight, isTuiMode = true))

        // Small velocity below cap passes through scaled
        val gentle = TerminalScrollPhysics.clampFlingVelocityPxPerSec(200f, lineHeight, isTuiMode = true, speedMultiplier = 1.2f)
        assertTrue(gentle in 239..241)
    }

    @Test
    fun `computeCursorAwareImePanPx pans only as much as needed to uncover cursor`() {
        val viewport = 1800
        val occluded = 700 // visibleHeight = 1100
        val lineH = 40 // 2-row margin = 80

        // IME closed -> 0 pan
        assertEquals(
            0,
            TerminalScrollPhysics.computeCursorAwareImePanPx(1700, lineH, viewport, occludedBottomPx = 0),
        )

        // Cursor near top (row 3 -> bottom=120, +80=200 <= 1100) -> 0 pan
        assertEquals(
            0,
            TerminalScrollPhysics.computeCursorAwareImePanPx(120, lineH, viewport, occluded),
        )

        // Cursor in lower-middle (bottom=1200, +80=1280 -> deficit=180)
        assertEquals(
            180,
            TerminalScrollPhysics.computeCursorAwareImePanPx(1200, lineH, viewport, occluded),
        )

        // Cursor at very bottom (bottom=1780, +80=1860 -> clamped to occluded=700)
        assertEquals(
            700,
            TerminalScrollPhysics.computeCursorAwareImePanPx(1780, lineH, viewport, occluded),
        )
    }
}
