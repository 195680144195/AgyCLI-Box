package com.msls1441.agyclibox.engine

import android.content.Context
import android.system.Os
import com.msls1441.agyclibox.model.ContainerConfig
import java.io.File
import java.nio.file.Files

/**
 * Resolves native PRoot binaries from applicationInfo.nativeLibraryDir with fallback
 * to filesDir/proot-libs (populated from offline component packages if missing).
 */
object ProotBinaryResolver {

    const val LIB_PROOT = "libproot.so"
    const val LIB_PROOT_LOADER = "libproot-loader.so"
    const val LIB_TALLOC = "libtalloc.so"
    const val LIB_TALLOC_SONAME = "libtalloc.so.2"
    const val LIB_ANDROID_SHMEM = "libandroid-shmem.so"

    data class ResolvedBinaries(
        val prootBinary: File,
        val prootLoader: File?,
        val libraryDirs: List<File>,
    )

    fun resolve(context: Context): ResolvedBinaries {
        val nativeLibDir = File(context.applicationInfo.nativeLibraryDir)
        val offlineLibsDir = ContainerPaths.prootLibsDir(context.filesDir).apply { mkdirs() }

        val proot = pickExistingExecutable(
            File(nativeLibDir, LIB_PROOT),
            File(offlineLibsDir, LIB_PROOT),
            File(offlineLibsDir, "proot"),
        ) ?: File(nativeLibDir, LIB_PROOT)

        val loader = pickExistingExecutable(
            File(nativeLibDir, LIB_PROOT_LOADER),
            File(offlineLibsDir, LIB_PROOT_LOADER),
            File(offlineLibsDir, "loader"),
        )

        val tallocSource = pickExistingFile(
            File(nativeLibDir, LIB_TALLOC),
            File(offlineLibsDir, LIB_TALLOC),
            File(offlineLibsDir, LIB_TALLOC_SONAME),
        )
        if (tallocSource != null) {
            ensureTallocSonameLink(tallocSource, offlineLibsDir)
        }

        val fromNativeLibDir = proot.parentFile?.absolutePath == nativeLibDir.absolutePath
        // libproot.so, libtalloc.so, and libandroid-shmem.so in nativeLibraryDir declare
        // RUNPATH=$ORIGIN, so omitting LD_LIBRARY_PATH avoids leaking Android libs into Ubuntu.
        val libDirs = if (fromNativeLibDir) {
            emptyList()
        } else {
            listOf(offlineLibsDir, nativeLibDir)
                .filter { it.exists() }
                .distinctBy { it.absolutePath }
        }

        return ResolvedBinaries(
            prootBinary = proot,
            prootLoader = loader,
            libraryDirs = libDirs,
        )
    }

    fun hasValidBinaries(context: Context): Boolean {
        val resolved = resolve(context)
        return resolved.prootBinary.exists() && resolved.prootBinary.canExecute()
    }

    /**
     * Prepares directories, fake /proc/stat, mount directories (including default mount if writable),
     * and returns a ready-to-launch [ProotPathsConfig].
     */
    fun preparePathsConfig(context: Context, container: ContainerConfig): ProotPathsConfig {
        val filesDir = context.filesDir
        val rootfs = ContainerPaths.rootfsDir(filesDir, container.id).apply { mkdirs() }
        val tmpDir = ContainerPaths.prootTmpDir(filesDir, container.id).apply { mkdirs() }
        val fakeProcStat = ContainerPaths.fakeProcStatFile(filesDir, container.id).apply {
            parentFile?.mkdirs()
            if (!exists() || length() == 0L) {
                writeText(ProotCommandBuilder.FAKE_PROC_STAT_CONTENT)
            }
        }

        // Best-effort creation of host mount directories and guest mount points
        for (mount in container.mounts) {
            if (!mount.enabled) continue
            runCatching {
                val hostDir = File(mount.hostPath)
                if (!hostDir.exists()) hostDir.mkdirs()
            }
            runCatching {
                val normalizedGuest = ContainerFileManager.normalizeGuestPath(mount.guestPath)
                val guestRel = normalizedGuest.trimStart('/')
                if (guestRel.isNotEmpty()) {
                    val rootfsPath = rootfs.toPath().normalize()
                    val candidate = rootfsPath.resolve(guestRel).normalize()
                    if (candidate.startsWith(rootfsPath) && !Files.isSymbolicLink(candidate)) {
                        candidate.toFile().mkdirs()
                    }
                }
            }
        }

        val resolved = resolve(context)
        return ProotPathsConfig(
            prootBinaryPath = resolved.prootBinary.absolutePath,
            prootLoaderPath = resolved.prootLoader?.absolutePath,
            rootfsPath = rootfs.absolutePath,
            tmpDirPath = tmpDir.absolutePath,
            fakeProcStatPath = fakeProcStat.absolutePath,
            ldLibraryPaths = resolved.libraryDirs.map { it.absolutePath },
        )
    }

    private fun pickExistingExecutable(vararg candidates: File): File? {
        for (file in candidates) {
            if (file.exists() && file.length() > 0L) {
                if (!file.canExecute()) {
                    file.setExecutable(true, false)
                }
                return file
            }
        }
        return null
    }

    private fun pickExistingFile(vararg candidates: File): File? =
        candidates.firstOrNull { it.exists() && it.length() > 0L }

    /**
     * Termux's libproot.so declares DT_NEEDED=libtalloc.so.2, whereas Android packages
     * jniLibs as libtalloc.so. Creating a symlink (or copy fallback) in filesDir/proot-libs
     * ensures Android's dynamic linker always resolves libtalloc.so.2.
     */
    private fun ensureTallocSonameLink(tallocSource: File, offlineLibsDir: File) {
        val sonameTarget = File(offlineLibsDir, LIB_TALLOC_SONAME)
        val sonamePath = sonameTarget.toPath()
        // If a valid symlink already points to the current nativeLibraryDir binary, keep it.
        if (Files.isSymbolicLink(sonamePath)) {
            val existingLink = runCatching { Files.readSymbolicLink(sonamePath).toString() }.getOrNull()
            if (existingLink == tallocSource.absolutePath && sonameTarget.exists() && sonameTarget.length() > 0L) {
                return
            }
            // Stale or dangling symlink (e.g. after APK update moved nativeLibraryDir): unlink first!
            runCatching { Files.deleteIfExists(sonamePath) }
        } else if (sonameTarget.exists() && sonameTarget.length() > 0L) {
            return
        }
        runCatching {
            Files.deleteIfExists(sonamePath)
            Os.symlink(tallocSource.absolutePath, sonameTarget.absolutePath)
        }.onFailure {
            runCatching {
                Files.deleteIfExists(sonamePath)
                tallocSource.copyTo(sonameTarget, overwrite = true)
                sonameTarget.setReadable(true, false)
                sonameTarget.setExecutable(true, false)
            }
        }
    }
}
