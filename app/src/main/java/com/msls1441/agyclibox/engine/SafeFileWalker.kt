package com.msls1441.agyclibox.engine

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

/**
 * Symlink-safe file tree traversal and cloning helpers that never follow symbolic links,
 * preventing infinite loops on circular Ubuntu rootfs symlinks (e.g. X11 -> .).
 */
object SafeFileWalker {

    data class CopyTreeResult(
        val entriesCopied: Int,
        val symlinksCreated: Int,
        val bytesCopied: Long,
    )

    fun calculateRegularFileBytes(rootDir: File, maxDepth: Int = 64): Long {
        if (!rootDir.exists()) return 0L
        return runCatching {
            var total = 0L
            Files.walkFileTree(
                rootDir.toPath(),
                emptySet(),
                maxDepth,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        if (attrs.isRegularFile && !attrs.isSymbolicLink) {
                            total += attrs.size()
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException?): FileVisitResult =
                        FileVisitResult.CONTINUE
                },
            )
            total
        }.getOrDefault(0L)
    }

    fun listRegularFilesNoFollow(rootDir: File, maxDepth: Int = 32): List<File> {
        if (!rootDir.exists()) return emptyList()
        return runCatching {
            val result = mutableListOf<File>()
            Files.walkFileTree(
                rootDir.toPath(),
                emptySet(),
                maxDepth,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        if (attrs.isRegularFile && !attrs.isSymbolicLink) {
                            result += file.toFile()
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException?): FileVisitResult =
                        FileVisitResult.CONTINUE
                },
            )
            result
        }.getOrDefault(emptyList())
    }

    fun copyTreePreservingSymlinks(
        sourceDir: File,
        targetDir: File,
        maxDepth: Int = 64,
        onProgress: ((entriesCopied: Int) -> Unit)? = null,
    ): CopyTreeResult {
        require(sourceDir.exists() && sourceDir.isDirectory) {
            "Source directory does not exist: ${sourceDir.absolutePath}"
        }
        val sourcePath = sourceDir.toPath().toAbsolutePath().normalize()
        val targetPath = targetDir.toPath().toAbsolutePath().normalize()
        Files.createDirectories(targetPath)

        var entriesCopied = 0
        var symlinksCreated = 0
        var bytesCopied = 0L

        Files.walkFileTree(
            sourcePath,
            emptySet(),
            maxDepth,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    val rel = sourcePath.relativize(dir)
                    val dest = if (rel.toString().isEmpty()) targetPath else targetPath.resolve(rel)
                    Files.createDirectories(dest)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    val rel = sourcePath.relativize(file)
                    val dest = targetPath.resolve(rel)
                    dest.parent?.let { Files.createDirectories(it) }

                    when {
                        attrs.isSymbolicLink -> {
                            val linkTarget = Files.readSymbolicLink(file)
                            Files.deleteIfExists(dest)
                            Files.createSymbolicLink(dest, linkTarget)
                            symlinksCreated++
                            entriesCopied++
                        }
                        attrs.isRegularFile -> {
                            if (Files.isSymbolicLink(dest)) {
                                Files.deleteIfExists(dest)
                            }
                            Files.copy(
                                file,
                                dest,
                                StandardCopyOption.REPLACE_EXISTING,
                                LinkOption.NOFOLLOW_LINKS,
                            )
                            copyPermissions(file, dest)
                            bytesCopied += attrs.size()
                            entriesCopied++
                        }
                        else -> {
                            // Skip sockets, FIFOs, and special device nodes.
                        }
                    }

                    if (entriesCopied > 0 && entriesCopied % 200 == 0) {
                        onProgress?.invoke(entriesCopied)
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    val rel = sourcePath.relativize(dir)
                    val dest = if (rel.toString().isEmpty()) targetPath else targetPath.resolve(rel)
                    copyPermissions(dir, dest)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException?): FileVisitResult =
                    FileVisitResult.CONTINUE
            },
        )

        if (entriesCopied > 0) {
            onProgress?.invoke(entriesCopied)
        }
        return CopyTreeResult(
            entriesCopied = entriesCopied,
            symlinksCreated = symlinksCreated,
            bytesCopied = bytesCopied,
        )
    }

    private fun copyPermissions(source: Path, target: Path) {
        runCatching {
            val perms = Files.getPosixFilePermissions(source, LinkOption.NOFOLLOW_LINKS)
            Files.setPosixFilePermissions(target, perms)
        }.onFailure {
            val srcFile = source.toFile()
            val dstFile = target.toFile()
            dstFile.setReadable(srcFile.canRead(), false)
            dstFile.setWritable(srcFile.canWrite(), true)
            dstFile.setExecutable(srcFile.canExecute(), false)
        }
    }
}
