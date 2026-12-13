package com.msls1441.agyclibox.engine

import java.io.File

/**
 * Computes isolated filesystem paths for multi-container PRoot Ubuntu 24.04 instances.
 * All container roots live under filesDir/containers/<id>/rootfs.
 */
object ContainerPaths {

    private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9._-]+$")

    fun sanitizeContainerId(containerId: String): String {
        val trimmed = containerId.trim()
        require(trimmed.isNotEmpty() && SAFE_ID_REGEX.matches(trimmed) && !trimmed.contains("..")) {
            "Invalid containerId: '$containerId'"
        }
        return trimmed
    }

    fun containersRootDir(filesDir: File): File = File(filesDir, "containers")

    fun containerDir(filesDir: File, containerId: String): File =
        File(containersRootDir(filesDir), sanitizeContainerId(containerId))

    fun rootfsDir(filesDir: File, containerId: String): File =
        File(containerDir(filesDir, containerId), "rootfs")

    fun prootTmpDir(filesDir: File, containerId: String): File =
        File(containerDir(filesDir, containerId), "tmp")

    fun fakeProcStatFile(filesDir: File, containerId: String): File =
        File(containerDir(filesDir, containerId), "proc_stat")

    fun prootLibsDir(filesDir: File): File = File(filesDir, "proot-libs")

    fun downloadsDir(filesDir: File): File = File(filesDir, "downloads")

    /**
     * Persistent cross-container shared host directory living inside app-private filesDir
     * (requires no external storage permission and survives deleting individual containers).
     */
    fun sharedContainersDir(filesDir: File): File = File(filesDir, "containers-shared")

    fun guestAgyConfigDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "root/.gemini/antigravity-cli")

    fun guestAgySettingsFile(filesDir: File, containerId: String): File =
        File(guestAgyConfigDir(filesDir, containerId), "settings.json")

    fun guestScriptsStagingDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "tmp/agycli-scripts")

    fun guestOfflineStagingDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "tmp/agy-offline")

    fun agycliIpcDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "tmp/.agycli")

    fun agycliUrlRequestFile(filesDir: File, containerId: String): File =
        File(agycliIpcDir(filesDir, containerId), "open_url.req")

    fun agycliUrlLogFile(filesDir: File, containerId: String): File =
        File(agycliIpcDir(filesDir, containerId), "urls.log")

    fun guestAgyLocalBin(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "root/.local/bin/agy")

    fun guestAgyUsrLocalBin(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "usr/local/bin/agy")

    fun isRootfsPopulated(filesDir: File, containerId: String): Boolean {
        val rootfs = rootfsDir(filesDir, containerId)
        val hasShell = File(rootfs, "bin/bash").exists() || File(rootfs, "usr/bin/bash").exists() ||
            File(rootfs, "bin/sh").exists()
        val hasEtc = File(rootfs, "etc").isDirectory
        return hasShell && hasEtc
    }

    fun isAgyInstalled(filesDir: File, containerId: String): Boolean {
        val localBin = guestAgyLocalBin(filesDir, containerId)
        val usrLocalBin = guestAgyUsrLocalBin(filesDir, containerId)
        return (localBin.exists() && localBin.length() > 0L) ||
            (usrLocalBin.exists() && usrLocalBin.length() > 0L)
    }
}
