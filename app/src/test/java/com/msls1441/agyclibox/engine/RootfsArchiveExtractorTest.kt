package com.msls1441.agyclibox.engine

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files

class RootfsArchiveExtractorTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `extract tar gz preserves symlinks, files, and handles rootfs absolute symlinks`() {
        val archive = tempFolder.newFile("rootfs.tar.gz")
        val target = tempFolder.newFolder("rootfs")

        FileOutputStream(archive).use { fos ->
            GzipCompressorOutputStream(fos).use { gzos ->
                TarArchiveOutputStream(gzos).use { tar ->
                    // Regular file
                    val content = "#!/bin/bash\necho ok\n".toByteArray()
                    val fileEntry = TarArchiveEntry("usr/bin/agy").apply {
                        size = content.size.toLong()
                        mode = 0b111_101_101 // 0755
                    }
                    tar.putArchiveEntry(fileEntry)
                    tar.write(content)
                    tar.closeArchiveEntry()

                    // Relative symlink
                    val symEntry = TarArchiveEntry("bin", TarArchiveEntry.LF_SYMLINK).apply {
                        linkName = "usr/bin"
                    }
                    tar.putArchiveEntry(symEntry)
                    tar.closeArchiveEntry()

                    // Absolute rootfs-internal symlink (/var/run -> /run) + file under it
                    val absSym = TarArchiveEntry("var/run", TarArchiveEntry.LF_SYMLINK).apply {
                        linkName = "/run"
                    }
                    tar.putArchiveEntry(absSym)
                    tar.closeArchiveEntry()

                    val pidBytes = "123".toByteArray()
                    val pidEntry = TarArchiveEntry("var/run/test.pid").apply {
                        size = pidBytes.size.toLong()
                        mode = 0b110_100_100
                    }
                    tar.putArchiveEntry(pidEntry)
                    tar.write(pidBytes)
                    tar.closeArchiveEntry()
                }
            }
        }

        val result = RootfsArchiveExtractor.extract(archive, target)
        assertTrue(result.entriesExtracted >= 4)
        assertEquals(2, result.symlinksCreated)
        val agy = File(target, "usr/bin/agy")
        assertTrue(agy.exists())
        assertTrue(agy.canExecute())
        assertTrue(Files.isSymbolicLink(File(target, "bin").toPath()))
        assertTrue(File(target, "run/test.pid").exists())
    }

    @Test
    fun `extract tar xz works properly`() {
        val archive = tempFolder.newFile("rootfs.tar.xz")
        val target = tempFolder.newFolder("rootfs-xz")

        FileOutputStream(archive).use { fos ->
            XZOutputStream(fos, LZMA2Options(1)).use { xzos ->
                TarArchiveOutputStream(xzos).use { tar ->
                    val bytes = "hello ubuntu\n".toByteArray()
                    val entry = TarArchiveEntry("etc/motd").apply {
                        size = bytes.size.toLong()
                        mode = 0b110_100_100
                    }
                    tar.putArchiveEntry(entry)
                    tar.write(bytes)
                    tar.closeArchiveEntry()
                }
            }
        }

        val result = RootfsArchiveExtractor.extract(archive, target)
        assertEquals(1, result.entriesExtracted)
        assertEquals("hello ubuntu\n", File(target, "etc/motd").readText())
    }

    @Test(expected = SecurityException::class)
    fun `extract blocks path traversal entries`() {
        val archive = tempFolder.newFile("evil.tar")
        val target = tempFolder.newFolder("rootfs-evil")

        FileOutputStream(archive).use { fos ->
            TarArchiveOutputStream(fos).use { tar ->
                val bytes = "evil".toByteArray()
                val entry = TarArchiveEntry("../../evil.txt").apply {
                    size = bytes.size.toLong()
                }
                tar.putArchiveEntry(entry)
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }

        RootfsArchiveExtractor.extract(archive, target)
    }
}
