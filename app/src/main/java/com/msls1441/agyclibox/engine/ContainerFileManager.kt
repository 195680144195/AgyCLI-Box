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
    ): File = resolveGuestPathToHostFile(context.filesDir, container, guestPath)

    fun resolveGuestPathToHostFile(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        followLeafSymlink: Boolean = true,
    ): File {
        val normalizedGuest = normalizeGuestPath(guestPath)
        val matchedMount = findLongestMatchingMount(container, normalizedGuest)
        if (matchedMount != null) {
            val mountGuest = normalizeGuestPath(matchedMount.guestPath)
            val mountHostRoot = File(matchedMount.hostPath.trim())
            val rel = if (normalizedGuest == mountGuest) {
                ""
            } else {
                normalizedGuest.removePrefix("$mountGuest/")
            }
            return resolveSafelyUnderRoot(mountHostRoot, rel, followLeafSymlink = false)
        }

        val rootfs = ContainerPaths.rootfsDir(filesDir, container.id)
        val rel = normalizedGuest.trimStart('/')
        return resolveSafelyUnderRoot(rootfs, rel, followLeafSymlink = followLeafSymlink)
    }

    suspend fun listDirectory(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
    ): Result<List<ContainerFileEntry>> = withContext(Dispatchers.IO) {
        listDirectory(context.filesDir, container, guestPath)
    }

    fun listDirectory(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
    ): Result<List<ContainerFileEntry>> = runCatching {
        val normalizedDir = normalizeGuestPath(guestPath)
        val hostDir = resolveGuestPathToHostFile(filesDir, container, normalizedDir, followLeafSymlink = true)
        require(hostDir.exists() && hostDir.isDirectory) {
            "目录不存在或不可访问: $normalizedDir"
        }

        val enabledMounts = enabledMountsMap(container)
        val entriesByName = LinkedHashMap<String, ContainerFileEntry>()

        val children = hostDir.listFiles() ?: emptyArray()
        for (child in children) {
            val childGuestPath = joinGuestPath(normalizedDir, child.name)
            val isMount = enabledMounts.containsKey(childGuestPath)
            val effectiveFile = if (isMount) {
                File(enabledMounts.getValue(childGuestPath).hostPath.trim())
            } else {
                child
            }
            entriesByName[child.name] = buildEntry(
                name = child.name,
                guestPath = childGuestPath,
                file = if (effectiveFile.exists()) effectiveFile else child,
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
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        createDirectory(context.filesDir, container, parentGuestPath, folderName)
    }

    fun createDirectory(
        filesDir: File,
        container: ContainerConfig,
        parentGuestPath: String,
        folderName: String,
    ): Result<ContainerFileEntry> = runCatching {
        val cleanName = validateEntryName(folderName)
        val targetGuest = joinGuestPath(normalizeGuestPath(parentGuestPath), cleanName)
        val targetFile = resolveGuestPathToHostFile(filesDir, container, targetGuest, followLeafSymlink = false)
        if (targetFile.exists()) {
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
            isMountPoint = enabledMountsMap(container).containsKey(targetGuest),
        )
    }

    suspend fun deleteEntry(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        deleteEntry(context.filesDir, container, guestPath)
    }

    fun deleteEntry(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
    ): Result<Unit> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        if (normalized == "/") {
            throw SecurityException("禁止删除根目录 '/'")
        }
        if (enabledMountsMap(container).containsKey(normalized)) {
            throw SecurityException("禁止删除活动挂载点根目录: $normalized")
        }
        val target = resolveGuestPathToHostFile(filesDir, container, normalized, followLeafSymlink = false)
        val path = target.toPath()
        if (!target.exists() && !Files.isSymbolicLink(path)) {
            throw IllegalArgumentException("文件或目录不存在: $normalized")
        }
        val deleted = if (Files.isSymbolicLink(path)) {
            Files.deleteIfExists(path)
        } else if (target.isDirectory) {
            target.deleteRecursively()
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
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        renameEntry(context.filesDir, container, guestPath, newName)
    }

    fun renameEntry(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        newName: String,
    ): Result<ContainerFileEntry> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        if (normalized == "/") {
            throw SecurityException("禁止重命名根目录 '/'")
        }
        if (enabledMountsMap(container).containsKey(normalized)) {
            throw SecurityException("禁止重命名活动挂载点根目录: $normalized")
        }
        val cleanName = validateEntryName(newName)
        val newGuest = joinGuestPath(parentGuestPath(normalized), cleanName)
        if (enabledMountsMap(container).containsKey(newGuest)) {
            throw SecurityException("目标路径与活动挂载点冲突: $newGuest")
        }
        val sourceFile = resolveGuestPathToHostFile(filesDir, container, normalized, followLeafSymlink = false)
        val destFile = resolveGuestPathToHostFile(filesDir, container, newGuest, followLeafSymlink = false)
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
    ): Result<String> = withContext(Dispatchers.IO) {
        readTextPreview(context.filesDir, container, guestPath, maxBytes)
    }

    fun readTextPreview(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        maxBytes: Int = 256 * 1024,
    ): Result<String> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        val file = resolveGuestPathToHostFile(filesDir, container, normalized, followLeafSymlink = true)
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
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = validateEntryName(displayName)
            val normalizedDir = normalizeGuestPath(targetDirGuestPath)
            val targetGuest = joinGuestPath(normalizedDir, cleanName)
            val destFile = resolveGuestPathToHostFile(context.filesDir, container, targetGuest, followLeafSymlink = false)
            destFile.parentFile?.mkdirs()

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
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeGuestPath(sourceGuestPath)
            val sourceFile = resolveGuestPathToHostFile(context.filesDir, container, normalized, followLeafSymlink = true)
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
    ): Result<File> = withContext(Dispatchers.IO) {
        quickExportToSharedDir(context.filesDir, container, sourceGuestPath)
    }

    fun quickExportToSharedDir(
        filesDir: File,
        container: ContainerConfig,
        sourceGuestPath: String,
    ): Result<File> = runCatching {
        val normalized = normalizeGuestPath(sourceGuestPath)
        val sourceFile = resolveGuestPathToHostFile(filesDir, container, normalized, followLeafSymlink = true)
        require(sourceFile.exists() && sourceFile.isFile) { "只能导出普通文件: $normalized" }

        val targetMount = container.mounts.firstOrNull { it.enabled && it.isDefault && it.hostPath.isNotBlank() }
            ?: container.mounts.firstOrNull { it.enabled && it.hostPath.isNotBlank() }
            ?: throw IllegalStateException("未找到已启用的共享挂载目录")

        val sharedDir = File(targetMount.hostPath.trim()).apply { mkdirs() }
        val destFile = File(sharedDir, sourceFile.name)
        if (sourceFile.canonicalFile == destFile.canonicalFile) {
            return@runCatching destFile
        }
        sourceFile.copyTo(destFile, overwrite = true)
        destFile
    }

    private fun enabledMountsMap(container: ContainerConfig): Map<String, MountBinding> {
        val map = LinkedHashMap<String, MountBinding>()
        for (m in container.mounts) {
            if (!m.enabled || m.hostPath.isBlank() || m.guestPath.isBlank()) continue
            map[normalizeGuestPath(m.guestPath)] = m
        }
        return map
    }

    private fun findLongestMatchingMount(
        container: ContainerConfig,
        normalizedGuestPath: String,
    ): MountBinding? {
        return container.mounts
            .asSequence()
            .filter { it.enabled && it.hostPath.isNotBlank() && it.guestPath.isNotBlank() }
            .map { it to normalizeGuestPath(it.guestPath) }
            .filter { (_, mGuest) ->
                normalizedGuestPath == mGuest || normalizedGuestPath.startsWith("$mGuest/")
            }
            .maxByOrNull { (_, mGuest) -> mGuest.length }
            ?.first
    }

    private fun resolveSafelyUnderRoot(
        rootDir: File,
        relativePath: String,
        followLeafSymlink: Boolean,
    ): File {
        val rootPath: Path = rootDir.toPath().toAbsolutePath().normalize()
        if (relativePath.isEmpty()) return rootPath.toFile()

        val segments = relativePath.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.any { it == ".." }) {
            throw SecurityException("Path traversal '..' is not allowed: $relativePath")
        }

        var current = rootPath
        for (i in segments.indices) {
            val seg = segments[i]
            val isLast = i == segments.lastIndex
            val next = current.resolve(seg).normalize()
            if (!next.startsWith(rootPath)) {
                throw SecurityException("Resolved path escapes root: $relativePath")
            }
            if ((!isLast || followLeafSymlink) && Files.isSymbolicLink(next)) {
                val linkTarget = Files.readSymbolicLink(next)
                val resolved = if (linkTarget.isAbsolute) {
                    val relLink = linkTarget.toString().trimStart('/')
                    rootPath.resolve(relLink).normalize()
                } else {
                    next.parent.resolve(linkTarget).normalize()
                }
                if (!resolved.startsWith(rootPath)) {
                    throw SecurityException("Symlink target escapes root: $relativePath")
                }
                current = resolved
            } else {
                current = next
            }
        }
        return current.toFile()
    }

    private fun buildEntry(
        name: String,
        guestPath: String,
        file: File,
        rawFileForSymlink: File,
        isMountPoint: Boolean,
    ): ContainerFileEntry {
        val rawPath = rawFileForSymlink.toPath()
        val isSym = Files.isSymbolicLink(rawPath)
        val symTarget = if (isSym) runCatching { Files.readSymbolicLink(rawPath).toString() }.getOrNull() else null
        val isDir = if (isMountPoint) true else file.isDirectory
        val size = if (isDir) 0L else file.length()
        return ContainerFileEntry(
            name = name,
            guestPath = guestPath,
            isDirectory = isDir,
            isSymlink = isSym,
            isMountPoint = isMountPoint,
            sizeBytes = size,
            lastModifiedMs = file.lastModified(),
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
