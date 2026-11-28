package com.msls1441.agyclibox.terminal

import com.msls1441.agyclibox.model.ContainerConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class TerminalTabDescriptor(
    val tabId: String,
    val containerId: String,
    val containerName: String,
    val title: String,
    val isRunning: Boolean = true,
    val exitCode: Int? = null,
    val mountsSignature: String = "",
    val createdAtEpochMs: Long = 0L,
)

data class TerminalUiState(
    val tabs: List<TerminalTabDescriptor> = emptyList(),
    val activeTabId: String? = null,
    val activeContainerId: String? = null,
    val activeContainerName: String = "",
    val isContainerInstalled: Boolean = false,
    val touchScrollMode: TouchScrollMode = TouchScrollMode.AUTO,
    val inputMode: TerminalInputMode = TerminalInputMode.DIRECT,
    val extraKeysExpanded: Boolean = false,
    val ctrlSticky: Boolean = false,
    val altSticky: Boolean = false,
    val hasMountChangesPendingRestart: Boolean = false,
    val statusBanner: String? = null,
) {
    val activeTab: TerminalTabDescriptor?
        get() = tabs.firstOrNull { it.tabId == activeTabId } ?: tabs.firstOrNull()

    fun tabsForContainer(containerId: String): List<TerminalTabDescriptor> =
        tabs.filter { it.containerId == containerId }
}

/**
 * Pure-Kotlin state machine managing terminal tabs, active tab selection (including cross-container
 * tab switching), sticky modifier state, touch scroll mode, and container mount-change detection.
 */
class TerminalTabStateStore {

    private val _state = MutableStateFlow(TerminalUiState())
    val state: StateFlow<TerminalUiState> = _state.asStateFlow()

    private val latestContainerSignatures = LinkedHashMap<String, String>()

    fun setActiveContainer(container: ContainerConfig?, isInstalled: Boolean) {
        _state.update { current ->
            val containerId = container?.id
            val newSig = container?.let { computeConfigSignature(it) }.orEmpty()
            if (containerId != null) {
                latestContainerSignatures[containerId] = newSig
            }
            val containerTabs = if (containerId != null) {
                current.tabs.filter { it.containerId == containerId }
            } else {
                emptyList()
            }
            val nextActiveTabId = when {
                current.activeTabId != null && containerTabs.any { it.tabId == current.activeTabId } ->
                    current.activeTabId
                else -> containerTabs.lastOrNull()?.tabId
            }
            val mountChanged = containerTabs.any { it.isRunning && it.mountsSignature != newSig }
            current.copy(
                activeContainerId = containerId,
                activeContainerName = container?.name ?: "",
                isContainerInstalled = isInstalled,
                activeTabId = nextActiveTabId,
                hasMountChangesPendingRestart = mountChanged,
            )
        }
    }

    /**
     * Updates container signature/metadata when the repository emits for the same container without
     * forcibly switching [TerminalUiState.activeTabId] away from a tab in another container.
     */
    fun updateContainerMetadata(container: ContainerConfig, isInstalled: Boolean) {
        _state.update { current ->
            val newSig = computeConfigSignature(container)
            latestContainerSignatures[container.id] = newSig
            val displayContainerId = current.activeTab?.containerId ?: current.activeContainerId
            if (displayContainerId == container.id) {
                val tabs = current.tabs.filter { it.containerId == container.id }
                val mountChanged = tabs.any { it.isRunning && it.mountsSignature != newSig }
                current.copy(
                    activeContainerId = container.id,
                    activeContainerName = container.name,
                    isContainerInstalled = isInstalled,
                    hasMountChangesPendingRestart = mountChanged,
                )
            } else {
                current
            }
        }
    }

    fun addTab(descriptor: TerminalTabDescriptor, select: Boolean = true) {
        _state.update { current ->
            latestContainerSignatures[descriptor.containerId] = descriptor.mountsSignature
            val updatedTabs = current.tabs.filterNot { it.tabId == descriptor.tabId } + descriptor
            val nextActive = if (select || current.activeTabId == null) {
                descriptor.tabId
            } else {
                current.activeTabId
            }
            val nextTab = updatedTabs.firstOrNull { it.tabId == nextActive }
            current.copy(
                tabs = updatedTabs,
                activeTabId = nextActive,
                activeContainerId = nextTab?.containerId ?: current.activeContainerId,
                activeContainerName = nextTab?.containerName ?: current.activeContainerName,
                isContainerInstalled = if (nextTab != null) true else current.isContainerInstalled,
                hasMountChangesPendingRestart = false,
            )
        }
    }

    fun selectTab(tabId: String, isContainerInstalled: Boolean = true) {
        _state.update { current ->
            val target = current.tabs.firstOrNull { it.tabId == tabId } ?: return@update current
            val latestSig = latestContainerSignatures[target.containerId]
            val containerTabs = current.tabs.filter { it.containerId == target.containerId }
            val mountChanged = latestSig != null &&
                containerTabs.any { it.isRunning && it.mountsSignature != latestSig }
            current.copy(
                activeTabId = target.tabId,
                activeContainerId = target.containerId,
                activeContainerName = target.containerName,
                isContainerInstalled = isContainerInstalled,
                hasMountChangesPendingRestart = mountChanged,
            )
        }
    }

    fun closeTab(tabId: String): String? {
        var nextTabId: String? = null
        _state.update { current ->
            val closingIndex = current.tabs.indexOfFirst { it.tabId == tabId }
            if (closingIndex < 0) {
                nextTabId = current.activeTabId
                return@update current
            }
            val closingTab = current.tabs[closingIndex]
            val remaining = current.tabs.filterNot { it.tabId == tabId }
            nextTabId = if (current.activeTabId == tabId) {
                val sameContainer = remaining.filter { it.containerId == closingTab.containerId }
                sameContainer.lastOrNull()?.tabId
                    ?: remaining.getOrNull((closingIndex - 1).coerceAtLeast(0))?.tabId
            } else {
                current.activeTabId
            }
            val nextTab = nextTabId?.let { id -> remaining.firstOrNull { it.tabId == id } }
            val nextContainerId = nextTab?.containerId ?: current.activeContainerId
            val latestSig = nextContainerId?.let { latestContainerSignatures[it] }
            val mountChanged = latestSig != null && nextContainerId != null &&
                remaining.any { it.containerId == nextContainerId && it.isRunning && it.mountsSignature != latestSig }
            current.copy(
                tabs = remaining,
                activeTabId = nextTabId,
                activeContainerId = nextContainerId,
                activeContainerName = nextTab?.containerName ?: current.activeContainerName,
                hasMountChangesPendingRestart = mountChanged,
            )
        }
        return nextTabId
    }

    fun removeContainerTabs(containerId: String) {
        _state.update { current ->
            val remaining = current.tabs.filterNot { it.containerId == containerId }
            val nextActive = if (remaining.any { it.tabId == current.activeTabId }) {
                current.activeTabId
            } else {
                remaining.lastOrNull()?.tabId
            }
            val nextTab = nextActive?.let { id -> remaining.firstOrNull { it.tabId == id } }
            current.copy(
                tabs = remaining,
                activeTabId = nextActive,
                activeContainerId = nextTab?.containerId ?: current.activeContainerId,
                activeContainerName = nextTab?.containerName ?: current.activeContainerName,
                hasMountChangesPendingRestart = false,
            )
        }
    }

    fun updateTabTitle(tabId: String, rawTitle: String?) {
        val clean = rawTitle?.trim().orEmpty()
        if (clean.isEmpty()) return
        _state.update { current ->
            current.copy(
                tabs = current.tabs.map { tab ->
                    if (tab.tabId == tabId) tab.copy(title = clean.take(28)) else tab
                },
            )
        }
    }

    fun markTabFinished(tabId: String, exitCode: Int) {
        _state.update { current ->
            current.copy(
                tabs = current.tabs.map { tab ->
                    if (tab.tabId == tabId) {
                        tab.copy(isRunning = false, exitCode = exitCode)
                    } else {
                        tab
                    }
                },
            )
        }
    }

    fun toggleCtrl() {
        _state.update { it.copy(ctrlSticky = !it.ctrlSticky) }
    }

    fun toggleAlt() {
        _state.update { it.copy(altSticky = !it.altSticky) }
    }

    fun consumeModifiers() {
        _state.update {
            if (it.ctrlSticky || it.altSticky) it.copy(ctrlSticky = false, altSticky = false) else it
        }
    }

    fun toggleTouchScrollMode(): TouchScrollMode {
        var next = TouchScrollMode.AUTO
        _state.update { current ->
            next = if (current.touchScrollMode == TouchScrollMode.AUTO) {
                TouchScrollMode.WHEEL_LOCK
            } else {
                TouchScrollMode.AUTO
            }
            current.copy(touchScrollMode = next)
        }
        return next
    }

    fun toggleInputMode(): TerminalInputMode {
        var next = TerminalInputMode.DIRECT
        _state.update { current ->
            next = if (current.inputMode == TerminalInputMode.DIRECT) {
                TerminalInputMode.IME
            } else {
                TerminalInputMode.DIRECT
            }
            current.copy(inputMode = next)
        }
        return next
    }

    fun toggleExtraKeysExpanded(): Boolean {
        var next = false
        _state.update { current ->
            next = !current.extraKeysExpanded
            current.copy(extraKeysExpanded = next)
        }
        return next
    }

    fun setStatusBanner(banner: String?) {
        _state.update { it.copy(statusBanner = banner) }
    }

    companion object {
        fun computeConfigSignature(container: ContainerConfig): String {
            val mountsPart = container.mounts
                .filter { it.enabled }
                .joinToString(";") { "${it.hostPath.trim()}:${it.guestPath.trim()}:${it.readOnly}" }
            val envPart = container.envVars.entries
                .sortedBy { it.key }
                .joinToString(";") { "${it.key}=${it.value}" }
            return "$mountsPart|$envPart|${container.effectiveAptMirrorUrl()}"
        }
    }
}
