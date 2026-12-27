package com.msls1441.agyclibox.engine

import android.content.Context
import android.net.Uri
import com.msls1441.agyclibox.BuildConfig
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.MountBinding
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.ProxyConfig
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.service.ContainerKeepAliveService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Orchestrates multi-container PRoot Ubuntu 24.04 LTS lifecycle, online rootfs downloads
 * with mirror fallback, offline component package imports (SAF Uri or local file),
 * provisioning scripts, disk usage calculation, and KeepAlive service coordination.
 */
class ContainerManager(
    private val context: Context,
    private val containerRepository: ContainerRepository,
    private val settingsRepository: SettingsRepository,
    private val processRunner: ProotProcessRunner = ProotProcessRunner(context),
) {

    data class RootfsCacheInfo(
        val file: File,
        val fileName: String,
        val sizeBytes: Long,
        val sourceLabel: String,
        val savedAtEpochMs: Long,
    )

    @Serializable
    private data class RootfsCacheMeta(
        val fileName: String = "",
        val sourceLabel: String = "",
        val savedAtEpochMs: Long = 0L,
    )

    private val cacheJson = Json { ignoreUnknownKeys = true }

    private val _setupProgress = MutableStateFlow(SetupProgress())
    val setupProgress: StateFlow<SetupProgress> = _setupProgress.asStateFlow()

    private val terminalSessionCounts = ConcurrentHashMap<String, Int>()
    private val webUiSessionCounts = ConcurrentHashMap<String, Int>()

    fun getCachedRootfsInfo(): RootfsCacheInfo? {
        val cacheDir = ContainerPaths.rootfsCacheDir(context.filesDir)
        if (!cacheDir.isDirectory) return null
        val metaFile = ContainerPaths.rootfsCacheMetaFile(context.filesDir)
        val meta = if (metaFile.exists()) {
            runCatching { cacheJson.decodeFromString<RootfsCacheMeta>(metaFile.readText()) }.getOrNull()
        } else {
            null
        }
        val candidates = listOfNotNull(
            meta?.fileName?.takeIf { it.isNotBlank() }?.let { File(cacheDir, it) },
            File(cacheDir, "ubuntu-24.04-arm64-base.tar.gz"),
            File(cacheDir, "ubuntu-24.04-arm64-base.tar.xz"),
            File(cacheDir, "ubuntu-24.04-arm64-base.tar"),
        )
        val archive = candidates.firstOrNull { it.exists() && it.isFile && it.length() > MIN_VALID_ROOTFS_BYTES }
            ?: return null
        return RootfsCacheInfo(
            file = archive,
            fileName = archive.name,
            sizeBytes = archive.length(),
            sourceLabel = meta?.sourceLabel?.ifBlank { "本地缓存" } ?: "本地缓存",
            savedAtEpochMs = meta?.savedAtEpochMs?.takeIf { it > 0L } ?: archive.lastModified(),
        )
    }

    suspend fun clearRootfsCache(): Boolean = withContext(Dispatchers.IO) {
        val cacheDir = ContainerPaths.rootfsCacheDir(context.filesDir)
        if (!cacheDir.exists()) return@withContext true
        SafeFileWalker.deleteTreeSafely(cacheDir)
    }

    private fun saveRootfsToCache(archiveFile: File, sourceLabel: String): File {
        val cacheDir = ContainerPaths.rootfsCacheDir(context.filesDir).apply { mkdirs() }
        val lower = archiveFile.name.lowercase()
        val ext = when {
            lower.endsWith(".tar.xz") -> "tar.xz"
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> "tar.gz"
            else -> "tar"
        }
        val targetName = "ubuntu-24.04-arm64-base.$ext"
        val targetFile = File(cacheDir, targetName)
        val tempFile = File.createTempFile("rootfs-cache-", ".tmp", cacheDir)

        // Remove stale caches with different extensions so we only keep one clean base archive.
        cacheDir.listFiles()?.forEach { existing ->
            if (existing.name.startsWith("ubuntu-24.04-arm64-base.") && existing.name != targetName) {
                existing.delete()
            }
        }

        if (archiveFile.canonicalFile != targetFile.canonicalFile) {
            try {
                archiveFile.copyTo(tempFile, overwrite = true)
                runCatching {
                    Files.move(tempFile.toPath(), targetFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }.getOrElse {
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                    }
                }
            } finally {
                if (tempFile.exists()) tempFile.delete()
            }
        } else if (tempFile.exists()) {
            tempFile.delete()
        }

        val meta = RootfsCacheMeta(
            fileName = targetName,
            sourceLabel = sourceLabel,
            savedAtEpochMs = System.currentTimeMillis(),
        )
        runCatching {
            ContainerPaths.rootfsCacheMetaFile(context.filesDir).writeText(cacheJson.encodeToString(meta))
        }
        return targetFile
    }

    suspend fun listContainers(): List<ContainerConfig> =
        containerRepository.getContainersSnapshot()

    suspend fun createContainer(
        name: String,
        profile: InstallProfile = InstallProfile.MINIMAL,
        selectedAgents: List<String> = AgentRegistry.defaultSelection(),
        mirrorSource: MirrorSource = MirrorSource.TUNA,
        customMirrorUrl: String = "",
        mounts: List<MountBinding> = listOf(MountBinding.defaultMount()),
        optionalPackages: List<String> = emptyList(),
        activate: Boolean = true,
    ): ContainerConfig = containerRepository.createContainer(
        name = name,
        profile = profile,
        selectedAgents = selectedAgents,
        mirrorSource = mirrorSource,
        customMirrorUrl = customMirrorUrl,
        mounts = mounts,
        optionalPackages = optionalPackages,
        activate = activate,
    )

    fun cloneContainer(
        sourceContainerId: String,
        newName: String,
        activate: Boolean = true,
    ): Flow<SetupProgress> = channelFlow {
        suspend fun emitProgress(progress: SetupProgress) {
            _setupProgress.value = progress
            send(progress)
        }

        val emitAsync: (SetupProgress) -> Unit = { progress ->
            _setupProgress.value = progress
            trySend(progress)
        }

        val source = containerRepository.getContainer(sourceContainerId)
        if (source == null || !ContainerPaths.isRootfsPopulated(context.filesDir, sourceContainerId)) {
            val msg = "源容器尚未安装完成，无法克隆"
            emitProgress(
                SetupProgress(
                    containerId = sourceContainerId,
                    phase = SetupPhase.FAILED,
                    progressFraction = 0f,
                    message = msg,
                    logLine = "[Clone-Error] $msg",
                    errorMessage = msg,
                ),
            )
            return@channelFlow
        }

        val clonedMounts = source.mounts.map { mount ->
            if (mount.isDefault) {
                mount
            } else {
                mount.copy(id = "mnt-${UUID.randomUUID().toString().take(8)}")
            }
        }
        val resolvedName = newName.trim().ifEmpty { "${source.name} 副本" }
        val created = containerRepository.createContainer(
            name = resolvedName,
            profile = source.installProfile,
            selectedAgents = source.selectedAgents,
            mirrorSource = source.mirrorSource,
            customMirrorUrl = source.customMirrorUrl,
            mounts = clonedMounts,
            optionalPackages = source.optionalPackages,
            activate = activate,
        )

        val effectiveCreated = if (
            source.envVars.isNotEmpty() ||
            source.notes.isNotEmpty() ||
            source.agyLaunchArgsOverride.isNotEmpty() ||
            source.autoLaunchAgentId.isNotEmpty() ||
            source.agentLaunchArgs.isNotEmpty()
        ) {
            created.copy(
                envVars = source.envVars,
                notes = source.notes,
                agyLaunchArgsOverride = source.agyLaunchArgsOverride,
                autoLaunchAgentId = source.autoLaunchAgentId,
                agentLaunchArgs = source.agentLaunchArgs,
            ).also {
                containerRepository.upsertContainer(it)
            }
        } else {
            created
        }

        containerRepository.updateStatus(
            containerRepository.getStatus(effectiveCreated.id).copy(
                state = ContainerState.INSTALLING,
                lastError = null,
            ),
        )

        try {
            emitProgress(
                SetupProgress(
                    containerId = effectiveCreated.id,
                    phase = SetupPhase.PREPARING,
                    progressFraction = 0.04f,
                    message = "正在准备克隆容器 ${source.name}...",
                    logLine = "[Clone] Source=${source.name} (${source.id}) -> Target=${effectiveCreated.name} (${effectiveCreated.id})",
                ),
            )

            val sourceRootfs = ContainerPaths.rootfsDir(context.filesDir, sourceContainerId)
            val targetRootfs = ContainerPaths.rootfsDir(context.filesDir, effectiveCreated.id)
            val copyResult = SafeFileWalker.copyTreePreservingSymlinks(
                sourceDir = sourceRootfs,
                targetDir = targetRootfs,
            ) { entries ->
                val frac = (0.08f + (entries.coerceAtMost(25000) / 25000f) * 0.80f).coerceIn(0.08f, 0.88f)
                emitAsync(
                    SetupProgress(
                        containerId = effectiveCreated.id,
                        phase = SetupPhase.EXTRACTING,
                        progressFraction = frac,
                        message = "正在克隆容器文件 ($entries 项)...",
                    ),
                )
            }

            emitProgress(
                SetupProgress(
                    containerId = effectiveCreated.id,
                    phase = SetupPhase.CONFIGURING_PROOT,
                    progressFraction = 0.92f,
                    message = "配置新容器环境...",
                    logLine = "[Clone] Copied ${copyResult.entriesCopied} entries (${copyResult.symlinksCreated} symlinks, ${copyResult.bytesCopied / (1024 * 1024)} MB).",
                ),
            )
            prepareContainerEnvironmentSuspend(effectiveCreated)

            emitProgress(
                SetupProgress(
                    containerId = effectiveCreated.id,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.96f,
                    message = "正在校验容器状态与统计空间...",
                ),
            )
            val status = refreshContainerStatus(
                containerId = effectiveCreated.id,
                finishActiveOperation = true,
                forceRescanAgents = true,
                forceRecalcDisk = true,
            )

            emitProgress(
                SetupProgress(
                    containerId = effectiveCreated.id,
                    phase = SetupPhase.COMPLETED,
                    progressFraction = 1.0f,
                    message = "容器克隆完成，已就绪",
                    logLine = "[Clone-Done] Disk usage: ${status.diskUsageBytes / (1024 * 1024)} MB, agy=${status.agyInstalled}",
                ),
            )
        } catch (t: Throwable) {
            val err = t.message ?: t.javaClass.simpleName
            withContext(NonCancellable) {
                runCatching {
                    SafeFileWalker.deleteTreeSafely(
                        ContainerPaths.containerDir(context.filesDir, effectiveCreated.id),
                    )
                }
                runCatching {
                    containerRepository.deleteContainer(effectiveCreated.id)
                }
            }
            emitProgress(
                SetupProgress(
                    containerId = effectiveCreated.id,
                    phase = SetupPhase.FAILED,
                    progressFraction = 0f,
                    message = "克隆容器失败: $err",
                    logLine = "[Clone-Error] $err",
                    errorMessage = err,
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    suspend fun switchContainer(containerId: String) {
        containerRepository.setActiveContainer(containerId)
    }

    suspend fun startContainer(containerId: String): Result<ProotPathsConfig> = withContext(Dispatchers.IO) {
        val container = containerRepository.getContainer(containerId)
            ?: return@withContext Result.failure(IllegalArgumentException("Container not found: $containerId"))

        if (!ContainerPaths.isRootfsPopulated(context.filesDir, containerId)) {
            return@withContext Result.failure(IllegalStateException("Container rootfs is not installed"))
        }

        val paths = prepareContainerEnvironmentSuspend(container)
        val installedAgents = resolveInstalledAgentsCached(container, forceRescan = false)
        val currentStatus = containerRepository.getStatus(containerId)
        containerRepository.updateStatus(
            currentStatus.copy(
                state = ContainerState.RUNNING,
                diskUsageBytes = currentStatus.diskUsageBytes.takeIf { it > 0L } ?: container.cachedDiskUsageBytes,
                agyInstalled = AgentRegistry.ID_AGY in installedAgents,
                installedAgents = installedAgents,
                lastError = null,
            ),
        )
        syncKeepAliveService(container)
        Result.success(paths)
    }

    suspend fun stopContainer(containerId: String) {
        processRunner.destroyProcessesForContainer(containerId)
        terminalSessionCounts.remove(containerId)
        webUiSessionCounts.remove(containerId)
        val currentStatus = containerRepository.getStatus(containerId)
        val installed = ContainerPaths.isRootfsPopulated(context.filesDir, containerId)
        containerRepository.updateStatus(
            currentStatus.copy(
                state = if (installed) ContainerState.STOPPED else ContainerState.NOT_INSTALLED,
                activeSessionCount = 0,
            ),
        )
        val runningContainers = containerRepository.statuses.value.values.filter { it.state == ContainerState.RUNNING }
        if (runningContainers.isEmpty()) {
            ContainerKeepAliveService.stop(context)
        } else {
            val fallbackId = runningContainers.first().containerId
            val fallbackContainer = containerRepository.getContainer(fallbackId)
            if (fallbackContainer != null) {
                syncKeepAliveService(fallbackContainer)
            }
        }
    }

    suspend fun deleteContainer(containerId: String) = withContext(Dispatchers.IO + NonCancellable) {
        stopContainer(containerId)
        val dir = ContainerPaths.containerDir(context.filesDir, containerId)
        if (dir.exists()) {
            SafeFileWalker.deleteTreeSafely(dir)
        }
        containerRepository.deleteContainer(containerId)
    }

    suspend fun resetContainer(containerId: String) = withContext(Dispatchers.IO + NonCancellable) {
        stopContainer(containerId)
        val rootfs = ContainerPaths.rootfsDir(context.filesDir, containerId)
        if (rootfs.exists()) {
            SafeFileWalker.deleteTreeSafely(rootfs)
        }
        val tmpDir = ContainerPaths.prootTmpDir(context.filesDir, containerId)
        if (tmpDir.exists()) {
            SafeFileWalker.deleteTreeSafely(tmpDir)
        }
        containerRepository.updateCachedDetection(
            containerId = containerId,
            installedAgents = emptyList(),
            agentsScanned = false,
            diskUsageBytes = 0L,
            rootfsInstalled = false,
        )
        containerRepository.updateStatus(
            ContainerStatus(
                containerId = containerId,
                state = ContainerState.NOT_INSTALLED,
                diskUsageBytes = 0L,
                agyInstalled = false,
            ),
        )
    }

    suspend fun prepareContainerEnvironmentSuspend(
        container: ContainerConfig,
        proxyConfig: ProxyConfig? = null,
    ): ProotPathsConfig = withContext(Dispatchers.IO) {
        val effectiveProxy = proxyConfig ?: settingsRepository.getSnapshot().proxyConfig
        prepareContainerEnvironment(container, effectiveProxy)
    }

    fun prepareContainerEnvironment(
        container: ContainerConfig,
        proxyConfig: ProxyConfig? = null,
    ): ProotPathsConfig {
        val paths = ProotBinaryResolver.preparePathsConfig(context, container)
        val rootfs = File(paths.rootfsPath)
        ContainerRepairManager.ensureHostSideBaselineFiles(rootfs, container.effectiveAptMirrorUrl())
        val effectiveProxy = proxyConfig ?: runBlocking(Dispatchers.IO) {
            settingsRepository.getSnapshot().proxyConfig
        }
        ContainerRepairManager.syncProxyProfile(rootfs, effectiveProxy)
        return paths
    }

    suspend fun syncProxyToAllContainers(proxyConfig: ProxyConfig) = withContext(Dispatchers.IO) {
        val containers = containerRepository.getContainersSnapshot()
        for (container in containers) {
            if (ContainerPaths.isRootfsPopulated(context.filesDir, container.id)) {
                val rootfs = ContainerPaths.rootfsDir(context.filesDir, container.id)
                ContainerRepairManager.syncProxyProfile(rootfs, proxyConfig)
            }
        }
    }

    suspend fun testProxyConnection(proxyConfig: ProxyConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val testUrl = "https://antigravity.google/cli/install.sh"
            if (proxyConfig.enabled) {
                val resolved = resolveJavaProxy(proxyConfig, URL(testUrl))
                    ?: throw IllegalArgumentException("代理地址为空或格式无效，请检查 HTTP/HTTPS/SOCKS5 代理配置")
                require(resolved != Proxy.NO_PROXY) { "代理地址解析失败" }
            }
            val startMs = System.currentTimeMillis()
            val conn = openConnectionFollowingRedirects(testUrl, proxyConfig)
            try {
                val code = conn.responseCode
                val elapsed = System.currentTimeMillis() - startMs
                val modeLabel = if (proxyConfig.enabled) "代理连通成功" else "直连连通成功（代理未启用）"
                if (code in 200..399) {
                    "$modeLabel: HTTP $code (${elapsed}ms)"
                } else {
                    throw IllegalStateException("HTTP $code (${conn.responseMessage ?: "Error"}) (${elapsed}ms)")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    private suspend fun resolveInstalledAgentsCached(
        container: ContainerConfig,
        forceRescan: Boolean,
    ): Set<String> {
        if (!forceRescan && container.agentsScanned) {
            return container.cachedInstalledAgents.toSet()
        }
        val detected = ContainerPaths.detectInstalledAgents(context.filesDir, container.id)
        containerRepository.updateCachedDetection(
            containerId = container.id,
            installedAgents = detected,
            agentsScanned = true,
        )
        return detected
    }

    suspend fun notifySessionCountChanged(containerId: String, activeSessionCount: Int) {
        val sanitized = activeSessionCount.coerceAtLeast(0)
        if (sanitized == 0) {
            terminalSessionCounts.remove(containerId)
        } else {
            terminalSessionCounts[containerId] = sanitized
        }
        publishCombinedSessionCount(containerId)
    }

    suspend fun notifyWebUiSessionStateChanged(containerId: String, isRunning: Boolean) {
        if (isRunning) {
            webUiSessionCounts[containerId] = 1
        } else {
            webUiSessionCounts.remove(containerId)
        }
        publishCombinedSessionCount(containerId)
    }

    private suspend fun publishCombinedSessionCount(containerId: String) {
        val totalSessions = (terminalSessionCounts[containerId] ?: 0) + (webUiSessionCounts[containerId] ?: 0)
        val current = containerRepository.getStatus(containerId)
        val container = containerRepository.getContainer(containerId)
        val installed = ContainerPaths.isRootfsPopulated(context.filesDir, containerId)
        val nextState = when {
            !installed -> ContainerState.NOT_INSTALLED
            totalSessions > 0 -> ContainerState.RUNNING
            else -> ContainerState.STOPPED
        }
        val installedAgents = when {
            !installed -> emptySet()
            container != null -> resolveInstalledAgentsCached(container, forceRescan = false)
            else -> current.installedAgents
        }
        containerRepository.updateStatus(
            current.copy(
                state = nextState,
                activeSessionCount = totalSessions.coerceAtLeast(0),
                diskUsageBytes = current.diskUsageBytes.takeIf { it > 0L } ?: (container?.cachedDiskUsageBytes ?: 0L),
                agyInstalled = AgentRegistry.ID_AGY in installedAgents,
                installedAgents = installedAgents,
            ),
        )
        if (totalSessions > 0 && container != null) {
            syncKeepAliveService(container)
        } else {
            val anyActive = containerRepository.statuses.value.values.any {
                it.state == ContainerState.RUNNING || it.activeSessionCount > 0
            }
            if (!anyActive) {
                ContainerKeepAliveService.stop(context)
            }
        }
    }

    suspend fun refreshContainerStatus(
        containerId: String,
        finishActiveOperation: Boolean = false,
        forceRescanAgents: Boolean = false,
        forceRecalcDisk: Boolean = false,
    ): ContainerStatus = withContext(Dispatchers.IO) {
        val existing = containerRepository.getStatus(containerId)
        val container = containerRepository.getContainer(containerId)
        val installed = ContainerPaths.isRootfsPopulated(context.filesDir, containerId)

        val installedAgents: Set<String>
        val diskBytes: Long
        if (!installed) {
            installedAgents = emptySet()
            diskBytes = 0L
            if (container != null && (container.rootfsInstalled || container.agentsScanned || container.cachedDiskUsageBytes > 0L)) {
                containerRepository.updateCachedDetection(
                    containerId = containerId,
                    installedAgents = emptyList(),
                    agentsScanned = false,
                    diskUsageBytes = 0L,
                    rootfsInstalled = false,
                )
            }
        } else {
            val needAgentScan = forceRescanAgents || container == null || !container.agentsScanned
            installedAgents = if (needAgentScan) {
                ContainerPaths.detectInstalledAgents(context.filesDir, containerId)
            } else {
                container.cachedInstalledAgents.toSet()
            }

            val needDiskWalk = forceRecalcDisk || container == null || container.cachedDiskUsageBytes <= 0L
            diskBytes = if (needDiskWalk) {
                calculateDiskUsageBytes(containerId)
            } else {
                container.cachedDiskUsageBytes
            }

            if (needAgentScan || needDiskWalk || (container != null && !container.rootfsInstalled)) {
                containerRepository.updateCachedDetection(
                    containerId = containerId,
                    installedAgents = installedAgents,
                    agentsScanned = true,
                    diskUsageBytes = diskBytes,
                    rootfsInstalled = true,
                )
            }
        }

        val agyReady = AgentRegistry.ID_AGY in installedAgents
        val state = when {
            !installed -> ContainerState.NOT_INSTALLED
            !finishActiveOperation &&
                (existing.state == ContainerState.INSTALLING || existing.state == ContainerState.REPAIRING) -> existing.state
            existing.activeSessionCount > 0 -> ContainerState.RUNNING
            else -> ContainerState.STOPPED
        }
        val updated = existing.copy(
            state = state,
            diskUsageBytes = diskBytes,
            agyInstalled = agyReady,
            installedAgents = installedAgents,
        )
        containerRepository.updateStatus(updated)
        updated
    }

    fun calculateDiskUsageBytes(containerId: String): Long {
        val dir = ContainerPaths.containerDir(context.filesDir, containerId)
        return SafeFileWalker.calculateRegularFileBytes(dir)
    }

    fun setupContainerOnline(
        containerId: String,
        profileOverride: InstallProfile? = null,
        selectedAgentsOverride: List<String>? = null,
        forceRedownloadRootfs: Boolean = false,
    ): Flow<SetupProgress> = channelFlow {
        val container = containerRepository.getContainer(containerId)
            ?: throw IllegalArgumentException("Container not found: $containerId")
        val targetProfile = profileOverride ?: container.installProfile
        val targetAgents = AgentRegistry.normalizeIds(selectedAgentsOverride ?: container.selectedAgents)
        val effectiveContainer = container.copy(
            installProfile = targetProfile,
            selectedAgents = targetAgents,
        )
        containerRepository.updateInstallConfig(
            containerId = containerId,
            installProfile = targetProfile,
            selectedAgents = targetAgents,
        )

        suspend fun emitProgress(progress: SetupProgress) {
            _setupProgress.value = progress
            send(progress)
        }

        val emitAsync: (SetupProgress) -> Unit = { progress ->
            _setupProgress.value = progress
            trySend(progress)
        }

        containerRepository.updateStatus(
            containerRepository.getStatus(containerId).copy(
                state = ContainerState.INSTALLING,
                lastError = null,
            ),
        )

        try {
            val agentsLabel = if (targetAgents.isEmpty()) "none" else targetAgents.joinToString(",")
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.PREPARING,
                    progressFraction = 0.02f,
                    message = "准备 Ubuntu 24.04 LTS arm64 环境...",
                    logLine = "[Setup] Container=${effectiveContainer.name}, Profile=${targetProfile.name}, Agents=$agentsLabel",
                ),
            )

            // 1. Try persistent local rootfs cache first for near-instant container creation.
            val cachedRootfs = if (!forceRedownloadRootfs) getCachedRootfsInfo() else null
            if (cachedRootfs != null) {
                val mb = cachedRootfs.sizeBytes / (1024f * 1024f)
                emitProgress(
                    SetupProgress(
                        containerId = containerId,
                        phase = SetupPhase.EXTRACTING,
                        progressFraction = 0.50f,
                        message = String.format(
                            java.util.Locale.US,
                            "已命中本地 Ubuntu 缓存 (%.1f MB)，跳过下载直接解压...",
                            mb,
                        ),
                        logLine = "[Cache] Reusing cached rootfs: ${cachedRootfs.fileName} (${cachedRootfs.sizeBytes} bytes, source=${cachedRootfs.sourceLabel})",
                    ),
                )
                val cachedExtractOk = runCatching {
                    extractAndProvision(
                        container = effectiveContainer,
                        rootfsArchive = cachedRootfs.file,
                        isOffline = false,
                        offlineAgyHostFile = null,
                        runProvisioning = true,
                        emitProgress = { emitProgress(it) },
                        emitAsync = emitAsync,
                    )
                }
                if (cachedExtractOk.isSuccess) {
                    return@channelFlow
                }
                val cacheErr = cachedExtractOk.exceptionOrNull()?.message ?: "cache error"
                // If extraction itself failed (e.g. corrupt cached tarball), wipe cache and fall back to online download.
                if (!ContainerPaths.isRootfsPopulated(context.filesDir, containerId)) {
                    clearRootfsCache()
                    emitProgress(
                        SetupProgress(
                            containerId = containerId,
                            phase = SetupPhase.DOWNLOADING,
                            progressFraction = 0.04f,
                            message = "本地缓存损坏，正在重新在线下载 Ubuntu rootfs...",
                            logLine = "[Cache] Extraction failed ($cacheErr); cleared cache and falling back to online download.",
                        ),
                    )
                } else {
                    throw cachedExtractOk.exceptionOrNull()!!
                }
            }

            val settings = settingsRepository.getSnapshot()
            val candidateUrls = MirrorConfigGenerator.candidateRootfsUrls(effectiveContainer)
            val downloadsDir = ContainerPaths.downloadsDir(context.filesDir).apply { mkdirs() }
            var downloadedFile: File? = null
            var downloadedSourceLabel = effectiveContainer.mirrorSource.displayName
            var lastDownloadError: Throwable? = null

            for (url in candidateUrls) {
                if (url.endsWith("/")) {
                    val isLxc = url.contains("lxc-images", ignoreCase = true)
                    emitProgress(
                        SetupProgress(
                            containerId = containerId,
                            phase = SetupPhase.DOWNLOADING,
                            progressFraction = 0.05f,
                            message = "正在查询镜像目录: ${url.substringAfter("://").substringBefore("/")}",
                            logLine = "[Download] Indexing $url",
                        ),
                    )
                    val resolvedAttempt = runCatching {
                        if (isLxc) {
                            resolveLxcRootfsUrl(url, settings.proxyConfig)
                        } else {
                            resolveUbuntuBaseRootfsUrl(url, settings.proxyConfig)
                        }
                    }
                    val resolved = resolvedAttempt.getOrNull()
                    if (resolved != null) {
                        val ext = if (resolved.endsWith(".tar.xz")) "tar.xz" else "tar.gz"
                        val dest = File(downloadsDir, "ubuntu-24.04-arm64-$containerId.$ext")
                        emitProgress(
                            SetupProgress(
                                containerId = containerId,
                                phase = SetupPhase.DOWNLOADING,
                                progressFraction = 0.05f,
                                message = "已匹配版本: ${resolved.substringAfterLast('/')}",
                                logLine = "[Download] Resolved index -> $resolved",
                            ),
                        )
                        val attempt = downloadWithProgress(resolved, dest, settings.proxyConfig) { bytes, total ->
                            val frac = if (total > 0) 0.05f + 0.45f * (bytes.toFloat() / total.toFloat()) else 0.25f
                            emitProgress(
                                SetupProgress(
                                    containerId = containerId,
                                    phase = SetupPhase.DOWNLOADING,
                                    progressFraction = frac.coerceIn(0.05f, 0.50f),
                                    bytesDownloaded = bytes,
                                    totalBytes = total,
                                    message = "正在从镜像下载 rootfs...",
                                ),
                            )
                        }
                        if (attempt.isSuccess) {
                            downloadedFile = dest
                            downloadedSourceLabel = resolved.substringAfter("://").substringBefore("/")
                            emitProgress(
                                SetupProgress(
                                    containerId = containerId,
                                    phase = SetupPhase.DOWNLOADING,
                                    progressFraction = 0.50f,
                                    message = "下载完成，已保存至本地缓存",
                                    logLine = "[Download] Saved to ${dest.name} (${dest.length()} bytes)",
                                ),
                            )
                            break
                        } else {
                            lastDownloadError = attempt.exceptionOrNull()
                            emitProgress(
                                SetupProgress(
                                    containerId = containerId,
                                    phase = SetupPhase.DOWNLOADING,
                                    progressFraction = 0.05f,
                                    message = "镜像下载失败，切换备用镜像...",
                                    logLine = "[Download] Failed ($resolved): ${lastDownloadError?.message}",
                                ),
                            )
                        }
                    } else {
                        val err = resolvedAttempt.exceptionOrNull()
                            ?: IllegalStateException("No matching Ubuntu 24.04 arm64 archive found at $url")
                        lastDownloadError = err
                        emitProgress(
                            SetupProgress(
                                containerId = containerId,
                                phase = SetupPhase.DOWNLOADING,
                                progressFraction = 0.05f,
                                message = "目录索引解析失败，切换备用镜像...",
                                logLine = "[Download] Index failed ($url): ${err.message}",
                            ),
                        )
                    }
                    continue
                }

                val ext = if (url.endsWith(".tar.xz")) "tar.xz" else "tar.gz"
                val dest = File(downloadsDir, "ubuntu-24.04-arm64-${containerId}.$ext")
                emitProgress(
                    SetupProgress(
                        containerId = containerId,
                        phase = SetupPhase.DOWNLOADING,
                        progressFraction = 0.05f,
                        message = "尝试下载: ${url.substringAfter("://").substringBefore("/")}",
                        logLine = "[Download] Trying $url",
                    ),
                )

                val attempt = downloadWithProgress(url, dest, settings.proxyConfig) { bytes, total ->
                    val frac = if (total > 0) 0.05f + 0.45f * (bytes.toFloat() / total.toFloat()) else 0.25f
                    emitProgress(
                        SetupProgress(
                            containerId = containerId,
                            phase = SetupPhase.DOWNLOADING,
                            progressFraction = frac.coerceIn(0.05f, 0.50f),
                            bytesDownloaded = bytes,
                            totalBytes = total,
                            message = "正在下载 Ubuntu 24.04 rootfs...",
                        ),
                    )
                }

                if (attempt.isSuccess) {
                    downloadedFile = dest
                    downloadedSourceLabel = url.substringAfter("://").substringBefore("/")
                    emitProgress(
                        SetupProgress(
                            containerId = containerId,
                            phase = SetupPhase.DOWNLOADING,
                            progressFraction = 0.50f,
                            message = "下载完成，已保存至本地缓存",
                            logLine = "[Download] Saved to ${dest.name} (${dest.length()} bytes)",
                        ),
                    )
                    break
                } else {
                    lastDownloadError = attempt.exceptionOrNull()
                    emitProgress(
                        SetupProgress(
                            containerId = containerId,
                            phase = SetupPhase.DOWNLOADING,
                            progressFraction = 0.05f,
                            message = "镜像下载失败，切换备用镜像...",
                            logLine = "[Download] Failed ($url): ${lastDownloadError?.message}",
                        ),
                    )
                }
            }

            if (downloadedFile == null || !downloadedFile.exists() || downloadedFile.length() == 0L) {
                throw IllegalStateException(
                    "All mirror downloads failed (${lastDownloadError?.message ?: "network error"}). " +
                        "You can import an offline component package instead.",
                )
            }

            // Extract first so corrupted/HTML responses are never promoted into persistent rootfs-cache;
            // promote inside onArchiveVerified right after extraction succeeds (before COMPLETED),
            // and always clean up temporary download files in finally.
            var cachedArchive: File? = null
            try {
                extractAndProvision(
                    container = effectiveContainer,
                    rootfsArchive = downloadedFile,
                    isOffline = false,
                    offlineAgyHostFile = null,
                    runProvisioning = true,
                    emitProgress = { emitProgress(it) },
                    emitAsync = emitAsync,
                    onArchiveVerified = {
                        cachedArchive = runCatching {
                            saveRootfsToCache(downloadedFile, downloadedSourceLabel)
                        }.getOrNull()
                    },
                )
            } finally {
                val keepAsCache = cachedArchive != null && cachedArchive!!.canonicalFile == downloadedFile.canonicalFile
                val isPreexistingCache = downloadedFile.parentFile?.canonicalFile == ContainerPaths.rootfsCacheDir(context.filesDir).canonicalFile
                if (!keepAsCache && !isPreexistingCache && downloadedFile.exists()) {
                    runCatching { downloadedFile.delete() }
                }
            }
        } catch (t: Throwable) {
            val err = t.message ?: t.javaClass.simpleName
            containerRepository.updateStatus(
                containerRepository.getStatus(containerId).copy(
                    state = ContainerState.ERROR,
                    lastError = err,
                ),
            )
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.FAILED,
                    progressFraction = 0f,
                    message = "安装失败: $err",
                    logLine = "[Error] $err",
                    errorMessage = err,
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Installs one or more selected AI Agents (`agy`, `codex`, `claude`) into an already-installed container.
     */
    fun installAgents(
        containerId: String,
        agents: Collection<String>,
    ): Flow<SetupProgress> = channelFlow {
        val container = containerRepository.getContainer(containerId)
            ?: throw IllegalArgumentException("Container not found: $containerId")
        val targetAgents = AgentRegistry.normalizeIds(agents)

        suspend fun emitProgress(progress: SetupProgress) {
            _setupProgress.value = progress
            send(progress)
        }

        val emitAsync: (SetupProgress) -> Unit = { progress ->
            _setupProgress.value = progress
            trySend(progress)
        }

        if (!ContainerPaths.isRootfsPopulated(context.filesDir, containerId)) {
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.FAILED,
                    progressFraction = 0f,
                    message = "容器尚未初始化，请先部署容器本体",
                    errorMessage = "Rootfs not installed",
                ),
            )
            return@channelFlow
        }
        if (targetAgents.isEmpty()) {
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.COMPLETED,
                    progressFraction = 1f,
                    message = "未选择需要安装的 Agent",
                ),
            )
            return@channelFlow
        }

        val mergedSelected = AgentRegistry.normalizeIds(container.selectedAgents + targetAgents)
        val effectiveContainer = container.copy(selectedAgents = mergedSelected)
        containerRepository.updateInstallConfig(
            containerId = containerId,
            installProfile = null,
            selectedAgents = mergedSelected,
        )

        try {
            val settings = settingsRepository.getSnapshot()
            prepareContainerEnvironment(effectiveContainer, settings.proxyConfig)

            val namesText = targetAgents.mapNotNull { AgentRegistry.findById(it)?.shortName }.joinToString(" / ")
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.12f,
                    message = "准备安装 $namesText...",
                    logLine = "[Agents] Installing [${targetAgents.joinToString(",")}] into ${effectiveContainer.name}",
                ),
            )

            var offlineAgyGuestPath: String? = null
            if (AgentRegistry.ID_AGY in targetAgents && !ContainerPaths.isAgyInstalled(context.filesDir, containerId)) {
                offlineAgyGuestPath = tryPrestageAgyBinaryFromHost(
                    container = effectiveContainer,
                    proxyConfig = settings.proxyConfig,
                    emitProgress = { emitProgress(it) },
                    emitAsync = emitAsync,
                )
            }

            val selection = ProvisioningScriptSelector.selectInstallAgentsScript(
                agents = targetAgents,
                offlineAgyGuestPath = offlineAgyGuestPath,
            )

            val result = processRunner.runScript(
                container = effectiveContainer,
                selection = selection,
                proxyConfig = settings.proxyConfig,
            ) { line ->
                emitAsync(
                    SetupProgress(
                        containerId = containerId,
                        phase = SetupPhase.PROVISIONING,
                        progressFraction = 0.68f,
                        message = "正在安装 $namesText...",
                        logLine = line,
                    ),
                )
            }

            val status = refreshContainerStatus(
                containerId = containerId,
                finishActiveOperation = true,
                forceRescanAgents = true,
                forceRecalcDisk = true,
            )
            val missing = targetAgents.filterNot { it in status.installedAgents }

            if (result.exitCode != 0 || missing.isNotEmpty()) {
                val missingLabels = missing.mapNotNull { AgentRegistry.findById(it)?.shortName }
                val errMsg = if (missingLabels.isNotEmpty()) {
                    "以下 Agent 未安装成功：${missingLabels.joinToString("、")}（请检查网络或代理）"
                } else {
                    "Agent 安装脚本退出码 ${result.exitCode}"
                }
                emitProgress(
                    SetupProgress(
                        containerId = containerId,
                        phase = SetupPhase.FAILED,
                        progressFraction = 0f,
                        message = errMsg,
                        logLine = "[Agents-Error] $errMsg",
                        errorMessage = errMsg,
                    ),
                )
            } else {
                emitProgress(
                    SetupProgress(
                        containerId = containerId,
                        phase = SetupPhase.COMPLETED,
                        progressFraction = 1f,
                        message = "已成功安装 $namesText",
                        logLine = "[Agents-Done] Installed: ${status.installedAgents.joinToString(",")}",
                    ),
                )
            }
        } catch (t: Throwable) {
            val err = t.message ?: t.javaClass.simpleName
            refreshContainerStatus(containerId, finishActiveOperation = true)
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.FAILED,
                    progressFraction = 0f,
                    message = "安装 Agent 失败: $err",
                    logLine = "[Agents-Error] $err",
                    errorMessage = err,
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    fun importOfflinePackage(
        containerId: String,
        spec: OfflinePackageSpec,
        profileOverride: InstallProfile? = null,
        selectedAgentsOverride: List<String>? = null,
        runProvisioning: Boolean = true,
    ): Flow<SetupProgress> = channelFlow {
        val container = containerRepository.getContainer(containerId)
            ?: throw IllegalArgumentException("Container not found: $containerId")
        val targetProfile = profileOverride ?: container.installProfile
        val targetAgents = AgentRegistry.normalizeIds(selectedAgentsOverride ?: container.selectedAgents)
        val effectiveContainer = container.copy(
            installProfile = targetProfile,
            selectedAgents = targetAgents,
        )
        containerRepository.updateInstallConfig(
            containerId = containerId,
            installProfile = targetProfile,
            selectedAgents = targetAgents,
        )

        suspend fun emitProgress(progress: SetupProgress) {
            _setupProgress.value = progress
            send(progress)
        }

        val emitAsync: (SetupProgress) -> Unit = { progress ->
            _setupProgress.value = progress
            trySend(progress)
        }

        containerRepository.updateStatus(
            containerRepository.getStatus(containerId).copy(
                state = ContainerState.INSTALLING,
                lastError = null,
            ),
        )

        val downloadsDir = ContainerPaths.downloadsDir(context.filesDir).apply { mkdirs() }
        var stagedInput: File? = null
        var unpackDir: File? = null

        try {
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.PREPARING,
                    progressFraction = 0.05f,
                    message = "正在读取离线组件包...",
                    logLine = "[Offline] Source=${spec.sourceUriOrPath} (${spec.sourceType})",
                    isOfflineImport = true,
                ),
            )

            val rawName = spec.displayName.ifBlank {
                spec.sourceUriOrPath.substringAfterLast('/').substringBefore('?').ifBlank { "package.tar.gz" }
            }
            val safeName = File(rawName).name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val staged = File(downloadsDir, "offline-pkg-$containerId-$safeName")
            stagedInput = staged

            copySpecToFile(spec, staged)

            if (!spec.expectedSha256.isNullOrBlank()) {
                emitProgress(
                    SetupProgress(
                        containerId = containerId,
                        phase = SetupPhase.VERIFYING,
                        progressFraction = 0.15f,
                        message = "校验离线包 SHA-256...",
                        isOfflineImport = true,
                    ),
                )
                val actual = sha256Hex(staged)
                if (!actual.equals(spec.expectedSha256.trim(), ignoreCase = true)) {
                    throw SecurityException("SHA-256 mismatch: expected ${spec.expectedSha256}, got $actual")
                }
            }

            // Apply optional standalone proot & agy bundles if specified in spec
            if (!spec.prootBundlePath.isNullOrBlank()) {
                val prootBundleFile = File(spec.prootBundlePath)
                if (prootBundleFile.exists()) {
                    emitProgress(
                        SetupProgress(
                            containerId = containerId,
                            phase = SetupPhase.CONFIGURING_PROOT,
                            progressFraction = 0.22f,
                            message = "导入离线 PRoot 组件...",
                            logLine = "[Offline] Extracting PRoot bundle: ${prootBundleFile.name}",
                            isOfflineImport = true,
                        ),
                    )
                    extractProotOfflineBundle(prootBundleFile)
                }
            }

            var offlineAgyHostFile: File? = spec.agyBundlePath
                ?.takeIf { it.isNotBlank() }
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }

            // Support either a direct rootfs archive (.tar/.tar.gz/.tar.xz) OR a combined .zip bundle
            val rootfsArchive = if (staged.name.lowercase().endsWith(".zip")) {
                val dir = File(downloadsDir, "bundle-$containerId")
                unpackDir = dir
                val unpacked = unpackCombinedZipBundle(staged, dir)
                if (offlineAgyHostFile == null) {
                    offlineAgyHostFile = unpacked.agyHostFile
                }
                unpacked.rootfsArchive
            } else {
                staged
            }

            // Cache offline rootfs archive too if no local cache exists yet
            if (getCachedRootfsInfo() == null && rootfsArchive.length() > MIN_VALID_ROOTFS_BYTES) {
                runCatching { saveRootfsToCache(rootfsArchive, "离线导入 (${spec.displayName})") }
            }

            extractAndProvision(
                container = effectiveContainer,
                rootfsArchive = rootfsArchive,
                isOffline = true,
                offlineAgyHostFile = offlineAgyHostFile,
                runProvisioning = runProvisioning,
                emitProgress = { emitProgress(it) },
                emitAsync = emitAsync,
            )

            settingsRepository.setOfflineFallback(preferOffline = true, spec = spec)
        } catch (t: Throwable) {
            val err = t.message ?: t.javaClass.simpleName
            containerRepository.updateStatus(
                containerRepository.getStatus(containerId).copy(
                    state = ContainerState.ERROR,
                    lastError = err,
                ),
            )
            emitProgress(
                SetupProgress(
                    containerId = containerId,
                    phase = SetupPhase.FAILED,
                    progressFraction = 0f,
                    message = "离线导入失败: $err",
                    logLine = "[Offline-Error] $err",
                    errorMessage = err,
                    isOfflineImport = true,
                ),
            )
        } finally {
            stagedInput?.delete()
            unpackDir?.let { SafeFileWalker.deleteTreeSafely(it) }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun extractAndProvision(
        container: ContainerConfig,
        rootfsArchive: File,
        isOffline: Boolean,
        offlineAgyHostFile: File?,
        runProvisioning: Boolean,
        emitProgress: suspend (SetupProgress) -> Unit,
        emitAsync: (SetupProgress) -> Unit,
        onArchiveVerified: (() -> Unit)? = null,
    ) {
        val rootfsDir = ContainerPaths.rootfsDir(context.filesDir, container.id)
        if (rootfsDir.exists()) {
            SafeFileWalker.deleteTreeSafely(rootfsDir)
        }
        rootfsDir.mkdirs()

        emitProgress(
            SetupProgress(
                containerId = container.id,
                phase = SetupPhase.EXTRACTING,
                progressFraction = 0.52f,
                message = "正在解压 Ubuntu 24.04 rootfs...",
                logLine = "[Extract] Unpacking ${rootfsArchive.name}",
                isOfflineImport = isOffline,
            ),
        )

        val extraction = RootfsArchiveExtractor.extract(
            archiveFile = rootfsArchive,
            targetDir = rootfsDir,
        ) { entries, _ ->
            val frac = (0.52f + (entries.coerceAtMost(20000) / 20000f) * 0.18f).coerceAtMost(0.70f)
            emitAsync(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.EXTRACTING,
                    progressFraction = frac,
                    message = "正在解压文件系统 ($entries 项)...",
                    isOfflineImport = isOffline,
                ),
            )
        }
        onArchiveVerified?.invoke()

        // Stage offline agy binary AFTER rootfsDir extraction so it is not deleted by rootfsDir.deleteRecursively().
        var offlineAgyGuestPath: String? = null
        if (offlineAgyHostFile != null && offlineAgyHostFile.exists() && offlineAgyHostFile.length() > 0L) {
            val agyStagingDir = ContainerPaths.guestOfflineStagingDir(context.filesDir, container.id).apply {
                mkdirs()
            }
            val dest = File(agyStagingDir, "agy")
            val destPath = dest.toPath()
            if (Files.isSymbolicLink(destPath)) {
                Files.deleteIfExists(destPath)
            }
            offlineAgyHostFile.copyTo(dest, overwrite = true)
            dest.setExecutable(true, false)
            offlineAgyGuestPath = "/tmp/agy-offline/agy"
        }

        emitProgress(
            SetupProgress(
                containerId = container.id,
                phase = SetupPhase.CONFIGURING_PROOT,
                progressFraction = 0.72f,
                message = "配置 PRoot 环境与软件源...",
                logLine = "[Extract] Extracted ${extraction.entriesExtracted} entries (${extraction.symlinksCreated} symlinks).",
                isOfflineImport = isOffline,
            ),
        )

        prepareContainerEnvironmentSuspend(container)

        if (runProvisioning) {
            if (!ProotBinaryResolver.hasValidBinaries(context)) {
                val msg = "PRoot 原生组件不可执行或缺失，无法运行初始化脚本"
                val status = refreshContainerStatus(container.id, finishActiveOperation = true)
                containerRepository.updateStatus(status.copy(state = ContainerState.ERROR, lastError = msg))
                emitProgress(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.FAILED,
                        progressFraction = 0f,
                        message = msg,
                        logLine = "[Provision-Error] $msg",
                        errorMessage = msg,
                        isOfflineImport = isOffline,
                    ),
                )
                return
            }

            val settings = settingsRepository.getSnapshot()
            val wantedAgents = AgentRegistry.normalizeIds(container.selectedAgents)

            if (AgentRegistry.ID_AGY in wantedAgents &&
                offlineAgyGuestPath == null &&
                !isOffline
            ) {
                offlineAgyGuestPath = tryPrestageAgyBinaryFromHost(
                    container = container,
                    proxyConfig = settings.proxyConfig,
                    emitProgress = emitProgress,
                    emitAsync = emitAsync,
                )
            }

            val selection = ProvisioningScriptSelector.selectProvisioningScript(
                profile = container.installProfile,
                selectedAgents = wantedAgents,
                offlineAgyGuestPath = offlineAgyGuestPath,
            )

            val agentsSummary = if (wantedAgents.isEmpty()) {
                "纯净容器（不安装 AI Agent）"
            } else {
                wantedAgents.mapNotNull { AgentRegistry.findById(it)?.shortName }.joinToString(" + ")
            }

            emitProgress(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.80f,
                    message = "正在执行 ${container.installProfile.displayName}（$agentsSummary）...",
                    logLine = "[Provision] Executing ${selection.assetPath} (profile=${container.installProfile.profileKey}, agents=${wantedAgents.joinToString(",")})",
                    isOfflineImport = isOffline,
                ),
            )

            val result = processRunner.runScript(
                container = container,
                selection = selection,
                proxyConfig = settings.proxyConfig,
            ) { line ->
                emitAsync(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.PROVISIONING,
                        progressFraction = 0.88f,
                        message = if (wantedAgents.isEmpty()) "正在初始化容器基础依赖..." else "正在安装依赖与 $agentsSummary...",
                        logLine = line,
                        isOfflineImport = isOffline,
                    ),
                )
            }

            emitProgress(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.95f,
                    message = if (result.exitCode == 0) "初始化脚本执行完成" else "初始化脚本退出码 ${result.exitCode}",
                    logLine = "[Provision] Exit code: ${result.exitCode}",
                    isOfflineImport = isOffline,
                ),
            )

            emitProgress(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.97f,
                    message = "正在校验容器状态与已装 Agent...",
                    isOfflineImport = isOffline,
                ),
            )

            val status = refreshContainerStatus(
                containerId = container.id,
                finishActiveOperation = true,
                forceRescanAgents = true,
                forceRecalcDisk = true,
            )
            if (result.exitCode != 0) {
                val lastErrLine = result.outputLines.lastOrNull { it.isNotBlank() }
                    ?: "Exit code ${result.exitCode}"
                val errMsg = "初始化脚本失败 (exit=${result.exitCode}): $lastErrLine"
                containerRepository.updateStatus(
                    status.copy(state = ContainerState.ERROR, lastError = errMsg),
                )
                emitProgress(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.FAILED,
                        progressFraction = 0f,
                        message = errMsg,
                        logLine = "[Provision-Error] $errMsg",
                        errorMessage = errMsg,
                        isOfflineImport = isOffline,
                    ),
                )
                return
            }

            val missingAgents = wantedAgents.filterNot { it in status.installedAgents }
            if (missingAgents.isNotEmpty()) {
                val missingNames = missingAgents.mapNotNull { AgentRegistry.findById(it)?.shortName }
                val warnMsg = "容器 rootfs 已就绪，但以下所选 Agent 尚未检测到：${missingNames.joinToString("、")}；可在容器卡片点击补装"
                containerRepository.updateStatus(status.copy(lastError = warnMsg))
                emitProgress(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.FAILED,
                        progressFraction = 0f,
                        message = warnMsg,
                        logLine = "[Provision-Warn] $warnMsg",
                        errorMessage = warnMsg,
                        isOfflineImport = isOffline,
                    ),
                )
                return
            }

            val readyMessage = if (status.installedAgents.isEmpty()) {
                "纯净 Ubuntu 24.04 容器已就绪"
            } else {
                val installedNames = status.installedAgents.mapNotNull { AgentRegistry.findById(it)?.shortName }
                "容器就绪，已安装：${installedNames.joinToString(" / ")}"
            }
            emitProgress(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.COMPLETED,
                    progressFraction = 1.0f,
                    message = readyMessage,
                    logLine = "[Done] Disk usage: ${status.diskUsageBytes / (1024 * 1024)} MB, agents=${status.installedAgents.joinToString(",")}",
                    isOfflineImport = isOffline,
                ),
            )
            return
        }

        emitProgress(
            SetupProgress(
                containerId = container.id,
                phase = SetupPhase.PROVISIONING,
                progressFraction = 0.97f,
                message = "正在校验容器状态与统计空间...",
                isOfflineImport = isOffline,
            ),
        )
        val status = refreshContainerStatus(
            containerId = container.id,
            finishActiveOperation = true,
            forceRescanAgents = true,
            forceRecalcDisk = true,
        )
        emitProgress(
            SetupProgress(
                containerId = container.id,
                phase = SetupPhase.COMPLETED,
                progressFraction = 1.0f,
                message = "容器 rootfs 已就绪（跳过初始化脚本）",
                logLine = "[Done] Disk usage: ${status.diskUsageBytes / (1024 * 1024)} MB, agents=${status.installedAgents.joinToString(",")}",
                isOfflineImport = isOffline,
            ),
        )
    }

    private suspend fun tryPrestageAgyBinaryFromHost(
        container: ContainerConfig,
        proxyConfig: ProxyConfig,
        emitProgress: suspend (SetupProgress) -> Unit,
        emitAsync: (SetupProgress) -> Unit,
    ): String? {
        val downloadsDir = ContainerPaths.downloadsDir(context.filesDir).apply { mkdirs() }
        val agyTarGz = File(downloadsDir, "agy-github-${container.id}.tar.gz")
        return try {
            emitProgress(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.73f,
                    message = "正在从 GitHub 下载 agy arm64 二进制...",
                    logLine = "[Agy] Downloading $AGY_GITHUB_LATEST_ARM64_URL",
                ),
            )
            val dlResult = downloadWithProgress(
                urlString = AGY_GITHUB_LATEST_ARM64_URL,
                dest = agyTarGz,
                proxyConfig = proxyConfig,
            ) { bytes, total ->
                val frac = if (total > 0) 0.73f + 0.08f * (bytes.toFloat() / total.toFloat()) else 0.77f
                val mb = bytes / (1024f * 1024f)
                emitAsync(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.PROVISIONING,
                        progressFraction = frac.coerceIn(0.73f, 0.81f),
                        bytesDownloaded = bytes,
                        totalBytes = total,
                        message = String.format(java.util.Locale.US, "正在下载 agy 二进制 (%.1f MB)...", mb),
                    ),
                )
            }
            if (dlResult.isSuccess && agyTarGz.exists() && agyTarGz.length() > 0L) {
                val stagingDir = ContainerPaths.guestOfflineStagingDir(context.filesDir, container.id).apply {
                    mkdirs()
                }
                val destAgy = File(stagingDir, "agy")
                extractAgyBinaryFromTarGz(agyTarGz, destAgy)
                destAgy.setExecutable(true, false)
                emitProgress(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.PROVISIONING,
                        progressFraction = 0.81f,
                        message = "agy 二进制已就绪",
                        logLine = "[Agy] Staged agy (${destAgy.length()} bytes) from GitHub",
                    ),
                )
                "/tmp/agy-offline/agy"
            } else {
                val err = dlResult.exceptionOrNull()?.message ?: "unknown download error"
                emitProgress(
                    SetupProgress(
                        containerId = container.id,
                        phase = SetupPhase.PROVISIONING,
                        progressFraction = 0.76f,
                        message = "宿主下载 agy 失败，将尝试容器内下载...",
                        logLine = "[Agy] Host download failed ($err); falling back to in-container curl",
                    ),
                )
                null
            }
        } catch (t: Throwable) {
            emitProgress(
                SetupProgress(
                    containerId = container.id,
                    phase = SetupPhase.PROVISIONING,
                    progressFraction = 0.76f,
                    message = "宿主准备 agy 失败，将尝试容器内下载...",
                    logLine = "[Agy] Host fetch error (${t.message}); falling back to in-container curl",
                ),
            )
            null
        } finally {
            agyTarGz.delete()
        }
    }

    private data class UnpackedBundle(
        val rootfsArchive: File,
        val agyHostFile: File?,
    )

    private fun unpackCombinedZipBundle(
        zipFile: File,
        unpackDir: File,
    ): UnpackedBundle {
        SafeFileWalker.deleteTreeSafely(unpackDir)
        unpackDir.mkdirs()
        RootfsArchiveExtractor.extract(zipFile, unpackDir, RootfsArchiveExtractor.ArchiveFormat.ZIP)

        val prootLibsDir = ContainerPaths.prootLibsDir(context.filesDir).apply { mkdirs() }

        var rootfsCandidate: File? = null
        var agyCandidate: File? = null
        SafeFileWalker.listRegularFilesNoFollow(unpackDir).forEach { file ->
            val lower = file.name.lowercase()
            when {
                lower.endsWith(".tar.xz") || lower.endsWith(".tar.gz") ||
                    lower.endsWith(".tgz") || lower.endsWith(".tar") -> {
                    val prev = rootfsCandidate
                    if (prev == null || file.length() > prev.length()) {
                        rootfsCandidate = file
                    }
                }
                lower == "libproot.so" || lower == "libproot-loader.so" ||
                    lower == "libtalloc.so" || lower == "libtalloc.so.2" ||
                    lower == "libandroid-shmem.so" -> {
                    val dest = File(prootLibsDir, file.name)
                    runCatching { Files.deleteIfExists(dest.toPath()) }
                    file.copyTo(dest, overwrite = true)
                    dest.setExecutable(true, false)
                }
                lower == "proot" -> {
                    val dest = File(prootLibsDir, ProotBinaryResolver.LIB_PROOT)
                    runCatching { Files.deleteIfExists(dest.toPath()) }
                    file.copyTo(dest, overwrite = true)
                    dest.setExecutable(true, false)
                }
                lower == "loader" -> {
                    val dest = File(prootLibsDir, ProotBinaryResolver.LIB_PROOT_LOADER)
                    runCatching { Files.deleteIfExists(dest.toPath()) }
                    file.copyTo(dest, overwrite = true)
                    dest.setExecutable(true, false)
                }
                lower == "agy" -> {
                    agyCandidate = file
                }
            }
        }

        val rootfs = rootfsCandidate
            ?: throw IllegalArgumentException("Offline zip bundle does not contain a rootfs .tar/.tar.gz/.tar.xz archive")
        return UnpackedBundle(rootfsArchive = rootfs, agyHostFile = agyCandidate)
    }

    private fun extractProotOfflineBundle(bundleFile: File) {
        val prootLibsDir = ContainerPaths.prootLibsDir(context.filesDir).apply { mkdirs() }
        val tempDir = File(context.cacheDir, "proot-bundle-extract").apply {
            SafeFileWalker.deleteTreeSafely(this)
            mkdirs()
        }
        try {
            RootfsArchiveExtractor.extract(bundleFile, tempDir)
            SafeFileWalker.listRegularFilesNoFollow(tempDir).forEach { file ->
                val targetName = when (file.name) {
                    "proot" -> ProotBinaryResolver.LIB_PROOT
                    "loader" -> ProotBinaryResolver.LIB_PROOT_LOADER
                    ProotBinaryResolver.LIB_PROOT,
                    ProotBinaryResolver.LIB_PROOT_LOADER,
                    ProotBinaryResolver.LIB_TALLOC,
                    ProotBinaryResolver.LIB_TALLOC_SONAME,
                    ProotBinaryResolver.LIB_ANDROID_SHMEM,
                    -> file.name
                    else -> null
                }
                if (targetName != null) {
                    val dest = File(prootLibsDir, targetName)
                    runCatching { Files.deleteIfExists(dest.toPath()) }
                    file.copyTo(dest, overwrite = true)
                    dest.setExecutable(true, true)
                }
            }
        } finally {
            SafeFileWalker.deleteTreeSafely(tempDir)
        }
    }

    private fun copySpecToFile(spec: OfflinePackageSpec, dest: File) {
        val input: InputStream = when (spec.sourceType) {
            OfflinePackageSourceType.SAF_URI -> {
                val uri = Uri.parse(spec.sourceUriOrPath)
                context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open SAF URI: ${spec.sourceUriOrPath}")
            }
            OfflinePackageSourceType.LOCAL_FILE -> {
                val file = File(spec.sourceUriOrPath)
                require(file.exists() && file.canRead()) {
                    "Cannot read local offline package: ${spec.sourceUriOrPath}"
                }
                FileInputStream(file)
            }
        }
        input.use { src ->
            FileOutputStream(dest).use { out ->
                src.copyTo(out, bufferSize = 64 * 1024)
            }
        }
    }

    private suspend fun downloadWithProgress(
        urlString: String,
        dest: File,
        proxyConfig: ProxyConfig,
        onProgress: suspend (bytes: Long, total: Long) -> Unit,
    ): Result<File> = runCatching {
        val conn = openConnectionFollowingRedirects(urlString, proxyConfig)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code (${conn.responseMessage ?: "Error"}) from ${conn.url}")
            }
            val total = conn.contentLengthLong
            var downloaded = 0L
            var lastEmitBytes = 0L
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastEmitBytes >= 256 * 1024) {
                            lastEmitBytes = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            onProgress(downloaded, total)
            dest
        } catch (t: Throwable) {
            runCatching { if (dest.exists()) dest.delete() }
            throw t
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveUbuntuBaseRootfsUrl(indexUrl: String, proxyConfig: ProxyConfig): String? {
        val conn = openConnectionFollowingRedirects(indexUrl, proxyConfig)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code (${conn.responseMessage ?: "Error"}) from ${conn.url}")
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            return MirrorConfigGenerator.resolveUbuntuBaseArchiveFromHtml(indexUrl, html)
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveLxcRootfsUrl(indexUrl: String, proxyConfig: ProxyConfig): String? {
        val conn = openConnectionFollowingRedirects(indexUrl, proxyConfig)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code (${conn.responseMessage ?: "Error"}) from ${conn.url}")
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            val dirRegex = Regex("""href="([0-9]{8}_[0-9]{2}:[0-9]{2}/)"""")
            val latestDir = dirRegex.findAll(html).map { it.groupValues[1] }.sorted().lastOrNull() ?: return null
            return "${indexUrl.trimEnd('/')}/$latestDir" + "rootfs.tar.xz"
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnectionFollowingRedirects(
        urlString: String,
        proxyConfig: ProxyConfig,
        maxHops: Int = 5,
    ): HttpURLConnection {
        var currentUrl = urlString
        for (hop in 0..maxHops) {
            val conn = openConnection(currentUrl, proxyConfig)
            val code = try {
                conn.connect()
                conn.responseCode
            } catch (t: Throwable) {
                runCatching { conn.disconnect() }
                throw t
            }
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("HTTP $code redirect missing Location header from $currentUrl")
                }
                val currentParsed = URL(currentUrl)
                val nextParsed = URL(currentParsed, location)
                val nextScheme = nextParsed.protocol.lowercase()
                if (nextScheme != "http" && nextScheme != "https") {
                    throw SecurityException("Blocked redirect to unsupported scheme: $nextScheme")
                }
                if (currentParsed.protocol.equals("https", ignoreCase = true) && nextScheme == "http") {
                    throw SecurityException("Blocked HTTPS to HTTP redirect downgrade: $nextParsed")
                }
                currentUrl = nextParsed.toString()
                continue
            }
            return conn
        }
        throw IllegalStateException("Too many HTTP redirects (> $maxHops) from $urlString")
    }

    private fun openConnection(urlString: String, proxyConfig: ProxyConfig): HttpURLConnection {
        val url = URL(urlString)
        val proxy = resolveJavaProxy(proxyConfig, url)
        val conn = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "AgyCLIBox/${BuildConfig.VERSION_NAME} (Linux; arm64)")
        return conn
    }

    private fun resolveJavaProxy(proxyConfig: ProxyConfig, targetUrl: URL? = null): Proxy? {
        if (!proxyConfig.enabled) return null
        val targetHost = targetUrl?.host?.lowercase().orEmpty()
        if (targetHost.isNotEmpty() && isHostBypassedByNoProxy(targetHost, proxyConfig.noProxy)) {
            return null
        }
        val isHttpOnly = targetUrl?.protocol.equals("http", ignoreCase = true)
        val raw = if (isHttpOnly) {
            proxyConfig.httpProxy.trim()
                .ifEmpty { proxyConfig.httpsProxy.trim() }
                .ifEmpty { proxyConfig.socksProxy.trim() }
        } else {
            proxyConfig.httpsProxy.trim()
                .ifEmpty { proxyConfig.httpProxy.trim() }
                .ifEmpty { proxyConfig.socksProxy.trim() }
        }
        if (raw.isEmpty()) return null
        return runCatching {
            val uri = URI(if (raw.contains("://")) raw else "http://$raw")
            val host = uri.host ?: return null
            val scheme = uri.scheme?.lowercase() ?: "http"
            val isSocks = scheme.startsWith("socks")
            val defaultPort = 7890
            val port = if (uri.port > 0) uri.port else defaultPort
            val type = if (isSocks) Proxy.Type.SOCKS else Proxy.Type.HTTP
            Proxy(type, InetSocketAddress(host, port))
        }.getOrNull()
    }

    private fun isHostBypassedByNoProxy(host: String, noProxy: String): Boolean {
        if (noProxy.isBlank()) return false
        return noProxy.split(',')
            .map { it.trim().lowercase().removePrefix("*.").removePrefix(".") }
            .filter { it.isNotEmpty() }
            .any { rule ->
                rule == "*" || host == rule || host.endsWith(".$rule")
            }
    }

    private suspend fun syncKeepAliveService(activeContainer: ContainerConfig) {
        val settings = settingsRepository.getSnapshot()
        if (!settings.keepAliveEnabled) return
        val statuses = containerRepository.statuses.value.values
        val runningCount = statuses.count { it.state == ContainerState.RUNNING }.coerceAtLeast(1)
        val sessionCount = statuses.sumOf { it.activeSessionCount }.coerceAtLeast(1)
        ContainerKeepAliveService.startOrUpdate(
            context = context,
            activeContainerName = activeContainer.name,
            activeContainers = runningCount,
            activeSessions = sessionCount,
            wakeLock = settings.wakeLockEnabled,
            wifiLock = settings.wifiLockEnabled,
        )
    }

    private fun extractAgyBinaryFromTarGz(tarGzFile: File, destFile: File) {
        destFile.parentFile?.mkdirs()
        val tempFallback = File(destFile.parentFile, "${destFile.name}.largest.tmp")
        var matchedPreferred = false
        var largestSize = -1L

        try {
            GzipCompressorInputStream(BufferedInputStream(FileInputStream(tarGzFile))).use { gz ->
                TarArchiveInputStream(gz).use { tar ->
                    val buffer = ByteArray(64 * 1024)
                    var entry = tar.nextEntry
                    while (entry != null) {
                        if (entry.isFile && entry.size > 0L) {
                            val baseName = File(entry.name).name.lowercase()
                            val isPreferred = baseName == "antigravity" || baseName == "agy"
                            if (isPreferred) {
                                FileOutputStream(destFile).use { out ->
                                    while (true) {
                                        val r = tar.read(buffer)
                                        if (r <= 0) break
                                        out.write(buffer, 0, r)
                                    }
                                }
                                matchedPreferred = true
                                break
                            } else if (!matchedPreferred && entry.size > largestSize) {
                                largestSize = entry.size
                                FileOutputStream(tempFallback).use { out ->
                                    while (true) {
                                        val r = tar.read(buffer)
                                        if (r <= 0) break
                                        out.write(buffer, 0, r)
                                    }
                                }
                            }
                        }
                        entry = tar.nextEntry
                    }
                }
            }

            if (!matchedPreferred) {
                if (!tempFallback.exists() || tempFallback.length() == 0L) {
                    throw IllegalStateException("No agy binary found inside ${tarGzFile.name}")
                }
                if (destFile.exists()) destFile.delete()
                if (!tempFallback.renameTo(destFile)) {
                    tempFallback.copyTo(destFile, overwrite = true)
                }
            }
        } finally {
            tempFallback.delete()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                digest.update(buf, 0, r)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MIN_VALID_ROOTFS_BYTES = 1024L * 1024L
        const val AGY_GITHUB_LATEST_ARM64_URL =
            "https://github.com/google-antigravity/antigravity-cli/releases/latest/download/agy_cli_linux_arm64.tar.gz"
    }
}
