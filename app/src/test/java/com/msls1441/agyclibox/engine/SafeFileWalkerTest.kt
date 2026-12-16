package com.msls1441.agyclibox.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

class SafeFileWalkerTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `calculateRegularFileBytes sums regular files and ignores circular and broken symlinks`() {
        val root = tempFolder.newFolder("rootfs")
        val sub = File(root, "usr/bin").apply { mkdirs() }
        File(sub, "bash").writeBytes(ByteArray(1234) { 1 })
        File(root, "etc").mkdirs()
        File(root, "etc/hosts").writeBytes(ByteArray(56) { 2 })

        // Circular symlink to self (loop -> .)
        Files.createSymbolicLink(File(sub, "loop").toPath(), Paths.get("."))
        // Parent symlink (up -> ..)
        Files.createSymbolicLink(File(sub, "up").toPath(), Paths.get(".."))
        // Broken symlink
        Files.createSymbolicLink(File(root, "broken").toPath(), Paths.get("/nonexistent/target"))

        val total = SafeFileWalker.calculateRegularFileBytes(root)
        assertEquals(1290L, total)

        val files = SafeFileWalker.listRegularFilesNoFollow(root)
        assertEquals(2, files.size)
        assertTrue(files.any { it.name == "bash" })
        assertTrue(files.any { it.name == "hosts" })
    }

    @Test
    fun `copyTreePreservingSymlinks clones nested dirs, executable bit, relative and circular symlinks`() {
        val src = tempFolder.newFolder("src-rootfs")
        val dst = tempFolder.newFolder("dst-rootfs")

        val binDir = File(src, "usr/bin").apply { mkdirs() }
        val agy = File(binDir, "agy").apply {
            writeText("#!/bin/sh\necho agy\n")
            setExecutable(true, false)
        }
        val nestedDir = File(src, "etc/apt/sources.list.d").apply { mkdirs() }
        File(nestedDir, "ubuntu.sources").writeText("Types: deb\n")

        Files.createSymbolicLink(File(src, "bin").toPath(), Paths.get("usr/bin"))
        Files.createSymbolicLink(File(binDir, "loop").toPath(), Paths.get("."))
        Files.createSymbolicLink(File(src, "broken").toPath(), Paths.get("/nonexistent/target"))

        val result = SafeFileWalker.copyTreePreservingSymlinks(src, dst)
        assertEquals(2, result.entriesCopied - result.symlinksCreated)
        assertEquals(3, result.symlinksCreated)
        assertEquals(agy.length() + File(nestedDir, "ubuntu.sources").length(), result.bytesCopied)

        val copiedAgy = File(dst, "usr/bin/agy")
        assertTrue(copiedAgy.exists())
        assertTrue(copiedAgy.canExecute())
        assertEquals("#!/bin/sh\necho agy\n", copiedAgy.readText())
        assertEquals("Types: deb\n", File(dst, "etc/apt/sources.list.d/ubuntu.sources").readText())

        assertTrue(Files.isSymbolicLink(File(dst, "bin").toPath()))
        assertEquals(Paths.get("usr/bin"), Files.readSymbolicLink(File(dst, "bin").toPath()))
        assertTrue(Files.isSymbolicLink(File(dst, "usr/bin/loop").toPath()))
        assertEquals(Paths.get("."), Files.readSymbolicLink(File(dst, "usr/bin/loop").toPath()))
        assertTrue(Files.isSymbolicLink(File(dst, "broken").toPath()))
    }

    @Test
    fun `deleteTreeSafely removes circular symlinks and read-only dirs without touching external symlink targets`() {
        val externalDir = tempFolder.newFolder("external-host-data")
        val externalFile = File(externalDir, "important.txt").apply { writeText("do not delete") }

        val target = tempFolder.newFolder("container-to-delete")
        val roDir = File(target, "go/pkg/mod").apply { mkdirs() }
        File(roDir, "mod.txt").writeText("readonly")
        // Circular symlink + symlink pointing outside into externalDir
        Files.createSymbolicLink(File(target, "loop").toPath(), Paths.get("."))
        Files.createSymbolicLink(File(target, "host-link").toPath(), externalDir.toPath())
        roDir.setWritable(false, false)

        val deleted = SafeFileWalker.deleteTreeSafely(target)
        assertTrue(deleted)
        assertFalse(target.exists())
        // External host directory and file must remain completely untouched
        assertTrue(externalDir.exists())
        assertTrue(externalFile.exists())
        assertEquals("do not delete", externalFile.readText())
    }
}
