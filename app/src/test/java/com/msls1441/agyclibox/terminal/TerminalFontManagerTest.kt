package com.msls1441.agyclibox.terminal

import com.termux.view.TerminalRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TerminalFontManagerTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `presets catalog has unique ids, single builtin default, and HTTPS urls for downloadable fonts`() {
        val presets = TerminalFontManager.PRESETS
        assertTrue(presets.size >= 10)
        assertEquals(presets.size, presets.map { it.id }.distinct().size)

        val builtIn = presets.filter { it.isBuiltIn }
        assertEquals(1, builtIn.size)
        assertEquals(TerminalFontManager.ID_BUILTIN_DEFAULT, builtIn.first().id)

        val downloadable = presets.filterNot { it.isBuiltIn }
        assertTrue(downloadable.any { it.category == TerminalFontCategory.OPEN_SOURCE })
        assertTrue(downloadable.any { it.category == TerminalFontCategory.VENDOR })
        for (spec in downloadable) {
            assertTrue("Preset ${spec.id} must have downloadUrls", spec.downloadUrls.isNotEmpty())
            assertTrue(
                "Preset ${spec.id} URLs must be HTTPS",
                spec.downloadUrls.all { it.startsWith("https://") },
            )
        }
    }

    @Test
    fun `hasValidFontHeader validates TTF OTF TTC headers and rejects text or tiny files`() {
        val ttfFile = tempFolder.newFile("valid.ttf").apply {
            val payload = ByteArray(2048)
            payload[0] = 0x00; payload[1] = 0x01; payload[2] = 0x00; payload[3] = 0x00
            writeBytes(payload)
        }
        assertTrue(TerminalFontManager.hasValidFontHeader(ttfFile))

        val otfFile = tempFolder.newFile("valid.otf").apply {
            val payload = ByteArray(2048)
            "OTTO".toByteArray(Charsets.US_ASCII).copyInto(payload)
            writeBytes(payload)
        }
        assertTrue(TerminalFontManager.hasValidFontHeader(otfFile))

        val ttcFile = tempFolder.newFile("valid.ttc").apply {
            val payload = ByteArray(2048)
            "ttcf".toByteArray(Charsets.US_ASCII).copyInto(payload)
            writeBytes(payload)
        }
        assertTrue(TerminalFontManager.hasValidFontHeader(ttcFile))

        val htmlErrorFile = tempFolder.newFile("error.html").apply {
            writeText("<html><body>404 Not Found</body></html>".repeat(50))
        }
        assertFalse(TerminalFontManager.hasValidFontHeader(htmlErrorFile))

        val lfsPointerFile = tempFolder.newFile("lfs.ttf").apply {
            writeText("version https://git-lfs.github.com/spec/v1\noid sha256:abc\nsize 12345\n")
        }
        assertFalse(TerminalFontManager.hasValidFontHeader(lfsPointerFile))
    }

    @Test
    fun `extractRegularFontFromZip ignores macOS AppleDouble junk and extracts preferred Regular TTF`() {
        val zipFile = tempFolder.newFile("MiSans.zip")
        val fakeRealPayload = ByteArray(2048).apply {
            this[0] = 0x00; this[1] = 0x01; this[2] = 0x00; this[3] = 0x00
            "REAL_MISANS_REGULAR".toByteArray(Charsets.US_ASCII).copyInto(this, destinationOffset = 16)
        }
        val fakeJunkPayload = ByteArray(2048).apply {
            "APPLEDOUBLE_JUNK".toByteArray(Charsets.US_ASCII).copyInto(this)
        }

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("__MACOSX/MiSans/ttf/._MiSans-Regular.ttf"))
            zos.write(fakeJunkPayload)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("MiSans/ttf/._MiSans-Regular.ttf"))
            zos.write(fakeJunkPayload)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("MiSans/ttf/MiSans-Bold.ttf"))
            zos.write(fakeJunkPayload)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("MiSans/ttf/MiSans-Regular.ttf"))
            zos.write(fakeRealPayload)
            zos.closeEntry()
        }

        val outFile = tempFolder.newFile("extracted.ttf")
        TerminalFontManager.extractRegularFontFromZip(
            zipFile = zipFile,
            destFile = outFile,
            preferredFileNames = listOf("MiSans-Regular.ttf", "MiSans-Normal.ttf"),
        )
        assertTrue(TerminalFontManager.hasValidFontHeader(outFile))
        assertTrue(outFile.readBytes().decodeToString().contains("REAL_MISANS_REGULAR"))
    }

    @Test
    fun `drainUrlRequests consumes sorted spool queue, ignores tmp files, and keeps legacy compat`() {
        val ipcDir = tempFolder.newFolder("ipc")
        val reqDir = File(ipcDir, "req").apply { mkdirs() }

        // Hidden tmp file still being written must be ignored and preserved
        val inFlightTmp = File(reqDir, ".tmp.1000.123").apply {
            writeText("https://example.com/in-flight\n")
        }
        val req2 = File(reqDir, "1002-200.req").apply {
            writeText("https://accounts.google.com/second\n")
        }
        val req1 = File(reqDir, "1001-100.req").apply {
            writeText("https://accounts.google.com/first\n")
        }
        val legacyReq = File(ipcDir, "open_url.req").apply {
            writeText("https://accounts.google.com/legacy\n")
        }

        val drained = TerminalSessionManager.drainUrlRequests(ipcDir)
        assertEquals(
            listOf(
                "https://accounts.google.com/first",
                "https://accounts.google.com/second",
                "https://accounts.google.com/legacy",
            ),
            drained,
        )
        assertFalse(req1.exists())
        assertFalse(req2.exists())
        assertFalse(legacyReq.exists())
        assertTrue("In-flight .tmp file must not be deleted", inFlightTmp.exists())
    }

    @Test
    fun `TerminalRenderer computeHorizontalFit centers narrow CJK and proportional glyphs at 1 to 1 instead of stretching`() {
        // CJK glyph (1.00em) inside 2-column JetBrains Mono cell (2 * 0.60em = 1.20em -> measured = 1.667 cols)
        val cjkFit = TerminalRenderer.computeHorizontalFit(2, 1.0f / 0.6f, false)
        assertEquals(1.0f, cjkFit[0], 0.0001f)
        assertEquals((2.0f - (1.0f / 0.6f)) * 0.5f, cjkFit[1], 0.001f)

        // Narrow proportional letter 'i' (0.25em) inside 1-column MiSans/OPPO cell (0.60em -> measured = 0.417 cols)
        val narrowLatinFit = TerminalRenderer.computeHorizontalFit(1, 0.25f / 0.60f, false)
        assertEquals(1.0f, narrowLatinFit[0], 0.0001f)
        assertTrue("Narrow letter must be centered cleanly", narrowLatinFit[1] > 0.25f)

        // Overflowing wide glyph (e.g. 'W' at 0.85em inside 0.60em cell -> measured = 1.417 cols) shrinks to fit
        val wideFit = TerminalRenderer.computeHorizontalFit(1, 0.85f / 0.60f, false)
        assertEquals(0.60f / 0.85f, wideFit[0], 0.001f)
        assertEquals(0.0f, wideFit[1], 0.0001f)

        // Box-drawing / block-element glyphs scale to exact cell width so TUI frames connect seamlessly
        assertTrue(TerminalRenderer.isBoxOrBlockGlyph('─'.code))
        assertTrue(TerminalRenderer.isBoxOrBlockGlyph('█'.code))
        assertFalse(TerminalRenderer.isBoxOrBlockGlyph('中'.code))
        assertFalse(TerminalRenderer.isBoxOrBlockGlyph('i'.code))
        val boxFit = TerminalRenderer.computeHorizontalFit(1, 0.8f, true)
        assertEquals(1.25f, boxFit[0], 0.001f)
        assertEquals(0.0f, boxFit[1], 0.0001f)
    }

    @Test
    fun `TerminalRenderer computeVerticalMetrics enforces comfortable row spacing floor for tight fonts`() {
        // Tight Ubuntu Mono at 36px: natural fontSpacing = 36px (1.00em), ascent = -30px
        val tight = TerminalRenderer.computeVerticalMetrics(36, 36.0f, -30.0f)
        val expectedMin = kotlin.math.ceil(36 * 1.28f).toInt()
        assertEquals(expectedMin, tight[0])
        assertTrue("Top padding must shift ascent upward", tight[1] < -30)
        assertEquals(tight[0] + tight[1], tight[2])

        // Spacious JetBrains Mono at 36px: natural fontSpacing = 47.52px (1.32em) > 1.28em floor
        val spacious = TerminalRenderer.computeVerticalMetrics(36, 47.52f, -36.72f)
        assertEquals(48, spacious[0])
        assertEquals(-36, spacious[1])
        assertEquals(12, spacious[2])
    }
}
