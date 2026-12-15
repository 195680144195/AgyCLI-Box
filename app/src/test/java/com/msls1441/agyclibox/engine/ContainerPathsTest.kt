package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.AgentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

class ContainerPathsTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `multi-container paths are completely isolated per container id`() {
        val filesDir = tempFolder.newFolder("files")
        val rootA = ContainerPaths.rootfsDir(filesDir, "container-a")
        val rootB = ContainerPaths.rootfsDir(filesDir, "container-b")
        val tmpA = ContainerPaths.prootTmpDir(filesDir, "container-a")
        val tmpB = ContainerPaths.prootTmpDir(filesDir, "container-b")

        assertNotEquals(rootA.absolutePath, rootB.absolutePath)
        assertNotEquals(tmpA.absolutePath, tmpB.absolutePath)
        assertEquals(
            File(filesDir, "containers/container-a/rootfs").absolutePath,
            rootA.absolutePath,
        )
        assertEquals(
            File(filesDir, "containers/container-b/rootfs").absolutePath,
            rootB.absolutePath,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `sanitizeContainerId rejects path traversal`() {
        ContainerPaths.sanitizeContainerId("../etc")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `sanitizeContainerId rejects slashes`() {
        ContainerPaths.sanitizeContainerId("a/b")
    }

    @Test
    fun `isRootfsPopulated and isAgyInstalled reflect guest files`() {
        val filesDir = tempFolder.newFolder("files-check")
        val id = "ubuntu-1"
        assertFalse(ContainerPaths.isRootfsPopulated(filesDir, id))
        assertFalse(ContainerPaths.isAgyInstalled(filesDir, id))

        val rootfs = ContainerPaths.rootfsDir(filesDir, id)
        File(rootfs, "bin").mkdirs()
        File(rootfs, "etc").mkdirs()
        File(rootfs, "bin/bash").writeText("#!/bin/sh\n")
        assertTrue(ContainerPaths.isRootfsPopulated(filesDir, id))
        assertFalse(ContainerPaths.isAgyInstalled(filesDir, id))

        val agy = ContainerPaths.guestAgyLocalBin(filesDir, id)
        agy.parentFile!!.mkdirs()
        agy.writeText("binary-payload")
        assertTrue(ContainerPaths.isAgyInstalled(filesDir, id))
    }

    @Test
    fun `agycliUrlRequestFile and agycliUrlLogFile resolve under rootfs tmp agycli`() {
        val filesDir = tempFolder.newFolder("files-ipc")
        val id = "ubuntu-ipc"
        val ipcDir = ContainerPaths.agycliIpcDir(filesDir, id)
        val req = ContainerPaths.agycliUrlRequestFile(filesDir, id)
        val log = ContainerPaths.agycliUrlLogFile(filesDir, id)

        assertEquals(
            File(filesDir, "containers/ubuntu-ipc/rootfs/tmp/.agycli").absolutePath,
            ipcDir.absolutePath,
        )
        assertEquals(File(ipcDir, "open_url.req").absolutePath, req.absolutePath)
        assertEquals(File(ipcDir, "urls.log").absolutePath, log.absolutePath)
    }

    @Test
    fun `detectInstalledAgents finds regular binaries relative symlinks and chroot absolute symlinks`() {
        val filesDir = tempFolder.newFolder("files-agents")
        val id = "ubuntu-multi-agent"
        val rootfs = ContainerPaths.rootfsDir(filesDir, id).apply { mkdirs() }

        assertTrue(ContainerPaths.detectInstalledAgents(filesDir, id).isEmpty())

        // 1. agy as regular binary in /root/.local/bin/agy
        val agyBin = File(rootfs, "root/.local/bin/agy").apply {
            parentFile!!.mkdirs()
            writeText("#!/bin/sh\n")
        }
        assertTrue(agyBin.exists())

        // 2. codex as relative symlink (mimicking npm global install)
        val codexTarget = File(rootfs, "usr/local/lib/node_modules/@openai/codex/bin/codex").apply {
            parentFile!!.mkdirs()
            writeText("#!/usr/bin/env node\n")
        }
        assertTrue(codexTarget.exists())
        val usrLocalBin = File(rootfs, "usr/local/bin").apply { mkdirs() }
        Files.createSymbolicLink(
            File(usrLocalBin, "codex").toPath(),
            Paths.get("../lib/node_modules/@openai/codex/bin/codex"),
        )

        // 3. claude as chroot-absolute symlink (/usr/local/bin/claude -> /opt/claude/bin/claude)
        val claudeReal = File(rootfs, "opt/claude/bin/claude").apply {
            parentFile!!.mkdirs()
            writeText("elf-binary")
        }
        assertTrue(claudeReal.exists())
        Files.createSymbolicLink(
            File(usrLocalBin, "claude").toPath(),
            Paths.get("/opt/claude/bin/claude"),
        )

        val detected = ContainerPaths.detectInstalledAgents(filesDir, id)
        assertEquals(
            setOf(AgentRegistry.ID_AGY, AgentRegistry.ID_CODEX, AgentRegistry.ID_CLAUDE),
            detected,
        )
    }

    @Test
    fun `rootfsCacheDir and rootfsCacheMetaFile resolve inside persistent rootfs-cache`() {
        val filesDir = tempFolder.newFolder("files-cache")
        val cacheDir = ContainerPaths.rootfsCacheDir(filesDir)
        val metaFile = ContainerPaths.rootfsCacheMetaFile(filesDir)
        assertEquals(File(filesDir, "rootfs-cache").absolutePath, cacheDir.absolutePath)
        assertEquals(File(cacheDir, "cache-meta.json").absolutePath, metaFile.absolutePath)
    }
}
