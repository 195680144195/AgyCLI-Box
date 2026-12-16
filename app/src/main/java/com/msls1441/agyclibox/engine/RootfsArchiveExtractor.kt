package com.msls1441.agyclibox.engine

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Extracts .tar, .tar.gz/.tgz, .tar.xz, and .zip archives safely while preserving symlinks,
 * hard links, and POSIX permissions, and preventing path traversal outside [targetDir].
 */
object RootfsArchiveExtractor {

    enum class ArchiveFormat {
        TAR_XZ,
        TAR_GZ,
        TAR,
        ZIP,
    }

    data class ExtractionResult(
        val entriesExtracted: Int,
        val symlinksCreated: Int,
        val bytesWritten: Long,
    )

    fun detectFormat(fileNameOrHint: String): ArchiveFormat {
        val lower = fileNameOrHint.lowercase().trim()
        return when {
            lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> ArchiveFormat.TAR_XZ
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> ArchiveFormat.TAR_GZ
            lower.endsWith(".tar") -> ArchiveFormat.TAR
            lower.endsWith(".zip") -> ArchiveFormat.ZIP
            else -> ArchiveFormat.TAR_GZ
        }
    }

    fun extract(
        archiveFile: File,
        targetDir: File,
        format: ArchiveFormat = detectFormat(archiveFile.name),
        onProgress: ((entries: Int, bytesWritten: Long) -> Unit)? = null,
    ): ExtractionResult {
        FileInputStream(archiveFile).use { fis ->
            return extract(fis, targetDir, format, onProgress)
        }
    }

    fun extract(
        inputStream: InputStream,
        targetDir: File,
        format: ArchiveFormat,
        onProgress: ((entries: Int, bytesWritten: Long) -> Unit)? = null,
    ): ExtractionResult {
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalFile.toPath()
        return when (format) {
            ArchiveFormat.ZIP -> extractZip(inputStream, targetDir, canonicalRoot, onProgress)
            ArchiveFormat.TAR -> extractTar(BufferedInputStream(inputStream), targetDir, canonicalRoot, onProgress)
            ArchiveFormat.TAR_GZ -> GzipCompressorInputStream(BufferedInputStream(inputStream), true).use { gz ->
                extractTar(gz, targetDir, canonicalRoot, onProgress)
            }
            ArchiveFormat.TAR_XZ -> XZInputStream(BufferedInputStream(inputStream)).use { xz ->
                extractTar(xz, targetDir, canonicalRoot, onProgress)
            }
        }
    }

    private fun extractTar(
        stream: InputStream,
        targetDir: File,
        canonicalRoot: Path,
        onProgress: ((entries: Int, bytesWritten: Long) -> Unit)?,
    ): ExtractionResult {
        var entries = 0
        var symlinks = 0
        var totalBytes = 0L
        val deferredHardLinks = mutableListOf<Pair<File, File>>()
        val deferredDirModes = mutableListOf<Pair<File, Int>>()
        val buffer = ByteArray(64 * 1024)

        TarArchiveInputStream(stream).use { tar ->
            var entry: TarArchiveEntry? = tar.nextEntry
            while (entry != null) {
                val relPath = normalizeRelativePath(entry.name)
                if (relPath != null) {
                    val outFile = resolveSafeTarget(targetDir, canonicalRoot, relPath)
                    when {
                        entry.isDirectory -> {
                            val outPath = outFile.toPath()
                            if (Files.isSymbolicLink(outPath)) {
                                Files.deleteIfExists(outPath)
                            }
                            outFile.mkdirs()
                            deferredDirModes += outFile to entry.mode
                            entries++
                        }
                        entry.isSymbolicLink -> {
                            outFile.parentFile?.mkdirs()
                            createSymlinkReplacing(outFile.toPath(), entry.linkName)
                            symlinks++
                            entries++
                        }
                        entry.isLink -> {
                            val linkRel = normalizeRelativePath(entry.linkName)
                            if (linkRel != null) {
                                val linkTarget = resolveSafeTarget(targetDir, canonicalRoot, linkRel)
                                deferredHardLinks += outFile to linkTarget
                            }
                            entries++
                        }
                        entry.isFile -> {
                            outFile.parentFile?.mkdirs()
                            val outPath = outFile.toPath()
                            if (Files.isSymbolicLink(outPath) || outFile.exists()) {
                                Files.deleteIfExists(outPath)
                            }
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    val read = tar.read(buffer)
                                    if (read <= 0) break
                                    fos.write(buffer, 0, read)
                                    totalBytes += read
                                }
                            }
                            applyMode(outFile, entry.mode)
                            entries++
                        }
                        else -> {
                            // Device nodes / FIFOs cannot be mknod'd inside unprivileged Android PRoot.
                        }
                    }
                    if (entries % 200 == 0) {
                        onProgress?.invoke(entries, totalBytes)
                    }
                }
                entry = tar.nextEntry
            }
        }

        for ((linkFile, targetFile) in deferredHardLinks) {
            val targetPath = targetFile.toPath().toAbsolutePath().normalize()
            if (!targetPath.startsWith(canonicalRoot)) {
                throw SecurityException("Blocked hardlink escape target: $targetPath")
            }
            if (Files.isSymbolicLink(targetPath) || !Files.isRegularFile(targetPath)) continue
            linkFile.parentFile?.mkdirs()
            Files.deleteIfExists(linkFile.toPath())
            runCatching {
                Files.createLink(linkFile.toPath(), targetPath)
            }.onFailure {
                targetFile.copyTo(linkFile, overwrite = true)
            }
        }

        // Apply directory permissions deepest-first so read-only dirs don't block child creation.
        for ((dir, mode) in deferredDirModes.asReversed()) {
            val dirPath = dir.toPath()
            if (!Files.isSymbolicLink(dirPath) && dir.isDirectory) {
                applyMode(dir, mode)
            }
        }

        onProgress?.invoke(entries, totalBytes)
        return ExtractionResult(entriesExtracted = entries, symlinksCreated = symlinks, bytesWritten = totalBytes)
    }

    private fun extractZip(
        stream: InputStream,
        targetDir: File,
        canonicalRoot: Path,
        onProgress: ((entries: Int, bytesWritten: Long) -> Unit)?,
    ): ExtractionResult {
        var entries = 0
        var totalBytes = 0L
        val buffer = ByteArray(64 * 1024)
        ZipArchiveInputStream(BufferedInputStream(stream)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val relPath = normalizeRelativePath(entry.name)
                if (relPath != null) {
                    val outFile = resolveSafeTarget(targetDir, canonicalRoot, relPath)
                    if (entry.isDirectory) {
                        val outPath = outFile.toPath()
                        if (Files.isSymbolicLink(outPath)) {
                            Files.deleteIfExists(outPath)
                        }
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        val outPath = outFile.toPath()
                        if (Files.isSymbolicLink(outPath) || outFile.exists()) {
                            Files.deleteIfExists(outPath)
                        }
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zip.read(buffer)
                                if (read <= 0) break
                                fos.write(buffer, 0, read)
                                totalBytes += read
                            }
                        }
                        if (entry.unixMode != 0) {
                            applyMode(outFile, entry.unixMode)
                        }
                    }
                    entries++
                    if (entries % 50 == 0) {
                        onProgress?.invoke(entries, totalBytes)
                    }
                }
                entry = zip.nextEntry
            }
        }
        onProgress?.invoke(entries, totalBytes)
        return ExtractionResult(entriesExtracted = entries, symlinksCreated = 0, bytesWritten = totalBytes)
    }

    private fun normalizeRelativePath(rawName: String): String? {
        var cleaned = rawName.trim()
        while (cleaned.startsWith("./")) cleaned = cleaned.removePrefix("./")
        cleaned = cleaned.trimStart('/')
        if (cleaned.isEmpty() || cleaned == ".") return null
        val segments = cleaned.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty()) return null
        if (segments.any { it == ".." }) {
            throw SecurityException("Archive entry escapes target root: $rawName")
        }
        return segments.joinToString("/")
    }

    private fun resolveSafeTarget(targetDir: File, canonicalRoot: Path, relPath: String): File {
        val pending = ArrayDeque<String>()
        relPath.split('/').filter { it.isNotEmpty() && it != "." }.forEach { pending.addLast(it) }
        if (pending.isEmpty()) {
            throw SecurityException("Blocked empty archive path: $relPath")
        }

        var current = canonicalRoot
        var symlinkHops = 0
        val maxSymlinkHops = 40

        while (pending.size > 1) {
            val seg = pending.removeFirst()
            if (seg == "..") {
                val parent = current.parent
                if (current == canonicalRoot || parent == null || !parent.startsWith(canonicalRoot)) {
                    throw SecurityException("Blocked path traversal entry: $relPath")
                }
                current = parent
                continue
            }
            val next = current.resolve(seg).normalize()
            if (!next.startsWith(canonicalRoot)) {
                throw SecurityException("Blocked path traversal entry: $relPath")
            }
            if (Files.isSymbolicLink(next)) {
                symlinkHops++
                if (symlinkHops > maxSymlinkHops) {
                    throw SecurityException("Blocked cyclic symlink chain for: $relPath")
                }
                val linkTarget = Files.readSymbolicLink(next)
                val targetStr = linkTarget.toString()
                val targetSegments = targetStr.split('/').filter { it.isNotEmpty() && it != "." }
                if (linkTarget.isAbsolute) {
                    // Chroot-style resolution: treat absolute symlinks (e.g. /var/run -> /run)
                    // as relative to canonicalRoot rather than the Android host filesystem.
                    current = canonicalRoot
                }
                // Prepend target segments in reverse order so every hop & intermediate symlink is validated.
                for (i in targetSegments.lastIndex downTo 0) {
                    pending.addFirst(targetSegments[i])
                }
            } else {
                if (!Files.exists(next)) {
                    Files.createDirectories(next)
                }
                current = next
            }
        }

        val lastSeg = pending.removeFirst()
        if (lastSeg == "..") {
            throw SecurityException("Blocked path traversal entry: $relPath")
        }
        val finalTarget = current.resolve(lastSeg).normalize()
        if (!finalTarget.startsWith(canonicalRoot)) {
            throw SecurityException("Blocked path traversal entry: $relPath")
        }
        return finalTarget.toFile()
    }

    private fun createSymlinkReplacing(linkPath: Path, rawTarget: String) {
        Files.deleteIfExists(linkPath)
        Files.createSymbolicLink(linkPath, Paths.get(rawTarget))
    }

    private fun applyMode(file: File, unixMode: Int) {
        val permBits = unixMode and 0b111_111_111
        if (permBits == 0) return
        val ownerExec = (permBits and 0b001_000_000) != 0
        val ownerWrite = (permBits and 0b010_000_000) != 0
        val ownerRead = (permBits and 0b100_000_000) != 0
        val otherRead = (permBits and 0b000_000_100) != 0
        val otherExec = (permBits and 0b000_000_001) != 0
        file.setReadable(ownerRead, !otherRead)
        file.setWritable(ownerWrite, true)
        file.setExecutable(ownerExec, !otherExec)
    }
}
