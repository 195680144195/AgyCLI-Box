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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.msls1441.agyclibox.ui.components.AgentIconBadge
import com.msls1441.agyclibox.ui.components.AgentStatusChip
import com.msls1441.agyclibox.ui.components.ContainerStateBadge
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.GenericAgentIcon
import com.msls1441.agyclibox.ui.components.HyperOsInlineAction
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.TerminalTabIcon
import com.msls1441.agyclibox.ui.components.agentColorFor
import com.msls1441.agyclibox.ui.components.agentIconFor
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.onboarding.PermissionHelpers
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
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
    pendingSetupRequest: Pair<String, OfflinePackageSpec?>? = null,
    onConsumePendingSetup: () -> Unit = {},
    pendingAgentManagerContainerId: String? = null,
    onConsumePendingAgentManager: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var moreActionsCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var agentManagerCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var renameCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var deleteCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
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
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "容器",
                subtitle = activeContainer?.let { "当前主容器：${it.name}" } ?: "PRoot Ubuntu 24.04",
                actions = {
                    IconButton(
                        onClick = { onOpenFileBrowser(activeContainer?.id, null) },
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Folder,
                            contentDescription = "容器文件浏览器",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onOpenCreateContainer,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Add,
                            contentDescription = "新建容器",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomOverlayPadding + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SmallTitle(
                    text = "多容器管理 (${containers.size})",
                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                )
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
                    onStart = {
                        onStartContainer(container.id)
                    },
                    onStop = {
                        onStopContainer(container.id)
                    },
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

            // Cross-Container Shared Directory (visible to all containers & AI agents)
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SmallTitle(
                    text = "多容器互通共享目录",
                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            if (pendingSharedRestartBanner) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = AgySemanticColors.warningColor().copy(alpha = 0.5f),
                                shape = RoundedCornerShape(16.dp),
                            ),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "多容器共享路径已变更",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AgySemanticColors.warningColor(),
                                )
                                Text(
                                    text = "需要重启运行中的终端会话以生效",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = {
                                    pendingSharedRestartBanner = false
                                    onRestartAllSessions()
                                },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text("重启全部", style = MiuixTheme.textStyles.button)
                            }
                        }
                    }
                }
            }

            item {
                val sharedHostPath = remember {
                    ContainerPaths.sharedContainersDir(context.filesDir).absolutePath
                }
                val effectiveGuestPath = crossContainerShare.guestPath
                    .trim()
                    .ifEmpty { CrossContainerShareConfig.DEFAULT_GUEST_PATH }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "自动挂载跨容器共享空间",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                StatusPill(
                                    text = "全容器互通",
                                    color = if (crossContainerShare.enabled) {
                                        AgySemanticColors.runningColor()
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "容器内路径：$effectiveGuestPath\n环境变量：AGYCLI_SHARED_DIR=$effectiveGuestPath",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MiuixTheme.colorScheme.primary,
                                lineHeight = 16.sp,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "位于应用私有存储 ($sharedHostPath)，免存储权限，删除单个容器不丢失数据",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                lineHeight = 15.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = crossContainerShare.enabled,
                            onCheckedChange = { enabled ->
                                onUpdateCrossContainerShare(crossContainerShare.copy(enabled = enabled))
                                pendingSharedRestartBanner = true
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HyperOsInlineAction(
                            text = "修改容器内路径",
                            onClick = { showSharedPathEditorDialog = true },
                        )
                        if (crossContainerShare.enabled && activeContainer != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            HyperOsInlineAction(
                                text = "浏览共享目录",
                                onClick = {
                                    ContainerPaths.sharedContainersDir(context.filesDir).mkdirs()
                                    onOpenFileBrowser(activeContainer.id, effectiveGuestPath)
                                },
                            )
                        }
                    }
                }
            }

            // Multi-Shared-Directory Mount Manager for Active Container
            if (activeContainer != null) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmallTitle(
                            text = "共享目录挂载 (${activeContainer.name})",
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        )
                        HyperOsInlineAction(
                            text = "+ 添加挂载",
                            onClick = {
                                editingMount = null
                                showMountEditorDialog = true
                            },
                        )
                    }
                }

                if (pendingMountRestartContainerId == activeContainer.id) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = AgySemanticColors.warningColor().copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(16.dp),
                                ),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "挂载配置已变更",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AgySemanticColors.warningColor(),
                                    )
                                    Text(
                                        text = "需要重启当前容器的终端会话使新挂载生效",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Button(
                                    onClick = {
                                        pendingMountRestartContainerId = null
                                        onRestartSessionsForContainer(activeContainer.id)
                                    },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    Text("重启会话", style = MiuixTheme.textStyles.button)
                                }
                            }
                        }
                    }
                }

                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        activeContainer.mounts.forEachIndexed { idx, mount ->
                            if (idx > 0) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            MountBindingRow(
                                mount = mount,
                                onToggle = { enabled ->
                                    scope.launch {
                                        containerRepository.toggleMount(activeContainer.id, mount.id, enabled)
                                        pendingMountRestartContainerId = activeContainer.id
                                    }
                                },
                                onEdit = {
                                    editingMount = mount
                                    showMountEditorDialog = true
                                },
                                onDelete = {
                                    scope.launch {
                                        containerRepository.removeMount(activeContainer.id, mount.id)
                                        pendingMountRestartContainerId = activeContainer.id
                                    }
                                },
                            )
                        }
                    }
                }

                // Persistent rootfs cache & offline component package management
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    SmallTitle(
                        text = "本地本体缓存与离线包",
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val cacheInfo = cachedRootfs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Ubuntu 24.04 本体缓存",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    StatusPill(
                                        text = if (cacheInfo != null) {
                                            formatBytes(cacheInfo.sizeBytes)
                                        } else {
                                            "未缓存"
                                        },
                                        color = if (cacheInfo != null) {
                                            AgySemanticColors.runningColor()
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                    )
                                }
                                Text(
                                    text = if (cacheInfo != null) {
                                        "来源：${cacheInfo.sourceLabel} · 新建容器直接复用，无需重复下载"
                                    } else {
                                        "首次在线部署或导入离线包后自动保存至本地缓存目录"
                                    },
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    lineHeight = 15.sp,
                                )
                            }
                            if (cacheInfo != null) {
                                HyperOsInlineAction(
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
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        val profiles = InstallProfile.entries
                        WindowDropdownPreference(
                            items = profiles.map { it.displayName },
                            selectedIndex = profiles.indexOf(offlineTargetProfile).coerceAtLeast(0),
                            title = "基础环境方案",
                            summary = offlineTargetProfile.subtitle,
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
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = "导入离线组件包 (.tar.gz / .tar.xz / .zip)",
                            summary = "为「${activeContainer.name}」导入 Ubuntu arm64 rootfs 或完整离线包",
                            startAction = {
                                Icon(
                                    imageVector = MiuixIcons.Download,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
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
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "当前预设包含组件 (${offlineTargetProfile.defaultPackages.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                offlineTargetProfile.defaultPackages.forEach { pkg ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MiuixTheme.colorScheme.surface)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = pkg,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    moreActionsCandidate?.let { target ->
        val latestStatus = statuses[target.id] ?: ContainerStatus(containerId = target.id)
        val isInstalled = target.rootfsInstalled ||
            latestStatus.state == ContainerState.RUNNING ||
            latestStatus.state == ContainerState.STOPPED ||
            latestStatus.state == ContainerState.REPAIRING
        val canDelete = containers.size > 1

        WindowDialog(
            show = true,
            title = "更多操作（${target.name}）",
            summary = "维护当前容器或刷新已缓存的 Agent 状态",
            onDismissRequest = { moreActionsCandidate = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    if (isInstalled) {
                        ContainerMoreActionRow(
                            icon = MiuixIcons.Tune,
                            title = "修复容器环境",
                            subtitle = "修复 DNS、权限、依赖并补全已选 Agent",
                            onClick = {
                                moreActionsCandidate = null
                                launchRepairContainer(target)
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        ContainerMoreActionRow(
                            icon = MiuixIcons.Refresh,
                            title = "重新检测已安装 Agent",
                            subtitle = "重新扫描容器内 Agent 并更新本地缓存",
                            onClick = {
                                moreActionsCandidate = null
                                scope.launch {
                                    val refreshed = containerManager.refreshContainerStatus(
                                        containerId = target.id,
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
                    }
                    if (!isInstalled && !canDelete) {
                        Text(
                            text = "当前容器尚未部署且为唯一容器，请先点击「部署」完成初始化。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                    if (canDelete) {
                        if (isInstalled) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        }
                        ContainerMoreActionRow(
                            icon = MiuixIcons.Delete,
                            title = "删除容器",
                            subtitle = "永久移除该容器 rootfs（不影响共享目录）",
                            tint = AgySemanticColors.errorColor(),
                            onClick = {
                                moreActionsCandidate = null
                                deleteCandidate = target
                            },
                        )
                    }
                }
                Button(
                    onClick = { moreActionsCandidate = null },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    agentManagerCandidate?.let { target ->
        val latestStatus = statuses[target.id] ?: ContainerStatus(containerId = target.id)
        val effectiveInstalled = if (latestStatus.effectiveInstalledAgents().isNotEmpty()) {
            latestStatus.effectiveInstalledAgents()
        } else {
            target.effectiveCachedAgents()
        }
        AgentInstallDialog(
            container = target,
            installedAgentIds = effectiveInstalled,
            onDismiss = { agentManagerCandidate = null },
            onLaunchAgent = { agentId ->
                agentManagerCandidate = null
                onOpenInTerminal(target.id, agentId)
            },
            onInstallSelected = { chosenAgents ->
                agentManagerCandidate = null
                startInstallAgents(target, chosenAgents)
            },
        )
    }

    if (showMountEditorDialog && activeContainer != null) {
        MountEditorDialog(
            existing = editingMount,
            onDismiss = { showMountEditorDialog = false },
            onSave = { saved ->
                showMountEditorDialog = false
                scope.launch {
                    if (editingMount == null) {
                        containerRepository.addMount(activeContainer.id, saved)
                    } else {
                        containerRepository.updateMount(activeContainer.id, saved)
                    }
                    pendingMountRestartContainerId = activeContainer.id
                }
            },
        )
    }

    if (showSharedPathEditorDialog) {
        val guestPathState = rememberTextFieldState(
            crossContainerShare.guestPath.ifBlank { CrossContainerShareConfig.DEFAULT_GUEST_PATH },
        )
        var pathErr by remember { mutableStateOf<String?>(null) }
        WindowDialog(
            show = true,
            title = "修改多容器共享路径",
            summary = "所有容器将统一挂载到该容器内路径，并导出 AGYCLI_SHARED_DIR 环境变量",
            onDismissRequest = { showSharedPathEditorDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = guestPathState,
                    label = "容器内共享路径 (默认 /root/containers-shared)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                pathErr?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = AgySemanticColors.errorColor())
                }
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "保存",
                    onNegative = { showSharedPathEditorDialog = false },
                    onPositive = {
                        val cleaned = guestPathState.text.toString().trim()
                        val segments = cleaned.split('/').filter { it.isNotEmpty() }
                        if (!cleaned.startsWith("/") || cleaned == "/" || segments.any { it == ".." }) {
                            pathErr = "请输入合法的绝对子路径（如 /root/containers-shared），不能为 / 或包含 .."
                            return@DialogActionFooter
                        }
                        showSharedPathEditorDialog = false
                        onUpdateCrossContainerShare(crossContainerShare.copy(guestPath = cleaned))
                        pendingSharedRestartBanner = true
                    },
                )
            }
        }
    }

    renameCandidate?.let { target ->
        val nameState = rememberTextFieldState(target.name)
        var renameErr by remember { mutableStateOf<String?>(null) }
        WindowDialog(
            show = true,
            title = "重命名容器",
            summary = "仅修改显示名称，不影响容器目录与正在运行的终端会话",
            onDismissRequest = { renameCandidate = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = nameState,
                    label = "新容器名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                renameErr?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = AgySemanticColors.errorColor())
                }
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "保存",
                    onNegative = { renameCandidate = null },
                    onPositive = {
                        val nextName = nameState.text.toString().trim()
                        if (nextName.isEmpty()) {
                            renameErr = "容器名称不能为空"
                            return@DialogActionFooter
                        }
                        val targetId = target.id
                        renameCandidate = null
                        scope.launch {
                            containerRepository.renameContainer(targetId, nextName)
                        }
                    },
                )
            }
        }
    }

    deleteCandidate?.let { target ->
        WindowDialog(
            show = true,
            title = "删除容器「${target.name}」",
            summary = "此操作将永久删除容器根目录 (${formatBytes(statuses[target.id]?.diskUsageBytes ?: 0L)})，不会删除宿主机共享目录与多容器共享目录中的文件。",
            onDismissRequest = { deleteCandidate = null },
        ) {
            DialogActionFooter(
                negativeText = "取消",
                positiveText = "确认删除",
                destructivePositive = true,
                onNegative = { deleteCandidate = null },
                onPositive = {
                    val id = target.id
                    deleteCandidate = null
                    onDeleteContainer(id)
                },
            )
        }
    }

    if (showSetupDialog) {
        WindowDialog(
            show = true,
            title = setupDialogTitle,
            summary = activeSetupProgress.message.ifBlank { "准备中..." },
            onDismissRequest = {
                if (activeSetupProgress.phase == SetupPhase.COMPLETED || activeSetupProgress.phase == SetupPhase.FAILED) {
                    showSetupDialog = false
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(
                    progress = { activeSetupProgress.progressFraction.coerceIn(0f, 1f) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = activeSetupProgress.phase.name,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = "${(activeSetupProgress.progressFraction * 100).toInt()}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
                val logScrollState = rememberScrollState()
                LaunchedEffect(setupLogs.size) {
                    if (setupLogs.isNotEmpty()) {
                        logScrollState.animateScrollTo(logScrollState.maxValue)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .verticalScroll(logScrollState)
                        .padding(10.dp),
                ) {
                    Text(
                        text = setupLogs.joinToString("\n").ifBlank { "正在初始化..." },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 15.sp,
                    )
                }
                val finished = activeSetupProgress.phase == SetupPhase.COMPLETED ||
                    activeSetupProgress.phase == SetupPhase.FAILED
                Button(
                    onClick = { showSetupDialog = false },
                    enabled = finished,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (finished) "完成" else "部署进行中...", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    if (showRepairDialog) {
        WindowDialog(
            show = true,
            title = "修复容器环境（$repairTargetName）",
            summary = if (isRepairing) {
                "正在修复 PRoot 基础环境与已选 AI Agent..."
            } else {
                repairResult?.summary ?: "操作完成"
            },
            onDismissRequest = { if (!isRepairing) showRepairDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isRepairing) {
                    LinearProgressIndicator()
                }
                val repairScrollState = rememberScrollState()
                LaunchedEffect(repairLogs.size) {
                    if (repairLogs.isNotEmpty()) {
                        repairScrollState.animateScrollTo(repairScrollState.maxValue)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .verticalScroll(repairScrollState)
                        .padding(10.dp),
                ) {
                    Text(
                        text = repairLogs.joinToString("\n").ifBlank { "准备执行 repair_container.sh..." },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 15.sp,
                    )
                }
                Button(
                    onClick = { showRepairDialog = false },
                    enabled = !isRepairing,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isRepairing) "修复进行中..." else "完成", style = MiuixTheme.textStyles.button)
                }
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
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isActive) 1.5.dp else 0.dp,
                color = if (isActive) MiuixTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(16.dp),
            ),
        insideMargin = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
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
                            imageVector = MiuixIcons.Edit,
                            contentDescription = "重命名容器",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(14.dp),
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

        // Auto-detected AI Agent chips (distinct brand icons & labels; clickable to launch or install)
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
                        imageVector = MiuixIcons.Add,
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
                            imageVector = MiuixIcons.Add,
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

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(10.dp))

        // HyperOS horizontal icon-action dock (40.dp circles + crisp 11.sp single-line labels)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isInstalled) {
                ContainerDockAction(
                    icon = MiuixIcons.Download,
                    label = "部署",
                    isPrimary = true,
                    onClick = onInstallOnline,
                )
                ContainerDockAction(
                    icon = MiuixIcons.Settings,
                    label = "设置",
                    onClick = onOpenSettings,
                )
                ContainerDockAction(
                    icon = MiuixIcons.More,
                    label = "更多",
                    onClick = onOpenMore,
                )
            } else {
                ContainerDockAction(
                    icon = TerminalTabIcon,
                    label = "终端",
                    isPrimary = true,
                    onClick = { onOpenTerminal(null) },
                )
                when {
                    installedAgentSpecs.isEmpty() -> {
                        ContainerDockAction(
                            icon = MiuixIcons.Add,
                            label = "装Agent",
                            tintOverride = MiuixTheme.colorScheme.primary,
                            onClick = onManageAgents,
                        )
                    }
                    installedAgentSpecs.size == 1 -> {
                        val only = installedAgentSpecs.first()
                        ContainerDockAction(
                            icon = agentIconFor(only.id),
                            label = only.shortName,
                            tintOverride = agentColorFor(only.id),
                            onClick = { onOpenTerminal(only.id) },
                        )
                    }
                    else -> {
                        ContainerDockAction(
                            icon = GenericAgentIcon,
                            label = "Agent",
                            tintOverride = MiuixTheme.colorScheme.primary,
                            onClick = onManageAgents,
                        )
                    }
                }
                ContainerDockAction(
                    icon = MiuixIcons.Folder,
                    label = "文件",
                    onClick = onOpenFiles,
                )
                ContainerDockAction(
                    icon = MiuixIcons.Settings,
                    label = "设置",
                    onClick = onOpenSettings,
                )
                ContainerDockAction(
                    icon = if (isRunning) MiuixIcons.Pause else MiuixIcons.Play,
                    label = if (isRunning) "停止" else "启动",
                    onClick = if (isRunning) onStop else onStart,
                )
                ContainerDockAction(
                    icon = MiuixIcons.More,
                    label = "更多",
                    onClick = onOpenMore,
                )
            }
        }
    }
}

@Composable
private fun ContainerMoreActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val resolvedTint = tint ?: MiuixTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = resolvedTint,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun ContainerDockAction(
    icon: ImageVector,
    label: String,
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
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(19.dp),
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

@Composable
private fun MountBindingRow(
    mount: MountBinding,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = MiuixIcons.Folder,
            contentDescription = null,
            tint = if (mount.enabled) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = mount.label.ifBlank { "自定义目录" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                if (mount.isDefault) {
                    StatusPill(text = "默认", color = MiuixTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${mount.hostPath}\n→ ${mount.guestPath}",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                lineHeight = 15.sp,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                imageVector = MiuixIcons.Edit,
                contentDescription = "编辑挂载",
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (!mount.isDefault) {
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = MiuixIcons.Delete,
                    contentDescription = "删除挂载",
                    tint = AgySemanticColors.errorColor(),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Switch(
            checked = mount.enabled,
            onCheckedChange = onToggle,
        )
    }
}

@Composable
private fun AgentInstallDialog(
    container: ContainerConfig,
    installedAgentIds: Set<String>,
    onDismiss: () -> Unit,
    onLaunchAgent: (agentId: String) -> Unit,
    onInstallSelected: (List<String>) -> Unit,
) {
    val missingSpecs = AgentRegistry.ALL.filter { it.id !in installedAgentIds }
    var chosenToInstall by remember(container.id, installedAgentIds) {
        mutableStateOf(
            if (installedAgentIds.isEmpty()) {
                listOf(AgentRegistry.ID_AGY)
            } else {
                emptyList()
            },
        )
    }

    WindowDialog(
        show = true,
        title = if (installedAgentIds.isEmpty()) {
            "安装 AI Agent（${container.name}）"
        } else {
            "管理 AI Agent（${container.name}）"
        },
        summary = if (installedAgentIds.isEmpty()) {
            "当前容器尚未安装 AI Agent，勾选下方 CLI 工具即可一键自动安装"
        } else {
            "点击已安装的 Agent 可直接进入终端运行，也可勾选安装其他 CLI 工具"
        },
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AgentRegistry.ALL.forEachIndexed { idx, spec ->
                        val isInstalled = spec.id in installedAgentIds
                        val isChecked = spec.id in chosenToInstall
                        val brandColor = Color(spec.accentColorArgb)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isInstalled) {
                                        onLaunchAgent(spec.id)
                                    } else {
                                        chosenToInstall = if (isChecked) {
                                            chosenToInstall - spec.id
                                        } else {
                                            AgentRegistry.normalizeIds(chosenToInstall + spec.id)
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AgentIconBadge(spec = spec, sizeDp = 34.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = spec.displayName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    StatusPill(text = spec.command, color = brandColor)
                                }
                                Text(
                                    text = spec.subtitle,
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    lineHeight = 14.sp,
                                )
                            }
                            if (isInstalled) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(brandColor.copy(alpha = 0.16f))
                                        .clickable { onLaunchAgent(spec.id) }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = "启动",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = brandColor,
                                    )
                                }
                            } else {
                                Switch(
                                    checked = isChecked,
                                    onCheckedChange = { on ->
                                        chosenToInstall = if (on) {
                                            AgentRegistry.normalizeIds(chosenToInstall + spec.id)
                                        } else {
                                            chosenToInstall - spec.id
                                        }
                                    },
                                )
                            }
                        }
                        if (idx < AgentRegistry.ALL.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                        }
                    }
                }
            }

            if (missingSpecs.isEmpty()) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("关闭", style = MiuixTheme.textStyles.button)
                }
            } else {
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = if (chosenToInstall.isEmpty()) {
                        "请选择 Agent"
                    } else {
                        "安装所选 (${chosenToInstall.size})"
                    },
                    positiveEnabled = chosenToInstall.isNotEmpty(),
                    onNegative = onDismiss,
                    onPositive = { onInstallSelected(chosenToInstall) },
                )
            }
        }
    }
}

@Composable
private fun MountEditorDialog(
    existing: MountBinding?,
    onDismiss: () -> Unit,
    onSave: (MountBinding) -> Unit,
) {
    val labelState = rememberTextFieldState(existing?.label ?: "自定义目录")
    val hostPathState = rememberTextFieldState(existing?.hostPath ?: "/storage/emulated/0/Documents")
    val guestPathState = rememberTextFieldState(existing?.guestPath ?: "/root/docs")
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            val resolved = PermissionHelpers.resolveTreeUriToHostPath(uri)
            if (resolved != null) {
                hostPathState.edit {
                    replace(0, length, resolved)
                }
                errorMsg = null
            } else {
                errorMsg = "无法解析所选 SAF 路径，请手动输入 /storage/emulated/0/... 路径"
            }
        }
    }

    WindowDialog(
        show = true,
        title = if (existing == null) "添加共享目录挂载" else "编辑挂载路径",
        summary = "配置 Android 宿主机目录到容器内部路径的 PRoot 绑定",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
                state = labelState,
                label = "备注名称",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    state = hostPathState,
                    label = "宿主机路径 (/storage/emulated/0/...)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    enabled = existing?.isDefault != true,
                    modifier = Modifier.weight(1f),
                )
                if (existing?.isDefault != true) {
                    TextButton(
                        text = "选择",
                        onClick = { folderPicker.launch(null) },
                    )
                }
            }
            TextField(
                state = guestPathState,
                label = "容器内挂载路径 (例如 /root/workspace)",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            errorMsg?.let { err ->
                Text(text = err, fontSize = 12.sp, color = AgySemanticColors.errorColor())
            }
            DialogActionFooter(
                negativeText = "取消",
                positiveText = "保存",
                onNegative = onDismiss,
                onPositive = {
                    val host = hostPathState.text.toString().trim()
                    val guest = guestPathState.text.toString().trim()
                    val guestSegments = guest.split('/').filter { it.isNotEmpty() }
                    if (!host.startsWith("/") || !guest.startsWith("/")) {
                        errorMsg = "宿主机路径和容器内路径都必须以 / 开头"
                        return@DialogActionFooter
                    }
                    if (guest == "/" || guestSegments.any { it == ".." }) {
                        errorMsg = "容器内挂载路径不能为 / 或包含 .."
                        return@DialogActionFooter
                    }
                    onSave(
                        MountBinding(
                            id = existing?.id ?: "mnt-${UUID.randomUUID().toString().take(8)}",
                            hostPath = host,
                            guestPath = guest,
                            label = labelState.text.toString().trim(),
                            enabled = existing?.enabled ?: true,
                            readOnly = existing?.readOnly ?: false,
                            isDefault = existing?.isDefault ?: false,
                        ),
                    )
                },
            )
        }
    }
}
