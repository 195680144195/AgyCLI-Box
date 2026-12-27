package com.msls1441.agyclibox.engine

import android.content.Context
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.MirrorSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Synchronizes Ubuntu 24.04 (noble) APT mirror sources bidirectionally between app state
 * ([ContainerRepository]) and the container's single deb822 `/etc/apt/sources.list.d/ubuntu.sources`
 * (while deduplicating legacy `/etc/apt/sources.list`), then optionally executes `apt-get update`
 * inside PRoot.
 */
class MirrorSyncManager(
    private val context: Context,
    private val containerRepository: ContainerRepository,
    private val settingsRepository: SettingsRepository,
    private val processRunner: ProotProcessRunner = ProotProcessRunner(context),
) {

    suspend fun updateAndSyncMirror(
        containerId: String,
        mirrorSource: MirrorSource,
        customMirrorUrl: String = "",
        runAptUpdate: Boolean = true,
        onLog: ((String) -> Unit)? = null,
    ): Result<List<String>> {
        containerRepository.updateMirror(containerId, mirrorSource, customMirrorUrl)
        val container = containerRepository.getContainer(containerId)
            ?: return Result.failure(IllegalArgumentException("Container not found: $containerId"))
        return syncMirrorToContainer(container, runAptUpdate, onLog)
    }

    suspend fun syncMirrorToContainer(
        container: ContainerConfig,
        runAptUpdate: Boolean = true,
        onLog: ((String) -> Unit)? = null,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val logs = mutableListOf<String>()
            fun emit(line: String) {
                logs += line
                onLog?.invoke(line)
            }

            val rootfs = ContainerPaths.rootfsDir(context.filesDir, container.id)
            if (!ContainerPaths.isRootfsPopulated(context.filesDir, container.id)) {
                throw IllegalStateException("Container '${container.name}' rootfs is not installed.")
            }

            val mirrorUrl = MirrorConfigGenerator.resolveMirrorUrl(container)
            emit("[MirrorSync] Writing APT sources for ${container.mirrorSource.displayName} ($mirrorUrl)")

            // Write host-side files directly inside rootfs first so they are immediately updated even offline.
            writeAptSourcesFiles(rootfs, mirrorUrl)

            if (!runAptUpdate) {
                emit("[MirrorSync] APT source files updated (apt-get update skipped).")
                return@runCatching logs
            }

            val settings = settingsRepository.getSnapshot()
            val selection = ProvisioningScriptSelector.selectMirrorSyncScript(mirrorUrl)
            val result = processRunner.runScript(
                container = container,
                selection = selection,
                proxyConfig = settings.proxyConfig,
                scriptArgs = listOf(mirrorUrl),
                onLog = { line ->
                    logs += line
                    onLog?.invoke(line)
                },
            )

            if (result.exitCode == 0) {
                logs
            } else {
                throw IllegalStateException("Mirror sync failed with exit code ${result.exitCode}")
            }
        }
    }

    companion object {
        fun writeAptSourcesFiles(rootfsDir: File, mirrorUrl: String) {
            val safeMirrorUrl = MirrorConfigGenerator.normalizeMirrorUrl(mirrorUrl)
            ContainerRepairManager.writeTextSafelyUnderRoot(
                rootfsDir = rootfsDir,
                relativePath = "etc/apt/sources.list.d/ubuntu.sources",
                content = MirrorConfigGenerator.generateDeb822UbuntuSources(safeMirrorUrl),
            )

            val legacySources = File(rootfsDir, "etc/apt/sources.list")
            val existingLegacy = if (legacySources.exists() && !java.nio.file.Files.isSymbolicLink(legacySources.toPath())) {
                runCatching { legacySources.readText() }.getOrDefault("")
            } else {
                ""
            }
            val cleanedLegacy = MirrorConfigGenerator.stripDuplicateUbuntuSourcesFromLegacyList(
                existingContent = existingLegacy,
                mirrorUrl = safeMirrorUrl,
            )
            ContainerRepairManager.writeTextSafelyUnderRoot(
                rootfsDir = rootfsDir,
                relativePath = "etc/apt/sources.list",
                content = cleanedLegacy,
            )
        }
    }
}
