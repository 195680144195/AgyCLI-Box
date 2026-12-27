package com.msls1441.agyclibox.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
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
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.util.Locale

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

data class TextFileContent(
    val content: String,
    val truncated: Boolean,
    val totalBytes: Long,
)

data class ContainerFileDetails(
    val entry: ContainerFileEntry,
    val hostPath: String,
    val permissions: String,
    val mimeType: String,
    val childCount: Int? = null,
)

enum class FileOpenMode {
    IMAGE,
    HTML,
    TEXT,
    EXTENSIONLESS_UNKNOWN,
    EXTERNAL,
}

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

        val children = hostDir.listFiles()
            ?: throw IllegalStateException("无权访问或读取目录失败: $normalizedDir")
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

    suspend fun createFile(
        context: Context,
        container: ContainerConfig,
        parentGuestPath: String,
        fileName: String,
        initialContent: String = "",
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        createFile(context.filesDir, container, parentGuestPath, fileName, initialContent, extraMounts)
    }

    fun createFile(
        filesDir: File,
        container: ContainerConfig,
        parentGuestPath: String,
        fileName: String,
        initialContent: String = "",
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = runCatching {
        val cleanName = validateEntryName(fileName)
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
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(initialContent, Charsets.UTF_8)
        buildEntry(
            name = cleanName,
            guestPath = targetGuest,
            file = targetFile,
            rawFileForSymlink = targetFile,
            isMountPoint = false,
        )
    }

    suspend fun readTextForEdit(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        maxBytes: Int = 512 * 1024,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<TextFileContent> = withContext(Dispatchers.IO) {
        readTextForEdit(context.filesDir, container, guestPath, maxBytes, extraMounts)
    }

    fun readTextForEdit(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        maxBytes: Int = 512 * 1024,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<TextFileContent> = runCatching {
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
            throw IllegalStateException("检测到二进制文件，请使用外部应用打开 (${file.length()} bytes)")
        }
        val totalBytes = file.length()
        val isTruncated = totalBytes > limit
        val safeSlice = if (isTruncated) trimIncompleteTrailingUtf8(slice) else slice
        TextFileContent(
            content = safeSlice.toString(Charsets.UTF_8),
            truncated = isTruncated,
            totalBytes = totalBytes,
        )
    }

    private fun trimIncompleteTrailingUtf8(bytes: ByteArray): ByteArray {
        if (bytes.isEmpty()) return bytes
        var end = bytes.size
        var contCount = 0
        while (end > 0 && (bytes[end - 1].toInt() and 0xC0) == 0x80 && contCount < 3) {
            end--
            contCount++
        }
        if (end == 0) return bytes
        val lead = bytes[end - 1].toInt() and 0xFF
        val expectedLen = when {
            lead and 0x80 == 0 -> 1
            lead and 0xE0 == 0xC0 -> 2
            lead and 0xF0 == 0xE0 -> 3
            lead and 0xF8 == 0xF0 -> 4
            else -> 1
        }
        val actualLen = bytes.size - (end - 1)
        return if (actualLen < expectedLen) bytes.copyOf(end - 1) else bytes
    }

    suspend fun writeTextFile(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        content: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        writeTextFile(context.filesDir, container, guestPath, content, extraMounts)
    }

    fun writeTextFile(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        content: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        if (normalized == "/") {
            throw SecurityException("禁止写入根目录 '/'")
        }
        val targetFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalized,
            followLeafSymlink = false,
            extraMounts = extraMounts,
        )
        val targetPath = targetFile.toPath()
        if (Files.isSymbolicLink(targetPath)) {
            throw SecurityException("为防止路径穿越，禁止直接覆盖符号链接文件: $normalized")
        }
        if (Files.isDirectory(targetPath, LinkOption.NOFOLLOW_LINKS)) {
            throw IllegalArgumentException("目标是目录，无法写入文本: $normalized")
        }
        val existingPerms = if (Files.exists(targetPath, LinkOption.NOFOLLOW_LINKS)) {
            runCatching { Files.getPosixFilePermissions(targetPath, LinkOption.NOFOLLOW_LINKS) }.getOrNull()
        } else {
            null
        }
        val parent = targetFile.parentFile
        parent?.mkdirs()
        val tempFile = if (parent != null) {
            File(parent, ".agycli_${System.nanoTime()}.tmp")
        } else {
            null
        }
        if (tempFile != null) {
            try {
                tempFile.writeText(content, Charsets.UTF_8)
                if (existingPerms != null) {
                    runCatching { Files.setPosixFilePermissions(tempFile.toPath(), existingPerms) }
                }
                val moved = runCatching {
                    Files.move(
                        tempFile.toPath(),
                        targetPath,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                    true
                }.recoverCatching {
                    Files.move(
                        tempFile.toPath(),
                        targetPath,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                    true
                }.getOrElse {
                    tempFile.renameTo(targetFile)
                }
                if (!moved) {
                    targetFile.writeText(content, Charsets.UTF_8)
                    if (existingPerms != null) {
                        runCatching { Files.setPosixFilePermissions(targetPath, existingPerms) }
                    }
                }
            } finally {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            }
        } else {
            targetFile.writeText(content, Charsets.UTF_8)
        }
        buildEntry(
            name = targetFile.name,
            guestPath = normalized,
            file = targetFile,
            rawFileForSymlink = targetFile,
            isMountPoint = false,
        )
    }

    suspend fun copyEntry(
        context: Context,
        sourceContainer: ContainerConfig,
        sourceGuestPath: String,
        targetContainer: ContainerConfig,
        targetDirGuestPath: String,
        sourceExtraMounts: List<MountBinding> = emptyList(),
        targetExtraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        copyEntry(
            filesDir = context.filesDir,
            sourceContainer = sourceContainer,
            sourceGuestPath = sourceGuestPath,
            targetContainer = targetContainer,
            targetDirGuestPath = targetDirGuestPath,
            sourceExtraMounts = sourceExtraMounts,
            targetExtraMounts = targetExtraMounts,
        )
    }

    fun copyEntry(
        filesDir: File,
        sourceContainer: ContainerConfig,
        sourceGuestPath: String,
        targetContainer: ContainerConfig,
        targetDirGuestPath: String,
        sourceExtraMounts: List<MountBinding> = emptyList(),
        targetExtraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = runCatching {
        val normSrc = normalizeGuestPath(sourceGuestPath)
        val normTargetDir = normalizeGuestPath(targetDirGuestPath)
        if (normSrc == "/") {
            throw SecurityException("禁止复制根目录 '/'")
        }
        val sourceFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = sourceContainer,
            guestPath = normSrc,
            followLeafSymlink = false,
            extraMounts = sourceExtraMounts,
        )
        val targetParentDir = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = targetContainer,
            guestPath = normTargetDir,
            followLeafSymlink = true,
            extraMounts = targetExtraMounts,
        )
        val srcPath = sourceFile.toPath()
        if (!Files.exists(srcPath, LinkOption.NOFOLLOW_LINKS)) {
            throw IllegalArgumentException("源文件或目录不存在: $normSrc")
        }
        require(targetParentDir.exists() && targetParentDir.isDirectory) {
            "目标目录不存在: $normTargetDir"
        }

        val srcIsDir = Files.isDirectory(srcPath, LinkOption.NOFOLLOW_LINKS)
        if (srcIsDir) {
            val srcCanonical = sourceFile.canonicalFile.toPath()
            val dstParentCanonical = targetParentDir.canonicalFile.toPath()
            if (dstParentCanonical == srcCanonical || dstParentCanonical.startsWith(srcCanonical)) {
                throw IllegalArgumentException("不能将目录复制到其自身或子目录中")
            }
        }

        val uniqueName = resolveUniqueTargetName(targetParentDir, sourceFile.name, srcIsDir)
        val destGuest = joinGuestPath(normTargetDir, uniqueName)
        val destFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = targetContainer,
            guestPath = destGuest,
            followLeafSymlink = false,
            extraMounts = targetExtraMounts,
        )
        val destPath = destFile.toPath()

        when {
            Files.isSymbolicLink(srcPath) -> {
                val linkTarget = Files.readSymbolicLink(srcPath)
                Files.createSymbolicLink(destPath, linkTarget)
            }
            srcIsDir -> {
                SafeFileWalker.copyTreePreservingSymlinks(sourceFile, destFile)
            }
            else -> {
                destFile.parentFile?.mkdirs()
                Files.copy(srcPath, destPath, LinkOption.NOFOLLOW_LINKS)
            }
        }

        buildEntry(
            name = uniqueName,
            guestPath = destGuest,
            file = destFile,
            rawFileForSymlink = destFile,
            isMountPoint = false,
        )
    }

    suspend fun moveEntry(
        context: Context,
        sourceContainer: ContainerConfig,
        sourceGuestPath: String,
        targetContainer: ContainerConfig,
        targetDirGuestPath: String,
        sourceExtraMounts: List<MountBinding> = emptyList(),
        targetExtraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = withContext(Dispatchers.IO) {
        moveEntry(
            filesDir = context.filesDir,
            sourceContainer = sourceContainer,
            sourceGuestPath = sourceGuestPath,
            targetContainer = targetContainer,
            targetDirGuestPath = targetDirGuestPath,
            sourceExtraMounts = sourceExtraMounts,
            targetExtraMounts = targetExtraMounts,
        )
    }

    fun moveEntry(
        filesDir: File,
        sourceContainer: ContainerConfig,
        sourceGuestPath: String,
        targetContainer: ContainerConfig,
        targetDirGuestPath: String,
        sourceExtraMounts: List<MountBinding> = emptyList(),
        targetExtraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileEntry> = runCatching {
        val normSrc = normalizeGuestPath(sourceGuestPath)
        val normTargetDir = normalizeGuestPath(targetDirGuestPath)
        if (normSrc == "/") {
            throw SecurityException("禁止移动根目录 '/'")
        }
        if (enabledMountsMap(sourceContainer, sourceExtraMounts).containsKey(normSrc)) {
            throw SecurityException("禁止移动活动挂载点根目录: $normSrc")
        }
        val sourceFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = sourceContainer,
            guestPath = normSrc,
            followLeafSymlink = false,
            extraMounts = sourceExtraMounts,
        )
        val targetParentDir = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = targetContainer,
            guestPath = normTargetDir,
            followLeafSymlink = true,
            extraMounts = targetExtraMounts,
        )
        val srcPath = sourceFile.toPath()
        if (!Files.exists(srcPath, LinkOption.NOFOLLOW_LINKS)) {
            throw IllegalArgumentException("源文件或目录不存在: $normSrc")
        }
        require(targetParentDir.exists() && targetParentDir.isDirectory) {
            "目标目录不存在: $normTargetDir"
        }

        if (sourceContainer.id == targetContainer.id && parentGuestPath(normSrc) == normTargetDir) {
            return@runCatching buildEntry(
                name = sourceFile.name,
                guestPath = normSrc,
                file = sourceFile,
                rawFileForSymlink = sourceFile,
                isMountPoint = false,
            )
        }

        val srcIsDir = Files.isDirectory(srcPath, LinkOption.NOFOLLOW_LINKS)
        if (srcIsDir) {
            val srcCanonical = sourceFile.canonicalFile.toPath()
            val dstParentCanonical = targetParentDir.canonicalFile.toPath()
            if (dstParentCanonical == srcCanonical || dstParentCanonical.startsWith(srcCanonical)) {
                throw IllegalArgumentException("不能将目录移动到其自身或子目录中")
            }
        }

        val uniqueName = resolveUniqueTargetName(targetParentDir, sourceFile.name, srcIsDir)
        val destGuest = joinGuestPath(normTargetDir, uniqueName)
        val destFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = targetContainer,
            guestPath = destGuest,
            followLeafSymlink = false,
            extraMounts = targetExtraMounts,
        )

        if (sourceFile.renameTo(destFile)) {
            return@runCatching buildEntry(
                name = uniqueName,
                guestPath = destGuest,
                file = destFile,
                rawFileForSymlink = destFile,
                isMountPoint = false,
            )
        }

        // Cross-filesystem fallback: copy safely then remove source without following symlinks.
        val copied = copyEntry(
            filesDir = filesDir,
            sourceContainer = sourceContainer,
            sourceGuestPath = normSrc,
            targetContainer = targetContainer,
            targetDirGuestPath = normTargetDir,
            sourceExtraMounts = sourceExtraMounts,
            targetExtraMounts = targetExtraMounts,
        ).getOrThrow()

        val deleted = if (Files.isSymbolicLink(srcPath)) {
            Files.deleteIfExists(srcPath)
        } else if (srcIsDir) {
            SafeFileWalker.deleteTreeSafely(sourceFile)
        } else {
            sourceFile.delete()
        }
        if (!deleted) {
            throw IllegalStateException("已复制到目标目录，但清理源文件失败: $normSrc")
        }
        copied
    }

    suspend fun prepareFileForExternalOpen(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeGuestPath(guestPath)
            val sourceFile = resolveGuestPathToHostFile(
                filesDir = context.filesDir,
                container = container,
                guestPath = normalized,
                followLeafSymlink = true,
                extraMounts = extraMounts,
            )
            require(sourceFile.exists() && sourceFile.isFile) { "只能打开普通文件: $normalized" }
            val maxPreviewBytes = 256L * 1024L * 1024L
            require(sourceFile.length() <= maxPreviewBytes) {
                "文件超过 256 MB，请先导出到手机目录再使用外部应用打开"
            }

            // Always stage into cacheDir/open-preview/ so FileProvider never exposes raw filesDir/datastore.
            val previewBase = File(context.cacheDir, "open-preview").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            previewBase.listFiles()?.forEach { old ->
                if (old.lastModified() < cutoff) {
                    SafeFileWalker.deleteTreeSafely(old)
                }
            }
            val batchDir = File(
                previewBase,
                "${System.currentTimeMillis()}-${java.util.UUID.randomUUID().toString().take(8)}",
            ).apply { mkdirs() }
            val shareableFile = File(batchDir, sourceFile.name)
            sourceFile.copyTo(shareableFile, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareableFile,
            )
            uri to guessMimeType(sourceFile.name)
        }
    }

    suspend fun getEntryDetails(
        context: Context,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileDetails> = withContext(Dispatchers.IO) {
        getEntryDetails(context.filesDir, container, guestPath, extraMounts)
    }

    fun getEntryDetails(
        filesDir: File,
        container: ContainerConfig,
        guestPath: String,
        extraMounts: List<MountBinding> = emptyList(),
    ): Result<ContainerFileDetails> = runCatching {
        val normalized = normalizeGuestPath(guestPath)
        val rawFile = resolveGuestPathToHostFile(
            filesDir = filesDir,
            container = container,
            guestPath = normalized,
            followLeafSymlink = false,
            extraMounts = extraMounts,
        )
        val resolvedFile = runCatching {
            resolveGuestPathToHostFile(
                filesDir = filesDir,
                container = container,
                guestPath = normalized,
                followLeafSymlink = true,
                extraMounts = extraMounts,
            )
        }.getOrNull() ?: rawFile

        val isMount = enabledMountsMap(container, extraMounts).containsKey(normalized)
        val entry = buildEntry(
            name = if (normalized == "/") "/" else normalized.substringAfterLast('/'),
            guestPath = normalized,
            file = resolvedFile,
            rawFileForSymlink = rawFile,
            isMountPoint = isMount,
        )
        val permString = runCatching {
            PosixFilePermissions.toString(
                Files.getPosixFilePermissions(resolvedFile.toPath(), LinkOption.NOFOLLOW_LINKS),
            )
        }.getOrElse {
            buildString {
                append(if (resolvedFile.canRead()) 'r' else '-')
                append(if (resolvedFile.canWrite()) 'w' else '-')
                append(if (resolvedFile.canExecute()) 'x' else '-')
            }
        }
        val childCount = if (entry.isDirectory) {
            runCatching { resolvedFile.listFiles()?.size }.getOrNull()
        } else {
            null
        }
        ContainerFileDetails(
            entry = entry,
            hostPath = resolvedFile.absolutePath,
            permissions = permString,
            mimeType = if (entry.isDirectory) "inode/directory" else guessMimeType(entry.name),
            childCount = childCount,
        )
    }

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun isLikelyTextFile(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        if (lower in EXTENSIONLESS_TEXT_NAMES) return true
        val ext = lower.substringAfterLast('.', missingDelimiterValue = "")
        if (ext.isNotEmpty() && ext in TEXT_EXTENSIONS) return true
        if (lower.startsWith(".") && lower in DOTFILE_TEXT_NAMES) return true
        return false
    }

    fun isImageFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
        return ext.isNotEmpty() && ext in IMAGE_EXTENSIONS
    }

    fun isHtmlFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
        return ext.isNotEmpty() && ext in HTML_EXTENSIONS
    }

    /**
     * Determines how tapping a file in the file browser should open it:
     * - Known image formats -> built-in zoomable Image viewer
     * - `.html`/`.htm`/`.xhtml` -> built-in HTML WebView viewer (with 1-tap switch to source editor)
     * - Known text extensions & known extensionless dotfiles/config names -> built-in text editor
     * - Other files with NO extension -> prompt the user to choose file type (Text / Image / Video / Audio / More)
     * - Other known binary extensions -> external app
     */
    fun classifyFileOpenMode(name: String): FileOpenMode {
        if (isImageFile(name)) return FileOpenMode.IMAGE
        if (isHtmlFile(name)) return FileOpenMode.HTML
        if (isLikelyTextFile(name)) return FileOpenMode.TEXT
        val trimmed = name.trim()
        val lastDot = trimmed.lastIndexOf('.')
        val hasExtension = lastDot > 0 && lastDot < trimmed.lastIndex
        return if (!hasExtension) FileOpenMode.EXTENSIONLESS_UNKNOWN else FileOpenMode.EXTERNAL
    }

    fun guessMimeType(name: String): String {
        val ext = name.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
        if (ext.isNotEmpty()) {
            COMMON_MIME_TYPES[ext]?.let { return it }
            runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return if (isLikelyTextFile(name)) "text/plain" else "*/*"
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
        val destPath = destFile.toPath()
        if (!Files.isSymbolicLink(destPath) && destFile.exists() && sourceFile.canonicalFile == destFile.canonicalFile) {
            return@runCatching destFile
        }
        // Defend against dangling symlinks planted inside the guest-writable shared directory.
        val tempFile = File(sharedDir, ".agycli_exp_${System.nanoTime()}.tmp")
        try {
            sourceFile.copyTo(tempFile, overwrite = true)
            if (Files.isSymbolicLink(destPath)) {
                Files.deleteIfExists(destPath)
            }
            runCatching {
                Files.move(tempFile.toPath(), destPath, StandardCopyOption.REPLACE_EXISTING)
            }.getOrElse {
                if (Files.isSymbolicLink(destPath)) Files.deleteIfExists(destPath)
                tempFile.copyTo(destFile, overwrite = true)
            }
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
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

    private fun resolveUniqueTargetName(
        parentHostDir: File,
        originalName: String,
        isDirectory: Boolean,
    ): String {
        fun exists(name: String): Boolean {
            val f = File(parentHostDir, name)
            return f.exists() || Files.isSymbolicLink(f.toPath())
        }
        if (!exists(originalName)) return originalName

        val dotIdx = if (isDirectory) -1 else originalName.lastIndexOf('.')
        val hasExt = dotIdx > 0 && dotIdx < originalName.lastIndex
        val stem = if (hasExt) originalName.substring(0, dotIdx) else originalName
        val ext = if (hasExt) originalName.substring(dotIdx) else ""

        for (index in 1..999) {
            val candidate = "$stem ($index)$ext"
            if (!exists(candidate)) return candidate
        }
        return "${stem}_${System.currentTimeMillis()}$ext"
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

    private val IMAGE_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif",
    )

    private val HTML_EXTENSIONS = setOf(
        "html", "htm", "xhtml",
    )

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "jsonc", "yaml", "yml", "toml",
        "ini", "conf", "cfg", "properties", "env", "sh", "bash", "zsh", "fish",
        "py", "kt", "kts", "java", "js", "jsx", "ts", "tsx", "mjs", "cjs",
        "c", "h", "cpp", "hpp", "cc", "cxx", "rs", "go", "rb", "php", "lua",
        "sql", "html", "htm", "css", "scss", "less", "xml", "svg", "csv", "tsv",
        "log", "gradle", "list", "sources", "service", "socket", "timer", "diff", "patch",
    )

    private val EXTENSIONLESS_TEXT_NAMES = setOf(
        "dockerfile", "makefile", "license", "readme", "changelog", "hosts",
        "fstab", "passwd", "group", "bashrc", "profile", "procfile", "gemfile",
    )

    private val DOTFILE_TEXT_NAMES = setOf(
        ".bashrc", ".bash_profile", ".bash_logout", ".profile", ".zshrc",
        ".vimrc", ".gitconfig", ".gitignore", ".gitattributes", ".editorconfig",
        ".env", ".npmrc", ".tmux.conf", ".inputrc", ".wgetrc", ".curlrc",
    )

    private val COMMON_MIME_TYPES = mapOf(
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "bmp" to "image/bmp",
        "svg" to "image/svg+xml",
        "pdf" to "application/pdf",
        "mp4" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "flac" to "audio/flac",
        "m4a" to "audio/mp4",
        "apk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "gz" to "application/gzip",
        "tar" to "application/x-tar",
        "xz" to "application/x-xz",
        "7z" to "application/x-7z-compressed",
        "json" to "application/json",
        "html" to "text/html",
        "htm" to "text/html",
        "css" to "text/css",
        "js" to "application/javascript",
        "mjs" to "application/javascript",
        "wasm" to "application/wasm",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "ico" to "image/x-icon",
        "xml" to "application/xml",
        "md" to "text/markdown",
        "txt" to "text/plain",
        "log" to "text/plain",
        "csv" to "text/csv",
    )
}
