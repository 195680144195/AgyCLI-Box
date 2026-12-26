package com.msls1441.agyclibox.webui

import com.msls1441.agyclibox.model.StartupTab
import com.msls1441.agyclibox.ui.components.MainTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebUiProtocolHelpersTest {

    @Test
    fun extractHubUrl_parsesStandardAndAnsiOutput() {
        val plain = "  ➜  Open in your browser:  http://localhost:14412/#t=9ccd9c5cc329dfded6064cb4f92bdc4d"
        assertEquals(
            "http://localhost:14412/#t=9ccd9c5cc329dfded6064cb4f92bdc4d",
            WebUiProtocolHelpers.extractHubUrl(plain),
        )

        val ansi = "\u001B[32m  ➜  Open in your browser:  \u001B[36mhttp://127.0.0.1:4400/#t=abc123_XYZ\u001B[0m\r"
        assertEquals(
            "http://127.0.0.1:4400/#t=abc123_XYZ",
            WebUiProtocolHelpers.extractHubUrl(ansi),
        )

        assertNull(WebUiProtocolHelpers.extractHubUrl("  Antigravity server is running."))
        assertNull(WebUiProtocolHelpers.extractHubUrl("  CLI version:  1.6.4"))
    }

    @Test
    fun buildThemedUrl_insertsOrReplacesHostThemeBeforeTokenFragment() {
        val raw = "http://localhost:14413/#t=35c42d22bf05f0b2c91aa1519e3f8196"
        assertEquals(
            "http://localhost:14413/?hostTheme=dark#t=35c42d22bf05f0b2c91aa1519e3f8196",
            WebUiProtocolHelpers.buildThemedUrl(raw, isDark = true),
        )
        assertEquals(
            "http://localhost:14413/?hostTheme=light#t=35c42d22bf05f0b2c91aa1519e3f8196",
            WebUiProtocolHelpers.buildThemedUrl(raw, isDark = false),
        )

        val existingQuery = "http://localhost:4400/?foo=1&hostTheme=dark#t=tok"
        assertEquals(
            "http://localhost:4400/?foo=1&hostTheme=light#t=tok",
            WebUiProtocolHelpers.buildThemedUrl(existingQuery, isDark = false),
        )
    }

    @Test
    fun isLocalHubUrl_allowsOnlyExpectedLoopbackHub() {
        assertTrue(WebUiProtocolHelpers.isLocalHubUrl("http://localhost:14412/#t=abc", 14412))
        assertTrue(WebUiProtocolHelpers.isLocalHubUrl("http://localhost:14412", 14412))
        assertTrue(WebUiProtocolHelpers.isLocalHubUrl("http://127.0.0.1:14412/chat", 14412))
        assertFalse(WebUiProtocolHelpers.isLocalHubUrl("http://localhost:9999/", 14412))
        assertFalse(WebUiProtocolHelpers.isLocalHubUrl("https://accounts.google.com/o/oauth2/auth", 14412))
        assertFalse(WebUiProtocolHelpers.isLocalHubUrl("https://github.com/195680144195/AgyCLI-Box", 14412))
    }

    @Test
    fun ensureLoopbackNoProxy_appendsMissingEntriesWithoutDuplicates() {
        assertEquals(
            "localhost,127.0.0.1,::1",
            WebUiProtocolHelpers.ensureLoopbackNoProxy(""),
        )
        assertEquals(
            "10.0.0.0/8,localhost,127.0.0.1,::1",
            WebUiProtocolHelpers.ensureLoopbackNoProxy("10.0.0.0/8, localhost"),
        )
    }

    @Test
    fun errorDetectors_identifyOldCliAndMissingBinary() {
        assertTrue(
            WebUiProtocolHelpers.detectHubUnsupportedError(
                listOf("flag provided but not defined: -hub"),
            ),
        )
        assertFalse(
            WebUiProtocolHelpers.detectHubUnsupportedError(
                listOf("Antigravity server is running."),
            ),
        )
        assertTrue(
            WebUiProtocolHelpers.detectAgyNotFoundError(
                listOf("/bin/bash: line 1: exec: agy: not found"),
            ),
        )
    }

    @Test
    fun navigationTabs_placeGuiFirstAndExposeStartupTabOption() {
        assertEquals(
            listOf(MainTab.GUI, MainTab.TERMINAL, MainTab.CONTAINERS, MainTab.SETTINGS),
            MainTab.entries,
        )
        assertEquals("GUI", MainTab.GUI.label)
        assertTrue(StartupTab.GUI in StartupTab.entries)
        assertEquals("GUI 页面", StartupTab.GUI.displayName)
    }

    @Test
    fun computeWebUiImePanPx_pansOnlyWhenFocusedInputIsOccluded() {
        assertEquals(0, WebUiProtocolHelpers.computeWebUiImePanPx(1800, 2000, 0))
        // Focused input near top: no pan needed
        assertEquals(0, WebUiProtocolHelpers.computeWebUiImePanPx(400, 2000, 600, comfortMarginPx = 24))
        // Focused input at bottom composer: pan full occluded height
        assertEquals(600, WebUiProtocolHelpers.computeWebUiImePanPx(1980, 2000, 600, comfortMarginPx = 24))
        // Focused input partially covered: exact deficit
        assertEquals(124, WebUiProtocolHelpers.computeWebUiImePanPx(1500, 2000, 600, comfortMarginPx = 24))
        // Unknown focus: safely pan full occluded height to reveal bottom composer
        assertEquals(600, WebUiProtocolHelpers.computeWebUiImePanPx(null, 2000, 600))
        assertEquals(600, WebUiProtocolHelpers.computeWebUiImePanPx(-1, 2000, 600))
    }
}
