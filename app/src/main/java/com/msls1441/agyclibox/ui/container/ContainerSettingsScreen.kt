package com.msls1441.agyclibox.ui.container

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.AgentSpec
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.terminal.TerminalKeySequences
import com.msls1441.agyclibox.ui.components.AgentIconBadge
import com.msls1441.agyclibox.ui.components.AgentStatusChip
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.HyperOsInlineAction
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Focused per-container Agent Settings screen:
 * - Auto-launch Agent when opening this container's terminal
 * - Per-Agent custom CLI launch arguments (agy / codex / claude)
 * - Multi-Agent config file editors (settings.json / config.toml)
 * - Cached installed Agents overview & manual rescan
 */
@OptIn(ExperimentalLayoutApi::class)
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
    var isRescanningAgents by remember { mutableStateOf(false) }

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

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 1. Cached AI Agents Status & Quick Actions
                item { SmallTitle(text = "已检测的 AI Agent（已缓存）") }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!isInstalled) {
                                StatusPill(
                                    text = "容器尚未部署 rootfs",
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            } else if (installedAgentSpecs.isEmpty()) {
                                StatusPill(
                                    text = "未安装 AI Agent",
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

                        if (isInstalled) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HyperOsInlineAction(
                                    text = if (isRescanningAgents) "检测中..." else "重新检测 Agent",
                                    onClick = {
                                        if (isRescanningAgents) return@HyperOsInlineAction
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
                                HyperOsInlineAction(
                                    text = "管理 / 安装 Agent",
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
                                "新建此容器终端会话时仅启动 bash"
                            } else {
                                "新建此容器终端且对应 Agent 已安装时自动运行"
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
                            val preview = TerminalKeySequences
                                .buildAgentLaunchCommand(spec.command, args)
                                .trimEnd('\r')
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

                item { Spacer(modifier = Modifier.height(16.dp)) }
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
}
