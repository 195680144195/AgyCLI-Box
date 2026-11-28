package com.msls1441.agyclibox.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.data.SettingsRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.engine.ProotCommandBuilder
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.TerminalAppearance
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Coordinates multi-tab PRoot Ubuntu PTY [TerminalSession] instances across containers,
 * handling quick/auto `agy` launches, container switches, cross-container tab switching,
 * exact OAuth URL IPC bridge polling, mount-change restarts, and clean process shutdown.
 */
class TerminalSessionManager(
    private val context: Context,
    private val containerRepository: ContainerRepository,
    private val settingsRepository: SettingsRepository,
    private val containerManager: ContainerManager,
) {

    private data class ManagedSession(
        val tabId: String,
        val containerId: String,
        val session: TerminalSession,
        var pendingCommand: String? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tabStore = TerminalTabStateStore()
    private val sessions = ConcurrentHashMap<String, ManagedSession>()
    private val tabCounter = AtomicInteger(0)

    val uiState: StateFlow<TerminalUiState> = tabStore.state

    private val _activeSession = MutableStateFlow<TerminalSession?>(null)
    val activeSession: StateFlow<TerminalSession?> = _activeSession.asStateFlow()

    private val _appearance = MutableStateFlow(TerminalAppearance())
    val appearance: StateFlow<TerminalAppearance> = _appearance.asStateFlow()

    private val _detectedUrls = MutableStateFlow<List<String>>(emptyList())
    val detectedUrls: StateFlow<List<String>> = _detectedUrls.asStateFlow()

    @Volatile
    private var attachedView: AgyTerminalView? = null

    private var lastObservedRepoContainerId: String? = null
    private var urlScanJob: Job? = null
    private val autoStartedContainers = ConcurrentHashMap.newKeySet<String>()
    private val userClosedOrStoppedContainers = ConcurrentHashMap.newKeySet<String>()
    private val recentAutoOpenedUrls = ConcurrentHashMap<String, Long>()

    init {
        scope.launch {
            settingsRepository.settings.collectLatest { settings ->
                _appearance.value = settings.terminalAppearance
            }
        }
        scope.launch {
            containerRepository.activeContainer.collectLatest { active ->
                val installed = active != null &&
                    ContainerPaths.isRootfsPopulated(context.filesDir, active.id)
                if (active?.id != lastObservedRepoContainerId) {
                    lastObservedRepoContainerId = active?.id
                    tabStore.setActiveContainer(active, installed)
                } else if (active != null) {
                    tabStore.updateContainerMetadata(active, installed)
                }
                syncActiveSessionPointer()
            }
        }
        startUrlBridgePoller()
    }

    fun attachTerminalView(view: AgyTerminalView?) {
        attachedView = view
        syncActiveSessionPointer()
    }

    fun shouldAutoStartContainer(containerId: String): Boolean {
        if (containerId in userClosedOrStoppedContainers) return false
        return autoStartedContainers.add(containerId)
    }

    fun isPendingAutoStart(containerId: String?): Boolean {
        if (containerId == null) return false
        val state = tabStore.state.value
        return state.isContainerInstalled &&
            state.tabsForContainer(containerId).isEmpty() &&
            containerId !in userClosedOrStoppedContainers
    }

    suspend fun ensureSessionForActiveContainer() {
        val active = containerRepository.getActiveContainerSnapshot()
            ?: containerRepository.ensureDefaultContainer()
        ensureSessionForContainer(active.id, launchAgy = false)
    }

    suspend fun ensureSessionForContainer(
        containerId: String,
        launchAgy: Boolean = false,
    ) {
        userClosedOrStoppedContainers.remove(containerId)
        val container = containerRepository.getContainer(containerId)
            ?: containerRepository.ensureDefaultContainer()
        val installed = ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
        if (!installed) {
            tabStore.setActiveContainer(container, isInstalled = false)
            return
        }

        val existingForContainer = tabStore.state.value.tabsForContainer(container.id)
        if (existingForContainer.isEmpty()) {
            openNewTab(
                containerOverride = container,
                initialCommand = if (launchAgy) TerminalKeySequences.QUICK_AGY_COMMAND else null,
            )
        } else {
            val targetId = tabStore.state.value.activeTabId
                ?.takeIf { id -> existingForContainer.any { it.tabId == id } }
                ?: existingForContainer.last().tabId
            switchTab(targetId)
            if (launchAgy) {
                launchAgyInActiveSession()
            }
        }
    }

    suspend fun openNewTab(
        containerOverride: ContainerConfig? = null,
        initialCommand: String? = null,
    ): String? {
        val container = containerOverride
            ?: tabStore.state.value.activeContainerId?.let { containerRepository.getContainer(it) }
            ?: containerRepository.getActiveContainerSnapshot()
            ?: containerRepository.ensureDefaultContainer()

        userClosedOrStoppedContainers.remove(container.id)
        autoStartedContainers.add(container.id)

        val installed = ContainerPaths.isRootfsPopulated(context.filesDir, container.id)
        if (!installed) {
            tabStore.setActiveContainer(container, isInstalled = false)
            tabStore.setStatusBanner("容器「${container.name}」尚未安装 rootfs，请先前往容器页完成初始化")
            return null
        }

        val paths = containerManager.prepareContainerEnvironment(container)
        val settingsSnapshot = settingsRepository.getSnapshot()
        val launchSpec = ProotCommandBuilder.buildShellLaunch(
            container = container,
            paths = paths,
            proxyConfig = settingsSnapshot.proxyConfig,
            guestCommand = listOf("/bin/bash", "--login"),
            guestWorkingDir = "/root",
        )

        val effectiveInitialCommand = when {
            initialCommand != null -> initialCommand
            settingsSnapshot.autoLaunchAgyOnTerminalStart &&
                ContainerPaths.isAgyInstalled(context.filesDir, container.id) ->
                TerminalKeySequences.QUICK_AGY_COMMAND
            else -> null
        }

        val tabId = "tab-${UUID.randomUUID().toString().take(8)}"
        val index = tabCounter.incrementAndGet()
        val scrollbackRows = settingsSnapshot.terminalAppearance.scrollbackLines
            .coerceIn(TerminalEmulator.TERMINAL_TRANSCRIPT_ROWS_MIN, 20000)

        val envArray = launchSpec.environment.entries
            .map { (k, v) -> "$k=$v" }
            .toTypedArray()

        val hostCwd = ContainerPaths.containerDir(context.filesDir, container.id)
            .apply { mkdirs() }
            .absolutePath

        val sessionClient = createSessionClient(tabId, container.id)
        val session = TerminalSession(
            launchSpec.command.first(),
            hostCwd,
            launchSpec.command.toTypedArray(),
            envArray,
            scrollbackRows,
            sessionClient,
        )

        val managed = ManagedSession(
            tabId = tabId,
            containerId = container.id,
            session = session,
            pendingCommand = effectiveInitialCommand,
        )
        sessions[tabId] = managed

        tabStore.addTab(
            TerminalTabDescriptor(
                tabId = tabId,
                containerId = container.id,
                containerName = container.name,
                title = "终端 $index",
                isRunning = true,
                mountsSignature = TerminalTabStateStore.computeConfigSignature(container),
                createdAtEpochMs = System.currentTimeMillis(),
            ),
            select = true,
        )
        tabStore.setStatusBanner(null)
        syncActiveSessionPointer()
        notifyContainerSessionCount(container.id)
        return tabId
    }

    fun switchTab(tabId: String) {
        val target = tabStore.state.value.tabs.firstOrNull { it.tabId == tabId } ?: return
        val installed = ContainerPaths.isRootfsPopulated(context.filesDir, target.containerId)
        tabStore.selectTab(tabId, isContainerInstalled = installed)
        syncActiveSessionPointer()
        scheduleUrlScan()
    }

    fun closeTab(tabId: String) {
        val removed = sessions.remove(tabId)
        safelyFinishSession(removed?.session)
        tabStore.closeTab(tabId)
        if (removed != null && tabStore.state.value.tabsForContainer(removed.containerId).isEmpty()) {
            userClosedOrStoppedContainers.add(removed.containerId)
        }
        syncActiveSessionPointer()
        if (removed != null) {
            scope.launch {
                notifyContainerSessionCount(removed.containerId)
            }
        }
    }

    suspend fun stopContainerSessions(containerId: String) {
        val toClose = sessions.values.filter { it.containerId == containerId }.map { it.tabId }
        toClose.forEach { tabId ->
            safelyFinishSession(sessions.remove(tabId)?.session)
        }
        tabStore.removeContainerTabs(containerId)
        userClosedOrStoppedContainers.add(containerId)
        autoStartedContainers.add(containerId)
        syncActiveSessionPointer()
        containerManager.notifySessionCountChanged(containerId, 0)
    }

    suspend fun restartContainerSessions(containerId: String) {
        val toClose = sessions.values.filter { it.containerId == containerId }.map { it.tabId }
        toClose.forEach { tabId ->
            safelyFinishSession(sessions.remove(tabId)?.session)
        }
        tabStore.removeContainerTabs(containerId)
        val container = containerRepository.getContainer(containerId)
        if (container != null && ContainerPaths.isRootfsPopulated(context.filesDir, containerId)) {
            openNewTab(container)
        } else {
            syncActiveSessionPointer()
            notifyContainerSessionCount(containerId)
        }
    }

    suspend fun restartActiveTab() {
        val currentTab = tabStore.state.value.activeTab
        val targetContainer = currentTab?.containerId?.let { containerRepository.getContainer(it) }
            ?: containerRepository.getActiveContainerSnapshot()
        if (currentTab != null) {
            closeTab(currentTab.tabId)
        }
        if (targetContainer != null) {
            openNewTab(targetContainer)
        }
    }

    fun launchAgyInActiveSession() {
        val active = _activeSession.value
        if (active != null && active.isRunning()) {
            active.write(TerminalKeySequences.QUICK_AGY_COMMAND)
            attachedView?.scrollToBottom()
        } else {
            scope.launch {
                openNewTab(initialCommand = TerminalKeySequences.QUICK_AGY_COMMAND)
            }
        }
    }

    fun sendExtraKey(keyId: ExtraKeyId) {
        when (keyId) {
            ExtraKeyId.CTRL -> {
                tabStore.toggleCtrl()
                syncModifiersToView()
                return
            }
            ExtraKeyId.ALT -> {
                tabStore.toggleAlt()
                syncModifiersToView()
                return
            }
            ExtraKeyId.SCROLL_LOCK -> {
                toggleTouchScrollMode()
                return
            }
            ExtraKeyId.INPUT_MODE -> {
                toggleInputMode()
                return
            }
            ExtraKeyId.EXPAND -> {
                toggleExtraKeysExpanded()
                return
            }
            ExtraKeyId.PGUP -> {
                attachedView?.scrollByPages(-1)
                return
            }
            ExtraKeyId.PGDN -> {
                attachedView?.scrollByPages(1)
                return
            }
            ExtraKeyId.PASTE -> {
                attachedView?.pasteFromClipboard()
                return
            }
            ExtraKeyId.AGY_QUICK -> {
                launchAgyInActiveSession()
                return
            }
            ExtraKeyId.URLS -> {
                refreshDetectedUrlsFromActiveView()
                return
            }
            else -> Unit
        }

        val state = tabStore.state.value
        val sequence = TerminalKeySequences.resolveSequence(
            keyId = keyId,
            ctrlActive = state.ctrlSticky,
            altActive = state.altSticky,
        ) ?: return

        _activeSession.value?.let { session ->
            if (session.isRunning()) {
                session.write(sequence)
            }
        }
        if (state.ctrlSticky || state.altSticky) {
            tabStore.consumeModifiers()
            syncModifiersToView()
        }
    }

    fun sendText(text: String) {
        val session = _activeSession.value ?: return
        if (!session.isRunning()) return
        session.write(text)
    }

    fun consumeStickyModifiersFromView() {
        tabStore.consumeModifiers()
    }

    fun toggleTouchScrollMode() {
        val next = tabStore.toggleTouchScrollMode()
        attachedView?.touchScrollMode = next
    }

    fun toggleInputMode() {
        val next = tabStore.toggleInputMode()
        attachedView?.inputMode = next
    }

    fun toggleExtraKeysExpanded() {
        tabStore.toggleExtraKeysExpanded()
    }

    fun updateFontSizeSp(fontSizeSp: Int) {
        val current = _appearance.value
        val clamped = fontSizeSp.coerceIn(current.minFontSizeSp, current.maxFontSizeSp)
        if (clamped == current.fontSizeSp) return
        val updated = current.copy(fontSizeSp = clamped)
        _appearance.value = updated
        scope.launch {
            settingsRepository.setTerminalAppearance(updated)
        }
    }

    fun refreshDetectedUrlsFromActiveView(): List<String> {
        val activeContainerId = tabStore.state.value.activeContainerId
        val bridgeLogUrls = if (activeContainerId != null) {
            readUrlLogFromContainer(activeContainerId)
        } else {
            emptyList()
        }
        val screenUrls = attachedView?.extractRecentUrls().orEmpty()
        val merged = mergePrioritizedUrls(bridgeLogUrls, screenUrls)
        if (merged != _detectedUrls.value) {
            _detectedUrls.value = merged
        }
        return merged
    }

    fun openUrlInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "未找到可用浏览器打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("AgyCLI Terminal", text))
        Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
    }

    fun shutdownAll() {
        urlScanJob?.cancel()
        sessions.values.forEach { managed ->
            safelyFinishSession(managed.session)
        }
        sessions.clear()
        _activeSession.value = null
        scope.cancel()
    }

    private fun safelyFinishSession(session: TerminalSession?) {
        if (session != null && shouldKillSession(session.pid, session.emulator != null)) {
            runCatching { session.finishIfRunning() }
        }
    }

    private fun startUrlBridgePoller() {
        scope.launch {
            while (isActive) {
                if (sessions.isEmpty()) {
                    delay(600L)
                    continue
                }
                delay(300L)
                val containerIds = buildList {
                    tabStore.state.value.activeContainerId?.let { add(it) }
                    sessions.values.forEach { add(it.containerId) }
                }.distinct()

                val requestedUrls = withContext(Dispatchers.IO) {
                    val found = mutableListOf<String>()
                    for (cid in containerIds) {
                        val reqFile = ContainerPaths.agycliUrlRequestFile(context.filesDir, cid)
                        if (reqFile.exists() && reqFile.length() > 0L) {
                            val raw = runCatching { reqFile.readText() }.getOrNull().orEmpty()
                            runCatching { reqFile.delete() }
                            parseRawBridgeUrls(raw).forEach { found.add(it) }
                        }
                    }
                    found.distinct()
                }

                if (requestedUrls.isNotEmpty()) {
                    _detectedUrls.value = mergePrioritizedUrls(requestedUrls, _detectedUrls.value)
                    val now = System.currentTimeMillis()
                    recentAutoOpenedUrls.entries.removeIf { now - it.value > 10_000L }
                    for (url in requestedUrls) {
                        val last = recentAutoOpenedUrls[url]
                        if (last == null || now - last >= 10_000L) {
                            recentAutoOpenedUrls[url] = now
                            openUrlInBrowser(url)
                        }
                    }
                }
            }
        }
    }

    private fun readUrlLogFromContainer(containerId: String): List<String> {
        val logFile = ContainerPaths.agycliUrlLogFile(context.filesDir, containerId)
        if (!logFile.exists() || logFile.length() == 0L) return emptyList()
        val raw = runCatching { logFile.readText() }.getOrNull().orEmpty()
        return parseRawBridgeUrls(raw).asReversed()
    }

    private fun parseRawBridgeUrls(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.startsWith("https://", ignoreCase = true) ||
                    line.startsWith("http://", ignoreCase = true)
            }
            .distinct()
            .toList()
    }

    private fun mergePrioritizedUrls(
        primary: List<String>,
        secondary: List<String>,
        maxResults: Int = 20,
    ): List<String> {
        val seen = LinkedHashSet<String>()
        primary.forEach { if (it.isNotBlank()) seen.add(it) }
        secondary.forEach { if (it.isNotBlank()) seen.add(it) }
        val oauth = seen.filter { TerminalUrlDetector.isOAuthUrl(it) }
        val other = seen.filterNot { TerminalUrlDetector.isOAuthUrl(it) }
        return (oauth + other).take(maxResults)
    }

    private fun scheduleUrlScan() {
        urlScanJob?.cancel()
        urlScanJob = scope.launch {
            delay(450L)
            refreshDetectedUrlsFromActiveView()
        }
    }

    private fun syncActiveSessionPointer() {
        val activeId = tabStore.state.value.activeTabId
        val session = activeId?.let { sessions[it]?.session }
        _activeSession.value = session
        attachedView?.let { view ->
            if (session != null) {
                view.attachSession(session)
            }
            view.touchScrollMode = tabStore.state.value.touchScrollMode
            view.inputMode = tabStore.state.value.inputMode
            syncModifiersToView()
        }
    }

    private fun syncModifiersToView() {
        val state = tabStore.state.value
        attachedView?.isCtrlActive = state.ctrlSticky
        attachedView?.isAltActive = state.altSticky
    }

    private suspend fun notifyContainerSessionCount(containerId: String) {
        val runningCount = tabStore.state.value.tabs
            .count { it.containerId == containerId && it.isRunning }
        containerManager.notifySessionCountChanged(containerId, runningCount)
    }

    private fun createSessionClient(tabId: String, containerId: String): TerminalSessionClient =
        object : TerminalSessionClient {
            override fun onTextChanged(changedSession: TerminalSession) {
                val managed = sessions[tabId]
                val pending = managed?.pendingCommand
                if (pending != null && changedSession.isRunning()) {
                    managed.pendingCommand = null
                    changedSession.write(pending)
                }
                if (changedSession === _activeSession.value) {
                    attachedView?.terminalView?.onScreenUpdated()
                    scheduleUrlScan()
                }
            }

            override fun onTitleChanged(changedSession: TerminalSession) {
                tabStore.updateTabTitle(tabId, changedSession.title)
            }

            override fun onSessionFinished(finishedSession: TerminalSession) {
                tabStore.markTabFinished(tabId, finishedSession.exitStatus)
                if (finishedSession === _activeSession.value) {
                    attachedView?.terminalView?.onScreenUpdated()
                }
                scope.launch {
                    notifyContainerSessionCount(containerId)
                }
            }

            override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
                if (!text.isNullOrEmpty()) {
                    copyToClipboard(text)
                }
            }

            override fun onPasteTextFromClipboard(session: TerminalSession?) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return
                val clip = clipboard.primaryClip ?: return
                if (clip.itemCount == 0) return
                val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: return
                if (text.isNotEmpty()) {
                    session?.write(text)
                }
            }

            override fun onBell(session: TerminalSession) = Unit

            override fun onColorsChanged(session: TerminalSession) {
                if (session === _activeSession.value) {
                    attachedView?.terminalView?.invalidate()
                }
            }

            override fun onTerminalCursorStateChange(state: Boolean) {
                attachedView?.terminalView?.setTerminalCursorBlinkerState(
                    state && _appearance.value.cursorBlink,
                    false,
                )
            }

            override fun getTerminalCursorStyle(): Int = TerminalEmulator.DEFAULT_TERMINAL_CURSOR_STYLE

            override fun logError(tag: String?, message: String?) = Unit
            override fun logWarn(tag: String?, message: String?) = Unit
            override fun logInfo(tag: String?, message: String?) = Unit
            override fun logDebug(tag: String?, message: String?) = Unit
            override fun logVerbose(tag: String?, message: String?) = Unit
            override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
            override fun logStackTrace(tag: String?, e: Exception?) = Unit
        }

    companion object {
        /**
         * Guards against Termux `TerminalSession.finishIfRunning()` calling `Os.kill(0, SIGKILL)`
         * when a session was created before `TerminalView` laid out / initialized `mShellPid`.
         */
        internal fun shouldKillSession(pid: Int, hasEmulator: Boolean): Boolean =
            hasEmulator && pid > 0
    }
}
