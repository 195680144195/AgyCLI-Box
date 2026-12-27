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

    @Test
    fun `createFile readTextForEdit writeTextFile and symlink write guard work properly`() {
        val created = ContainerFileManager.createFile(
            filesDir = filesDir,
            container = container,
            parentGuestPath = "/root",
            fileName = "script.sh",
            initialContent = "#!/bin/bash\necho hi\n",
        ).getOrThrow()
        assertEquals("/root/script.sh", created.guestPath)
        assertFalse(created.isDirectory)

        val loaded = ContainerFileManager.readTextForEdit(filesDir, container, "/root/script.sh").getOrThrow()
        assertFalse(loaded.truncated)
        assertEquals("#!/bin/bash\necho hi\n", loaded.content)

        ContainerFileManager.writeTextFile(
            filesDir = filesDir,
            container = container,
            guestPath = "/root/script.sh",
            content = "#!/bin/bash\necho updated\n",
        ).getOrThrow()
        val reloaded = ContainerFileManager.readTextForEdit(filesDir, container, "/root/script.sh").getOrThrow()
        assertEquals("#!/bin/bash\necho updated\n", reloaded.content)

        // Refuses writing directly through a symlink
        val rootfs = ContainerPaths.rootfsDir(filesDir, "c1")
        Files.createSymbolicLink(File(rootfs, "root/link.txt").toPath(), Paths.get("hello.txt"))
        assertTrue(
            ContainerFileManager.writeTextFile(filesDir, container, "/root/link.txt", "evil").isFailure,
        )
    }

    @Test
    fun `copyEntry and moveEntry support collision deduplication self-copy block and cross-container transfer`() {
        val rootfs1 = ContainerPaths.rootfsDir(filesDir, "c1")
        File(rootfs1, "root/srcDir/sub").mkdirs()
        File(rootfs1, "root/srcDir/sub/a.txt").writeText("nested")

        // Same-directory copy auto-deduplicates to "hello (1).txt"
        val dup = ContainerFileManager.copyEntry(
            filesDir = filesDir,
            sourceContainer = container,
            sourceGuestPath = "/root/hello.txt",
            targetContainer = container,
            targetDirGuestPath = "/root",
        ).getOrThrow()
        assertEquals("hello (1).txt", dup.name)
        assertEquals("hello container", File(rootfs1, "root/hello (1).txt").readText())

        // Copying a directory into itself / descendant must fail
        assertTrue(
            ContainerFileManager.copyEntry(
                filesDir = filesDir,
                sourceContainer = container,
                sourceGuestPath = "/root/srcDir",
                targetContainer = container,
                targetDirGuestPath = "/root/srcDir/sub",
            ).isFailure,
        )

        // Cross-container move into c2
        val rootfs2 = ContainerPaths.rootfsDir(filesDir, "c2")
        File(rootfs2, "root").mkdirs()
        val container2 = ContainerConfig(id = "c2", name = "Ubuntu 2", mounts = emptyList())

        val moved = ContainerFileManager.moveEntry(
            filesDir = filesDir,
            sourceContainer = container,
            sourceGuestPath = "/root/srcDir",
            targetContainer = container2,
            targetDirGuestPath = "/root",
        ).getOrThrow()
        assertEquals("/root/srcDir", moved.guestPath)
        assertFalse(File(rootfs1, "root/srcDir").exists())
        assertEquals("nested", File(rootfs2, "root/srcDir/sub/a.txt").readText())

        // Details & MIME / text heuristics
        val details = ContainerFileManager.getEntryDetails(filesDir, container, "/root/hello.txt").getOrThrow()
        assertEquals("/root/hello.txt", details.entry.guestPath)
        assertEquals("text/plain", details.mimeType)
        assertTrue(ContainerFileManager.isLikelyTextFile("settings.json"))
        assertTrue(ContainerFileManager.isLikelyTextFile(".bashrc"))
        assertFalse(ContainerFileManager.isLikelyTextFile("photo.png"))
        assertEquals("image/png", ContainerFileManager.guessMimeType("photo.png"))
    }

    @Test
    fun `writeTextFile preserves executable permissions and readTextForEdit avoids split UTF-8`() {
        val filesDir = tempFolder.newFolder("files-perms")
        val rootfs = ContainerPaths.rootfsDir(filesDir, "c-perm")
        File(rootfs, "root").mkdirs()
        val container = ContainerConfig(id = "c-perm", name = "PermTest", mounts = emptyList())

        val script = File(rootfs, "root/run.sh").apply {
            writeText("#!/bin/sh\necho hi\n")
            setExecutable(true, false)
        }
        assertTrue(script.canExecute())

        ContainerFileManager.writeTextFile(
            filesDir = filesDir,
            container = container,
            guestPath = "/root/run.sh",
            content = "#!/bin/sh\necho updated\n",
        ).getOrThrow()
        assertTrue(File(rootfs, "root/run.sh").canExecute())

        // 400 x 3-byte UTF-8 chars = 1200 bytes; 1024-byte cap (1024 % 3 == 1) splits the 342nd char.
        val utf8File = File(rootfs, "root/cn.txt")
        utf8File.writeText("你".repeat(400), Charsets.UTF_8)
        val truncated = ContainerFileManager.readTextForEdit(
            filesDir = filesDir,
            container = container,
            guestPath = "/root/cn.txt",
            maxBytes = 1024,
        ).getOrThrow()
        assertTrue(truncated.truncated)
        assertEquals("你".repeat(341), truncated.content)
        assertFalse(truncated.content.contains('\uFFFD'))
    }
}
