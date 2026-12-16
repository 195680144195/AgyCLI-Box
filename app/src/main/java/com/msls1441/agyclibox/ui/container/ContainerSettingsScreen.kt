package com.msls1441.agyclibox.ui.container

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.engine.MirrorSyncManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.AgentSpec
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.MountBinding
import com.msls1441.agyclibox.model.SetupPhase
import com.msls1441.agyclibox.model.SetupProgress
import com.msls1441.agyclibox.terminal.TerminalKeySequences
import com.msls1441.agyclibox.ui.components.AgentIconBadge
import com.msls1441.agyclibox.ui.components.AgentStatusChip
import com.msls1441.agyclibox.ui.components.ContainerStateBadge
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.HyperOsInlineAction
import com.msls1441.agyclibox.ui.components.StatusPill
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
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.util.UUID

/**
 * Dedicated per-container Settings screen hosting:
 * - Basic container info, rename, active container toggle, cached Agent scan & manual rescan
 * - Per-container auto-launch Agent & per-Agent custom CLI launch arguments
 * - Multi-Agent config file editors (`agy`, `codex`, `claude`)
 * - Per-container APT mirror bidirectional sync & install profile
 * - Per-container shared directory mounts
 * - Maintenance actions (repair, clone, delete)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContainerSettingsScreen(
    container: ContainerConfig?,
    status: ContainerStatus,
    isActiveContainer: Boolean,
    canDelete: Boolean,
    legacyGlobalAgyArgs: String,
    containerRepository: ContainerRepository,
    containerManager: ContainerManager,
    mirrorSyncManager: MirrorSyncManager,
    onOpenAgentConfigEditor: (containerId: String, agentId: String) -> Unit,
    onOpenAgentManager: (ContainerConfig) -> Unit,
    onLaunchAgentInTerminal: (containerId: String, agentId: String) -> Unit,
    onRestartContainerSessions: (containerId: String) -> Unit,
    onRepairContainer: (ContainerConfig) -> Unit,
    onDeleteContainer: (containerId: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = true) { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showRenameDialog by remember { mutableStateOf(false) }
    var editingArgsAgent by remember { mutableStateOf<AgentSpec?>(null) }
    var showCustomMirrorDialog by remember { mutableStateOf(false) }
    var showMirrorSyncDialog by remember { mutableStateOf(false) }
    var isSyncingMirror by remember { mutableStateOf(false) }
    var mirrorSyncFailed by remember { mutableStateOf(false) }
    var mirrorSyncTitle by remember { mutableStateOf("同步 APT 镜像源") }
    val mirrorSyncLogs = remember { mutableStateListOf<String>() }

    var showMountEditorDialog by remember { mutableStateOf(false) }
    var editingMount by remember { mutableStateOf<MountBinding?>(null) }
    var pendingMountRestartBanner by remember { mutableStateOf(false) }

    var showCloneDialog by remember { mutableStateOf(false) }
    var showCloneProgressDialog by remember { mutableStateOf(false) }
    var cloneProgress by remember { mutableStateOf(SetupProgress()) }
    val cloneLogs = remember { mutableStateListOf<String>() }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var isRescanningAgents by remember { mutableStateOf(false) }

    fun triggerMirrorSync(target: ContainerConfig, mirror: MirrorSource, customUrl: String) {
        scope.launch {
            mirrorSyncLogs.clear()
            mirrorSyncTitle = "同步镜像源：${mirror.displayName}"
            isSyncingMirror = true
            mirrorSyncFailed = false
            showMirrorSyncDialog = true
            val res = mirrorSyncManager.updateAndSyncMirror(
                containerId = target.id,
                mirrorSource = mirror,
                customMirrorUrl = customUrl,
                runAptUpdate = true,
                onLog = { line -> scope.launch { mirrorSyncLogs += line } },
            )
            isSyncingMirror = false
            if (res.isFailure) {
                mirrorSyncFailed = true
                mirrorSyncLogs += "[Error] ${res.exceptionOrNull()?.message ?: "Sync failed"}"
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "容器设置",
                subtitle = container?.name ?: "容器已不存在",
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        if (container == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "该容器已被删除",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            val isInstalled = container.rootfsInstalled ||
                status.state == ContainerState.RUNNING ||
                status.state == ContainerState.STOPPED ||
                status.state == ContainerState.REPAIRING
            val installedAgentIds = if (status.effectiveInstalledAgents().isNotEmpty()) {
                status.effectiveInstalledAgents()
            } else {
                container.effectiveCachedAgents()
            }
            val installedAgentSpecs = AgentRegistry.ALL.filter { it.id in installedAgentIds }
            val effectiveDiskBytes = status.diskUsageBytes.takeIf { it > 0L } ?: container.cachedDiskUsageBytes

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Container Overview & Cached Agent Detection
                item { SmallTitle(text = "基本信息与已装 Agent") }
                item {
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
                                        text = container.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    if (isActiveContainer) {
                                        StatusPill(text = "主容器", color = MiuixTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${container.distroName} (${container.arch}) · ${container.installProfile.displayName} · 占用 ${formatBytes(effectiveDiskBytes)}",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            ContainerStateBadge(state = status.state)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!isInstalled) {
                                StatusPill(
                                    text = "尚未部署 rootfs",
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            } else if (installedAgentSpecs.isEmpty()) {
                                StatusPill(
                                    text = "当前未安装 AI Agent（点击下方可安装）",
                                    color = AgySemanticColors.warningColor(),
                                )
                            } else {
                                installedAgentSpecs.forEach { spec ->
                                    AgentStatusChip(
                                        spec = spec,
                                        suffix = "就绪",
                                        onClick = {
                                            onClose()
                                            onLaunchAgentInTerminal(container.id, spec.id)
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isActiveContainer) {
                                HyperOsInlineAction(
                                    text = "设为主容器",
                                    onClick = {
                                        scope.launch {
                                            containerManager.switchContainer(container.id)
                                            Toast.makeText(context, "已将「${container.name}」设为主容器", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                            }
                            HyperOsInlineAction(
                                text = "重命名",
                                onClick = { showRenameDialog = true },
                            )
                            if (isInstalled) {
                                HyperOsInlineAction(
                                    text = if (isRescanningAgents) "检测中..." else "重新检测",
                                    onClick = {
                                        if (isRescanningAgents) return@HyperOsInlineAction
                                        isRescanningAgents = true
                                        scope.launch {
                                            val refreshed = containerManager.refreshContainerStatus(
                                                containerId = container.id,
                                                forceRescanAgents = true,
                                                forceRecalcDisk = true,
                                            )
                                            isRescanningAgents = false
                                            val labels = refreshed.installedAgents
                                                .mapNotNull { AgentRegistry.findById(it)?.shortName }
                                            val msg = if (labels.isEmpty()) {
                                                "检测完成：未检测到已安装的 AI Agent"
                                            } else {
                                                "检测完成并已缓存：${labels.joinToString(" / ")}"
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                                HyperOsInlineAction(
                                    text = "管理 Agent",
                                    onClick = { onOpenAgentManager(container) },
                                )
                            }
                        }
                    }
                }

                // 2. Per-Container Launch Behavior & Custom CLI Launch Args
                item { SmallTitle(text = "启动行为与自定义启动参数") }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val autoOptions = listOf("" to "不自动启动（仅进入 bash）") +
                            AgentRegistry.ALL.map { it.id to "${it.displayName} (${it.command})" }
                        val currentAutoIdx = autoOptions
                            .indexOfFirst { it.first == container.autoLaunchAgentId.lowercase() }
                            .coerceAtLeast(0)
                        WindowDropdownPreference(
                            items = autoOptions.map { it.second },
                            selectedIndex = currentAutoIdx,
                            title = "打开终端自动启动 Agent",
                            summary = if (currentAutoIdx == 0) {
                                "新建此容器终端会话时仅启动 bash 命令行"
                            } else {
                                "新建此容器终端且对应 Agent 已安装时自动执行启动命令"
                            },
                            onSelectedIndexChange = { idx ->
                                val chosenId = autoOptions[idx].first
                                scope.launch {
                                    containerRepository.updateAgentLaunchConfig(
                                        containerId = container.id,
                                        autoLaunchAgentId = chosenId,
                                        agentLaunchArgs = container.agentLaunchArgs,
                                    )
                                }
                            },
                        )

                        AgentRegistry.ALL.forEach { spec ->
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val args = container.effectiveLaunchArgsFor(spec.id, legacyGlobalAgyArgs)
                            val preview = TerminalKeySequences.buildAgentLaunchCommand(spec.command, args).trimEnd('\r')
                            ArrowPreference(
                                title = "${spec.shortName} 启动参数",
                                summary = "当前命令：$preview",
                                startAction = {
                                    AgentIconBadge(spec = spec, sizeDp = 30.dp)
                                },
                                onClick = { editingArgsAgent = spec },
                            )
                        }
                    }
                }

                // 3. Multi-Agent Config File Editors (agy / codex / claude)
                item { SmallTitle(text = "Agent 配置文件编辑器") }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        AgentRegistry.ALL.forEachIndexed { idx, spec ->
                            if (idx > 0) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            val configPathHint = when (spec.id) {
                                AgentRegistry.ID_CODEX -> "~/.codex/config.toml · 沙箱、审批、模型与 TOML 源码"
                                AgentRegistry.ID_CLAUDE -> "~/.claude/settings.json · 权限、模型、API 与 JSON 源码"
                                else -> "~/.gemini/antigravity-cli/settings.json · 权限、模型与外观"
                            }
                            val installedTag = if (spec.id in installedAgentIds) "（已安装）" else ""
                            ArrowPreference(
                                title = "${spec.displayName} 配置$installedTag",
                                summary = if (isInstalled) configPathHint else "请先部署容器后再编辑配置文件",
                                startAction = {
                                    AgentIconBadge(spec = spec, sizeDp = 30.dp)
                                },
                                enabled = isInstalled,
                                onClick = { onOpenAgentConfigEditor(container.id, spec.id) },
                            )
                        }
                    }
                }

                // 4. Per-Container APT Mirror & Install Profile
                item { SmallTitle(text = "软件源与基础方案") }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val mirrors = MirrorSource.entries
                        val currentMirror = container.mirrorSource
                        val currentCustomUrl = container.customMirrorUrl
                        WindowDropdownPreference(
                            items = mirrors.map { it.displayName },
                            selectedIndex = mirrors.indexOf(currentMirror).coerceAtLeast(0),
                            title = "Ubuntu APT 镜像源（双向同步）",
                            summary = currentMirror.resolveAptBaseUrl(currentCustomUrl),
                            onSelectedIndexChange = { idx ->
                                val chosen = mirrors[idx]
                                if (chosen == MirrorSource.CUSTOM) {
                                    showCustomMirrorDialog = true
                                } else {
                                    triggerMirrorSync(container, chosen, currentCustomUrl)
                                }
                            },
                        )
                        if (currentMirror == MirrorSource.CUSTOM) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "自定义镜像源 URL",
                                summary = currentCustomUrl.ifBlank { "点击配置 Ubuntu Ports URL" },
                                onClick = { showCustomMirrorDialog = true },
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        val profiles = InstallProfile.entries
                        WindowDropdownPreference(
                            items = profiles.map { it.displayName },
                            selectedIndex = profiles.indexOf(container.installProfile).coerceAtLeast(0),
                            title = "基础环境方案",
                            summary = container.installProfile.subtitle,
                            onSelectedIndexChange = { idx ->
                                val chosen = profiles[idx]
                                scope.launch {
                                    containerRepository.upsertContainer(container.copy(installProfile = chosen))
                                }
                            },
                        )
                    }
                }

                // 5. Per-Container Shared Directory Mounts
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmallTitle(
                            text = "共享目录挂载 (${container.mounts.size})",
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

                if (pendingMountRestartBanner) {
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
                                        text = "需要重启此容器的终端会话使新挂载生效",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Button(
                                    onClick = {
                                        pendingMountRestartBanner = false
                                        onRestartContainerSessions(container.id)
                                        onClose()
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
                        container.mounts.forEachIndexed { idx, mount ->
                            if (idx > 0) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            ContainerSettingsMountRow(
                                mount = mount,
                                onToggle = { enabled ->
                                    scope.launch {
                                        containerRepository.toggleMount(container.id, mount.id, enabled)
                                        pendingMountRestartBanner = true
                                    }
                                },
                                onEdit = {
                                    editingMount = mount
                                    showMountEditorDialog = true
                                },
                                onDelete = {
                                    scope.launch {
                                        containerRepository.removeMount(container.id, mount.id)
                                        pendingMountRestartBanner = true
                                    }
                                },
                            )
                        }
                    }
                }

                // 6. Maintenance & Danger Zone
                item { SmallTitle(text = "容器维护") }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (isInstalled) {
                            ArrowPreference(
                                title = "一键修复容器环境",
                                summary = "修复 DNS、权限、APT 依赖及本容器已选 AI Agent（不删除用户数据）",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Tune,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = { onRepairContainer(container) },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "克隆此容器",
                                summary = "完整复制本容器的 rootfs、Agent 配置与启动参数生成独立副本",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Refresh,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = { showCloneDialog = true },
                            )
                        }
                        if (canDelete) {
                            if (isInstalled) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            ArrowPreference(
                                title = "删除容器「${container.name}」",
                                summary = "永久删除容器文件系统（不会影响宿主机与跨容器共享目录）",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Delete,
                                        contentDescription = null,
                                        tint = AgySemanticColors.errorColor(),
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = { showDeleteConfirmDialog = true },
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Rename Dialog
    if (showRenameDialog && container != null) {
        val nameState = rememberTextFieldState(container.name)
        var err by remember { mutableStateOf<String?>(null) }
        WindowDialog(
            show = true,
            title = "重命名容器",
            summary = "仅修改显示名称，不影响容器目录与正在运行的终端会话",
            onDismissRequest = { showRenameDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = nameState,
                    label = "新容器名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                err?.let {
                    Text(text = it, fontSize = 12.sp, color = AgySemanticColors.errorColor())
                }
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "保存",
                    onNegative = { showRenameDialog = false },
                    onPositive = {
                        val next = nameState.text.toString().trim()
                        if (next.isEmpty()) {
                            err = "容器名称不能为空"
                            return@DialogActionFooter
                        }
                        showRenameDialog = false
                        scope.launch { containerRepository.renameContainer(container.id, next) }
                    },
                )
            }
        }
    }

    // Per-Agent Custom Launch Args Dialog
    editingArgsAgent?.let { spec ->
        if (container != null) {
            val initialArgs = container.effectiveLaunchArgsFor(spec.id, legacyGlobalAgyArgs)
            val argsState = rememberTextFieldState(initialArgs)
            val previewCmd = TerminalKeySequences
                .buildAgentLaunchCommand(spec.command, argsState.text.toString())
                .trimEnd('\r')

            val presets: List<Pair<String, String>> = when (spec.id) {
                AgentRegistry.ID_AGY -> listOf(
                    "清空默认" to "",
                    "自动改文件 + 免审" to "--mode=accept-edits --dangerously-skip-permissions",
                    "自动改文件" to "--mode=accept-edits",
                    "规划模式" to "--mode=plan",
                )
                AgentRegistry.ID_CODEX -> listOf(
                    "清空默认" to "",
                    "PRoot 免沙箱" to "--sandbox danger-full-access",
                    "免后台服务" to "--no-daemon",
                    "全自动免审" to "--dangerously-bypass-approvals-and-sandbox",
                )
                AgentRegistry.ID_CLAUDE -> listOf(
                    "清空默认" to "",
                    "完全免审" to "--dangerously-skip-permissions",
                    "自动改文件" to "--permission-mode acceptEdits",
                    "继续上次会话" to "--continue",
                )
                else -> listOf("清空默认" to "")
            }

            WindowDialog(
                show = true,
                title = "${spec.shortName} 自定义启动参数（${container.name}）",
                summary = "仅作用于当前容器，启动 ${spec.command} 时将自动附加这些命令行参数",
                onDismissRequest = { editingArgsAgent = null },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        presets.forEach { (label, flags) ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.13f))
                                    .clickable {
                                        argsState.edit { replace(0, length, flags) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    TextField(
                        state = argsState,
                        label = "输入附加参数（留空即仅运行 ${spec.command}）",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "执行预览：\$ $previewCmd",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }

                    DialogActionFooter(
                        negativeText = "取消",
                        positiveText = "保存",
                        onNegative = { editingArgsAgent = null },
                        onPositive = {
                            val nextVal = argsState.text.toString().trim()
                            val nextMap = container.agentLaunchArgs.toMutableMap()
                            if (nextVal.isEmpty()) {
                                nextMap.remove(spec.id)
                            } else {
                                nextMap[spec.id] = nextVal
                            }
                            editingArgsAgent = null
                            scope.launch {
                                containerRepository.updateAgentLaunchConfig(
                                    containerId = container.id,
                                    autoLaunchAgentId = container.autoLaunchAgentId,
                                    agentLaunchArgs = nextMap,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    // Custom Mirror URL Dialog
    if (showCustomMirrorDialog && container != null) {
        val urlState = rememberTextFieldState(container.customMirrorUrl)
        WindowDialog(
            show = true,
            title = "自定义 Ubuntu Ports 镜像源",
            summary = "输入如 https://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/",
            onDismissRequest = { showCustomMirrorDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    state = urlState,
                    label = "APT 镜像 URL",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "保存并同步",
                    onNegative = { showCustomMirrorDialog = false },
                    onPositive = {
                        showCustomMirrorDialog = false
                        triggerMirrorSync(container, MirrorSource.CUSTOM, urlState.text.toString())
                    },
                )
            }
        }
    }

    // Mirror Sync Progress Dialog
    if (showMirrorSyncDialog) {
        WindowDialog(
            show = true,
            title = mirrorSyncTitle,
            summary = when {
                isSyncingMirror -> "正在写入容器 sources.list 并执行 apt update..."
                mirrorSyncFailed -> "镜像源已写入，但 apt update 失败，请检查网络或代理"
                else -> "镜像源已同步到容器内部并验证可用"
            },
            onDismissRequest = { if (!isSyncingMirror) showMirrorSyncDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isSyncingMirror) {
                    LinearProgressIndicator()
                }
                val scroll = rememberScrollState()
                LaunchedEffect(mirrorSyncLogs.size) {
                    if (mirrorSyncLogs.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .verticalScroll(scroll)
                        .padding(10.dp),
                ) {
                    Text(
                        text = mirrorSyncLogs.joinToString("\n").ifBlank { "准备同步..." },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 15.sp,
                    )
                }
                Button(
                    onClick = { showMirrorSyncDialog = false },
                    enabled = !isSyncingMirror,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isSyncingMirror) "同步中..." else "完成", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // Mount Editor Dialog
    if (showMountEditorDialog && container != null) {
        ContainerSettingsMountEditorDialog(
            existing = editingMount,
            onDismiss = { showMountEditorDialog = false },
            onSave = { saved ->
                showMountEditorDialog = false
                scope.launch {
                    if (editingMount == null) {
                        containerRepository.addMount(container.id, saved)
                    } else {
                        containerRepository.updateMount(container.id, saved)
                    }
                    pendingMountRestartBanner = true
                }
            },
        )
    }

    // Clone Dialog
    if (showCloneDialog && container != null) {
        val newNameState = rememberTextFieldState("${container.name} 副本")
        var activateAfterClone by remember { mutableStateOf(true) }
        WindowDialog(
            show = true,
            title = "克隆容器「${container.name}」",
            summary = "完整复制当前容器的系统环境、Agent 安装状态与配置生成独立副本",
            onDismissRequest = { showCloneDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    state = newNameState,
                    label = "新容器名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("克隆完成后设为当前主容器", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
                    Switch(checked = activateAfterClone, onCheckedChange = { activateAfterClone = it })
                }
                val trimmed = newNameState.text.toString().trim()
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "开始克隆",
                    positiveEnabled = trimmed.isNotEmpty(),
                    onNegative = { showCloneDialog = false },
                    onPositive = {
                        showCloneDialog = false
                        cloneLogs.clear()
                        cloneProgress = SetupProgress(
                            phase = SetupPhase.PREPARING,
                            message = "正在准备克隆容器...",
                        )
                        showCloneProgressDialog = true
                        scope.launch {
                            containerManager.cloneContainer(
                                sourceContainerId = container.id,
                                newName = trimmed,
                                activate = activateAfterClone,
                            ).collect { p ->
                                cloneProgress = p
                                p.logLine?.let { cloneLogs += it }
                            }
                        }
                    },
                )
            }
        }
    }

    if (showCloneProgressDialog) {
        val finished = cloneProgress.phase == SetupPhase.COMPLETED || cloneProgress.phase == SetupPhase.FAILED
        WindowDialog(
            show = true,
            title = when (cloneProgress.phase) {
                SetupPhase.COMPLETED -> "克隆完成"
                SetupPhase.FAILED -> "克隆失败"
                else -> "正在克隆容器"
            },
            summary = cloneProgress.message.ifBlank { "准备克隆容器..." },
            onDismissRequest = { if (finished) showCloneProgressDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(progress = { cloneProgress.progressFraction.coerceIn(0f, 1f) })
                val scroll = rememberScrollState()
                LaunchedEffect(cloneLogs.size) {
                    if (cloneLogs.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .verticalScroll(scroll)
                        .padding(10.dp),
                ) {
                    Text(
                        text = cloneLogs.joinToString("\n").ifBlank { "正在初始化克隆任务..." },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 15.sp,
                    )
                }
                Button(
                    onClick = { showCloneProgressDialog = false },
                    enabled = finished,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (finished) "完成" else "克隆中...", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    if (showDeleteConfirmDialog && container != null) {
        WindowDialog(
            show = true,
            title = "删除容器「${container.name}」",
            summary = "此操作将永久删除容器根目录，不会删除宿主机共享目录与多容器共享目录中的文件。",
            onDismissRequest = { showDeleteConfirmDialog = false },
        ) {
            DialogActionFooter(
                negativeText = "取消",
                positiveText = "确认删除",
                destructivePositive = true,
                onNegative = { showDeleteConfirmDialog = false },
                onPositive = {
                    val id = container.id
                    showDeleteConfirmDialog = false
                    onDeleteContainer(id)
                    onClose()
                },
            )
        }
    }
}

@Composable
private fun ContainerSettingsMountRow(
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
private fun ContainerSettingsMountEditorDialog(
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
                hostPathState.edit { replace(0, length, resolved) }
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
