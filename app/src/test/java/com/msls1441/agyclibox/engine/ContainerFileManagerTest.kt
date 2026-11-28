package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MountBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ContainerFileManagerTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var sharedHostDir: File
    private lateinit var container: ContainerConfig

    @Before
    fun setUp() {
        filesDir = tempFolder.newFolder("files")
        sharedHostDir = tempFolder.newFolder("shared-agycli")
        val rootfs = ContainerPaths.rootfsDir(filesDir, "c1")
        File(rootfs, "root").mkdirs()
        File(rootfs, "etc").mkdirs()
        File(rootfs, "root/hello.txt").writeText("hello container")
        File(sharedHostDir, "shared_note.md").writeText("# shared")

        container = ContainerConfig(
            id = "c1",
            name = "Ubuntu",
            mounts = listOf(
                MountBinding(
                    id = MountBinding.DEFAULT_ID,
                    hostPath = sharedHostDir.absolutePath,
                    guestPath = "/root/agycli",
                    enabled = true,
                    isDefault = true,
                ),
            ),
        )
    }

    @Test
    fun `resolveGuestPathToHostFile maps mounts and rootfs paths and blocks traversal`() {
        val mountFile = ContainerFileManager.resolveGuestPathToHostFile(filesDir, container, "/root/agycli/shared_note.md")
        assertEquals(File(sharedHostDir, "shared_note.md").absolutePath, mountFile.absolutePath)

        val rootfsFile = ContainerFileManager.resolveGuestPathToHostFile(filesDir, container, "/root/hello.txt")
        assertEquals(
            File(ContainerPaths.rootfsDir(filesDir, "c1"), "root/hello.txt").absolutePath,
            rootfsFile.absolutePath,
        )

        var threw = false
        try {
            ContainerFileManager.resolveGuestPathToHostFile(filesDir, container, "/root/../../etc/passwd")
        } catch (_: SecurityException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `listDirectory shows directories and mount points first in alphabetical order`() {
        val rootfs = ContainerPaths.rootfsDir(filesDir, "c1")
        File(rootfs, "root/zeta").mkdirs()
        File(rootfs, "root/alpha.txt").writeText("a")

        val entries = ContainerFileManager.listDirectory(filesDir, container, "/root").getOrThrow()
        assertEquals(listOf("agycli", "zeta", "alpha.txt", "hello.txt"), entries.map { it.name })
        assertTrue(entries[0].isMountPoint)
        assertTrue(entries[0].isDirectory)
        assertFalse(entries[2].isDirectory)
    }

    @Test
    fun `createDirectory renameEntry readTextPreview and deleteEntry work safely`() {
        val created = ContainerFileManager.createDirectory(filesDir, container, "/root", "docs").getOrThrow()
        assertTrue(created.isDirectory)
        assertEquals("/root/docs", created.guestPath)

        val renamed = ContainerFileManager.renameEntry(filesDir, container, "/root/hello.txt", "welcome.txt").getOrThrow()
        assertEquals("/root/welcome.txt", renamed.guestPath)

        val preview = ContainerFileManager.readTextPreview(filesDir, container, "/root/welcome.txt").getOrThrow()
        assertEquals("hello container", preview)

        // Cannot delete '/' or active mount root
        assertTrue(ContainerFileManager.deleteEntry(filesDir, container, "/").isFailure)
        assertTrue(ContainerFileManager.deleteEntry(filesDir, container, "/root/agycli").isFailure)

        assertTrue(ContainerFileManager.deleteEntry(filesDir, container, "/root/welcome.txt").isSuccess)
    }

    @Test
    fun `quickExportToSharedDir copies guest file into enabled shared mount directory`() {
        val exported = ContainerFileManager.quickExportToSharedDir(filesDir, container, "/root/hello.txt").getOrThrow()
        assertEquals(File(sharedHostDir, "hello.txt").canonicalPath, exported.canonicalPath)
        assertEquals("hello container", exported.readText())
    }
}
