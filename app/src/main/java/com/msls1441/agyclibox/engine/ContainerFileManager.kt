package com.msls1441.agyclibox.engine

import android.content.Context
import android.net.Uri
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MountBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * Metadata entry for a file, directory, symlink, or bind mount inside a container.
 */
data class ContainerFileEntry(
    val name: String,
    val guestPath: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val isMountPoint: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val symlinkTarget: String? = null,
)

/**
 * Host-side container file browser & transfer operations mapping guest paths across
 * container rootfs and active [MountBinding] host directories with path-traversal protection.
 */
object ContainerFileManager {

    fun normalizeGuestPath(rawPath: String): String {
        val raw = rawPath.trim()
        if (raw.isEmpty() || raw == "/") return "/"
        val segments = raw.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.any { it == ".." }) {
            throw SecurityException("Path traversal '..' is not allowed: $rawPath")
        }
        return if (segments.isEmpty()) "/" else "/${segments.joinToString("/")}"
    }

    fun parentGuestPath(guestPath: String): String {
        val normalized = normalizeGuestPath(guestPath)
        if (normalized == "/") return "/"
        val idx = normalized.lastIndexOf('/')
        return if (idx <= 0) "/" else normalized.substring(0, idx)
    }

    fun resolveGuestPathToHostFile(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): File = resolveGuestPathToHostFile(
        filesDir = context.filesDir,
        container = container,
        guestPath = guestPath,
        extraMounts = extraMounts,
    )

    fun resolveGuestPathToHostFile(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        followLeafSymlink: Boolean = true,
        extraMounts: List<MountBinding> = emptyList(),
    ): File {
        val normalizedGuest = normalizeGuestPath(guestPath)
        val matchedMount = findLongestMatchingMount(container, normalizedGuest, extraMounts)
        if (matchedMount != null) {
            val mountGuest = normalizeGuestPath(matchedMount.guestPath)
            val mountHostRoot = File(matchedMount.hostPath.trim())
            val rel = if (normalizedGuest == mountGuest) {
                ""
            } else {
                normalizedGuest.removePrefix("$mountGuest/")
            }
            return resolveSafelyUnderRoot(mountHostRoot, rel, followLeafSymlink = followLeafSymlink)
        }

        val rootfs = ContainerPaths.rootfsDir(filesDir, container.id)
        val rel = normalizedGuest.trimStart('/')
        return resolveSafelyUnderRoot(rootfs, rel, followLeafSymlink = followLeafSymlink)
    }

    suspend fun listDirectory(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<List<ContainerFileEntry>> = withContext(Dispatchers.IO) {
        listDirectory(context.filesDir, container, guestPath, extraMounts)
    }

    fun listDirectory(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<List<ContainerFileEntry>> = runCatching {
        val normalizedDir = normalizeGuestPath(guestPath)
        val hostDir = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalizedDir,
            followLeafSymlink = true,
            extraMounts = extraMounts,
        )
        require(hostDir.exists() && hostDir.isDirectory) {
            "目录不存在或不可访问: $normalizedDir"
        }

        val enabledMounts = enabledMountsMap(container, extraMounts)
        val entriesByName = LinkedHashMap<String, ContainerFileEntry>()

        val children = hostDir.listFiles() ?: emptyArray()
        for (child in children) {
            val childGuestPath = joinGuestPath(normalizedDir, child.name)
            val isMount = enabledMounts.containsKey(childGuestPath)
            val isSym = Files.isSymbolicLink(child.toPath())
            val effectiveFile = when {
                isMount -> File(enabledMounts.getValue(childGuestPath).hostPath.trim())
                isSym -> runCatching {
                    resolveGuestPathToHostFile(
                        filesDir = filesDir,
                        container = container,
                        guestPath = childGuestPath,
                        followLeafSymlink = true,
                        extraMounts = extraMounts,
                    )
                }.getOrNull()
                else -> child
            }
            entriesByName[child.name] = buildEntry(
                name = child.name,
                guestPath = childGuestPath,
                file = effectiveFile,
                rawFileForSymlink = child,
                isMountPoint = isMount,
            )
        }

        // Ensure enabled mount points whose parent matches normalizedDir appear even if not yet created in rootfs
        for ((mountGuest, binding) in enabledMounts) {
            if (parentGuestPath(mountGuest) == normalizedDir) {
                val mountName = mountGuest.substringAfterLast('/')
                if (!entriesByName.containsKey(mountName)) {
                    val hostTarget = File(binding.hostPath.trim())
                    entriesByName[mountName] = ContainerFileEntry(
                        name = mountName,
                        guestPath = mountGuest,
                        isDirectory = true,
                        isSymlink = false,
                        isMountPoint = true,
                        sizeBytes = 0L,
                        lastModifiedMs = if (hostTarget.exists()) hostTarget.lastModified() else 0L,
                    )
                }
            }
        }

        entriesByName.values.sortedWith(
            compareBy<ContainerFileEntry>({ !it.isDirectory }, { it.name.lowercase() }),
        )
    }

    suspend fun createDirectory(
        context: Context,
        container: ContainerConfig,
        parentGuestPath: String,
        folderName: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        createDirectory(context.filesDir, container, parentGuestPath, folderName, extraMounts)
    }

    fun createDirectory(
        filesDir: File,
        container: ContainerConfig,
        parentGuestPath: String,
        folderName: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = runCatching {
        val cleanName = validateEntryName(folderName)
        val targetGuest = joinGuestPath(normalizeGuestPath(parentGuestPath), cleanName)
        val targetFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = targetGuest,
            followLeafSymlink = false,
            extraMounts = extraMounts,
        )
        if (targetFile.exists() || Files.isSymbolicLink(targetFile.toPath())) {
            throw IllegalStateException("目标已存在: $cleanName")
        }
        if (!targetFile.mkdirs()) {
            throw IllegalStateException("无法创建目录: $targetGuest")
        }
        buildEntry(
            name = cleanName,
            guestPath = targetGuest,
            file = targetFile,
            rawFileForSymlink = targetFile,
            isMountPoint = enabledMountsMap(container, extraMounts).containsKey(targetGuest),
        )
    }

    suspend fun deleteEntry(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<Unit> = withContext(Dispatchers.IO) {
        deleteEntry(context.filesDir, container, guestPath, extraMounts)
    }

    fun deleteEntry(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<Unit> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        if (normalized == "/") {
            throw SecurityException("禁止删除根目录 '/'")
        }
        if (enabledMountsMap(container, extraMounts).containsKey(normalized)) {
            throw SecurityException("禁止删除活动挂载点根目录: $normalized")
        }
        val target = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalized,
            followLeafSymlink = false,
            extraMounts = extraMounts,
        )
        val path = target.toPath()
        if (!target.exists() && !Files.isSymbolicLink(path)) {
            throw IllegalArgumentException("文件或目录不存在: $normalized")
        }
        val deleted = if (Files.isSymbolicLink(path)) {
            Files.deleteIfExists(path)
        } else if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            SafeFileWalker.deleteTreeSafely(target)
        } else {
            target.delete()
        }
        if (!deleted) {
            throw IllegalStateException("删除失败: $normalized")
        }
    }

    suspend fun renameEntry(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        newName: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        renameEntry(context.filesDir, container, guestPath, newName, extraMounts)
    }

    fun renameEntry(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        newName: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        if (normalized == "/") {
            throw SecurityException("禁止重命名根目录 '/'")
        }
        if (enabledMountsMap(container, extraMounts).containsKey(normalized)) {
            throw SecurityException("禁止重命名活动挂载点根目录: $normalized")
        }
        val cleanName = validateEntryName(newName)
        val newGuest = joinGuestPath(parentGuestPath(normalized), cleanName)
        if (enabledMountsMap(container, extraMounts).containsKey(newGuest)) {
            throw SecurityException("目标路径与活动挂载点冲突: $newGuest")
        }
        val sourceFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalized,
            followLeafSymlink = false,
            extraMounts = extraMounts,
        )
        val destFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = newGuest,
            followLeafSymlink = false,
            extraMounts = extraMounts,
        )
        if (!sourceFile.exists() && !Files.isSymbolicLink(sourceFile.toPath())) {
            throw IllegalArgumentException("源文件不存在: $normalized")
        }
        if (destFile.exists() || Files.isSymbolicLink(destFile.toPath())) {
            throw IllegalStateException("目标名称已存在: $cleanName")
        }
        if (!sourceFile.renameTo(destFile)) {
            throw IllegalStateException("重命名失败: $normalized -> $cleanName")
        }
        buildEntry(
            name = cleanName,
            guestPath = newGuest,
            file = destFile,
            rawFileForSymlink = destFile,
            isMountPoint = false,
        )
    }

    suspend fun readTextPreview(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        maxBytes: Int = 256 * 1024,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<String> = withContext(Dispatchers.IO) {
        readTextPreview(context.filesDir, container, guestPath, maxBytes, extraMounts)
    }

    fun readTextPreview(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        maxBytes: Int = 256 * 1024,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<String> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        val file = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalized,
            followLeafSymlink = true,
            extraMounts = extraMounts,
        )
        require(file.exists() && file.isFile) { "不是可读普通文件: $normalized" }
        val limit = maxBytes.coerceAtLeast(1024)
        val buffer = ByteArray(limit)
        val readCount = FileInputStream(file).use { fis ->
            var total = 0
            while (total < limit) {
                val n = fis.read(buffer, total, limit - total)
                if (n <= 0) break
                total += n
            }
            total
        }
        val slice = buffer.copyOf(readCount)
        val binaryControlCount = slice.count { b ->
            val u = b.toInt() and 0xFF
            u == 0 || (u < 0x20 && u != '\n'.code && u != '\r'.code && u != '\t'.code)
        }
        if (readCount > 0 && binaryControlCount * 10 > readCount) {
            throw IllegalStateException("检测到二进制文件，暂不支持文本预览 (${file.length()} bytes)")
        }
        val text = slice.toString(Charsets.UTF_8)
        if (file.length() > limit) {
            "$text\n\n... [已截断，仅显示前 ${limit / 1024} KB / 总大小 ${file.length()} bytes]"
        } else {
            text
        }
    }

    suspend fun importFromUri(
        context: Context,
        container: ContainerConfig,
        targetDirGuestPath: String,
        sourceUri: Uri,
        displayName: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = validateEntryName(displayName)
            val normalizedDir = normalizeGuestPath(targetDirGuestPath)
            val targetGuest = joinGuestPath(normalizedDir, cleanName)
            val destFile = resolveGuestPathToHostFile(
                filesDir = context.filesDir,
                container = container,
                guestPath = targetGuest,
                followLeafSymlink = false,
                extraMounts = extraMounts,
            )
            destFile.parentFile?.mkdirs()
            val destPath = destFile.toPath()
            if (Files.isSymbolicLink(destPath)) {
                // Never write through an existing symlink that could point outside the container/mount root.
                Files.deleteIfExists(destPath)
            }

            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("无法读取所选文件: $sourceUri")
            input.use { src ->
                FileOutputStream(destFile).use { out ->
                    src.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            buildEntry(
                name = cleanName,
                guestPath = targetGuest,
                file = destFile,
                rawFileForSymlink = destFile,
                isMountPoint = false,
            )
        }
    }

    suspend fun exportToUri(
        context: Context,
        container: ContainerConfig,
        sourceGuestPath: String,
        destUri: Uri,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeGuestPath(sourceGuestPath)
            val sourceFile = resolveGuestPathToHostFile(
                filesDir = context.filesDir,
                container = container,
                guestPath = normalized,
                followLeafSymlink = true,
                extraMounts = extraMounts,
            )
            require(sourceFile.exists() && sourceFile.isFile) { "只能导出普通文件: $normalized" }

            val output = context.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("无法写入目标 URI: $destUri")
            var copied = 0L
            FileInputStream(sourceFile).use { src ->
                output.use { out ->
                    copied = src.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            copied
        }
    }

    suspend fun quickExportToSharedDir(
        context: Context,
        container: ContainerConfig,
        sourceGuestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<File> = withContext(Dispatchers.IO) {
        quickExportToSharedDir(context.filesDir, container, sourceGuestPath, extraMounts)
    }

    fun quickExportToSharedDir(
        filesDir: File,
        container: ContainerConfig,
        sourceGuestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<File> = runCatching {
        val normalized = normalizeGuestPath(sourceGuestPath)
        val sourceFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalized,
            followLeafSymlink = true,
            extraMounts = extraMounts,
        )
        require(sourceFile.exists() && sourceFile.isFile) { "只能导出普通文件: $normalized" }

        val targetMount = container.mounts.firstOrNull { it.enabled && it.isDefault && it.hostPath.isNotBlank() }
            ?: container.mounts.firstOrNull { it.enabled && it.hostPath.isNotBlank() }
            ?: extraMounts.firstOrNull { it.enabled && it.hostPath.isNotBlank() }
            ?: throw IllegalStateException("未找到已启用的共享挂载目录")

        val sharedDir = File(targetMount.hostPath.trim()).apply { mkdirs() }
        val destFile = File(sharedDir, sourceFile.name)
        if (sourceFile.canonicalFile == destFile.canonicalFile) {
            return@runCatching destFile
        }
        sourceFile.copyTo(destFile, overwrite = true)
        destFile
    }

    private fun enabledMountsMap(
        container: ContainerConfig,
        extraMounts: List<MountBinding> = emptyList(),
    ): Map<String, MountBinding> {
        val map = LinkedHashMap<String, MountBinding>()
        for (m in container.mounts) {
            if (!m.enabled || m.hostPath.isBlank() || m.guestPath.isBlank()) continue
            map[normalizeGuestPath(m.guestPath)] = m
        }
        for (m in extraMounts) {
            if (!m.enabled || m.hostPath.isBlank() || m.guestPath.isBlank()) continue
            val key = normalizeGuestPath(m.guestPath)
            if (!map.containsKey(key)) {
                map[key] = m
            }
        }
        return map
    }

    private fun findLongestMatchingMount(
        container: ContainerConfig,
        normalizedGuestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): MountBinding? {
        return enabledMountsMap(container, extraMounts)
            .entries
            .asSequence()
            .filter { (mGuest, _) ->
                normalizedGuestPath == mGuest || normalizedGuestPath.startsWith("$mGuest/")
            }
            .maxByOrNull { (mGuest, _) -> mGuest.length }
            ?.value
    }

    private fun resolveSafelyUnderRoot(
        rootDir: File,
        relativePath: String,
        followLeafSymlink: Boolean,
    ): File {
        val rootPath: Path = rootDir.toPath().toAbsolutePath().normalize()
        if (relativePath.isEmpty()) return rootPath.toFile()

        val initialSegments = relativePath.split('/').filter { it.isNotEmpty() && it != "." }
        if (initialSegments.any { it == ".." }) {
            throw SecurityException("Path traversal '..' is not allowed: $relativePath")
        }

        val pending = ArrayDeque<String>(initialSegments)
        var current = rootPath
        var symlinkHops = 0
        val maxSymlinkHops = 40

        while (pending.isNotEmpty()) {
            val seg = pending.removeFirst()
            val isLast = pending.isEmpty()
            if (seg == "..") {
                val parent = current.parent
                if (current == rootPath || parent == null || !parent.startsWith(rootPath)) {
                    throw SecurityException("Symlink target escapes root: $relativePath")
                }
                current = parent
                continue
            }

            val next = current.resolve(seg).normalize()
            if (!next.startsWith(rootPath)) {
                throw SecurityException("Resolved path escapes root: $relativePath")
            }

            if ((!isLast || followLeafSymlink) && Files.isSymbolicLink(next)) {
                symlinkHops++
                if (symlinkHops > maxSymlinkHops) {
                    throw SecurityException("Cyclic symlink chain detected: $relativePath")
                }
                val linkTarget = Files.readSymbolicLink(next)
                val targetSegments = linkTarget.toString().split('/').filter { it.isNotEmpty() && it != "." }
                if (linkTarget.isAbsolute) {
                    current = rootPath
                }
                for (i in targetSegments.lastIndex downTo 0) {
                    pending.addFirst(targetSegments[i])
                }
            } else {
                current = next
            }
        }
        return current.toFile()
    }

    private fun buildEntry(
        name: String,
        guestPath: String,
        file: File?,
        rawFileForSymlink: File,
        isMountPoint: Boolean,
    ): ContainerFileEntry {
        val rawPath = rawFileForSymlink.toPath()
        val isSym = Files.isSymbolicLink(rawPath)
        val symTarget = if (isSym) runCatching { Files.readSymbolicLink(rawPath).toString() }.getOrNull() else null
        val targetPath = file?.toPath()
        val isDir = when {
            isMountPoint -> true
            targetPath != null -> Files.isDirectory(targetPath, LinkOption.NOFOLLOW_LINKS)
            else -> false
        }
        val size = when {
            isDir -> 0L
            targetPath != null && Files.isRegularFile(targetPath, LinkOption.NOFOLLOW_LINKS) -> file.length()
            else -> 0L
        }
        val lastMod = when {
            file != null && Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS) -> file.lastModified()
            else -> 0L
        }
        return ContainerFileEntry(
            name = name,
            guestPath = guestPath,
            isDirectory = isDir,
            isSymlink = isSym,
            isMountPoint = isMountPoint,
            sizeBytes = size,
            lastModifiedMs = lastMod,
            symlinkTarget = symTarget,
        )
    }

    private fun joinGuestPath(parent: String, child: String): String =
        if (parent == "/") "/$child" else "$parent/$child"

    private fun validateEntryName(rawName: String): String {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." ||
            trimmed.contains('/') || trimmed.contains('\\')
        ) {
            throw IllegalArgumentException("无效文件名: '$rawName'")
        }
        return trimmed
    }
}
