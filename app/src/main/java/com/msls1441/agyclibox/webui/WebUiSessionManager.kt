package com.msls1441.agyclibox.webui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.engine.ProotCommandBuilder
import com.msls1441.agyclibox.terminal.TerminalSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Manages PRoot `agy --hub` WebUI server processes per container, including dynamic loopback
 * port allocation, live startup log parsing, error diagnostics, OAuth URL bridge polling,
 * and clean shutdown on container stop/delete or app exit.
 */
class WebUiSessionManager(
    private val context: Context,
    private val containerRepository: ContainerRepository,
    private val settingsRepository: SettingsRepository,
    private val containerManager: ContainerManager,
    private val onRequestOpenUrl: ((String) -> Unit)? = null,
) {

    private class ManagedWebUiProcess(
        val containerId: String,
        val port: Int,
        val process: Process,
        val revision: Long,
        val intentionallyStopped: AtomicBoolean = AtomicBoolean(false),
        var readerJob: Job? = null,
        var timeoutJob: Job? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _uiState = MutableStateFlow(WebUiUiState())
    val uiState: StateFlow<WebUiUiState> = _uiState.asStateFlow()

    private val managedProcesses = ConcurrentHashMap<String, ManagedWebUiProcess>()
    private val startJobs = ConcurrentHashMap<String, Job>()
    private val processRegistrationLock = Any()
    private val revisionCounter = AtomicLong(0L)
    private val recentAutoOpenedUrls = ConcurrentHashMap<String, Long>()
    private var explicitSelectedContainerId: String? = null

    init {
        scope.launch {
            containerRepository.activeContainer.collectLatest { active ->
                val targetId = explicitSelectedContainerId ?: active?.id
                syncSelectedContainerMetadata(targetId)
            }
        }
        scope.launch {
            containerRepository.containers.collectLatest { allContainers ->
                val targetId = explicitSelectedContainerId
                    ?.takeIf { id -> allContainers.any { it.id == id } }
                    ?: containerRepository.getActiveContainerSnapshot()?.id
                    ?: allContainers.firstOrNull()?.id
                if (explicitSelectedContainerId != null && allContainers.none { it.id == explicitSelectedContainerId }) {
                    explicitSelectedContainerId = null
                }
                syncSelectedContainerMetadata(targetId)
            }
        }
        startUrlBridgePoller()
    }

    private suspend fun syncSelectedContainerMetadata(targetContainerId: String?) {
        val container = targetContainerId?.let { containerRepository.getContainer(it) }
            ?: containerRepository.getActiveContainerSnapshot()
        if (container == null) {
            _uiState.update {
                it.copy(
                    activeContainerId = null,
                    activeContainerName = "",
                    isContainerInstalled = false,
                    isAgyInstalled = false,
                )
            }
            return
        }
        val (installed, agyInstalled) = withContext(Dispatchers.IO) {
            val rootfsOk = ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
            val agyOk = rootfsOk && ContainerPaths.isAgyInstalled(context.filesDir, container.id)
            rootfsOk to agyOk
        }
        // Guard against an older IO check overwriting a newer explicit container switch.
        val currentExplicit = explicitSelectedContainerId
        if (currentExplicit != null && currentExplicit != container.id) {
            return
        }
        _uiState.update { state ->
            val updatedSessions = state.sessions.toMutableMap()
            val existing = updatedSessions[container.id]
            if (existing != null && existing.containerName != container.name) {
                updatedSessions[container.id] = existing.copy(containerName = container.name)
            }
            state.copy(
                activeContainerId = container.id,
                activeContainerName = container.name,
                isContainerInstalled = installed,
                isAgyInstalled = agyInstalled,
                sessions = updatedSessions,
            )
        }
    }

    /**
     * Ensures the active/default container's `agy --hub` WebUI is started when the user enters
     * the GUI tab. No-ops if it is already starting or running.
     */
    suspend fun ensureStartedForActiveContainer() {
        val targetId = explicitSelectedContainerId
            ?: containerRepository.getActiveContainerSnapshot()?.id
            ?: containerRepository.ensureDefaultContainer().id
        val existing = _uiState.value.sessions[targetId]
        val existingProc = managedProcesses[targetId]
        val activeStart = startJobs[targetId]
        if (existing != null &&
            (existing.userStopped ||
                activeStart?.isActive == true ||
                ((existing.phase == WebUiPhase.RUNNING || existing.phase == WebUiPhase.STARTING) &&
                    existingProc?.process?.isAlive == true))
        ) {
            syncSelectedContainerMetadata(targetId)
            return
        }
        startForContainer(targetId, forceRestart = false)
    }

    suspend fun selectAndStartContainer(containerId: String) {
        explicitSelectedContainerId = containerId
        containerRepository.setActiveContainer(containerId)
        syncSelectedContainerMetadata(containerId)
        val existing = _uiState.value.sessions[containerId]
        val existingProc = managedProcesses[containerId]
        val activeStart = startJobs[containerId]
        if (activeStart?.isActive == true ||
            (existing != null &&
                (existing.phase == WebUiPhase.RUNNING || existing.phase == WebUiPhase.STARTING) &&
                existingProc?.process?.isAlive == true)
        ) {
            return
        }
        startForContainer(containerId, forceRestart = false)
    }

    suspend fun switchToContainerTab(containerId: String) {
        explicitSelectedContainerId = containerId
        containerRepository.setActiveContainer(containerId)
        syncSelectedContainerMetadata(containerId)
    }

    suspend fun restartActiveContainer() {
        val targetId = _uiState.value.activeContainerId
            ?: containerRepository.getActiveContainerSnapshot()?.id
            ?: containerRepository.ensureDefaultContainer().id
        startForContainer(targetId, forceRestart = true)
    }

    suspend fun startForContainer(
        containerId: String,
        forceRestart: Boolean = false,
    ) {
        val container = containerRepository.getContainer(containerId)
            ?: containerRepository.ensureDefaultContainer()
        explicitSelectedContainerId = container.id

        if (!forceRestart) {
            val currentProc = managedProcesses[container.id]
            val currentState = _uiState.value.sessions[container.id]
            val activeStart = startJobs[container.id]
            if ((activeStart != null && !activeStart.isCompleted) ||
                (currentProc?.process?.isAlive == true &&
                    (currentState?.phase == WebUiPhase.STARTING || currentState?.phase == WebUiPhase.RUNNING))
            ) {
                syncSelectedContainerMetadata(container.id)
                return
            }
        }

        val targetRevision = revisionCounter.incrementAndGet()
        if (forceRestart) {
            // Transition out of RUNNING synchronously BEFORE launching the detached restart job
            // so WebUiTabScreen unmounts the old WebView immediately and never re-attaches a
            // destroyed WebView while the previous PRoot process is shutting down.
            updateContainerSession(container.id) {
                WebUiContainerSessionState(
                    containerId = container.id,
                    containerName = container.name,
                    phase = WebUiPhase.STARTING,
                    statusMessage = "正在重启 Antigravity WebUI 服务...",
                    errorKind = WebUiErrorKind.NONE,
                    errorDetail = null,
                    recentLogs = emptyList(),
                    startedAtEpochMs = System.currentTimeMillis(),
                    revision = targetRevision,
                )
            }
        }

        // Launch detached on sessionManager.scope so Composable LaunchedEffect key changes
        // (e.g. activeContainerId null->id, containers.size update, or switching tabs) NEVER
        // cancel an in-flight PRoot `agy --hub` startup or restart.
        var previousJobToJoin: Job? = null
        lateinit var job: Job
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                previousJobToJoin?.let { prev ->
                    runCatching { prev.join() }
                }
                startForContainerBody(container, targetRevision)
            } finally {
                startJobs.remove(container.id, job)
            }
        }
        if (forceRestart) {
            previousJobToJoin = startJobs.put(container.id, job)
            previousJobToJoin?.cancel()
            job.start()
        } else {
            while (true) {
                val prev = startJobs.putIfAbsent(container.id, job)
                if (prev == null) {
                    job.start()
                    return
                }
                if (!prev.isCompleted) {
                    job.cancel()
                    syncSelectedContainerMetadata(container.id)
                    return
                }
                if (startJobs.replace(container.id, prev, job)) {
                    job.start()
                    return
                }
            }
        }
    }

    private suspend fun startForContainerBody(
        container: com.msls1441.agyclibox.model.ContainerConfig,
        revision: Long,
    ) {

        val (rootfsInstalled, agyInstalled) = withContext(Dispatchers.IO) {
            val rootfsOk = ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
            val agyOk = rootfsOk && ContainerPaths.isAgyInstalled(context.filesDir, container.id)
            rootfsOk to agyOk
        }

        if (!rootfsInstalled) {
            updateContainerSession(container.id) {
                WebUiContainerSessionState(
                    containerId = container.id,
                    containerName = container.name,
                    phase = WebUiPhase.ERROR,
                    statusMessage = "容器尚未安装",
                    errorKind = WebUiErrorKind.ROOTFS_NOT_INSTALLED,
                    errorDetail = "当前容器「${container.name}」尚未安装 Ubuntu 24.04 rootfs，请先前往容器页完成初始化。",
                    revision = revision,
                )
            }
            syncSelectedContainerMetadata(container.id)
            return
        }

        if (!agyInstalled) {
            updateContainerSession(container.id) {
                WebUiContainerSessionState(
                    containerId = container.id,
                    containerName = container.name,
                    phase = WebUiPhase.ERROR,
                    statusMessage = "未安装 Antigravity CLI",
                    errorKind = WebUiErrorKind.AGY_NOT_INSTALLED,
                    errorDetail = "容器「${container.name}」尚未安装 agy CLI，请前往容器页补装 Antigravity。",
                    revision = revision,
                )
            }
            syncSelectedContainerMetadata(container.id)
            return
        }

        // Stop any stale process handle before launching a new one (do not cancel our own start job!)
        stopContainerWebUiInternal(container.id, updateToIdle = false, cancelStartJob = false)

        updateContainerSession(container.id) {
            WebUiContainerSessionState(
                containerId = container.id,
                containerName = container.name,
                phase = WebUiPhase.STARTING,
                statusMessage = "正在启动 Antigravity WebUI 服务...",
                errorKind = WebUiErrorKind.NONE,
                errorDetail = null,
                recentLogs = emptyList(),
                startedAtEpochMs = System.currentTimeMillis(),
                revision = revision,
            )
        }
        syncSelectedContainerMetadata(container.id)

        val settingsSnapshot = settingsRepository.getSnapshot()
        val effectiveProxy = if (settingsSnapshot.proxyConfig.enabled) {
            settingsSnapshot.proxyConfig.copy(
                noProxy = WebUiProtocolHelpers.ensureLoopbackNoProxy(settingsSnapshot.proxyConfig.noProxy),
            )
        } else {
            settingsSnapshot.proxyConfig
        }

        var startedProcess: Process? = null
        val launchOutcome: Result<Pair<Int, Process>> = try {
            withContext(Dispatchers.IO) {
                val paths = containerManager.prepareContainerEnvironmentSuspend(
                    container = container,
                    proxyConfig = effectiveProxy,
                )
                val extraMounts = listOfNotNull(
                    ProotCommandBuilder.buildCrossContainerSharedMount(
                        filesDir = context.filesDir,
                        shareConfig = settingsSnapshot.crossContainerShare,
                        ensureHostDir = true,
                    ),
                )
                val port = allocateFreeLocalPort()
                val launchSpec = ProotCommandBuilder.buildShellLaunch(
                    container = container,
                    paths = paths,
                    proxyConfig = effectiveProxy,
                    guestCommand = WebUiProtocolHelpers.buildHubShellCommand(port),
                    guestWorkingDir = "/root",
                    extraEnv = mapOf(
                        "NO_PROXY" to WebUiProtocolHelpers.ensureLoopbackNoProxy(effectiveProxy.noProxy),
                        "no_proxy" to WebUiProtocolHelpers.ensureLoopbackNoProxy(effectiveProxy.noProxy),
                    ),
                    extraMounts = extraMounts,
                )
                val pb = ProcessBuilder(launchSpec.command).apply {
                    redirectErrorStream(true)
                    directory(ContainerPaths.containerDir(context.filesDir, container.id).apply { mkdirs() })
                    environment().clear()
                    environment().putAll(launchSpec.environment)
                }
                val proc = pb.start()
                startedProcess = proc
                if (!isActive) {
                    throw CancellationException("WebUI start cancelled immediately after spawn")
                }
                Result.success(port to proc)
            }
        } catch (ce: CancellationException) {
            startedProcess?.let { proc ->
                withContext(NonCancellable + Dispatchers.IO) {
                    destroyProcessGracefully(proc)
                }
            }
            throw ce
        } catch (t: Throwable) {
            startedProcess?.let { proc ->
                withContext(NonCancellable + Dispatchers.IO) {
                    destroyProcessGracefully(proc)
                }
            }
            Result.failure(t)
        }

        val (port, process) = launchOutcome.getOrElse { err ->
            updateContainerSession(container.id) { current ->
                if (current.revision != revision) current
                else current.copy(
                    phase = WebUiPhase.ERROR,
                    statusMessage = "启动失败",
                    errorKind = WebUiErrorKind.LAUNCH_FAILED,
                    errorDetail = err.message ?: "无法启动 PRoot WebUI 进程",
                )
            }
            return
        }

        // Atomically verify revision and register process so a racing stop/restart can never
        // orphan or be overwritten by a stale process handle.
        val managed = ManagedWebUiProcess(
            containerId = container.id,
            port = port,
            process = process,
            revision = revision,
        )
        val registered = synchronized(processRegistrationLock) {
            if (_uiState.value.sessions[container.id]?.revision != revision) {
                false
            } else {
                managedProcesses[container.id] = managed
                true
            }
        }
        if (!registered) {
            withContext(NonCancellable + Dispatchers.IO) { destroyProcessGracefully(process) }
            return
        }
        containerManager.notifyWebUiSessionStateChanged(container.id, isRunning = true)

        updateContainerSession(container.id) { current ->
            if (current.revision != revision) current
            else current.copy(
                port = port,
                statusMessage = "正在初始化本地服务 (端口 $port)...",
            )
        }

        managed.timeoutJob = scope.launch {
            delay(STARTUP_TIMEOUT_MS)
            val current = _uiState.value.sessions[container.id]
            if (current?.revision == revision && current.phase == WebUiPhase.STARTING) {
                managed.intentionallyStopped.set(true)
                withContext(Dispatchers.IO) { destroyProcessGracefully(process) }
                managedProcesses.remove(container.id, managed)
                containerManager.notifyWebUiSessionStateChanged(container.id, isRunning = false)
                updateContainerSession(container.id) { state ->
                    if (state.revision != revision) state
                    else state.copy(
                        phase = WebUiPhase.ERROR,
                        statusMessage = "WebUI 启动超时",
                        errorKind = WebUiErrorKind.START_TIMEOUT,
                        errorDetail = "等待 agy --hub 返回本地地址超过 ${STARTUP_TIMEOUT_MS / 1000} 秒，请检查网络代理或重试。",
                    )
                }
            }
        }

        managed.readerJob = scope.launch(Dispatchers.IO) {
            val collectedLogs = ArrayList<String>()
            try {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    while (isActive) {
                        val rawLine = reader.readLine() ?: break
                        val cleanLine = WebUiProtocolHelpers.stripAnsi(rawLine).trimEnd()
                        val safeLogLine = TOKEN_REDACT_REGEX.replace(cleanLine, "#t=<redacted>")
                        if (safeLogLine.isNotBlank()) {
                            collectedLogs.add(safeLogLine)
                            if (collectedLogs.size > MAX_LOG_LINES) {
                                collectedLogs.removeAt(0)
                            }
                        }
                        val discoveredUrl = WebUiProtocolHelpers.extractHubUrl(rawLine)
                        if (discoveredUrl != null) {
                            val resolvedPort = WebUiProtocolHelpers.extractPortFromUrl(discoveredUrl) ?: port
                            managed.timeoutJob?.cancel()
                            val logSnapshot = collectedLogs.toList()
                            updateContainerSession(container.id) { state ->
                                if (state.revision != revision) state
                                else state.copy(
                                    phase = WebUiPhase.RUNNING,
                                    hubUrl = discoveredUrl,
                                    port = resolvedPort,
                                    statusMessage = "WebUI 服务运行中",
                                    errorKind = WebUiErrorKind.NONE,
                                    errorDetail = null,
                                    recentLogs = logSnapshot,
                                )
                            }
                        } else if (cleanLine.isNotBlank()) {
                            // Only emit live log state updates while STARTING; once RUNNING, keep
                            // logs buffered locally so background HTTP/WS output never causes
                            // continuous Compose recompositions or WebView flicker.
                            val currentPhase = _uiState.value.sessions[container.id]?.phase
                            if (currentPhase == WebUiPhase.STARTING) {
                                val logSnapshot = collectedLogs.toList()
                                val progressHint = when {
                                    cleanLine.contains("Antigravity server is running", ignoreCase = true) ->
                                        "Antigravity 服务已就绪，正在获取 WebUI 访问令牌..."
                                    cleanLine.contains("Starting", ignoreCase = true) ->
                                        "正在启动本地 Antigravity 服务..."
                                    else -> null
                                }
                                updateContainerSession(container.id) { state ->
                                    if (state.revision != revision || state.phase != WebUiPhase.STARTING) state
                                    else state.copy(
                                        statusMessage = progressHint ?: state.statusMessage,
                                        recentLogs = logSnapshot,
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                return@launch
            } catch (t: Throwable) {
                if (!managed.intentionallyStopped.get()) {
                    collectedLogs.add("[reader] ${t.message ?: t.javaClass.simpleName}")
                }
            } finally {
                managed.timeoutJob?.cancel()
                val exitCode = runCatching {
                    if (!process.waitFor(2, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                        process.waitFor(1, TimeUnit.SECONDS)
                    }
                    process.exitValue()
                }.getOrDefault(-1)

                val removed = managedProcesses.remove(container.id, managed)
                if (removed) {
                    scope.launch {
                        containerManager.notifyWebUiSessionStateChanged(container.id, isRunning = false)
                    }
                }

                if (!managed.intentionallyStopped.get()) {
                    val logsSnapshot = collectedLogs.toList()
                    val (errorKind, errorDetail) = when {
                        WebUiProtocolHelpers.detectHubUnsupportedError(logsSnapshot) ->
                            WebUiErrorKind.HUB_UNSUPPORTED to
                                "当前容器内的 agy 版本暂不支持 --hub WebUI（需 v1.6.0 及以上），请前往终端运行 agy update 升级。"
                        WebUiProtocolHelpers.detectAgyNotFoundError(logsSnapshot) ->
                            WebUiErrorKind.AGY_NOT_INSTALLED to
                                "未找到 agy 可执行文件，请前往容器页安装或修复 Antigravity CLI。"
                        else ->
                            WebUiErrorKind.PROCESS_EXITED to
                                "WebUI 服务已退出（退出码 $exitCode），可展开下方日志排查或点击重启。"
                    }
                    updateContainerSession(container.id) { state ->
                        if (state.revision != revision) state
                        else state.copy(
                            phase = WebUiPhase.ERROR,
                            statusMessage = "WebUI 服务已停止",
                            errorKind = errorKind,
                            errorDetail = errorDetail,
                            recentLogs = logsSnapshot,
                        )
                    }
                }
            }
        }
    }

    suspend fun stopContainerWebUi(containerId: String) {
        stopContainerWebUiInternal(containerId, updateToIdle = true, asyncProcessCleanup = true)
        // If user closed the currently displayed tab and another container's WebUI tab remains
        // open (preferring RUNNING/STARTING first, then ERROR), switch focus so top tab strip and
        // main pane always stay consistent.
        if (_uiState.value.activeContainerId == containerId) {
            val remaining = _uiState.value.sessions.values.filter {
                it.containerId != containerId && !(it.phase == WebUiPhase.IDLE && it.userStopped)
            }
            val fallback = remaining.firstOrNull {
                it.phase == WebUiPhase.RUNNING || it.phase == WebUiPhase.STARTING
            } ?: remaining.firstOrNull()
            if (fallback != null) {
                explicitSelectedContainerId = fallback.containerId
                syncSelectedContainerMetadata(fallback.containerId)
            }
        }
    }

    private suspend fun stopContainerWebUiInternal(
        containerId: String,
        updateToIdle: Boolean,
        asyncProcessCleanup: Boolean = false,
        cancelStartJob: Boolean = true,
    ) {
        if (cancelStartJob) {
            startJobs.remove(containerId)?.cancel()
        }
        val managed = synchronized(processRegistrationLock) {
            // Update UI revision atomically with map removal so any in-flight start job fails registration.
            if (updateToIdle) {
                val stopRevision = revisionCounter.incrementAndGet()
                val containerName = _uiState.value.sessions[containerId]?.containerName.orEmpty()
                updateContainerSession(containerId) { current ->
                    current.copy(
                        containerName = containerName.ifEmpty { current.containerName },
                        phase = WebUiPhase.IDLE,
                        hubUrl = null,
                        port = null,
                        statusMessage = "WebUI 已停止",
                        errorKind = WebUiErrorKind.NONE,
                        errorDetail = null,
                        revision = stopRevision,
                        userStopped = true,
                    )
                }
            }
            managedProcesses.remove(containerId)
        }
        if (managed != null) {
            managed.intentionallyStopped.set(true)
            managed.timeoutJob?.cancel()
            managed.readerJob?.cancel()
            if (asyncProcessCleanup) {
                scope.launch(Dispatchers.IO) {
                    destroyProcessGracefully(managed.process)
                }
            } else {
                withContext(NonCancellable + Dispatchers.IO) {
                    destroyProcessGracefully(managed.process)
                }
            }
            containerManager.notifyWebUiSessionStateChanged(containerId, isRunning = false)
        }
    }

    fun openUrlInExternalBrowser(url: String) {
        val interceptor = onRequestOpenUrl
        if (interceptor != null) {
            interceptor.invoke(url)
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "未找到可用浏览器打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    fun shutdownAll() {
        startJobs.values.forEach { it.cancel() }
        startJobs.clear()
        val snapshot = managedProcesses.values.toList()
        managedProcesses.clear()
        snapshot.forEach { managed ->
            managed.intentionallyStopped.set(true)
            managed.timeoutJob?.cancel()
            managed.readerJob?.cancel()
            runCatching { managed.process.destroyForcibly() }
        }
        scope.cancel()
    }

    private fun startUrlBridgePoller() {
        scope.launch {
            while (isActive) {
                if (managedProcesses.isEmpty()) {
                    delay(800L)
                    continue
                }
                delay(350L)
                val containerIds = managedProcesses.keys.toList()
                val requestedUrls = withContext(Dispatchers.IO) {
                    val found = mutableListOf<String>()
                    for (cid in containerIds) {
                        val ipcDir = ContainerPaths.agycliIpcDir(context.filesDir, cid)
                        TerminalSessionManager.drainUrlRequests(ipcDir).forEach { found.add(it) }
                    }
                    found.distinct()
                }
                if (requestedUrls.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    recentAutoOpenedUrls.entries.removeIf { now - it.value > 10_000L }
                    for (url in requestedUrls) {
                        val last = recentAutoOpenedUrls[url]
                        if (last == null || now - last >= 10_000L) {
                            recentAutoOpenedUrls[url] = now
                            openUrlInExternalBrowser(url)
                        }
                    }
                }
            }
        }
    }

    private fun updateContainerSession(
        containerId: String,
        transform: (WebUiContainerSessionState) -> WebUiContainerSessionState,
    ) {
        _uiState.update { state ->
            val current = state.sessions[containerId] ?: WebUiContainerSessionState(
                containerId = containerId,
                containerName = if (state.activeContainerId == containerId) state.activeContainerName else "",
            )
            val updatedMap = state.sessions.toMutableMap()
            updatedMap[containerId] = transform(current)
            state.copy(sessions = updatedMap)
        }
    }

    private fun allocateFreeLocalPort(): Int {
        ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { socket ->
            socket.reuseAddress = true
            return socket.localPort
        }
    }

    private fun destroyProcessGracefully(process: Process) {
        runCatching { process.outputStream.close() }
        runCatching {
            process.destroy()
            if (!process.waitFor(400, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                process.waitFor(1, TimeUnit.SECONDS)
            }
        }
        runCatching { process.inputStream.close() }
        runCatching { process.errorStream.close() }
    }

    companion object {
        private const val STARTUP_TIMEOUT_MS = 60_000L
        private const val MAX_LOG_LINES = 60
        private val TOKEN_REDACT_REGEX = Regex("""#t=[A-Za-z0-9._~-]+""")
    }
}
