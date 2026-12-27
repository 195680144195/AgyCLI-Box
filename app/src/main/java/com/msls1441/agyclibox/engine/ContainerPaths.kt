package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.AgentRegistry
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/**
 * Computes isolated filesystem paths for multi-container PRoot Ubuntu 24.04 instances.
 * All container roots live under filesDir/containers/<id>/rootfs.
 */
object ContainerPaths {

    private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9._-]+$")

    fun sanitizeContainerId(containerId: String): String {
        val trimmed = containerId.trim()
        require(
            trimmed.isNotEmpty() &&
                trimmed != "." &&
                !trimmed.startsWith(".") &&
                !trimmed.endsWith(".") &&
                SAFE_ID_REGEX.matches(trimmed) &&
                !trimmed.contains(".."),
        ) {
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
     * Persistent cache directory storing the downloaded Ubuntu 24.04 arm64 rootfs archive
     * so creating additional containers reuses it immediately without re-downloading.
     */
    fun rootfsCacheDir(filesDir: File): File = File(filesDir, "rootfs-cache")

    fun rootfsCacheMetaFile(filesDir: File): File = File(rootfsCacheDir(filesDir), "cache-meta.json")

    /**
     * Persistent cross-container shared host directory living inside app-private filesDir
     * (requires no external storage permission and survives deleting individual containers).
     */
    fun sharedContainersDir(filesDir: File): File = File(filesDir, "containers-shared")

    fun guestAgyConfigDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "root/.gemini/antigravity-cli")

    fun guestAgySettingsFile(filesDir: File, containerId: String): File =
        File(guestAgyConfigDir(filesDir, containerId), "settings.json")

    fun guestAgySharedConfigDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "root/.gemini/config")

    fun guestAgyWebUiConfigFile(filesDir: File, containerId: String): File =
        File(guestAgySharedConfigDir(filesDir, containerId), "config.json")

    fun guestAgyMcpConfigFile(filesDir: File, containerId: String): File =
        File(guestAgySharedConfigDir(filesDir, containerId), "mcp_config.json")

    fun guestCodexConfigDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "root/.codex")

    fun guestCodexConfigFile(filesDir: File, containerId: String): File =
        File(guestCodexConfigDir(filesDir, containerId), "config.toml")

    fun guestClaudeConfigDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "root/.claude")

    fun guestClaudeSettingsFile(filesDir: File, containerId: String): File =
        File(guestClaudeConfigDir(filesDir, containerId), "settings.json")

    fun guestConfigFileForAgent(filesDir: File, containerId: String, agentId: String): File =
        when (agentId.lowercase()) {
            AgentRegistry.ID_CODEX -> guestCodexConfigFile(filesDir, containerId)
            AgentRegistry.ID_CLAUDE -> guestClaudeSettingsFile(filesDir, containerId)
            else -> guestAgySettingsFile(filesDir, containerId)
        }

    fun guestScriptsStagingDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "tmp/agycli-scripts")

    fun guestOfflineStagingDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "tmp/agy-offline")

    fun agycliIpcDir(filesDir: File, containerId: String): File =
        File(rootfsDir(filesDir, containerId), "tmp/.agycli")

    fun agycliUrlQueueDir(filesDir: File, containerId: String): File =
        File(agycliIpcDir(filesDir, containerId), "req")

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

    fun isAgyInstalled(filesDir: File, containerId: String): Boolean =
        AgentRegistry.ID_AGY in detectInstalledAgents(filesDir, containerId)

    /**
     * Scans container rootfs for all registered AI Agent binaries (handling both regular files,
     * relative symlinks such as npm global bins, and chroot-absolute symlinks).
     */
    fun detectInstalledAgents(filesDir: File, containerId: String): Set<String> {
        val rootfs = rootfsDir(filesDir, containerId)
        if (!rootfs.isDirectory) return emptySet()
        val found = LinkedHashSet<String>()
        for (spec in AgentRegistry.ALL) {
            if (spec.binarySearchPaths.any { rel -> isGuestBinaryPresent(rootfs, rel) }) {
                found += spec.id
            }
        }
        return found
    }

    /**
     * Resolves a guest-relative path inside [rootfs] while following BOTH relative and
     * chroot-absolute symlinks at every intermediate directory component (such as Codex's
     * `/root/.local/bin/codex -> /root/.codex/packages/standalone/current/bin/codex`
     * where `current -> /root/.codex/packages/standalone/releases/<ver>`).
     */
    fun resolveGuestPath(rootfs: File, relativePath: String): File? {
        val rootPath = rootfs.toPath().toAbsolutePath().normalize()
        val pending = ArrayDeque<String>()
        relativePath.split('/').filter { it.isNotEmpty() }.forEach { pending.addLast(it) }

        var current: Path = rootPath
        var symlinkHops = 0

        while (pending.isNotEmpty()) {
            val segment = pending.removeFirst()
            if (segment == ".") continue
            if (segment == "..") {
                if (current != rootPath) {
                    current = current.parent ?: rootPath
                }
                continue
            }
            current = current.resolve(segment)
            if (!current.startsWith(rootPath)) return null

            if (Files.isSymbolicLink(current)) {
                symlinkHops++
                if (symlinkHops > 24) return null
                val target = runCatching { Files.readSymbolicLink(current) }.getOrNull() ?: return null
                val targetStr = target.toString()
                val targetSegments = targetStr.split('/').filter { it.isNotEmpty() }
                if (target.isAbsolute) {
                    current = rootPath
                } else {
                    current = current.parent ?: rootPath
                }
                for (i in targetSegments.lastIndex downTo 0) {
                    pending.addFirst(targetSegments[i])
                }
            }
        }
        return current.toFile()
    }

    private fun isGuestBinaryPresent(rootfs: File, relativePath: String): Boolean {
        val resolvedFile = resolveGuestPath(rootfs, relativePath) ?: return false
        return resolvedFile.exists() && resolvedFile.isFile && resolvedFile.length() > 0L
    }
}
