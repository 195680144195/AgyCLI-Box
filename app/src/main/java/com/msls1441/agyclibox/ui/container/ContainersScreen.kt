package com.msls1441.agyclibox.ui.container

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.MountBinding
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.model.RepairResult
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.ui.components.ContainerStateBadge
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.HyperOsInlineAction
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.TerminalTabIcon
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
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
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
    onOpenInTerminal: (containerId: String, launchAgy: Boolean) -> Unit,
    onRestartSessionsForContainer: (containerId: String) -> Unit,
    onRestartAllSessions: () -> Unit,
    onStartContainer: (containerId: String) -> Unit,
    onStopContainer: (containerId: String) -> Unit,
    onDeleteContainer: (containerId: String) -> Unit,
    onUpdateCrossContainerShare: (CrossContainerShareConfig) -> Unit,
    onOpenFileBrowser: (containerId: String?, initialPath: String?) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var deleteCandidate by remember { mutableStateOf<ContainerConfig?>(null) }
    var showMountEditorDialog by remember { mutableStateOf(false) }
    var editingMount by remember { mutableStateOf<MountBinding?>(null) }
    var showSharedPathEditorDialog by remember { mutableStateOf(false) }
    var pendingMountRestartContainerId by remember { mutableStateOf<String?>(null) }
    var pendingSharedRestartBanner by remember { mutableStateOf(false) }

    // Active setup/import job modal
    var showSetupDialog by remember { mutableStateOf(false) }
    var activeSetupProgress by remember { mutableStateOf(SetupProgress()) }
    val setupLogs = remember { mutableStateListOf<String>() }
    var offlineTargetProfile by remember(activeContainer?.id, activeContainer?.installProfile) {
        mutableStateOf(activeContainer?.installProfile ?: InstallProfile.MINIMAL)
    }

    // Active repair / agy install modal
    var showRepairDialog by remember { mutableStateOf(false) }
    var isRepairing by remember { mutableStateOf(false) }
    var repairTargetName by remember { mutableStateOf("") }
    var repairResult by remember { mutableStateOf<RepairResult?>(null) }
    val repairLogs = remember { mutableStateListOf<String>() }

    fun launchRepairOrInstallAgy(target: ContainerConfig) {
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
            containerManager.refreshContainerStatus(target.id)
        }
    }

    fun beginSetupDialog(containerId: String, isOffline: Boolean) {
        setupLogs.clear()
        activeSetupProgress = SetupProgress(
            containerId = containerId,
            phase = SetupPhase.PREPARING,
            message = "准备中...",
            isOfflineImport = isOffline,
        )
        showSetupDialog = true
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
            beginSetupDialog(target.id, isOffline = true)
            scope.launch {
                containerManager.importOfflinePackage(
                    containerId = target.id,
                    spec = spec,
                    profileOverride = offlineTargetProfile,
                ).collect { progress ->
                    activeSetupProgress = progress
                    progress.logLine?.let { setupLogs += it }
                }
            }
        }
    }

    LaunchedEffect(containers.size) {
        containers.forEach { container ->
            containerManager.refreshContainerStatus(container.id)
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
                        onClick = { showCreateDialog = true },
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
                val status = statuses[container.id] ?: ContainerStatus(containerId = container.id)
                val isActive = container.id == activeContainer?.id
                ContainerItemCard(
                    container = container,
                    status = status,
                    isActive = isActive,
                    canDelete = containers.size > 1,
                    onStart = {
                        onStartContainer(container.id)
                    },
                    onStop = {
                        onStopContainer(container.id)
                    },
                    onInstallOnline = {
                        beginSetupDialog(container.id, isOffline = false)
                        scope.launch {
                            containerManager.setupContainerOnline(container.id).collect { progress ->
                                activeSetupProgress = progress
                                progress.logLine?.let { setupLogs += it }
                            }
                        }
                    },
                    onRepairOrInstallAgy = { launchRepairOrInstallAgy(container) },
                    onRename = { renameCandidate = container },
                    onOpenFiles = { onOpenFileBrowser(container.id, null) },
                    onOpenTerminal = { launchAgy ->
                        onOpenInTerminal(container.id, launchAgy)
                    },
                    onDelete = { deleteCandidate = container },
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

                // Offline component package import & preinstalled profile management
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    SmallTitle(
                        text = "离线组件包与预装配置",
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val profiles = InstallProfile.entries
                        WindowDropdownPreference(
                            items = profiles.map { it.displayName },
                            selectedIndex = profiles.indexOf(offlineTargetProfile).coerceAtLeast(0),
                            title = "预装包配置方案",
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

    if (showCreateDialog) {
        CreateContainerDialog(
            show = true,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, profile, mirror, customUrl, startSetupNow ->
                showCreateDialog = false
                scope.launch {
                    val created = containerManager.createContainer(
                        name = name,
                        profile = profile,
                        mirrorSource = mirror,
                        customMirrorUrl = customUrl,
                        activate = true,
                    )
                    if (startSetupNow) {
                        beginSetupDialog(created.id, isOffline = false)
                        containerManager.setupContainerOnline(created.id, profile).collect { progress ->
                            activeSetupProgress = progress
                            progress.logLine?.let { setupLogs += it }
                        }
                    }
                }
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
            title = if (activeSetupProgress.isOfflineImport) "导入离线组件包" else "部署容器环境",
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
            title = "修复 / 安装 agy（$repairTargetName）",
            summary = if (isRepairing) {
                "正在修复环境并检查安装 Google Antigravity CLI..."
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
    canDelete: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onInstallOnline: () -> Unit,
    onRepairOrInstallAgy: () -> Unit,
    onRename: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenTerminal: (launchAgy: Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val isInstalled = container.rootfsInstalled ||
        status.state == ContainerState.RUNNING ||
        status.state == ContainerState.STOPPED ||
        status.state == ContainerState.REPAIRING
    val isRunning = status.state == ContainerState.RUNNING
    val agyReady = status.agyInstalled || container.agyInstalled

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

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "占用：${formatBytes(status.diskUsageBytes)}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = "镜像：${container.mirrorSource.displayName}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            StatusPill(
                text = if (agyReady) "agy 就绪" else "agy 未安装",
                color = if (agyReady) AgySemanticColors.runningColor() else AgySemanticColors.warningColor(),
            )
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
            } else {
                ContainerDockAction(
                    icon = TerminalTabIcon,
                    label = "终端",
                    isPrimary = true,
                    onClick = { onOpenTerminal(false) },
                )
                if (agyReady) {
                    ContainerDockAction(
                        icon = MiuixIcons.Play,
                        label = "Agy",
                        onClick = { onOpenTerminal(true) },
                    )
                }
                ContainerDockAction(
                    icon = MiuixIcons.Folder,
                    label = "文件",
                    onClick = onOpenFiles,
                )
                ContainerDockAction(
                    icon = MiuixIcons.Tune,
                    label = if (agyReady) "修复" else "装Agy",
                    onClick = onRepairOrInstallAgy,
                )
                ContainerDockAction(
                    icon = if (isRunning) MiuixIcons.Pause else MiuixIcons.Play,
                    label = if (isRunning) "停止" else "启动",
                    onClick = if (isRunning) onStop else onStart,
                )
            }

            if (canDelete) {
                ContainerDockAction(
                    icon = MiuixIcons.Delete,
                    label = "删除",
                    tintOverride = AgySemanticColors.errorColor(),
                    onClick = onDelete,
                )
            }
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
private fun CreateContainerDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, profile: InstallProfile, mirror: MirrorSource, customUrl: String, startSetupNow: Boolean) -> Unit,
) {
    val nameState = rememberTextFieldState("Ubuntu Dev")
    val customMirrorState = rememberTextFieldState("")
    var profile by remember { mutableStateOf(InstallProfile.MINIMAL) }
    var mirror by remember { mutableStateOf(MirrorSource.TUNA) }
    var startSetupNow by remember { mutableStateOf(true) }

    WindowDialog(
        show = show,
        title = "新建 PRoot 容器",
        summary = "创建独立隔离的 Ubuntu 24.04 arm64 运行环境",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
                state = nameState,
                label = "容器名称",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                val profiles = InstallProfile.entries
                WindowDropdownPreference(
                    items = profiles.map { it.displayName },
                    selectedIndex = profiles.indexOf(profile).coerceAtLeast(0),
                    title = "预装包方案",
                    onSelectedIndexChange = { profile = profiles[it] },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                val mirrors = MirrorSource.entries
                WindowDropdownPreference(
                    items = mirrors.map { it.displayName },
                    selectedIndex = mirrors.indexOf(mirror).coerceAtLeast(0),
                    title = "APT 镜像源",
                    onSelectedIndexChange = { mirror = mirrors[it] },
                )
            }
            if (mirror == MirrorSource.CUSTOM) {
                TextField(
                    state = customMirrorState,
                    label = "自定义镜像源 URL",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("创建后立即在线下载安装", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
                Switch(checked = startSetupNow, onCheckedChange = { startSetupNow = it })
            }
            Spacer(modifier = Modifier.height(4.dp))
            DialogActionFooter(
                negativeText = "取消",
                positiveText = "创建",
                onNegative = onDismiss,
                onPositive = {
                    onCreate(
                        nameState.text.toString().trim().ifEmpty { "Ubuntu 24.04" },
                        profile,
                        mirror,
                        customMirrorState.text.toString(),
                        startSetupNow,
                    )
                },
            )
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
