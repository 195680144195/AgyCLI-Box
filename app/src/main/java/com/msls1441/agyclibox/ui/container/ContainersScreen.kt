package com.msls1441.agyclibox.ui.container

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.ContainerPaths
import com.msls1441.agyclibox.engine.ContainerRepairManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MountBinding
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.RepairResult
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.ui.components.AgentStatusChip
import com.msls1441.agyclibox.ui.components.ContainerStateBadge
import com.msls1441.agyclibox.ui.components.GenericAgentIcon
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.TerminalTabIcon
import com.msls1441.agyclibox.ui.components.agentColorFor
import com.msls1441.agyclibox.ui.components.agentIconFor
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.onboarding.PermissionHelpers
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Repair1
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import java.util.UUID

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun ContainersScreen(
    containers: List<ContainerConfig>,
    activeContainer: ContainerConfig?,
    statuses: Map<String, ContainerStatus>,
    crossContainerShare: CrossContainerShareConfig,
    containerRepository: ContainerRepository,
    containerManager: ContainerManager,
    repairManager: ContainerRepairManager,
    bottomOverlayPadding: Dp,
    onOpenInTerminal: (containerId: String, launchAgentId: String?) -> Unit,
    onOpenCreateContainer: () -> Unit,
    onOpenContainerSettings: (containerId: String) -> Unit,
    onRestartSessionsForContainer: (containerId: String) -> Unit,
    onRestartAllSessions: () -> Unit,
    onStartContainer: (containerId: String) -> Unit,
    onStopContainer: (containerId: String) -> Unit,
    onDeleteContainer: (containerId: String) -> Unit,
    onUpdateCrossContainerShare: (CrossContainerShareConfig) -> Unit,
    onOpenFileBrowser: (containerId: String?, initialPath: String?) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    topBarState: TopAppBarState = rememberTopAppBarState(),
    pendingSetupRequest: Pair<String, OfflinePackageSpec?>? = null,
    onConsumePendingSetup: () -> Unit = {},
    pendingAgentManagerContainerId: String? = null,
    onConsumePendingAgentManager: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val contentBackdrop = rememberGlassBackdrop()
    val pageBackdrop = rememberGlassBackdrop()
    val scrollBehavior = MiuixScrollBehavior(state = topBarState)

    LaunchedEffect(topBarState.heightOffsetLimit) {
        val limit = topBarState.heightOffsetLimit
        if (limit >= 0f || limit <= -Float.MAX_VALUE / 2f) return@LaunchedEffect
        when {
            listState.canScrollBackward && topBarState.heightOffset != limit -> {
                topBarState.heightOffset = limit
                if (topBarState.contentOffset == 0f) {
                    topBarState.contentOffset = limit
                }
            }
            !listState.canScrollBackward &&
                !listState.isScrollInProgress &&
                topBarState.heightOffset < 0f &&
                topBarState.heightOffset > limit -> {
                topBarState.heightOffset = 0f
                topBarState.contentOffset = 0f
            }
        }
    }

    LaunchedEffect(listState.canScrollBackward, listState.canScrollForward, listState.isScrollInProgress) {
        if (!listState.canScrollBackward &&
            !listState.canScrollForward &&
            !listState.isScrollInProgress &&
            topBarState.heightOffset != 0f
        ) {
            topBarState.heightOffset = 0f
            topBarState.contentOffset = 0f
        }
    }

    var moreActionsCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var lastMoreActionsCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    if (moreActionsCandidate != null) lastMoreActionsCandidate = moreActionsCandidate

    var agentManagerCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var lastAgentManagerCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    if (agentManagerCandidate != null) lastAgentManagerCandidate = agentManagerCandidate

    var renameCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var lastRenameCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    if (renameCandidate != null) lastRenameCandidate = renameCandidate

    var deleteCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var lastDeleteCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    if (deleteCandidate != null) lastDeleteCandidate = deleteCandidate

    var showMountEditorDialog by remember { mutableStateOf(false) }
    var editingMount by remember { mutableStateOf<MountBinding?>(null) }
    var showSharedPathEditorDialog by remember { mutableStateOf(false) }
    var pendingMountRestartContainerId by remember { mutableStateOf<String?>(null) }
    var pendingSharedRestartBanner by remember { mutableStateOf(false) }

    // Persistent Ubuntu 24.04 rootfs local cache status
    var cachedRootfs by remember { mutableStateOf(containerManager.getCachedRootfsInfo()) }

    // Active setup / import / agent-install job modal
    var showSetupDialog by remember { mutableStateOf(false) }
    var setupDialogTitle by remember { mutableStateOf("部署容器环境") }
    var activeSetupProgress by remember { mutableStateOf(SetupProgress()) }
    val setupLogs = remember { mutableStateListOf<String>() }
    var offlineTargetProfile by remember(activeContainer?.id, activeContainer?.installProfile) {
        mutableStateOf(activeContainer?.installProfile ?: InstallProfile.MINIMAL)
    }

    // Active repair modal
    var showRepairDialog by remember { mutableStateOf(false) }
    var isRepairing by remember { mutableStateOf(false) }
    var repairTargetName by remember { mutableStateOf("") }
    var repairResult by remember { mutableStateOf<RepairResult?>(null) }
    val repairLogs = remember { mutableStateListOf<String>() }

    // Keep pageBackdrop attached through each dialog's exit animation via onDismissFinished
    var keepMountEditorBackdrop by remember { mutableStateOf(false) }
    if (showMountEditorDialog && activeContainer != null) keepMountEditorBackdrop = true
    var keepSharedPathBackdrop by remember { mutableStateOf(false) }
    if (showSharedPathEditorDialog) keepSharedPathBackdrop = true
    var keepSetupBackdrop by remember { mutableStateOf(false) }
    if (showSetupDialog) keepSetupBackdrop = true
    var keepRepairBackdrop by remember { mutableStateOf(false) }
    if (showRepairDialog) keepRepairBackdrop = true

    val anyOverlayActive = lastMoreActionsCandidate != null ||
        lastAgentManagerCandidate != null ||
        lastRenameCandidate != null ||
        lastDeleteCandidate != null ||
        keepMountEditorBackdrop ||
        keepSharedPathBackdrop ||
        keepSetupBackdrop ||
        keepRepairBackdrop

    fun launchRepairContainer(target: ContainerConfig) {
        repairTargetName = target.name
        repairLogs.clear()
        repairResult = null
        isRepairing = true
        showRepairDialog = true
        scope.launch {
            val res = repairManager.repairContainer(
                containerId = target.id,
                onLog = { line ->
                    scope.launch { repairLogs += line }
                },
            )
            repairResult = res
            isRepairing = false
            containerManager.refreshContainerStatus(
                containerId = target.id,
                forceRescanAgents = true,
                forceRecalcDisk = true,
            )
        }
    }

    fun beginSetupDialog(
        containerId: String,
        isOffline: Boolean,
        title: String = if (isOffline) "导入离线组件包" else "部署容器环境",
    ) {
        setupLogs.clear()
        setupDialogTitle = title
        activeSetupProgress = SetupProgress(
            containerId = containerId,
            phase = SetupPhase.PREPARING,
            message = "准备中...",
            isOfflineImport = isOffline,
        )
        showSetupDialog = true
    }

    fun startOnlineSetup(containerId: String, forceRedownload: Boolean = false) {
        beginSetupDialog(containerId, isOffline = false, title = "部署容器环境")
        scope.launch {
            containerManager.setupContainerOnline(
                containerId = containerId,
                forceRedownloadRootfs = forceRedownload,
            ).collect { progress ->
                activeSetupProgress = progress
                progress.logLine?.let { setupLogs += it }
            }
            cachedRootfs = containerManager.getCachedRootfsInfo()
        }
    }

    fun startOfflineImport(
        containerId: String,
        spec: OfflinePackageSpec,
        profileOverride: InstallProfile? = null,
    ) {
        beginSetupDialog(containerId, isOffline = true, title = "导入离线组件包")
        scope.launch {
            containerManager.importOfflinePackage(
                containerId = containerId,
                spec = spec,
                profileOverride = profileOverride,
            ).collect { progress ->
                activeSetupProgress = progress
                progress.logLine?.let { setupLogs += it }
            }
            cachedRootfs = containerManager.getCachedRootfsInfo()
        }
    }

    fun startInstallAgents(container: ContainerConfig, agents: List<String>) {
        if (agents.isEmpty()) return
        val labels = agents.mapNotNull { AgentRegistry.findById(it)?.shortName }.joinToString(" / ")
        beginSetupDialog(container.id, isOffline = false, title = "安装 AI Agent（$labels）")
        scope.launch {
            containerManager.installAgents(container.id, agents).collect { progress ->
                activeSetupProgress = progress
                progress.logLine?.let { setupLogs += it }
            }
        }
    }

    LaunchedEffect(pendingSetupRequest) {
        val req = pendingSetupRequest ?: return@LaunchedEffect
        onConsumePendingSetup()
        val (containerId, offlineSpec) = req
        if (offlineSpec != null) {
            startOfflineImport(containerId, offlineSpec)
        } else {
            startOnlineSetup(containerId)
        }
    }

    LaunchedEffect(pendingAgentManagerContainerId, containers) {
        val id = pendingAgentManagerContainerId ?: return@LaunchedEffect
        onConsumePendingAgentManager()
        containers.firstOrNull { it.id == id }?.let { agentManagerCandidate = it }
    }

    val offlinePackagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val target = activeContainer ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            var displayName = "offline-package.tar.gz"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }
            val spec = OfflinePackageSpec(
                sourceUriOrPath = uri.toString(),
                sourceType = OfflinePackageSourceType.SAF_URI,
                displayName = displayName,
                sizeBytes = sizeBytes,
            )
            startOfflineImport(target.id, spec, profileOverride = offlineTargetProfile)
        }
    }

    LaunchedEffect(containers.size) {
        cachedRootfs = containerManager.getCachedRootfsInfo()
        containers.forEach { container ->
            containerManager.refreshContainerStatus(
                containerId = container.id,
                forceRescanAgents = false,
                forceRecalcDisk = false,
            )
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .then(if (pageBackdrop != null && anyOverlayActive) Modifier.layerBackdrop(pageBackdrop) else Modifier),
        topBar = {
            GlassTopAppBar(
                title = "容器",
                subtitle = activeContainer?.let { "当前主容器：${it.name}" } ?: "PRoot Ubuntu 24.04",
                isContentScrolled = listState.canScrollBackward,
                backdrop = contentBackdrop,
                progressiveBlur = contentBackdrop != null,
                scrollBehavior = scrollBehavior,
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(
                            onClick = { onOpenFileBrowser(activeContainer?.id, null) },
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                                contentDescription = "容器文件浏览器",
                                modifier = Modifier.size(28.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                        GlassIconButton(
                            onClick = onOpenCreateContainer,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                contentDescription = "新建容器",
                                modifier = Modifier.size(28.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = bottomOverlayPadding + 24.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                overscrollEffect = null,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "containers_title") {
                    SmallTitle(text = "多容器管理 (${containers.size})")
                }

                items(containers, key = { it.id }) { container ->
                    val status = statuses[container.id] ?: ContainerStatus(
                        containerId = container.id,
                        state = if (container.rootfsInstalled) ContainerState.STOPPED else ContainerState.NOT_INSTALLED,
                        diskUsageBytes = container.cachedDiskUsageBytes,
                        agyInstalled = container.agyInstalled,
                        installedAgents = container.effectiveCachedAgents(),
                    )
                    val isActive = container.id == activeContainer?.id
                    ContainerItemCard(
                        container = container,
                        status = status,
                        isActive = isActive,
                        onStart = { onStartContainer(container.id) },
                        onStop = { onStopContainer(container.id) },
                        onInstallOnline = { startOnlineSetup(container.id) },
                        onOpenSettings = { onOpenContainerSettings(container.id) },
                        onOpenMore = { moreActionsCandidate = container },
                        onManageAgents = { agentManagerCandidate = container },
                        onRename = { renameCandidate = container },
                        onOpenFiles = { onOpenFileBrowser(container.id, null) },
                        onOpenTerminal = { launchAgentId ->
                            onOpenInTerminal(container.id, launchAgentId)
                        },
                    )
                }

                // Cross-Container Shared Directory
                item(key = "shared_title") {
                    SmallTitle(text = "多容器互通共享目录")
                }

                if (pendingSharedRestartBanner) {
                    item(key = "shared_restart_banner") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = "多容器共享路径已变更",
                                summary = "需要重启运行中的终端会话以生效",
                                endActions = {
                                    Button(
                                        onClick = {
                                            pendingSharedRestartBanner = false
                                            onRestartAllSessions()
                                        },
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                    ) {
                                        Text("重启全部", style = MiuixTheme.textStyles.button)
                                    }
                                },
                            )
                        }
                    }
                }

                item(key = "shared_card") {
                    val sharedHostPath = remember {
                        ContainerPaths.sharedContainersDir(context.filesDir).absolutePath
                    }
                    val effectiveGuestPath = crossContainerShare.guestPath
                        .trim()
                        .ifEmpty { CrossContainerShareConfig.DEFAULT_GUEST_PATH }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            checked = crossContainerShare.enabled,
                            onCheckedChange = { enabled ->
                                onUpdateCrossContainerShare(crossContainerShare.copy(enabled = enabled))
                                pendingSharedRestartBanner = true
                            },
                            title = "自动挂载跨容器共享空间",
                            summary = "容器内路径：$effectiveGuestPath · AGYCLI_SHARED_DIR\n应用私有存储 ($sharedHostPath)，删除单个容器不丢失数据",
                        )
                        ArrowPreference(
                            title = "修改容器内共享路径",
                            summary = effectiveGuestPath,
                            onClick = { showSharedPathEditorDialog = true },
                        )
                        if (crossContainerShare.enabled && activeContainer != null) {
                            ArrowPreference(
                                title = "浏览共享目录",
                                summary = "在文件浏览器中打开 $effectiveGuestPath",
                                onClick = {
                                    ContainerPaths.sharedContainersDir(context.filesDir).mkdirs()
                                    onOpenFileBrowser(activeContainer.id, effectiveGuestPath)
                                },
                            )
                        }
                    }
                }

                // Multi-Shared-Directory Mount Manager for Active Container
                if (activeContainer != null) {
                    item(key = "mounts_title") {
                        SmallTitle(text = "共享目录挂载 (${activeContainer.name})")
                    }

                    if (pendingMountRestartContainerId == activeContainer.id) {
                        item(key = "mounts_restart_banner") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = "挂载配置已变更",
                                    summary = "需要重启当前容器的终端会话使新挂载生效",
                                    endActions = {
                                        Button(
                                            onClick = {
                                                pendingMountRestartContainerId = null
                                                onRestartSessionsForContainer(activeContainer.id)
                                            },
                                            colors = ButtonDefaults.buttonColorsPrimary(),
                                        ) {
                                            Text("重启会话", style = MiuixTheme.textStyles.button)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    item(key = "mounts_card") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            activeContainer.mounts.forEach { mount ->
                                BasicComponent(
                                    title = if (mount.isDefault) {
                                        "${mount.label.ifBlank { "默认共享目录" }}（默认）"
                                    } else {
                                        mount.label.ifBlank { "自定义目录" }
                                    },
                                    summary = "${mount.hostPath}\n→ ${mount.guestPath}",
                                    startAction = {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                                            contentDescription = null,
                                            tint = if (mount.enabled) {
                                                MiuixTheme.colorScheme.primary
                                            } else {
                                                MiuixTheme.colorScheme.onSurfaceVariantActions
                                            },
                                            modifier = Modifier
                                                .padding(end = 12.dp)
                                                .size(24.dp),
                                        )
                                    },
                                    endActions = {
                                        if (!mount.isDefault) {
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        containerRepository.removeMount(activeContainer.id, mount.id)
                                                        pendingMountRestartContainerId = activeContainer.id
                                                    }
                                                },
                                            ) {
                                                Icon(
                                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                                    contentDescription = "删除挂载",
                                                    tint = MiuixTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = mount.enabled,
                                            onCheckedChange = { enabled ->
                                                scope.launch {
                                                    containerRepository.toggleMount(activeContainer.id, mount.id, enabled)
                                                    pendingMountRestartContainerId = activeContainer.id
                                                }
                                            },
                                        )
                                    },
                                    onClick = {
                                        editingMount = mount
                                        showMountEditorDialog = true
                                    },
                                )
                            }
                            ArrowPreference(
                                title = "添加共享目录挂载",
                                summary = "将手机目录映射到容器内部路径",
                                startAction = {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .size(24.dp),
                                    )
                                },
                                onClick = {
                                    editingMount = null
                                    showMountEditorDialog = true
                                },
                            )
                        }
                    }

                    // Persistent rootfs cache & offline component package management
                    item(key = "cache_title") {
                        SmallTitle(text = "本地本体缓存与离线包")
                    }

                    item(key = "cache_card") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val cacheInfo = cachedRootfs
                            BasicComponent(
                                title = "Ubuntu 24.04 本体缓存",
                                summary = if (cacheInfo != null) {
                                    "${formatBytes(cacheInfo.sizeBytes)} · 来源：${cacheInfo.sourceLabel} · 新建容器直接复用"
                                } else {
                                    "未缓存 · 首次在线部署或导入离线包后自动保存"
                                },
                                endActions = {
                                    if (cacheInfo != null) {
                                        TextButton(
                                            text = "清理缓存",
                                            onClick = {
                                                scope.launch {
                                                    containerManager.clearRootfsCache()
                                                    cachedRootfs = containerManager.getCachedRootfsInfo()
                                                    Toast.makeText(
                                                        context,
                                                        "已清理本地 Ubuntu 本体缓存",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                            val profiles = InstallProfile.entries
                            GlassDropdownPreference(
                                items = profiles.map { it.displayName },
                                selectedIndex = profiles.indexOf(offlineTargetProfile).coerceAtLeast(0),
                                title = "基础环境方案",
                                summary = offlineTargetProfile.subtitle,
                                backdrop = contentBackdrop,
                                onSelectedIndexChange = { idx ->
                                    val chosen = profiles[idx]
                                    offlineTargetProfile = chosen
                                    scope.launch {
                                        containerRepository.upsertContainer(
                                            activeContainer.copy(installProfile = chosen),
                                        )
                                    }
                                },
                            )
                            ArrowPreference(
                                title = "导入离线组件包 (.tar.gz / .tar.xz / .zip)",
                                summary = "为「${activeContainer.name}」导入 Ubuntu arm64 rootfs 或完整离线包",
                                startAction = {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .size(24.dp),
                                    )
                                },
                                onClick = {
                                    offlinePackagePicker.launch(
                                        arrayOf(
                                            "application/gzip",
                                            "application/x-gzip",
                                            "application/x-xz",
                                            "application/x-tar",
                                            "application/zip",
                                            "application/octet-stream",
                                            "*/*",
                                        ),
                                    )
                                },
                            )
                            BasicComponent(
                                title = "当前预设包含组件 (${offlineTargetProfile.defaultPackages.size})",
                                summary = offlineTargetProfile.defaultPackages.joinToString(", "),
                            )
                        }
                    }
                }
            }

            VerticalScrollBar(
                adapter = rememberScrollBarAdapter(listState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(),
                trackPadding = contentPadding,
                topAppBarScrollBehavior = scrollBehavior,
            )
        }
    }

    // 1. Container More Actions GlassBottomSheet
    val moreTarget = lastMoreActionsCandidate
    GlassBottomSheet(
        show = moreActionsCandidate != null,
        backdrop = pageBackdrop,
        title = moreTarget?.let { "更多操作（${it.name}）" },
        onDismissRequest = { moreActionsCandidate = null },
        onDismissFinished = {
            if (moreActionsCandidate == null) lastMoreActionsCandidate = null
        },
    ) { innerPadding ->
        if (moreTarget != null) {
            val latestStatus = statuses[moreTarget.id] ?: ContainerStatus(containerId = moreTarget.id)
            val isInstalled = moreTarget.rootfsInstalled ||
                latestStatus.state == ContainerState.RUNNING ||
                latestStatus.state == ContainerState.STOPPED ||
                latestStatus.state == ContainerState.REPAIRING
            val canDelete = containers.size > 1

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    if (isInstalled) {
                        ArrowPreference(
                            title = "修复容器环境",
                            summary = "修复 DNS、权限、依赖并补全已选 Agent",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Repair1),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                                )
                            },
                            onClick = {
                                moreActionsCandidate = null
                                launchRepairContainer(moreTarget)
                            },
                        )
                        ArrowPreference(
                            title = "重新检测已安装 Agent",
                            summary = "重新扫描容器内 Agent 并更新本地缓存",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                                )
                            },
                            onClick = {
                                moreActionsCandidate = null
                                scope.launch {
                                    val refreshed = containerManager.refreshContainerStatus(
                                        containerId = moreTarget.id,
                                        forceRescanAgents = true,
                                        forceRecalcDisk = true,
                                    )
                                    val labels = refreshed.installedAgents
                                        .mapNotNull { AgentRegistry.findById(it)?.shortName }
                                    val msg = if (labels.isEmpty()) {
                                        "检测完成并已缓存：未检测到 AI Agent"
                                    } else {
                                        "检测完成并已缓存：${labels.joinToString(" / ")}"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                        ArrowPreference(
                            title = "管理 / 安装 AI Agent",
                            summary = "一键启动或勾选安装其他 CLI 工具",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Ai),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                                )
                            },
                            onClick = {
                                moreActionsCandidate = null
                                agentManagerCandidate = moreTarget
                            },
                        )
                    }
                    if (!isInstalled && !canDelete) {
                        BasicComponent(
                            title = "当前容器尚未部署",
                            summary = "该容器为唯一容器，请先点击「部署容器」完成初始化",
                        )
                    }
                    if (canDelete) {
                        ArrowPreference(
                            title = "删除容器",
                            summary = "永久移除该容器 rootfs（不影响共享目录）",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.error,
                                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                                )
                            },
                            onClick = {
                                moreActionsCandidate = null
                                deleteCandidate = moreTarget
                            },
                        )
                    }
                }
                GlassDialogButton(
                    onClick = { moreActionsCandidate = null },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 2. Agent Manager / Installer GlassBottomSheet
    val agentTarget = lastAgentManagerCandidate
    var chosenAgentsToInstall by remember(agentTarget?.id) {
        mutableStateOf<List<String>>(emptyList())
    }
    LaunchedEffect(agentManagerCandidate?.id) {
        val target = agentManagerCandidate ?: return@LaunchedEffect
        val st = statuses[target.id] ?: ContainerStatus(containerId = target.id)
        val installed = if (st.effectiveInstalledAgents().isNotEmpty()) {
            st.effectiveInstalledAgents()
        } else {
            target.effectiveCachedAgents()
        }
        chosenAgentsToInstall = if (installed.isEmpty()) listOf(AgentRegistry.ID_AGY) else emptyList()
    }

    GlassBottomSheet(
        show = agentManagerCandidate != null,
        backdrop = pageBackdrop,
        title = agentTarget?.let { "管理 AI Agent（${it.name}）" },
        onDismissRequest = { agentManagerCandidate = null },
        onDismissFinished = {
            if (agentManagerCandidate == null) lastAgentManagerCandidate = null
        },
    ) { innerPadding ->
        if (agentTarget != null) {
            val latestStatus = statuses[agentTarget.id] ?: ContainerStatus(containerId = agentTarget.id)
            val effectiveInstalled = if (latestStatus.effectiveInstalledAgents().isNotEmpty()) {
                latestStatus.effectiveInstalledAgents()
            } else {
                agentTarget.effectiveCachedAgents()
            }
            val missingSpecs = AgentRegistry.ALL.filter { it.id !in effectiveInstalled }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    AgentRegistry.ALL.forEach { spec ->
                        val isInstalled = spec.id in effectiveInstalled
                        if (isInstalled) {
                            ArrowPreference(
                                title = "${spec.displayName} (${spec.command})",
                                summary = "${spec.subtitle} · 点击立即进入终端运行",
                                endActions = {
                                    Text(
                                        text = "启动",
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    agentManagerCandidate = null
                                    onOpenInTerminal(agentTarget.id, spec.id)
                                },
                            )
                        } else {
                            val isChecked = spec.id in chosenAgentsToInstall
                            CheckboxPreference(
                                title = "${spec.displayName} (${spec.command})",
                                summary = spec.subtitle,
                                checked = isChecked,
                                onCheckedChange = { on ->
                                    chosenAgentsToInstall = if (on) {
                                        AgentRegistry.normalizeIds(chosenAgentsToInstall + spec.id)
                                    } else {
                                        chosenAgentsToInstall - spec.id
                                    }
                                },
                            )
                        }
                    }
                }

                if (missingSpecs.isEmpty()) {
                    GlassDialogButton(
                        onClick = { agentManagerCandidate = null },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("关闭", style = MiuixTheme.textStyles.button)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlassDialogButton(
                            onClick = { agentManagerCandidate = null },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("取消", style = MiuixTheme.textStyles.button)
                        }
                        GlassDialogButton(
                            onClick = {
                                val selected = chosenAgentsToInstall
                                agentManagerCandidate = null
                                startInstallAgents(agentTarget, selected)
                            },
                            enabled = chosenAgentsToInstall.isNotEmpty(),
                            role = GlassDialogButtonRole.Primary,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = if (chosenAgentsToInstall.isEmpty()) {
                                    "请选择 Agent"
                                } else {
                                    "安装所选 (${chosenAgentsToInstall.size})"
                                },
                                style = MiuixTheme.textStyles.button,
                            )
                        }
                    }
                }
            }
        }
    }

    // 3. Mount Editor GlassDialog
    val mountLabelState = rememberTextFieldState("自定义目录")
    val mountHostState = rememberTextFieldState("/storage/emulated/0/Documents")
    val mountGuestState = rememberTextFieldState("/root/docs")
    var mountErrorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showMountEditorDialog, editingMount?.id) {
        if (showMountEditorDialog) {
            val existing = editingMount
            mountLabelState.edit { replace(0, length, existing?.label ?: "自定义目录") }
            mountHostState.edit { replace(0, length, existing?.hostPath ?: "/storage/emulated/0/Documents") }
            mountGuestState.edit { replace(0, length, existing?.guestPath ?: "/root/docs") }
            mountErrorMsg = null
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            val resolved = PermissionHelpers.resolveTreeUriToHostPath(uri)
            if (resolved != null) {
                mountHostState.edit { replace(0, length, resolved) }
                mountErrorMsg = null
            } else {
                mountErrorMsg = "无法解析所选 SAF 路径，请手动输入 /storage/emulated/0/... 路径"
            }
        }
    }

    GlassDialog(
        show = showMountEditorDialog && activeContainer != null,
        backdrop = pageBackdrop,
        title = if (editingMount == null) "添加共享目录挂载" else "编辑挂载路径",
        summary = "配置 Android 宿主机目录到容器内部路径的 PRoot 绑定",
        onDismissRequest = { showMountEditorDialog = false },
        onDismissFinished = { if (!showMountEditorDialog || activeContainer == null) keepMountEditorBackdrop = false },
    ) {
        val currentActive = activeContainer
        if (currentActive != null) {
            val existing = editingMount
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    state = mountLabelState,
                    label = "备注名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                GlassTextField(
                    state = mountHostState,
                    label = "宿主机路径 (/storage/emulated/0/...)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    enabled = existing?.isDefault != true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existing?.isDefault != true) {
                    GlassDialogButton(
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("从手机文件夹选择器选取", style = MiuixTheme.textStyles.button)
                    }
                }
                GlassTextField(
                    state = mountGuestState,
                    label = "容器内挂载路径 (例如 /root/workspace)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                mountErrorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { showMountEditorDialog = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val host = mountHostState.text.toString().trim()
                            val guest = mountGuestState.text.toString().trim()
                            val guestSegments = guest.split('/').filter { it.isNotEmpty() }
                            if (!host.startsWith("/") || !guest.startsWith("/")) {
                                mountErrorMsg = "宿主机路径和容器内路径都必须以 / 开头"
                                return@GlassDialogButton
                            }
                            if (guest == "/" || guestSegments.any { it == ".." }) {
                                mountErrorMsg = "容器内挂载路径不能为 / 或包含 .."
                                return@GlassDialogButton
                            }
                            val saved = MountBinding(
                                id = existing?.id ?: "mnt-${UUID.randomUUID().toString().take(8)}",
                                hostPath = host,
                                guestPath = guest,
                                label = mountLabelState.text.toString().trim(),
                                enabled = existing?.enabled ?: true,
                                readOnly = existing?.readOnly ?: false,
                                isDefault = existing?.isDefault ?: false,
                            )
                            showMountEditorDialog = false
                            scope.launch {
                                if (existing == null) {
                                    containerRepository.addMount(currentActive.id, saved)
                                } else {
                                    containerRepository.updateMount(currentActive.id, saved)
                                }
                                pendingMountRestartContainerId = currentActive.id
                            }
                        },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("保存", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 4. Cross-Container Shared Path Editor GlassDialog
    val sharedGuestPathState = rememberTextFieldState(CrossContainerShareConfig.DEFAULT_GUEST_PATH)
    var sharedPathErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showSharedPathEditorDialog) {
        if (showSharedPathEditorDialog) {
            sharedGuestPathState.edit {
                replace(0, length, crossContainerShare.guestPath.ifBlank { CrossContainerShareConfig.DEFAULT_GUEST_PATH })
            }
            sharedPathErr = null
        }
    }

    GlassDialog(
        show = showSharedPathEditorDialog,
        backdrop = pageBackdrop,
        title = "修改多容器共享路径",
        summary = "所有容器将统一挂载到该容器内路径，并导出 AGYCLI_SHARED_DIR 环境变量",
        onDismissRequest = { showSharedPathEditorDialog = false },
        onDismissFinished = { if (!showSharedPathEditorDialog) keepSharedPathBackdrop = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassTextField(
                state = sharedGuestPathState,
                label = "容器内共享路径 (默认 /root/containers-shared)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            sharedPathErr?.let { err ->
                Text(
                    text = err,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = { showSharedPathEditorDialog = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val cleaned = sharedGuestPathState.text.toString().trim()
                        val segments = cleaned.split('/').filter { it.isNotEmpty() }
                        if (!cleaned.startsWith("/") || cleaned == "/" || segments.any { it == ".." }) {
                            sharedPathErr = "请输入合法的绝对子路径（如 /root/containers-shared），不能为 / 或包含 .."
                            return@GlassDialogButton
                        }
                        showSharedPathEditorDialog = false
                        onUpdateCrossContainerShare(crossContainerShare.copy(guestPath = cleaned))
                        pendingSharedRestartBanner = true
                    },
                    role = GlassDialogButtonRole.Primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 5. Rename Container GlassDialog
    val renameNameState = rememberTextFieldState("")
    var renameErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(renameCandidate?.id) {
        val target = renameCandidate ?: return@LaunchedEffect
        renameNameState.edit { replace(0, length, target.name) }
        renameErr = null
    }

    GlassDialog(
        show = renameCandidate != null,
        backdrop = pageBackdrop,
        title = "重命名容器",
        summary = "仅修改显示名称，不影响容器目录与正在运行的终端会话",
        onDismissRequest = { renameCandidate = null },
        onDismissFinished = {
            if (renameCandidate == null) lastRenameCandidate = null
        },
    ) {
        val target = lastRenameCandidate
        if (target != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    state = renameNameState,
                    label = "新容器名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                renameErr?.let { err ->
                    Text(
                        text = err,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { renameCandidate = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val nextName = renameNameState.text.toString().trim()
                            if (nextName.isEmpty()) {
                                renameErr = "容器名称不能为空"
                                return@GlassDialogButton
                            }
                            val targetId = target.id
                            renameCandidate = null
                            scope.launch {
                                containerRepository.renameContainer(targetId, nextName)
                            }
                        },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("保存", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 6. Delete Container Confirmation GlassDialog
    val deleteTarget = lastDeleteCandidate
    GlassDialog(
        show = deleteCandidate != null,
        backdrop = pageBackdrop,
        title = deleteTarget?.let { "删除容器「${it.name}」" },
        summary = deleteTarget?.let {
            "此操作将永久删除容器根目录 (${formatBytes(statuses[it.id]?.diskUsageBytes ?: 0L)})，不会删除宿主机共享目录与多容器共享目录中的文件。"
        },
        onDismissRequest = { deleteCandidate = null },
        onDismissFinished = {
            if (deleteCandidate == null) lastDeleteCandidate = null
        },
    ) {
        if (deleteTarget != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = { deleteCandidate = null },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val id = deleteTarget.id
                        deleteCandidate = null
                        onDeleteContainer(id)
                    },
                    role = GlassDialogButtonRole.Destructive,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("确认删除", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 7. Setup / Import / Agent Install Progress GlassDialog
    val setupFinished = activeSetupProgress.phase == SetupPhase.COMPLETED ||
        activeSetupProgress.phase == SetupPhase.FAILED
    GlassDialog(
        show = showSetupDialog,
        backdrop = pageBackdrop,
        title = setupDialogTitle,
        summary = activeSetupProgress.message.ifBlank { "准备中..." },
        onDismissRequest = {
            if (setupFinished) showSetupDialog = false
        },
        onDismissFinished = { if (!showSetupDialog) keepSetupBackdrop = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LinearProgressIndicator(
                progress = { activeSetupProgress.progressFraction.coerceIn(0f, 1f) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = activeSetupProgress.phase.name,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "${(activeSetupProgress.progressFraction * 100).toInt()}%",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            val logScrollState = rememberScrollState()
            LaunchedEffect(setupLogs.size) {
                if (setupLogs.isNotEmpty()) {
                    logScrollState.animateScrollTo(logScrollState.maxValue)
                }
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp),
            ) {
                Text(
                    text = setupLogs.joinToString("\n").ifBlank { "正在初始化..." },
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .verticalScroll(logScrollState),
                )
            }
            GlassDialogButton(
                onClick = { showSetupDialog = false },
                enabled = setupFinished,
                role = GlassDialogButtonRole.Primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (setupFinished) "完成" else "部署进行中...",
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }

    // 8. Repair Container Progress GlassDialog
    GlassDialog(
        show = showRepairDialog,
        backdrop = pageBackdrop,
        title = "修复容器环境（$repairTargetName）",
        summary = if (isRepairing) {
            "正在修复 PRoot 基础环境与已选 AI Agent..."
        } else {
            repairResult?.summary ?: "操作完成"
        },
        onDismissRequest = { if (!isRepairing) showRepairDialog = false },
        onDismissFinished = { if (!showRepairDialog) keepRepairBackdrop = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isRepairing) {
                LinearProgressIndicator()
            }
            val repairScrollState = rememberScrollState()
            LaunchedEffect(repairLogs.size) {
                if (repairLogs.isNotEmpty()) {
                    repairScrollState.animateScrollTo(repairScrollState.maxValue)
                }
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp),
            ) {
                Text(
                    text = repairLogs.joinToString("\n").ifBlank { "准备执行 repair_container.sh..." },
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .verticalScroll(repairScrollState),
                )
            }
            GlassDialogButton(
                onClick = { showRepairDialog = false },
                enabled = !isRepairing,
                role = GlassDialogButtonRole.Primary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isRepairing) "修复进行中..." else "完成",
                    style = MiuixTheme.textStyles.button,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainerItemCard(
    container: ContainerConfig,
    status: ContainerStatus,
    isActive: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onInstallOnline: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMore: () -> Unit,
    onManageAgents: () -> Unit,
    onRename: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenTerminal: (launchAgentId: String?) -> Unit,
) {
    val isInstalled = container.rootfsInstalled ||
        status.state == ContainerState.RUNNING ||
        status.state == ContainerState.STOPPED ||
        status.state == ContainerState.REPAIRING
    val isRunning = status.state == ContainerState.RUNNING
    val installedAgentIds = if (status.effectiveInstalledAgents().isNotEmpty()) {
        status.effectiveInstalledAgents()
    } else {
        container.effectiveCachedAgents()
    }
    val installedAgentSpecs = AgentRegistry.ALL.filter { it.id in installedAgentIds }
    val plannedAgentSpecs = AgentRegistry.ALL.filter { it.id in container.selectedAgents }
    val effectiveDiskBytes = status.diskUsageBytes.takeIf { it > 0L } ?: container.cachedDiskUsageBytes

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isActive) {
                        Modifier.squircleBorder(
                            width = 1.5.dp,
                            color = MiuixTheme.colorScheme.primary,
                            cornerRadius = CardDefaults.CornerRadius,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(16.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = container.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onRename),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                            contentDescription = "重命名容器",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (isActive) {
                        StatusPill(text = "主容器", color = MiuixTheme.colorScheme.primary)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${container.distroName} (${container.arch}) · ${container.installProfile.displayName}",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            ContainerStateBadge(state = status.state)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "占用：${formatBytes(effectiveDiskBytes)}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = "镜像：${container.mirrorSource.displayName}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!isInstalled) {
                if (plannedAgentSpecs.isEmpty()) {
                    StatusPill(
                        text = "纯净容器（不预装 Agent）",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    plannedAgentSpecs.forEach { spec ->
                        AgentStatusChip(spec = spec, suffix = "待安装")
                    }
                }
            } else if (installedAgentSpecs.isEmpty()) {
                val warnColor = AgySemanticColors.warningColor()
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(warnColor.copy(alpha = 0.14f))
                        .border(0.75.dp, warnColor.copy(alpha = 0.35f), CircleShape)
                        .clickable(onClick = onManageAgents)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = null,
                        tint = warnColor,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "未安装 Agent · 点击选择安装",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = warnColor,
                    )
                }
            } else {
                installedAgentSpecs.forEach { spec ->
                    AgentStatusChip(
                        spec = spec,
                        suffix = "就绪",
                        onClick = { onOpenTerminal(spec.id) },
                    )
                }
                if (installedAgentSpecs.size < AgentRegistry.ALL.size) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surface)
                            .border(
                                0.75.dp,
                                MiuixTheme.colorScheme.outline.copy(alpha = 0.3f),
                                CircleShape,
                            )
                            .clickable(onClick = onManageAgents)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "安装 Agent",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isInstalled) {
                ContainerDockAction(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                    iconSize = 21.dp,
                    label = "部署",
                    isPrimary = true,
                    onClick = onInstallOnline,
                )
                ContainerDockAction(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Settings),
                    iconSize = 21.dp,
                    label = "设置",
                    onClick = onOpenSettings,
                )
                ContainerDockAction(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                    iconSize = 21.dp,
                    label = "更多",
                    onClick = onOpenMore,
                )
            } else {
                ContainerDockAction(
                    painter = rememberVectorPainter(TerminalTabIcon),
                    label = "终端",
                    isPrimary = true,
                    onClick = { onOpenTerminal(null) },
                )
                when {
                    installedAgentSpecs.isEmpty() -> {
                        ContainerDockAction(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            iconSize = 21.dp,
                            label = "装Agent",
                            tintOverride = MiuixTheme.colorScheme.primary,
                            onClick = onManageAgents,
                        )
                    }
                    installedAgentSpecs.size == 1 -> {
                        val only = installedAgentSpecs.first()
                        ContainerDockAction(
                            painter = rememberVectorPainter(agentIconFor(only.id)),
                            label = only.shortName,
                            tintOverride = agentColorFor(only.id),
                            onClick = { onOpenTerminal(only.id) },
                        )
                    }
                    else -> {
                        ContainerDockAction(
                            painter = rememberVectorPainter(GenericAgentIcon),
                            label = "Agent",
                            tintOverride = MiuixTheme.colorScheme.primary,
                            onClick = onManageAgents,
                        )
                    }
                }
                ContainerDockAction(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                    iconSize = 21.dp,
                    label = "文件",
                    onClick = onOpenFiles,
                )
                ContainerDockAction(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Settings),
                    iconSize = 21.dp,
                    label = "设置",
                    onClick = onOpenSettings,
                )
                ContainerDockAction(
                    painter = rememberSymbolPainter(if (isRunning) MiuixIcons.Symbol.Pause else MiuixIcons.Symbol.Play),
                    iconSize = 21.dp,
                    label = if (isRunning) "停止" else "启动",
                    onClick = if (isRunning) onStop else onStart,
                )
                ContainerDockAction(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                    iconSize = 21.dp,
                    label = "更多",
                    onClick = onOpenMore,
                )
            }
        }
        }
    }
}

@Composable
private fun ContainerDockAction(
    painter: Painter,
    label: String,
    iconSize: Dp = 19.dp,
    isPrimary: Boolean = false,
    tintOverride: Color? = null,
    onClick: () -> Unit,
) {
    val circleBg = when {
        isPrimary -> MiuixTheme.colorScheme.primary
        tintOverride != null -> tintOverride.copy(alpha = 0.12f)
        else -> MiuixTheme.colorScheme.surface
    }
    val iconTint = when {
        isPrimary -> MiuixTheme.colorScheme.onPrimary
        tintOverride != null -> tintOverride
        else -> MiuixTheme.colorScheme.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(circleBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painter,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Normal,
            color = tintOverride ?: MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
