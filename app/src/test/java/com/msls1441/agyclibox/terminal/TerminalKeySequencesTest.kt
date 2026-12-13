package com.msls1441.agyclibox.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TerminalKeySequencesTest {

    @Test
    fun `basic extra keys produce expected ANSI sequences`() {
        assertEquals("\u001B", TerminalKeySequences.resolveSequence(ExtraKeyId.ESC))
        assertEquals("\t", TerminalKeySequences.resolveSequence(ExtraKeyId.TAB))
        assertEquals("\u001B[A", TerminalKeySequences.resolveSequence(ExtraKeyId.UP))
        assertEquals("\u001B[B", TerminalKeySequences.resolveSequence(ExtraKeyId.DOWN))
        assertEquals("\u001B[C", TerminalKeySequences.resolveSequence(ExtraKeyId.RIGHT))
        assertEquals("\u001B[D", TerminalKeySequences.resolveSequence(ExtraKeyId.LEFT))
        assertEquals("\u001B[5~", TerminalKeySequences.resolveSequence(ExtraKeyId.PGUP))
        assertEquals("\u001B[6~", TerminalKeySequences.resolveSequence(ExtraKeyId.PGDN))
        assertEquals("/", TerminalKeySequences.resolveSequence(ExtraKeyId.SLASH))
        assertEquals("-", TerminalKeySequences.resolveSequence(ExtraKeyId.MINUS))
        assertEquals("\r", TerminalKeySequences.resolveSequence(ExtraKeyId.ENTER))
        assertEquals("\u001B\r", TerminalKeySequences.resolveSequence(ExtraKeyId.ENTER, altActive = true))
        assertEquals("agy\r", TerminalKeySequences.resolveSequence(ExtraKeyId.AGY_QUICK))
    }

    @Test
    fun `modifier arrows, tab, and paging include xterm modifier parameters and Shift+Tab backtab`() {
        assertEquals("\u001B[Z", TerminalKeySequences.resolveSequence(ExtraKeyId.TAB, shiftActive = true))
        assertEquals("\u001B[1;2A", TerminalKeySequences.resolveSequence(ExtraKeyId.UP, shiftActive = true))
        assertEquals("\u001B[1;2B", TerminalKeySequences.resolveSequence(ExtraKeyId.DOWN, shiftActive = true))
        assertEquals("\u001B[1;5A", TerminalKeySequences.resolveSequence(ExtraKeyId.UP, ctrlActive = true))
        assertEquals("\u001B[1;3D", TerminalKeySequences.resolveSequence(ExtraKeyId.LEFT, altActive = true))
        assertEquals(
            "\u001B[1;7C",
            TerminalKeySequences.resolveSequence(ExtraKeyId.RIGHT, ctrlActive = true, altActive = true),
        )
        assertEquals(
            "\u001B[1;8C",
            TerminalKeySequences.resolveSequence(ExtraKeyId.RIGHT, ctrlActive = true, altActive = true, shiftActive = true),
        )
        assertEquals("\u001B[5;2~", TerminalKeySequences.resolveSequence(ExtraKeyId.PGUP, shiftActive = true))
        assertEquals("\u001B[5;5~", TerminalKeySequences.resolveSequence(ExtraKeyId.PGUP, ctrlActive = true))
        assertEquals("\u001B[6;3~", TerminalKeySequences.resolveSequence(ExtraKeyId.PGDN, altActive = true))
    }

    @Test
    fun `ui-only keys return null sequence`() {
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.CTRL))
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.ALT))
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.SHIFT))
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.SCROLL_LOCK))
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.URLS))
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.PASTE))
        assertNull(TerminalKeySequences.resolveSequence(ExtraKeyId.EXPAND))
    }

    @Test
    fun `buildAgyLaunchCommand sanitizes custom flags and strips redundant agy prefix`() {
        assertEquals("agy\r", TerminalKeySequences.buildAgyLaunchCommand(""))
        assertEquals("agy\r", TerminalKeySequences.buildAgyLaunchCommand("   "))
        assertEquals("agy\r", TerminalKeySequences.buildAgyLaunchCommand("agy"))
        assertEquals(
            "agy --mode=accept-edits --continue\r",
            TerminalKeySequences.buildAgyLaunchCommand("--mode=accept-edits --continue"),
        )
        assertEquals(
            "agy --continue\r",
            TerminalKeySequences.buildAgyLaunchCommand("agy --continue"),
        )
        assertEquals(
            "agy --effort=high --continue\r",
            TerminalKeySequences.buildAgyLaunchCommand("--effort=high\n--continue\r"),
        )
    }

    @Test
    fun `sticky ctrl and alt encode ASCII control characters`() {
        assertEquals("\u0003", TerminalKeySequences.applyModifiersToChar('c', ctrlActive = true, altActive = false))
        assertEquals("\u0004", TerminalKeySequences.applyModifiersToChar('D', ctrlActive = true, altActive = false))
        assertEquals("\u000C", TerminalKeySequences.applyModifiersToChar('l', ctrlActive = true, altActive = false))
        assertEquals("\u001A", TerminalKeySequences.applyModifiersToChar('z', ctrlActive = true, altActive = false))
        assertEquals("\u001F", TerminalKeySequences.applyModifiersToChar('/', ctrlActive = true, altActive = false))
        assertEquals("\u001Bx", TerminalKeySequences.applyModifiersToChar('x', ctrlActive = false, altActive = true))
        assertEquals("\u001B\u0003", TerminalKeySequences.applyModifiersToChar('c', ctrlActive = true, altActive = true))
    }

    @Test
    fun `extra keys layout places UP directly above DOWN in inverted-T arrangement`() {
        val row1 = TerminalKeySequences.EXTRA_KEYS_ROW_1
        val row2 = TerminalKeySequences.EXTRA_KEYS_ROW_2
        assertEquals(9, row1.size)
        assertEquals(9, row2.size)
        assertEquals(ExtraKeyId.UP, row1[4])
        assertEquals(ExtraKeyId.ALT, row2[0])
        assertEquals(ExtraKeyId.SHIFT, row2[1])
        assertEquals(ExtraKeyId.LEFT, row2[3])
        assertEquals(ExtraKeyId.DOWN, row2[4])
        assertEquals(ExtraKeyId.RIGHT, row2[5])
        assertEquals(ExtraKeyId.SCROLL_LOCK, row2[7])
        assertEquals(ExtraKeyId.ENTER, row2[8])
        assertEquals(8, TerminalKeySequences.EXTRA_KEYS_EXPAND_ROW_1.size)
        assertEquals(8, TerminalKeySequences.EXTRA_KEYS_EXPAND_ROW_2.size)
    }

    @Test
    fun `expandable symbol and control keys resolve expected sequences`() {
        assertEquals("~", TerminalKeySequences.resolveSequence(ExtraKeyId.TILDE))
        assertEquals("|", TerminalKeySequences.resolveSequence(ExtraKeyId.PIPE))
        assertEquals("\\", TerminalKeySequences.resolveSequence(ExtraKeyId.BACKSLASH))
        assertEquals("_", TerminalKeySequences.resolveSequence(ExtraKeyId.UNDERSCORE))
        assertEquals(":", TerminalKeySequences.resolveSequence(ExtraKeyId.COLON))
        assertEquals("\"", TerminalKeySequences.resolveSequence(ExtraKeyId.DQUOTE))
        assertEquals("'", TerminalKeySequences.resolveSequence(ExtraKeyId.SQUOTE))
        assertEquals("=", TerminalKeySequences.resolveSequence(ExtraKeyId.EQUALS))
        assertEquals("(", TerminalKeySequences.resolveSequence(ExtraKeyId.LPAREN))
        assertEquals(")", TerminalKeySequences.resolveSequence(ExtraKeyId.RPAREN))
        assertEquals("[", TerminalKeySequences.resolveSequence(ExtraKeyId.LBRACKET))
        assertEquals("]", TerminalKeySequences.resolveSequence(ExtraKeyId.RBRACKET))
        assertEquals("{", TerminalKeySequences.resolveSequence(ExtraKeyId.LBRACE))
        assertEquals("}", TerminalKeySequences.resolveSequence(ExtraKeyId.RBRACE))
        assertEquals("\u0003", TerminalKeySequences.resolveSequence(ExtraKeyId.CTRL_C))
        assertEquals("\u0004", TerminalKeySequences.resolveSequence(ExtraKeyId.CTRL_D))
    }
}
