package com.msls1441.agyclibox.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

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
}
