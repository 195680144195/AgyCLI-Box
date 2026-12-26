package com.msls1441.agyclibox.ui.container

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.data.ContainerRepository
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.AgentSpec
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.terminal.TerminalKeySequences
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * Pure Miuix HyperOS 4 per-container Agent Settings screen.
 */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun ContainerSettingsScreen(
    container: ContainerConfig?,
    status: ContainerStatus,
    legacyGlobalAgyArgs: String,
    containerRepository: ContainerRepository,
    containerManager: ContainerManager,
    onOpenAgentConfigEditor: (containerId: String, agentId: String) -> Unit,
    onOpenAgentManager: (ContainerConfig) -> Unit,
    onLaunchAgentInTerminal: (containerId: String, agentId: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = true) { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var editingArgsAgent by remember { mutableStateOf<AgentSpec?>(null) }
    var lastEditingArgsAgent by remember { mutableStateOf<AgentSpec?>(null) }
    if (editingArgsAgent != null) {
        lastEditingArgsAgent = editingArgsAgent
    }
    var isRescanningAgents by remember { mutableStateOf(false) }

    val contentBackdrop = rememberGlassBackdrop()
    val pageBackdrop = rememberGlassBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val dialogActive = editingArgsAgent != null || lastEditingArgsAgent != null

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .then(if (pageBackdrop != null && dialogActive) Modifier.layerBackdrop(pageBackdrop) else Modifier),
        topBar = {
            GlassTopAppBar(
                title = "容器设置",
                subtitle = container?.name ?: "容器已不存在",
                isContentScrolled = listState.canScrollBackward,
                backdrop = contentBackdrop,
                progressiveBlur = contentBackdrop != null,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onClose) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = maxOf(innerPadding.calculateBottomPadding(), navBottom) + 24.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier),
        ) {
            if (container == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = "该容器已被删除",
                            summary = "请返回容器列表选择其他容器",
                        )
                    }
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

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    overscrollEffect = null,
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 1. Cached AI Agents Status & Quick Actions
                    item(key = "agents_title") { SmallTitle(text = "已检测的 AI Agent（已缓存）") }
                    item(key = "agents_card") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            if (!isInstalled) {
                                BasicComponent(
                                    title = "容器尚未部署 rootfs",
                                    summary = "请先在容器页部署环境后再管理 AI Agent",
                                )
                            } else {
                                if (installedAgentSpecs.isEmpty()) {
                                    BasicComponent(
                                        title = "未安装 AI Agent",
                                        summary = "当前为纯净容器，点击下方入口可随时安装",
                                    )
                                } else {
                                    installedAgentSpecs.forEachIndexed { idx, spec ->
                                        if (idx > 0) {
                                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        }
                                        ArrowPreference(
                                            title = spec.displayName,
                                            summary = "命令：${spec.command} · 点击立即在终端启动",
                                            startAction = {
                                                Icon(
                                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Ai),
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                                                )
                                            },
                                            endActions = {
                                                Text(
                                                    text = "就绪",
                                                    style = MiuixTheme.textStyles.body2,
                                                    color = MiuixTheme.colorScheme.primary,
                                                )
                                            },
                                            onClick = {
                                                onClose()
                                                onLaunchAgentInTerminal(container.id, spec.id)
                                            },
                                        )
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                ArrowPreference(
                                    title = if (isRescanningAgents) "正在重新检测 Agent..." else "重新检测已安装 Agent",
                                    summary = "扫描容器环境并刷新本地缓存",
                                    enabled = !isRescanningAgents,
                                    onClick = {
                                        if (isRescanningAgents) return@ArrowPreference
                                        isRescanningAgents = true
                                        scope.launch {
                                            val refreshed = containerManager.refreshContainerStatus(
                                                containerId = container.id,
                                                forceRescanAgents = true,
                                                forceRecalcDisk = false,
                                            )
                                            isRescanningAgents = false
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
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                ArrowPreference(
                                    title = "管理 / 安装 Agent",
                                    summary = "一键安装或启动 Antigravity、Codex、Claude Code",
                                    onClick = { onOpenAgentManager(container) },
                                )
                            }
                        }
                    }

                    // 2. Per-Container Launch Behavior & Custom CLI Launch Args
                    item(key = "launch_title") { SmallTitle(text = "启动行为与自定义启动参数") }
                    item(key = "launch_card") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val autoOptions = listOf("" to "不自动启动（仅进入 bash）") +
                                AgentRegistry.ALL.map { it.id to "${it.displayName} (${it.command})" }
                            val currentAutoIdx = autoOptions
                                .indexOfFirst { it.first == container.autoLaunchAgentId.lowercase() }
                                .coerceAtLeast(0)
                            GlassDropdownPreference(
                                items = autoOptions.map { it.second },
                                selectedIndex = currentAutoIdx,
                                title = "打开终端自动启动 Agent",
                                summary = if (currentAutoIdx == 0) {
                                    "新建此容器终端会话时仅启动 bash"
                                } else {
                                    "新建此容器终端且对应 Agent 已安装时自动运行"
                                },
                                backdrop = contentBackdrop,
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
                                val preview = TerminalKeySequences
                                    .buildAgentLaunchCommand(spec.command, args)
                                    .trimEnd('\r')
                                ArrowPreference(
                                    title = "${spec.shortName} 启动参数",
                                    summary = "当前命令：$preview",
                                    onClick = { editingArgsAgent = spec },
                                )
                            }
                        }
                    }

                    // 3. Multi-Agent Config File Editors (agy / codex / claude)
                    item(key = "config_title") { SmallTitle(text = "Agent 配置文件编辑器") }
                    item(key = "config_card") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            AgentRegistry.ALL.forEachIndexed { idx, spec ->
                                if (idx > 0) {
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                }
                                val configPathHint = when (spec.id) {
                                    AgentRegistry.ID_CODEX -> "~/.codex/config.toml · 沙箱、审批、模型与 TOML 源码"
                                    AgentRegistry.ID_CLAUDE -> "~/.claude/settings.json · 权限、模型、API 与 JSON 源码"
                                    else -> "CLI settings.json · WebUI 共享 config.json · MCP 配置"
                                }
                                val installedTag = if (spec.id in installedAgentIds) "（已安装）" else ""
                                ArrowPreference(
                                    title = "${spec.displayName} 配置$installedTag",
                                    summary = if (isInstalled) configPathHint else "请先部署容器后再编辑配置文件",
                                    enabled = isInstalled,
                                    onClick = { onOpenAgentConfigEditor(container.id, spec.id) },
                                )
                            }
                        }
                    }

                    item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(12.dp)) }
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
    }

    // Per-Agent Custom Launch Args GlassDialog (always composed for native HyperOS 4 transition)
    val dialogSpec = lastEditingArgsAgent
    val argsState = rememberTextFieldState("")
    LaunchedEffect(editingArgsAgent?.id, container?.id) {
        val spec = editingArgsAgent ?: return@LaunchedEffect
        val c = container ?: return@LaunchedEffect
        val initialArgs = c.effectiveLaunchArgsFor(spec.id, legacyGlobalAgyArgs)
        argsState.edit { replace(0, length, initialArgs) }
    }

    GlassDialog(
        show = editingArgsAgent != null && container != null,
        backdrop = pageBackdrop,
        title = dialogSpec?.let { spec ->
            container?.let { "${spec.shortName} 自定义启动参数（${it.name}）" }
        },
        summary = dialogSpec?.let { spec ->
            "仅作用于当前容器，启动 ${spec.command} 时将自动附加这些命令行参数"
        },
        onDismissRequest = { editingArgsAgent = null },
        onDismissFinished = {
            if (editingArgsAgent == null) {
                lastEditingArgsAgent = null
            }
        },
    ) {
        if (dialogSpec != null && container != null) {
            val previewCmd = TerminalKeySequences
                .buildAgentLaunchCommand(dialogSpec.command, argsState.text.toString())
                .trimEnd('\r')

            val presets: List<Pair<String, String>> = when (dialogSpec.id) {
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

            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    presets.forEachIndexed { idx, (label, flags) ->
                        if (idx > 0) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        RadioButtonPreference(
                            title = label,
                            summary = flags.ifEmpty { "仅运行 ${dialogSpec.command}" },
                            selected = argsState.text.toString().trim() == flags,
                            onClick = {
                                argsState.edit { replace(0, length, flags) }
                            },
                        )
                    }
                }

                GlassTextField(
                    state = argsState,
                    label = "输入附加参数（留空即仅运行 ${dialogSpec.command}）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "执行预览",
                        summary = "\$ $previewCmd",
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { editingArgsAgent = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val nextVal = argsState.text.toString().trim()
                            val nextMap = container.agentLaunchArgs.toMutableMap()
                            if (nextVal.isEmpty()) {
                                nextMap.remove(dialogSpec.id)
                            } else {
                                nextMap[dialogSpec.id] = nextVal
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
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("保存", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }
}
