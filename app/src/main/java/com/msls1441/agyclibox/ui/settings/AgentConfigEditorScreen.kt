package com.msls1441.agyclibox.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ClaudePermissionPreset
import com.msls1441.agyclibox.engine.ClaudeSettingsDraft
import com.msls1441.agyclibox.engine.ClaudeSettingsManager
import com.msls1441.agyclibox.engine.CodexConfigDraft
import com.msls1441.agyclibox.engine.CodexConfigManager
import com.msls1441.agyclibox.engine.CodexPermissionPreset
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.HyperOsInlineAction
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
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
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Unified Multi-Agent Config File Editor supporting:
 * - Antigravity CLI (`~/.gemini/antigravity-cli/settings.json`)
 * - OpenAI Codex CLI (`~/.codex/config.toml`)
 * - Anthropic Claude Code (`~/.claude/settings.json`)
 */
@Composable
fun AgentConfigEditorScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    initialAgentId: String? = null,
    onRestartContainerSessions: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolvedInitialAgent = remember(initialContainerId, initialAgentId, containers, statuses) {
        val explicit = initialAgentId?.trim()?.lowercase()?.takeIf { AgentRegistry.findById(it) != null }
        if (explicit != null) {
            explicit
        } else {
            val target = containers.firstOrNull { it.id == initialContainerId } ?: containers.firstOrNull()
            val detected = target?.let { c ->
                val st = statuses[c.id]
                if (st != null && st.effectiveInstalledAgents().isNotEmpty()) {
                    st.effectiveInstalledAgents()
                } else {
                    c.effectiveCachedAgents()
                }
            }.orEmpty()
            AgentRegistry.ALL.firstOrNull { it.id in detected }?.id ?: AgentRegistry.ID_AGY
        }
    }

    var activeAgentId by rememberSaveable(initialContainerId, initialAgentId) {
        mutableStateOf(resolvedInitialAgent)
    }

    when (activeAgentId) {
        AgentRegistry.ID_CODEX -> {
            CodexConfigEditorScreen(
                containers = containers,
                statuses = statuses,
                initialContainerId = initialContainerId,
                onSelectAgent = { activeAgentId = it },
                onRestartContainerSessions = onRestartContainerSessions,
                onClose = onClose,
                modifier = modifier,
            )
        }
        AgentRegistry.ID_CLAUDE -> {
            ClaudeSettingsEditorScreen(
                containers = containers,
                statuses = statuses,
                initialContainerId = initialContainerId,
                onSelectAgent = { activeAgentId = it },
                onRestartContainerSessions = onRestartContainerSessions,
                onClose = onClose,
                modifier = modifier,
            )
        }
        else -> {
            AgySettingsEditorScreen(
                containers = containers,
                statuses = statuses,
                initialContainerId = initialContainerId,
                onRestartContainerSessions = onRestartContainerSessions,
                onClose = onClose,
                onSelectAgent = { activeAgentId = it },
                modifier = modifier,
            )
        }
    }
}

// =================================================================================================
// OpenAI Codex CLI (`~/.codex/config.toml`) Editor
// =================================================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodexConfigEditorScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    onSelectAgent: (String) -> Unit,
    onRestartContainerSessions: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val installedContainers = remember(containers, statuses) {
        containers.filter { c ->
            val st = statuses[c.id]?.state
            c.rootfsInstalled ||
                st == ContainerState.RUNNING ||
                st == ContainerState.STOPPED ||
                st == ContainerState.REPAIRING
        }
    }
    var selectedContainerId by rememberSaveable(initialContainerId) {
        mutableStateOf(
            initialContainerId?.takeIf { id -> installedContainers.any { it.id == id } }
                ?: installedContainers.firstOrNull()?.id,
        )
    }
    val currentContainer = remember(selectedContainerId, installedContainers) {
        installedContainers.firstOrNull { it.id == selectedContainerId }
            ?: installedContainers.firstOrNull()
    }

    var isRawMode by rememberSaveable { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var baseToml by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf(CodexConfigDraft()) }
    var rawTomlText by remember { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }

    var showModelDialog by remember { mutableStateOf(false) }
    var showProviderDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentContainer?.id, reloadNonce) {
        val target = currentContainer ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            CodexConfigManager.load(context.filesDir, target.id)
        }
        baseToml = loaded.rawText
        draft = loaded.draft
        rawTomlText = loaded.rawText
        dirty = false
    }

    fun switchToRawMode() {
        if (!isRawMode) {
            rawTomlText = CodexConfigManager.applyDraftToToml(baseToml, draft)
            isRawMode = true
        }
    }

    fun switchToVisualMode() {
        if (isRawMode) {
            baseToml = rawTomlText
            draft = CodexConfigManager.parseDraftFromToml(rawTomlText)
            isRawMode = false
        }
    }

    fun performSave(restartAfterSave: Boolean, closeAfterSave: Boolean = false) {
        val target = currentContainer ?: run {
            if (closeAfterSave) onClose()
            return
        }
        scope.launch {
            val file = CodexConfigManager.configFileForContainer(context.filesDir, target.id)
            val result = withContext(Dispatchers.IO) {
                if (isRawMode) {
                    CodexConfigManager.saveRawToml(file, rawTomlText)
                } else {
                    CodexConfigManager.saveDraft(file, baseToml, draft)
                }
            }
            result.onSuccess { saved ->
                baseToml = saved.rawText
                draft = saved.draft
                rawTomlText = saved.rawText
                dirty = false
                when {
                    restartAfterSave -> {
                        Toast.makeText(context, "已保存 config.toml，正在重启「${target.name}」会话", Toast.LENGTH_SHORT).show()
                        onRestartContainerSessions(target.id)
                        onClose()
                    }
                    closeAfterSave -> {
                        Toast.makeText(context, "已自动保存配置，重启 codex 后生效", Toast.LENGTH_SHORT).show()
                        onClose()
                    }
                    else -> {
                        Toast.makeText(context, "已保存到 ${target.name}，重启 codex 后生效", Toast.LENGTH_SHORT).show()
                    }
                }
            }.onFailure { err ->
                Toast.makeText(context, "保存失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun handleBackWithAutoSave() {
        if (currentContainer == null || !dirty) {
            onClose()
        } else {
            performSave(restartAfterSave = false, closeAfterSave = true)
        }
    }

    BackHandler(enabled = true) { handleBackWithAutoSave() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "Codex CLI 配置",
                subtitle = currentContainer?.let { "${it.name} · config.toml" } ?: "无可用容器",
                navigationIcon = {
                    IconButton(onClick = { handleBackWithAutoSave() }) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回并自动保存",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        if (currentContainer == null) {
            EmptyConfigContainerHint(
                pathHint = "~/.codex/config.toml",
                modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
            )
        } else {
            val matchedPreset: CodexPermissionPreset? = remember(draft) {
                when {
                    draft.sandboxMode == "danger-full-access" && draft.approvalPolicy == "on-request" ->
                        CodexPermissionPreset.PROOT_RECOMMENDED
                    draft.sandboxMode == "danger-full-access" && draft.approvalPolicy == "never" ->
                        CodexPermissionPreset.PROOT_FULL_OPEN
                    draft.sandboxMode == "workspace-write" && draft.approvalPolicy == "on-request" ->
                        CodexPermissionPreset.STANDARD
                    else -> null
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val agents = AgentRegistry.ALL
                        val codexIdx = agents.indexOfFirst { it.id == AgentRegistry.ID_CODEX }.coerceAtLeast(0)
                        WindowDropdownPreference(
                            items = agents.map { "${it.displayName} (${it.command})" },
                            selectedIndex = codexIdx,
                            title = "目标 AI Agent",
                            summary = "/root/.codex/config.toml",
                            onSelectedIndexChange = { nextIdx ->
                                val chosen = agents.getOrNull(nextIdx) ?: return@WindowDropdownPreference
                                if (chosen.id != AgentRegistry.ID_CODEX) {
                                    onSelectAgent(chosen.id)
                                }
                            },
                        )
                        if (installedContainers.size > 1) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val idx = installedContainers.indexOfFirst { it.id == currentContainer.id }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = installedContainers.map { it.name },
                                selectedIndex = idx,
                                title = "目标容器",
                                summary = "/root/.codex/config.toml",
                                onSelectedIndexChange = { nextIdx ->
                                    selectedContainerId = installedContainers[nextIdx].id
                                },
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        WindowDropdownPreference(
                            items = listOf("可视化编辑", "TOML 源码"),
                            selectedIndex = if (isRawMode) 1 else 0,
                            title = "编辑模式",
                            summary = if (isRawMode) "直接编辑原始 TOML 文本" else "无损修改常用字段，保留注释、MCP 与 Profile",
                            onSelectedIndexChange = { idx ->
                                if (idx == 0) switchToVisualMode() else switchToRawMode()
                            },
                        )
                        if (!isRawMode) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val presetLabels = listOf(
                                CodexPermissionPreset.PROOT_RECOMMENDED.title,
                                CodexPermissionPreset.PROOT_FULL_OPEN.title,
                                CodexPermissionPreset.STANDARD.title,
                                "自定义",
                            )
                            val selectedPresetIdx = when (matchedPreset) {
                                CodexPermissionPreset.PROOT_RECOMMENDED -> 0
                                CodexPermissionPreset.PROOT_FULL_OPEN -> 1
                                CodexPermissionPreset.STANDARD -> 2
                                null -> 3
                            }
                            WindowDropdownPreference(
                                items = presetLabels,
                                selectedIndex = selectedPresetIdx,
                                title = "一键策略预设",
                                summary = matchedPreset?.summary ?: "当前为自定义配置组合",
                                onSelectedIndexChange = { idx ->
                                    val chosen = when (idx) {
                                        0 -> CodexPermissionPreset.PROOT_RECOMMENDED
                                        1 -> CodexPermissionPreset.PROOT_FULL_OPEN
                                        2 -> CodexPermissionPreset.STANDARD
                                        else -> null
                                    }
                                    if (chosen != null) {
                                        draft = CodexConfigManager.applyPreset(draft, chosen)
                                        dirty = true
                                    }
                                },
                            )
                        }
                    }
                }

                if (!isRawMode) {
                    item { SmallTitle(text = "安全与运行策略") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val sandboxOpts = CodexConfigManager.SANDBOX_MODE_OPTIONS
                            val sandboxIdx = sandboxOpts.indexOfFirst { it.value == draft.sandboxMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = sandboxOpts.map { it.shortLabel },
                                selectedIndex = sandboxIdx,
                                title = "沙箱模式 (sandbox_mode)",
                                summary = sandboxOpts[sandboxIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(sandboxMode = sandboxOpts[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val approvalOpts = CodexConfigManager.APPROVAL_POLICY_OPTIONS
                            val approvalIdx = approvalOpts.indexOfFirst { it.value == draft.approvalPolicy }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = approvalOpts.map { it.shortLabel },
                                selectedIndex = approvalIdx,
                                title = "审批策略 (approval_policy)",
                                summary = approvalOpts[approvalIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(approvalPolicy = approvalOpts[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.disableDaemonAutoStart,
                                onCheckedChange = { checked ->
                                    draft = draft.copy(disableDaemonAutoStart = checked)
                                    dirty = true
                                },
                                title = "禁用后台守护进程 (daemon_auto_start = false)",
                                summary = "PRoot 下若后台 daemon 异常，开启此项等效默认 --no-daemon",
                            )
                        }
                    }

                    item { SmallTitle(text = "模型与推理") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "默认模型 (model)",
                                summary = draft.model.ifBlank { "未指定（跟随账号默认模型）" },
                                onClick = { showModelDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "模型提供方 (model_provider)",
                                summary = draft.modelProvider.ifBlank { "默认（OpenAI 官方）" },
                                onClick = { showProviderDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val effortOpts = CodexConfigManager.REASONING_EFFORT_OPTIONS
                            val effortIdx = effortOpts.indexOfFirst { it.value == draft.modelReasoningEffort }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = effortOpts.map { it.shortLabel },
                                selectedIndex = effortIdx,
                                title = "推理深度 (model_reasoning_effort)",
                                summary = effortOpts[effortIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(modelReasoningEffort = effortOpts[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val searchOpts = CodexConfigManager.WEB_SEARCH_OPTIONS
                            val searchIdx = searchOpts.indexOfFirst { it.value == draft.webSearch }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = searchOpts.map { it.shortLabel },
                                selectedIndex = searchIdx,
                                title = "联网搜索 (web_search)",
                                summary = searchOpts[searchIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(webSearch = searchOpts[idx].value)
                                    dirty = true
                                },
                            )
                        }
                    }
                } else {
                    item {
                        RawConfigEditorCard(
                            filePathLabel = "/root/.codex/config.toml",
                            text = rawTomlText,
                            onTextChange = {
                                rawTomlText = it
                                dirty = true
                            },
                            onCopy = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("config.toml", rawTomlText))
                                Toast.makeText(context, "已复制 TOML 内容", Toast.LENGTH_SHORT).show()
                            },
                            onReload = { reloadNonce++ },
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    ConfigEditorBottomActions(
                        onSave = { performSave(restartAfterSave = false) },
                        onSaveAndRestart = { performSave(restartAfterSave = true) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }

    if (showModelDialog) {
        TextValuePickerDialog(
            title = "设置 Codex 默认模型",
            summary = "填入模型名称（留空则移除该项，交由 Codex 默认选择）",
            initialValue = draft.model,
            label = "模型名（如 gpt-5.3-codex）",
            suggestions = CodexConfigManager.MODEL_SUGGESTIONS,
            onDismiss = { showModelDialog = false },
            onSave = { v ->
                draft = draft.copy(model = v)
                dirty = true
                showModelDialog = false
            },
        )
    }

    if (showProviderDialog) {
        TextValuePickerDialog(
            title = "设置模型提供方 (model_provider)",
            summary = "填写 config.toml 中定义的 [model_providers.<id>] 名称，留空使用 OpenAI 官方",
            initialValue = draft.modelProvider,
            label = "Provider ID",
            suggestions = emptyList(),
            onDismiss = { showProviderDialog = false },
            onSave = { v ->
                draft = draft.copy(modelProvider = v)
                dirty = true
                showProviderDialog = false
            },
        )
    }
}

// =================================================================================================
// Anthropic Claude Code (`~/.claude/settings.json`) Editor
// =================================================================================================

private enum class ClaudeRuleBucket(val title: String, val hint: String) {
    ALLOW("Allow 允许规则", "如 Bash(git *)、Edit(*)"),
    ASK("Ask 询问规则", "执行前始终弹窗确认，如 Bash(git push *)"),
    DENY("Deny 禁止规则", "永久拦截（最高优先级），如 Read(.env*)"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClaudeSettingsEditorScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    onSelectAgent: (String) -> Unit,
    onRestartContainerSessions: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val installedContainers = remember(containers, statuses) {
        containers.filter { c ->
            val st = statuses[c.id]?.state
            c.rootfsInstalled ||
                st == ContainerState.RUNNING ||
                st == ContainerState.STOPPED ||
                st == ContainerState.REPAIRING
        }
    }
    var selectedContainerId by rememberSaveable(initialContainerId) {
        mutableStateOf(
            initialContainerId?.takeIf { id -> installedContainers.any { it.id == id } }
                ?: installedContainers.firstOrNull()?.id,
        )
    }
    val currentContainer = remember(selectedContainerId, installedContainers) {
        installedContainers.firstOrNull { it.id == selectedContainerId }
            ?: installedContainers.firstOrNull()
    }

    var isRawMode by rememberSaveable { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var baseJson by remember { mutableStateOf(JsonObject(emptyMap())) }
    var draft by remember { mutableStateOf(ClaudeSettingsDraft()) }
    var rawJsonText by remember { mutableStateOf("{}\n") }
    var parseError by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }

    var showModelDialog by remember { mutableStateOf(false) }
    var showApiBaseDialog by remember { mutableStateOf(false) }
    var showAuthTokenDialog by remember { mutableStateOf(false) }
    var addRuleBucket by remember { mutableStateOf<ClaudeRuleBucket?>(null) }
    var showInvalidExitDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentContainer?.id, reloadNonce) {
        val target = currentContainer ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            ClaudeSettingsManager.load(context.filesDir, target.id)
        }
        baseJson = loaded.baseJson
        draft = loaded.draft
        rawJsonText = loaded.rawText
        parseError = loaded.parseError
        dirty = false
        if (loaded.parseError != null) {
            isRawMode = true
        }
    }

    fun switchToRawMode() {
        if (!isRawMode) {
            val merged = ClaudeSettingsManager.applyDraftToJson(baseJson, draft)
            rawJsonText = ClaudeSettingsManager.formatJsonObject(merged)
            parseError = null
            isRawMode = true
        }
    }

    fun switchToVisualMode() {
        if (isRawMode) {
            ClaudeSettingsManager.validateAndFormatRawJson(rawJsonText)
                .onSuccess { (obj, formatted) ->
                    baseJson = obj
                    draft = ClaudeSettingsManager.parseDraftFromJson(obj)
                    rawJsonText = formatted
                    parseError = null
                    isRawMode = false
                }
                .onFailure { err ->
                    parseError = err.message ?: "JSON 语法错误，修复后再切回可视化模式"
                }
        }
    }

    fun performSave(restartAfterSave: Boolean, closeAfterSave: Boolean = false) {
        val target = currentContainer ?: run {
            if (closeAfterSave) onClose()
            return
        }
        scope.launch {
            val file = ClaudeSettingsManager.settingsFileForContainer(context.filesDir, target.id)
            val result = withContext(Dispatchers.IO) {
                if (isRawMode) {
                    ClaudeSettingsManager.saveRawJson(file, rawJsonText)
                } else {
                    ClaudeSettingsManager.saveDraft(file, baseJson, draft)
                }
            }
            result.onSuccess { saved ->
                baseJson = saved.baseJson
                draft = saved.draft
                rawJsonText = saved.rawText
                parseError = null
                dirty = false
                when {
                    restartAfterSave -> {
                        Toast.makeText(context, "已保存 settings.json，正在重启「${target.name}」会话", Toast.LENGTH_SHORT).show()
                        onRestartContainerSessions(target.id)
                        onClose()
                    }
                    closeAfterSave -> {
                        Toast.makeText(context, "已自动保存配置，重启 claude 后生效", Toast.LENGTH_SHORT).show()
                        onClose()
                    }
                    else -> {
                        Toast.makeText(context, "已保存到 ${target.name}，重启 claude 后生效", Toast.LENGTH_SHORT).show()
                    }
                }
            }.onFailure { err ->
                parseError = err.message ?: "保存失败"
                if (closeAfterSave) {
                    showInvalidExitDialog = true
                } else {
                    Toast.makeText(context, "保存失败：${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun handleBackWithAutoSave() {
        if (currentContainer == null || !dirty) {
            onClose()
            return
        }
        if (isRawMode) {
            val check = ClaudeSettingsManager.validateAndFormatRawJson(rawJsonText)
            if (check.isFailure) {
                parseError = check.exceptionOrNull()?.message ?: "JSON 语法有误"
                showInvalidExitDialog = true
                return
            }
        }
        performSave(restartAfterSave = false, closeAfterSave = true)
    }

    BackHandler(enabled = true) { handleBackWithAutoSave() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "Claude Code 配置",
                subtitle = currentContainer?.let { "${it.name} · settings.json" } ?: "无可用容器",
                navigationIcon = {
                    IconButton(onClick = { handleBackWithAutoSave() }) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回并自动保存",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        if (currentContainer == null) {
            EmptyConfigContainerHint(
                pathHint = "~/.claude/settings.json",
                modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
            )
        } else {
            val matchedPreset: ClaudePermissionPreset? = remember(draft) {
                when (draft.defaultMode) {
                    "default" -> ClaudePermissionPreset.STANDARD
                    "acceptEdits" -> ClaudePermissionPreset.ACCEPT_EDITS
                    "bypassPermissions" -> ClaudePermissionPreset.BYPASS_ALL
                    else -> null
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        val agents = AgentRegistry.ALL
                        val claudeIdx = agents.indexOfFirst { it.id == AgentRegistry.ID_CLAUDE }.coerceAtLeast(0)
                        WindowDropdownPreference(
                            items = agents.map { "${it.displayName} (${it.command})" },
                            selectedIndex = claudeIdx,
                            title = "目标 AI Agent",
                            summary = "/root/.claude/settings.json",
                            onSelectedIndexChange = { nextIdx ->
                                val chosen = agents.getOrNull(nextIdx) ?: return@WindowDropdownPreference
                                if (chosen.id != AgentRegistry.ID_CLAUDE) {
                                    onSelectAgent(chosen.id)
                                }
                            },
                        )
                        if (installedContainers.size > 1) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val idx = installedContainers.indexOfFirst { it.id == currentContainer.id }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = installedContainers.map { it.name },
                                selectedIndex = idx,
                                title = "目标容器",
                                summary = "/root/.claude/settings.json",
                                onSelectedIndexChange = { nextIdx ->
                                    selectedContainerId = installedContainers[nextIdx].id
                                },
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        WindowDropdownPreference(
                            items = listOf("可视化编辑", "JSON 源码"),
                            selectedIndex = if (isRawMode) 1 else 0,
                            title = "编辑模式",
                            summary = if (isRawMode) "直接编辑原始 JSON 文本" else "无损编辑常用项，保留 hooks / mcpServers 等字段",
                            onSelectedIndexChange = { idx ->
                                if (idx == 0) switchToVisualMode() else switchToRawMode()
                            },
                        )
                        if (!isRawMode) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val presetLabels = listOf(
                                ClaudePermissionPreset.STANDARD.title,
                                ClaudePermissionPreset.ACCEPT_EDITS.title,
                                ClaudePermissionPreset.BYPASS_ALL.title,
                                "自定义",
                            )
                            val presetIdx = when (matchedPreset) {
                                ClaudePermissionPreset.STANDARD -> 0
                                ClaudePermissionPreset.ACCEPT_EDITS -> 1
                                ClaudePermissionPreset.BYPASS_ALL -> 2
                                null -> 3
                            }
                            WindowDropdownPreference(
                                items = presetLabels,
                                selectedIndex = presetIdx,
                                title = "一键权限预设",
                                summary = matchedPreset?.summary ?: "当前为自定义权限模式",
                                onSelectedIndexChange = { idx ->
                                    val chosen = when (idx) {
                                        0 -> ClaudePermissionPreset.STANDARD
                                        1 -> ClaudePermissionPreset.ACCEPT_EDITS
                                        2 -> ClaudePermissionPreset.BYPASS_ALL
                                        else -> null
                                    }
                                    if (chosen != null) {
                                        draft = ClaudeSettingsManager.applyPreset(draft, chosen)
                                        dirty = true
                                    }
                                },
                            )
                        }
                    }
                }

                parseError?.let { err ->
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = AgySemanticColors.errorColor().copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(16.dp),
                                ),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Text(
                                text = err,
                                fontSize = 12.sp,
                                color = AgySemanticColors.errorColor(),
                                lineHeight = 17.sp,
                            )
                        }
                    }
                }

                if (!isRawMode) {
                    item { SmallTitle(text = "模型与接口 (API / Env)") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "默认模型 (model)",
                                summary = draft.model.ifBlank { "未指定（使用默认模型）" },
                                onClick = { showModelDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.alwaysThinkingEnabled,
                                onCheckedChange = { enabled ->
                                    draft = draft.copy(alwaysThinkingEnabled = enabled)
                                    dirty = true
                                },
                                title = "始终开启深度思考",
                                summary = "alwaysThinkingEnabled · 启用 Extended Thinking",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "自定义 API 地址 (ANTHROPIC_BASE_URL)",
                                summary = draft.apiBaseUrl.ifBlank { "默认（Anthropic 官方）" },
                                onClick = { showApiBaseDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "API Token (ANTHROPIC_AUTH_TOKEN)",
                                summary = if (draft.authToken.isBlank()) {
                                    "未配置（使用账号登录或环境变量）"
                                } else {
                                    val tail = draft.authToken.takeLast(4)
                                    "已配置 (****$tail)"
                                },
                                onClick = { showAuthTokenDialog = true },
                            )
                        }
                    }

                    item { SmallTitle(text = "权限控制 (permissions)") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val modeOpts = ClaudeSettingsManager.DEFAULT_MODE_OPTIONS
                            val modeIdx = modeOpts.indexOfFirst { it.value == draft.defaultMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = modeOpts.map { it.shortLabel },
                                selectedIndex = modeIdx,
                                title = "默认权限模式 (defaultMode)",
                                summary = modeOpts[modeIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(defaultMode = modeOpts[idx].value)
                                    dirty = true
                                },
                            )
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                MultiAgentRuleChipSection(
                                    title = "允许规则 (permissions.allow)",
                                    items = draft.permissionsAllow,
                                    tint = AgySemanticColors.runningColor(),
                                    onAddClick = { addRuleBucket = ClaudeRuleBucket.ALLOW },
                                    onRemove = { r ->
                                        draft = draft.copy(permissionsAllow = draft.permissionsAllow - r)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                MultiAgentRuleChipSection(
                                    title = "询问规则 (permissions.ask)",
                                    items = draft.permissionsAsk,
                                    tint = AgySemanticColors.warningColor(),
                                    onAddClick = { addRuleBucket = ClaudeRuleBucket.ASK },
                                    onRemove = { r ->
                                        draft = draft.copy(permissionsAsk = draft.permissionsAsk - r)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                MultiAgentRuleChipSection(
                                    title = "禁止规则 (permissions.deny)",
                                    items = draft.permissionsDeny,
                                    tint = AgySemanticColors.errorColor(),
                                    onAddClick = { addRuleBucket = ClaudeRuleBucket.DENY },
                                    onRemove = { r ->
                                        draft = draft.copy(permissionsDeny = draft.permissionsDeny - r)
                                        dirty = true
                                    },
                                )
                            }
                        }
                    }
                } else {
                    item {
                        RawConfigEditorCard(
                            filePathLabel = "/root/.claude/settings.json",
                            text = rawJsonText,
                            onTextChange = {
                                rawJsonText = it
                                dirty = true
                            },
                            onCopy = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("settings.json", rawJsonText))
                                Toast.makeText(context, "已复制 JSON 内容", Toast.LENGTH_SHORT).show()
                            },
                            onReload = { reloadNonce++ },
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    ConfigEditorBottomActions(
                        onSave = { performSave(restartAfterSave = false) },
                        onSaveAndRestart = { performSave(restartAfterSave = true) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }

    if (showModelDialog) {
        TextValuePickerDialog(
            title = "设置 Claude 默认模型",
            summary = "可填别名（sonnet / opus / haiku）或完整模型 ID，留空使用默认",
            initialValue = draft.model,
            label = "模型名称",
            suggestions = ClaudeSettingsManager.MODEL_SUGGESTIONS,
            onDismiss = { showModelDialog = false },
            onSave = { v ->
                draft = draft.copy(model = v)
                dirty = true
                showModelDialog = false
            },
        )
    }

    if (showApiBaseDialog) {
        TextValuePickerDialog(
            title = "自定义 ANTHROPIC_BASE_URL",
            summary = "写入 settings.json 的 env.ANTHROPIC_BASE_URL，留空清除",
            initialValue = draft.apiBaseUrl,
            label = "例如 https://api.example.com",
            suggestions = emptyList(),
            onDismiss = { showApiBaseDialog = false },
            onSave = { v ->
                draft = draft.copy(apiBaseUrl = v)
                dirty = true
                showApiBaseDialog = false
            },
        )
    }

    if (showAuthTokenDialog) {
        TextValuePickerDialog(
            title = "设置 ANTHROPIC_AUTH_TOKEN",
            summary = "写入 settings.json 的 env.ANTHROPIC_AUTH_TOKEN，留空清除",
            initialValue = draft.authToken,
            label = "API Token / Key",
            suggestions = emptyList(),
            onDismiss = { showAuthTokenDialog = false },
            onSave = { v ->
                draft = draft.copy(authToken = v)
                dirty = true
                showAuthTokenDialog = false
            },
        )
    }

    addRuleBucket?.let { bucket ->
        TextValuePickerDialog(
            title = "添加 ${bucket.title}",
            summary = bucket.hint,
            initialValue = "",
            label = "权限规则表达式",
            suggestions = ClaudeSettingsManager.PERMISSION_RULE_TEMPLATES,
            onDismiss = { addRuleBucket = null },
            onSave = { rule ->
                if (rule.isNotEmpty()) {
                    draft = when (bucket) {
                        ClaudeRuleBucket.ALLOW -> draft.copy(permissionsAllow = (draft.permissionsAllow + rule).distinct())
                        ClaudeRuleBucket.ASK -> draft.copy(permissionsAsk = (draft.permissionsAsk + rule).distinct())
                        ClaudeRuleBucket.DENY -> draft.copy(permissionsDeny = (draft.permissionsDeny + rule).distinct())
                    }
                    dirty = true
                }
                addRuleBucket = null
            },
        )
    }

    if (showInvalidExitDialog) {
        WindowDialog(
            show = true,
            title = "JSON 语法存在错误",
            summary = "当前源码包含语法错误，无法自动保存。是否放弃未保存修改并返回？",
            onDismissRequest = { showInvalidExitDialog = false },
        ) {
            DialogActionFooter(
                negativeText = "继续编辑",
                positiveText = "放弃修改",
                destructivePositive = true,
                onNegative = { showInvalidExitDialog = false },
                onPositive = {
                    showInvalidExitDialog = false
                    onClose()
                },
            )
        }
    }
}

// =================================================================================================
// Shared Config Editor Building Blocks
// =================================================================================================

@Composable
private fun EmptyConfigContainerHint(
    pathHint: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Text(
                text = "暂无已安装的容器",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "请先在「容器」页面部署至少一个 Ubuntu 容器后再编辑 $pathHint。",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun RawConfigEditorCard(
    filePathLabel: String,
    text: String,
    onTextChange: (String) -> Unit,
    onCopy: () -> Unit,
    onReload: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = filePathLabel,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HyperOsInlineAction(text = "复制", onClick = onCopy)
                HyperOsInlineAction(text = "重新加载", onClick = onReload)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 480.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surface)
                .border(
                    width = 1.dp,
                    color = MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp),
                )
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ConfigEditorBottomActions(
    onSave: () -> Unit,
    onSaveAndRestart: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onSave,
            modifier = Modifier.weight(1f),
        ) {
            Text("保存", style = MiuixTheme.textStyles.button)
        }
        Button(
            onClick = onSaveAndRestart,
            colors = ButtonDefaults.buttonColorsPrimary(),
            modifier = Modifier.weight(1f),
        ) {
            Text("保存并重启会话", style = MiuixTheme.textStyles.button)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextValuePickerDialog(
    title: String,
    summary: String,
    initialValue: String,
    label: String,
    suggestions: List<String>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val state = rememberTextFieldState(initialValue)
    WindowDialog(
        show = true,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (suggestions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    suggestions.forEach { tpl ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.13f))
                                .clickable {
                                    state.edit { replace(0, length, tpl) }
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = tpl,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            TextField(
                state = state,
                label = label,
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogActionFooter(
                negativeText = "取消",
                positiveText = "保存",
                onNegative = onDismiss,
                onPositive = { onSave(state.text.toString().trim()) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiAgentRuleChipSection(
    title: String,
    items: List<String>,
    tint: Color,
    onAddClick: () -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$title (${items.size})",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            HyperOsInlineAction(text = "+ 添加", onClick = onAddClick)
        }
        if (items.isEmpty()) {
            Text(
                text = "暂无条目",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.13f))
                            .clickable { onRemove(item) }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = item,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "×",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}
