package com.msls1441.agyclibox.terminal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSessionSafetyTest {

    @Test
    fun `shouldKillSession guards against uninitialized pid 0 or negative pid`() {
        assertFalse(TerminalSessionManager.shouldKillSession(pid = 0, hasEmulator = false))
        assertFalse(TerminalSessionManager.shouldKillSession(pid = 0, hasEmulator = true))
        assertFalse(TerminalSessionManager.shouldKillSession(pid = -1, hasEmulator = true))
        assertFalse(TerminalSessionManager.shouldKillSession(pid = -1, hasEmulator = false))
        assertFalse(TerminalSessionManager.shouldKillSession(pid = 12345, hasEmulator = false))
        assertTrue(TerminalSessionManager.shouldKillSession(pid = 12345, hasEmulator = true))
    }
}
