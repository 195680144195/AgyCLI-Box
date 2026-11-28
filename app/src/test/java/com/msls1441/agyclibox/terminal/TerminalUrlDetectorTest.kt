package com.msls1441.agyclibox.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalUrlDetectorTest {

    @Test
    fun `extracts google oauth url and strips trailing punctuation`() {
        val output = """
            Please open this URL in your browser to authenticate:
            (https://accounts.google.com/o/oauth2/v2/auth?client_id=12345&redirect_uri=http://localhost:8080/oauth2callback&scope=openid).
            Then return to agy.
        """.trimIndent()

        val urls = TerminalUrlDetector.extractUrls(output)
        assertEquals(
            listOf("https://accounts.google.com/o/oauth2/v2/auth?client_id=12345&redirect_uri=http://localhost:8080/oauth2callback&scope=openid"),
            urls,
        )
        assertTrue(TerminalUrlDetector.isOAuthUrl(urls.first()))
    }

    @Test
    fun `extractUrlsFromBuffer orders most recent urls first and deduplicates`() {
        val transcript = """
            Fetching https://example.com/first
            Login: https://accounts.google.com/o/oauth2/auth?state=abc
            Fetching https://example.com/first
            Docs: https://developers.google.com/antigravity
        """.trimIndent()

        val urls = TerminalUrlDetector.extractUrlsFromBuffer(transcript)
        assertEquals(
            listOf(
                "https://developers.google.com/antigravity",
                "https://accounts.google.com/o/oauth2/auth?state=abc",
                "https://example.com/first",
            ),
            urls,
        )
        assertFalse(TerminalUrlDetector.isOAuthUrl("https://example.com/first"))
    }

    @Test
    fun `extractUrlAt locates url spanning tapped column`() {
        val line = "Open https://accounts.google.com/signin?flow=1 now"
        assertEquals(
            "https://accounts.google.com/signin?flow=1",
            TerminalUrlDetector.extractUrlAt(wordAtTap = null, lineText = line, column = 12),
        )
        assertNull(TerminalUrlDetector.extractUrlAt(wordAtTap = null, lineText = line, column = 1))
    }

    @Test
    fun `preserves balanced parentheses inside url`() {
        val text = "See https://en.wikipedia.org/wiki/Foo_(bar)."
        assertEquals(
            listOf("https://en.wikipedia.org/wiki/Foo_(bar)"),
            TerminalUrlDetector.extractUrls(text),
        )
    }

    @Test
    fun `extracts full 14-line hard-wrapped google oauth url intact`() {
        val wrappedOutput = """
            Opening browser for authentication. If it doesn't open, visit:
            https://accounts.google.com/o/oauth2/auth?a
            ccess_type=offline&client_id=1071006060591
            -4uhccin2s0h5m08i80r3f4d9132h901r.apps.go
            ogleusercontent.com&code_challenge=ABCDEFG
            HIJKLMNOPQRSTUVWXYZ1234567890abcdefghijklm
            &code_challenge_method=S256&prompt=consent
            &redirect_uri=http%3A%2F%2Flocalhost%3A412
            34%2Foauth2callback&response_type=code&sco
            pe=https%3A%2F%2Fwww.googleapis.com%2Fauth
            %2Fcloud-platform+https%3A%2F%2Fwww.google
            apis.com%2Fauth%2Fuserinfo.email+https%3A%
            2F%2Fwww.googleapis.com%2Fauth%2Fuserinfo.
            profile+openid&state=0123456789abcdef01234
            56789abcdef
            Waiting for callback...
        """.trimIndent()

        val expectedUrl =
            "https://accounts.google.com/o/oauth2/auth?" +
                "access_type=offline&client_id=1071006060591" +
                "-4uhccin2s0h5m08i80r3f4d9132h901r.apps.googleusercontent.com" +
                "&code_challenge=ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890abcdefghijklm" +
                "&code_challenge_method=S256&prompt=consent" +
                "&redirect_uri=http%3A%2F%2Flocalhost%3A41234%2Foauth2callback" +
                "&response_type=code&scope=https%3A%2F%2Fwww.googleapis.com%2Fauth" +
                "%2Fcloud-platform+https%3A%2F%2Fwww.googleapis.com%2Fauth" +
                "%2Fuserinfo.email+https%3A%2F%2Fwww.googleapis.com%2Fauth" +
                "%2Fuserinfo.profile+openid&state=0123456789abcdef0123456789abcdef"

        val extracted = TerminalUrlDetector.extractUrls(wrappedOutput)
        assertEquals(listOf(expectedUrl), extracted)
        assertTrue(TerminalUrlDetector.isOAuthUrl(extracted.first()))
    }

    @Test
    fun `strips control chars and stray box borders from continuation lines`() {
        val wrapped = "│ https://accounts.google.com/o/oauth2/auth?st\u0000\n│ ate=abc123&scope=openid │\nDone."
        assertEquals(
            listOf("https://accounts.google.com/o/oauth2/auth?state=abc123&scope=openid"),
            TerminalUrlDetector.extractUrls(wrapped),
        )
    }
}
