package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.model.MountBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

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

    @Test
    fun `listDirectory resolves chroot absolute symlinks and blocks chained symlink escape`() {
        val rootfs = ContainerPaths.rootfsDir(filesDir, "c1")
        val runDir = File(rootfs, "run").apply { mkdirs() }
        File(runDir, "daemon.pid").writeText("42")
        val varDir = File(rootfs, "var").apply { mkdirs() }
        Files.createSymbolicLink(File(varDir, "run").toPath(), Paths.get("/run"))

        // Chroot absolute symlink /var/run -> /run must show as directory
        val varEntries = ContainerFileManager.listDirectory(filesDir, container, "/var").getOrThrow()
        val runEntry = varEntries.single { it.name == "run" }
        assertTrue(runEntry.isSymlink)
        assertTrue(runEntry.isDirectory)

        // 2-hop symlink escape must throw SecurityException
        Files.createSymbolicLink(File(rootfs, "root/escape1").toPath(), Paths.get("../../../../etc"))
        Files.createSymbolicLink(File(rootfs, "root/escape2").toPath(), Paths.get("escape1"))
        var blocked = false
        try {
            ContainerFileManager.resolveGuestPathToHostFile(filesDir, container, "/root/escape2/passwd", followLeafSymlink = true)
        } catch (_: SecurityException) {
            blocked = true
        }
        assertTrue(blocked)
    }

    @Test
    fun `cross-container shared extraMount is visible and browsable across containers`() {
        val shareConfig = CrossContainerShareConfig(enabled = true, guestPath = "/root/containers-shared")
        val sharedMount = ProotCommandBuilder.buildCrossContainerSharedMount(
            filesDir = filesDir,
            shareConfig = shareConfig,
            ensureHostDir = true,
        )!!
        File(sharedMount.hostPath, "handoff.txt").writeText("shared between containers")

        val entries = ContainerFileManager.listDirectory(
            filesDir = filesDir,
            container = container,
            guestPath = "/root",
            extraMounts = listOf(sharedMount),
        ).getOrThrow()
        assertTrue(entries.any { it.name == "containers-shared" && it.isMountPoint && it.isDirectory })

        val content = ContainerFileManager.readTextPreview(
            filesDir = filesDir,
            container = container,
            guestPath = "/root/containers-shared/handoff.txt",
            extraMounts = listOf(sharedMount),
        ).getOrThrow()
        assertEquals("shared between containers", content)
    }
}
