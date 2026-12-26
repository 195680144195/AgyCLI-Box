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
import com.msls1441.agyclibox.engine.AgyCliSettingsDraft
import com.msls1441.agyclibox.engine.AgyPermissionPreset
import com.msls1441.agyclibox.engine.AgySettingsManager
import com.msls1441.agyclibox.engine.AgyWebUiConfigDraft
import com.msls1441.agyclibox.engine.AgyWebUiConfigManager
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

private enum class RuleBucket(val title: String, val hint: String) {
    ALLOW("Allow 允许规则", "匹配的操作将直接放行（如 command(git)、write_file(*)）"),
    ASK("Ask 询问规则", "匹配的操作始终弹窗确认（优先级高于 Allow 与 always-proceed）"),
    DENY("Deny 禁止规则", "匹配的操作永久拦截（最高优先级，所有模式下生效）"),
}

private enum class AgyConfigTarget(
    val title: String,
    val fileName: String,
    val guestPath: String,
    val summary: String,
) {
    CLI_SETTINGS(
        title = "CLI 配置 (settings.json)",
        fileName = "settings.json",
        guestPath = "/root/.gemini/antigravity-cli/settings.json",
        summary = "终端 agy 专属配置：权限、模型、外观与工作区",
    ),
    WEBUI_SHARED(
        title = "WebUI / 全局共享配置 (config.json)",
        fileName = "config.json",
        guestPath = "/root/.gemini/config/config.json",
        summary = "WebUI 与 CLI 共享配置：插件开关、共享权限与 Remote Control",
    ),
    MCP_SHARED(
        title = "共享 MCP 配置 (mcp_config.json)",
        fileName = "mcp_config.json",
        guestPath = "/root/.gemini/config/mcp_config.json",
        summary = "WebUI 与 CLI 共用的 MCP 服务器定义",
    ),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgySettingsEditorScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    onRestartContainerSessions: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectAgent: ((String) -> Unit)? = null,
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

    var selectedConfigTarget by rememberSaveable { mutableStateOf(AgyConfigTarget.CLI_SETTINGS) }
    var isRawMode by rememberSaveable { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var fileExists by remember { mutableStateOf(false) }
    var baseJson by remember { mutableStateOf(JsonObject(emptyMap())) }
    var draft by remember { mutableStateOf(AgyCliSettingsDraft()) }
    var webUiDraft by remember { mutableStateOf(AgyWebUiConfigDraft()) }
    var rawJsonText by remember { mutableStateOf("{}\n") }
    var parseError by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }

    // Dialog states
    var showModelDialog by remember { mutableStateOf(false) }
    var showEditorCmdDialog by remember { mutableStateOf(false) }
    var showUsageIndicatorsDialog by remember { mutableStateOf(false) }
    var addRuleBucket by remember { mutableStateOf<RuleBucket?>(null) }
    var showAddWorkspaceDialog by remember { mutableStateOf(false) }
    var showInvalidExitDialog by remember { mutableStateOf(false) }
    var showRemoteHostDialog by remember { mutableStateOf(false) }
    var showCliRemoteHostDialog by remember { mutableStateOf(false) }
    var showAddPluginDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentContainer?.id, selectedConfigTarget, reloadNonce) {
        val target = currentContainer ?: return@LaunchedEffect
        isLoading = true
        when (selectedConfigTarget) {
            AgyConfigTarget.CLI_SETTINGS -> {
                val loaded = withContext(Dispatchers.IO) {
                    AgySettingsManager.load(context.filesDir, target.id)
                }
                fileExists = loaded.fileExists
                baseJson = loaded.baseJson
                draft = loaded.draft
                rawJsonText = loaded.rawText
                parseError = loaded.parseError
                dirty = false
                if (loaded.parseError != null) {
                    isRawMode = true
                }
            }

            AgyConfigTarget.WEBUI_SHARED -> {
                val loaded = withContext(Dispatchers.IO) {
                    AgyWebUiConfigManager.loadWebUiConfig(context.filesDir, target.id)
                }
                fileExists = loaded.fileExists
                baseJson = loaded.baseJson
                webUiDraft = loaded.draft
                rawJsonText = loaded.rawText
                parseError = loaded.parseError
                dirty = false
                if (loaded.parseError != null) {
                    isRawMode = true
                }
            }

            AgyConfigTarget.MCP_SHARED -> {
                val loaded = withContext(Dispatchers.IO) {
                    AgyWebUiConfigManager.loadMcpConfig(context.filesDir, target.id)
                }
                fileExists = loaded.fileExists
                baseJson = loaded.baseJson
                rawJsonText = loaded.rawText
                parseError = loaded.parseError
                dirty = false
                isRawMode = true
            }
        }
        isLoading = false
    }

    fun switchToRawMode() {
        if (!isRawMode) {
            val merged = when (selectedConfigTarget) {
                AgyConfigTarget.CLI_SETTINGS -> AgySettingsManager.applyDraftToJson(baseJson, draft)
                AgyConfigTarget.WEBUI_SHARED -> AgyWebUiConfigManager.applyDraftToJson(baseJson, webUiDraft)
                AgyConfigTarget.MCP_SHARED -> baseJson
            }
            rawJsonText = AgySettingsManager.formatJsonObject(merged)
            parseError = null
            isRawMode = true
        }
    }

    fun switchToVisualMode() {
        if (selectedConfigTarget == AgyConfigTarget.MCP_SHARED) return
        if (isRawMode) {
            val res = AgyWebUiConfigManager.validateAndFormatRawJson(rawJsonText)
            res.onSuccess { (obj, formatted) ->
                baseJson = obj
                when (selectedConfigTarget) {
                    AgyConfigTarget.CLI_SETTINGS -> draft = AgySettingsManager.parseDraftFromJson(obj)
                    AgyConfigTarget.WEBUI_SHARED -> webUiDraft = AgyWebUiConfigManager.parseDraftFromJson(obj)
                    AgyConfigTarget.MCP_SHARED -> Unit
                }
                rawJsonText = formatted
                parseError = null
                isRawMode = false
            }.onFailure { err ->
                parseError = err.message ?: "JSON 语法错误，修复后再切回可视化模式"
            }
        }
    }

    fun performSave(
        restartAfterSave: Boolean,
        closeAfterSave: Boolean = false,
        nextTargetAfterSave: AgyConfigTarget? = null,
    ) {
        val target = currentContainer ?: run {
            if (nextTargetAfterSave != null) selectedConfigTarget = nextTargetAfterSave
            if (closeAfterSave) onClose()
            return
        }
        val activeTarget = selectedConfigTarget
        val currentRawMode = isRawMode
        val currentRawText = rawJsonText
        val currentBaseJson = baseJson
        val currentCliDraft = draft
        val currentWebUiDraft = webUiDraft
        scope.launch {
            val result: Result<Any> = withContext(Dispatchers.IO) {
                when (activeTarget) {
                    AgyConfigTarget.CLI_SETTINGS -> {
                        val settingsFile = AgySettingsManager.settingsFileForContainer(context.filesDir, target.id)
                        if (currentRawMode) {
                            AgySettingsManager.saveRawJson(settingsFile, currentRawText)
                        } else {
                            AgySettingsManager.saveDraft(settingsFile, currentBaseJson, currentCliDraft)
                        }
                    }

                    AgyConfigTarget.WEBUI_SHARED -> {
                        val configFile = AgyWebUiConfigManager.webUiConfigFileForContainer(context.filesDir, target.id)
                        if (currentRawMode) {
                            AgyWebUiConfigManager.saveWebUiRawJson(configFile, currentRawText)
                        } else {
                            AgyWebUiConfigManager.saveWebUiDraft(configFile, currentBaseJson, currentWebUiDraft)
                        }
                    }

                    AgyConfigTarget.MCP_SHARED -> {
                        val mcpFile = AgyWebUiConfigManager.mcpConfigFileForContainer(context.filesDir, target.id)
                        AgyWebUiConfigManager.saveMcpRawJson(mcpFile, currentRawText)
                    }
                }
            }
            result.onSuccess { savedObj ->
                when (savedObj) {
                    is com.msls1441.agyclibox.engine.LoadedAgySettings -> {
                        fileExists = savedObj.fileExists
                        baseJson = savedObj.baseJson
                        draft = savedObj.draft
                        rawJsonText = savedObj.rawText
                    }
                    is com.msls1441.agyclibox.engine.LoadedAgyWebUiConfig -> {
                        fileExists = savedObj.fileExists
                        baseJson = savedObj.baseJson
                        webUiDraft = savedObj.draft
                        rawJsonText = savedObj.rawText
                    }
                    is com.msls1441.agyclibox.engine.LoadedAgyMcpConfig -> {
                        fileExists = savedObj.fileExists
                        baseJson = savedObj.baseJson
                        rawJsonText = savedObj.rawText
                    }
                }
                parseError = null
                dirty = false
                if (nextTargetAfterSave != null) {
                    if (nextTargetAfterSave != AgyConfigTarget.MCP_SHARED) {
                        isRawMode = false
                    }
                    selectedConfigTarget = nextTargetAfterSave
                    Toast.makeText(context, "已自动保存 ${activeTarget.fileName}", Toast.LENGTH_SHORT).show()
                    return@onSuccess
                }
                when {
                    restartAfterSave -> {
                        Toast.makeText(
                            context,
                            "已保存 ${activeTarget.fileName}，正在重启「${target.name}」会话",
                            Toast.LENGTH_SHORT,
                        ).show()
                        onRestartContainerSessions(target.id)
                        onClose()
                    }
                    closeAfterSave -> {
                        Toast.makeText(
                            context,
                            "已自动保存 ${activeTarget.fileName}，重启会话后生效",
                            Toast.LENGTH_SHORT,
                        ).show()
                        onClose()
                    }
                    else -> {
                        Toast.makeText(
                            context,
                            "已保存 ${activeTarget.fileName} 到 ${target.name}",
                            Toast.LENGTH_SHORT,
                        ).show()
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

    fun switchConfigTarget(next: AgyConfigTarget) {
        if (next == selectedConfigTarget) return
        if (dirty && currentContainer != null) {
            if (isRawMode && AgyWebUiConfigManager.validateAndFormatRawJson(rawJsonText).isFailure) {
                parseError = AgyWebUiConfigManager.validateAndFormatRawJson(rawJsonText)
                    .exceptionOrNull()?.message ?: "当前 JSON 有误，请先修复再切换"
                Toast.makeText(context, "当前 JSON 有误，请修复后再切换配置文件", Toast.LENGTH_SHORT).show()
                return
            }
            performSave(restartAfterSave = false, closeAfterSave = false, nextTargetAfterSave = next)
        } else {
            if (next != AgyConfigTarget.MCP_SHARED) {
                isRawMode = false
            }
            selectedConfigTarget = next
        }
    }

    fun handleBackWithAutoSave() {
        val target = currentContainer
        if (target == null || !dirty) {
            onClose()
            return
        }
        if (isRawMode && AgyWebUiConfigManager.validateAndFormatRawJson(rawJsonText).isFailure) {
            parseError = AgyWebUiConfigManager.validateAndFormatRawJson(rawJsonText)
                .exceptionOrNull()?.message ?: "JSON 语法有误"
            showInvalidExitDialog = true
            return
        }
        performSave(restartAfterSave = false, closeAfterSave = true)
    }

    BackHandler(enabled = true) { handleBackWithAutoSave() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "Antigravity 配置",
                subtitle = currentContainer?.let { "${it.name} · ${selectedConfigTarget.fileName}" } ?: "无可用容器",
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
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
                        text = "请先在「容器」页面部署至少一个 Ubuntu 容器后再编辑 ~/.gemini/antigravity-cli/settings.json。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else {
            val matchedPreset: AgyPermissionPreset? = remember(draft) {
                when {
                    draft.agentMode == "" &&
                        draft.toolPermission == "request-review" &&
                        !draft.allowNonWorkspaceAccess &&
                        draft.artifactReviewPolicy == "asks-for-review" -> AgyPermissionPreset.STANDARD
                    draft.agentMode == "accept-edits" &&
                        draft.toolPermission == "always-proceed" &&
                        draft.allowNonWorkspaceAccess &&
                        draft.artifactReviewPolicy == "asks-for-review" -> AgyPermissionPreset.AUTO_EXEC_KEEP_PLAN
                    draft.agentMode == "accept-edits" &&
                        draft.toolPermission == "always-proceed" &&
                        draft.allowNonWorkspaceAccess &&
                        draft.artifactReviewPolicy == "always-proceed" -> AgyPermissionPreset.FULL_OPEN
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
                // Top unified Miuix dropdown card: Agent + Container + Edit Mode + Permission Preset
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (onSelectAgent != null) {
                            val agents = AgentRegistry.ALL
                            val agyIdx = agents.indexOfFirst { it.id == AgentRegistry.ID_AGY }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = agents.map { "${it.displayName} (${it.command})" },
                                selectedIndex = agyIdx,
                                title = "目标 AI Agent",
                                summary = selectedConfigTarget.guestPath,
                                onSelectedIndexChange = { nextIdx ->
                                    val chosen = agents.getOrNull(nextIdx) ?: return@WindowDropdownPreference
                                    if (chosen.id != AgentRegistry.ID_AGY) {
                                        onSelectAgent(chosen.id)
                                    }
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        val configTargets = AgyConfigTarget.entries
                        WindowDropdownPreference(
                            items = configTargets.map { it.title },
                            selectedIndex = selectedConfigTarget.ordinal,
                            title = "Antigravity 配置文件",
                            summary = "${selectedConfigTarget.guestPath} · ${selectedConfigTarget.summary}",
                            onSelectedIndexChange = { idx ->
                                configTargets.getOrNull(idx)?.let(::switchConfigTarget)
                            },
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        if (installedContainers.size > 1) {
                            val idx = installedContainers.indexOfFirst { it.id == currentContainer.id }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = installedContainers.map { it.name },
                                selectedIndex = idx,
                                title = "目标容器",
                                summary = selectedConfigTarget.guestPath,
                                onSelectedIndexChange = { nextIdx ->
                                    selectedContainerId = installedContainers[nextIdx].id
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }

                        if (selectedConfigTarget != AgyConfigTarget.MCP_SHARED) {
                            val editModeItems = listOf("可视化编辑", "JSON 源码")
                            WindowDropdownPreference(
                                items = editModeItems,
                                selectedIndex = if (isRawMode) 1 else 0,
                                title = "编辑模式",
                                summary = if (isRawMode) "直接编辑原始 JSON 文本" else "通过开关与下拉项配置，保留未知字段",
                                onSelectedIndexChange = { idx ->
                                    if (idx == 0) switchToVisualMode() else switchToRawMode()
                                },
                            )
                        }

                        if (selectedConfigTarget == AgyConfigTarget.CLI_SETTINGS && !isRawMode) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val presetLabels = listOf(
                                "标准审批",
                                "自动 + 保留计划审批",
                                "完全免审",
                                "自定义",
                            )
                            val presetSelectedIdx = when (matchedPreset) {
                                AgyPermissionPreset.STANDARD -> 0
                                AgyPermissionPreset.AUTO_EXEC_KEEP_PLAN -> 1
                                AgyPermissionPreset.FULL_OPEN -> 2
                                null -> 3
                            }
                            val presetSummary = matchedPreset?.summary ?: "当前为自定义权限组合"
                            WindowDropdownPreference(
                                items = presetLabels,
                                selectedIndex = presetSelectedIdx,
                                title = "一键权限预设",
                                summary = presetSummary,
                                onSelectedIndexChange = { idx ->
                                    val chosen = when (idx) {
                                        0 -> AgyPermissionPreset.STANDARD
                                        1 -> AgyPermissionPreset.AUTO_EXEC_KEEP_PLAN
                                        2 -> AgyPermissionPreset.FULL_OPEN
                                        else -> null
                                    }
                                    if (chosen != null) {
                                        draft = AgySettingsManager.applyPreset(draft, chosen)
                                        dirty = true
                                    }
                                },
                            )
                        }
                    }
                }

                // Error banner (e.g. malformed JSON)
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

                if (selectedConfigTarget == AgyConfigTarget.CLI_SETTINGS && !isRawMode) {
                    // 1. Safety & Permissions
                    item { SmallTitle(text = "安全与权限") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val modeOptions = AgySettingsManager.AGENT_MODE_OPTIONS
                            val modeIdx = modeOptions.indexOfFirst { it.value == draft.agentMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = modeOptions.map { it.shortLabel },
                                selectedIndex = modeIdx,
                                title = "Agent 模式 (agentMode)",
                                summary = modeOptions[modeIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(agentMode = modeOptions[idx].value)
                                    dirty = true
                                },
                            )
                            if (draft.agentMode == "auto") {
                                Text(
                                    text = "提示：Android PRoot 内核未开启 CONFIG_USER_NS，auto 模式会自动回退到 default；推荐改用 accept-edits + always-proceed。",
                                    fontSize = 11.sp,
                                    color = AgySemanticColors.warningColor(),
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val permOptions = AgySettingsManager.TOOL_PERMISSION_OPTIONS
                            val permIdx = permOptions.indexOfFirst { it.value == draft.toolPermission }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = permOptions.map { it.shortLabel },
                                selectedIndex = permIdx,
                                title = "工具权限 (toolPermission)",
                                summary = permOptions[permIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(toolPermission = permOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.allowNonWorkspaceAccess,
                                onCheckedChange = { enabled ->
                                    draft = draft.copy(allowNonWorkspaceAccess = enabled)
                                    dirty = true
                                },
                                title = "工作区外文件访问",
                                summary = "allowNonWorkspaceAccess · 允许读写当前目录以外的文件",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val reviewOptions = AgySettingsManager.ARTIFACT_REVIEW_OPTIONS
                            val reviewIdx = reviewOptions.indexOfFirst { it.value == draft.artifactReviewPolicy }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = reviewOptions.map { it.shortLabel },
                                selectedIndex = reviewIdx,
                                title = "计划 / Artifact 审核",
                                summary = reviewOptions[reviewIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(artifactReviewPolicy = reviewOptions[idx].value)
                                    dirty = true
                                },
                            )
                        }
                    }

                    // 1b. Permissions Rules & Trusted Workspaces
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                RuleChipSection(
                                    title = "允许规则 (permissions.allow)",
                                    items = draft.permissionsAllow,
                                    tint = AgySemanticColors.runningColor(),
                                    onAddClick = { addRuleBucket = RuleBucket.ALLOW },
                                    onRemove = { rule ->
                                        draft = draft.copy(permissionsAllow = draft.permissionsAllow - rule)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                RuleChipSection(
                                    title = "询问规则 (permissions.ask)",
                                    items = draft.permissionsAsk,
                                    tint = AgySemanticColors.warningColor(),
                                    onAddClick = { addRuleBucket = RuleBucket.ASK },
                                    onRemove = { rule ->
                                        draft = draft.copy(permissionsAsk = draft.permissionsAsk - rule)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                RuleChipSection(
                                    title = "禁止规则 (permissions.deny)",
                                    items = draft.permissionsDeny,
                                    tint = AgySemanticColors.errorColor(),
                                    onAddClick = { addRuleBucket = RuleBucket.DENY },
                                    onRemove = { rule ->
                                        draft = draft.copy(permissionsDeny = draft.permissionsDeny - rule)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                RuleChipSection(
                                    title = "受信任工作区 (trustedWorkspaces)",
                                    items = draft.trustedWorkspaces,
                                    tint = MiuixTheme.colorScheme.primary,
                                    onAddClick = { showAddWorkspaceDialog = true },
                                    onRemove = { dir ->
                                        draft = draft.copy(trustedWorkspaces = draft.trustedWorkspaces - dir)
                                        dirty = true
                                    },
                                )
                            }
                        }
                    }

                    // 2. Model & Quota
                    item { SmallTitle(text = "模型与额度") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "默认模型 (model)",
                                summary = draft.model.ifBlank { "未指定（使用账号默认模型）" },
                                onClick = { showModelDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val providerOptions = AgySettingsManager.MODEL_PROVIDER_OPTIONS
                            val providerIdx = providerOptions.indexOfFirst { it.value == draft.modelProvider }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = providerOptions.map { it.shortLabel },
                                selectedIndex = providerIdx,
                                title = "模型提供方",
                                summary = providerOptions[providerIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(modelProvider = providerOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.useG1Credits,
                                onCheckedChange = { enabled ->
                                    draft = draft.copy(useG1Credits = enabled)
                                    dirty = true
                                },
                                title = "使用 AI Credits",
                                summary = "useG1Credits · 套餐配额用完后自动消耗 AI Credits",
                            )
                        }
                    }

                    // 3. Interface & Behavior
                    item { SmallTitle(text = "界面与交互") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val verbOptions = AgySettingsManager.VERBOSITY_OPTIONS
                            val verbIdx = verbOptions.indexOfFirst { it.value == draft.verbosity }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = verbOptions.map { it.shortLabel },
                                selectedIndex = verbIdx,
                                title = "输出详细度",
                                summary = verbOptions[verbIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(verbosity = verbOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val schemeOptions = AgySettingsManager.COLOR_SCHEME_OPTIONS
                            val schemeIdx = schemeOptions.indexOfFirst { it.value == draft.colorScheme }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = schemeOptions.map { it.shortLabel },
                                selectedIndex = schemeIdx,
                                title = "CLI 配色",
                                summary = schemeOptions[schemeIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(colorScheme = schemeOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val altOptions = AgySettingsManager.ALT_SCREEN_OPTIONS
                            val altIdx = altOptions.indexOfFirst { it.value == draft.altScreenMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = altOptions.map { it.shortLabel },
                                selectedIndex = altIdx,
                                title = "渲染模式",
                                summary = altOptions[altIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(altScreenMode = altOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val queueOptions = AgySettingsManager.QUEUED_MESSAGES_OPTIONS
                            val queueIdx = queueOptions.indexOfFirst { it.value == draft.queuedMessages }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = queueOptions.map { it.shortLabel },
                                selectedIndex = queueIdx,
                                title = "排队消息策略",
                                summary = queueOptions[queueIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(queuedMessages = queueOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val speedOptions = AgySettingsManager.ANIMATION_SPEED_OPTIONS
                            val speedIdx = speedOptions.indexOfFirst { it.value == draft.runningLightSpeed }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = speedOptions.map { it.shortLabel },
                                selectedIndex = speedIdx,
                                title = "动画速度",
                                summary = speedOptions[speedIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(runningLightSpeed = speedOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val edModeOptions = AgySettingsManager.EDITOR_MODE_OPTIONS
                            val edModeIdx = edModeOptions.indexOfFirst { it.value == draft.editorMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = edModeOptions.map { it.shortLabel },
                                selectedIndex = edModeIdx,
                                title = "输入框编辑模式",
                                summary = edModeOptions[edModeIdx].description,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(editorMode = edModeOptions[idx].value)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "外部编辑器命令 (editor)",
                                summary = draft.editor.ifBlank { "auto" },
                                onClick = { showEditorCmdDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val usageSummary = remember(draft.usageIndicators) {
                                val knownOptions = AgySettingsManager.USAGE_INDICATOR_OPTIONS
                                val knownKeys = knownOptions.map { it.value }.toSet()
                                val labels = knownOptions
                                    .filter { it.value in draft.usageIndicators }
                                    .map { it.shortLabel } +
                                    draft.usageIndicators.filterNot { it in knownKeys }
                                if (labels.isEmpty()) "未显示任何指示器" else labels.joinToString(" · ")
                            }
                            ArrowPreference(
                                title = "状态栏用量指示器 (usageIndicators)",
                                summary = usageSummary,
                                onClick = { showUsageIndicatorsDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.notifications,
                                onCheckedChange = {
                                    draft = draft.copy(notifications = it)
                                    dirty = true
                                },
                                title = "终端响铃通知",
                                summary = "notifications · 需要审批或任务完成时响铃提示",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.showTips,
                                onCheckedChange = {
                                    draft = draft.copy(showTips = it)
                                    dirty = true
                                },
                                title = "显示使用小提示",
                                summary = "showTips · 生成回复期间展示使用技巧提示",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.copyOnSelect,
                                onCheckedChange = {
                                    draft = draft.copy(copyOnSelect = it)
                                    dirty = true
                                },
                                title = "选中即复制",
                                summary = "copyOnSelect · 在 alt-screen 模式下选区松手即自动复制",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.useTerminalCursor,
                                onCheckedChange = {
                                    draft = draft.copy(useTerminalCursor = it)
                                    dirty = true
                                },
                                title = "使用终端原生光标",
                                summary = "useTerminalCursor · 改用终端自身光标形态替代块状光标",
                            )
                        }
                    }
                } else if (selectedConfigTarget == AgyConfigTarget.WEBUI_SHARED && !isRawMode) {
                    // WebUI & Shared Global Config (`~/.gemini/config/config.json`) Visual Editor
                    item { SmallTitle(text = "WebUI 与全局常规 (userSettings)") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ArrowPreference(
                                title = "WebUI Remote Control 主机名",
                                summary = webUiDraft.remoteControlHostname.ifBlank { "默认（未自定义 remoteControlHostname）" },
                                onClick = { showRemoteHostDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = "CLI Remote Control 主机名",
                                summary = webUiDraft.cliRemoteControlHostname.ifBlank { "默认（未自定义 cliRemoteControlHostname）" },
                                onClick = { showCliRemoteHostDialog = true },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = webUiDraft.enableAdc,
                                onCheckedChange = { enabled ->
                                    webUiDraft = webUiDraft.copy(enableAdc = enabled)
                                    dirty = true
                                },
                                title = "启用应用默认凭据 (enableAdc)",
                                summary = "允许 Antigravity 使用 Google Cloud ADC 凭据",
                            )
                        }
                    }

                    item { SmallTitle(text = "插件开关 (plugins)") }
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = if (webUiDraft.pluginEnabledStates.isEmpty()) PaddingValues(14.dp) else PaddingValues(0.dp),
                        ) {
                            if (webUiDraft.pluginEnabledStates.isEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "暂无已配置插件开关（如 swarm）",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    HyperOsInlineAction(
                                        text = "+ 添加插件",
                                        onClick = { showAddPluginDialog = true },
                                    )
                                }
                            } else {
                                val entries = webUiDraft.pluginEnabledStates.entries.toList()
                                entries.forEachIndexed { idx, (pluginId, enabled) ->
                                    SwitchPreference(
                                        checked = enabled,
                                        onCheckedChange = { next ->
                                            val updated = LinkedHashMap(webUiDraft.pluginEnabledStates)
                                            updated[pluginId] = next
                                            webUiDraft = webUiDraft.copy(pluginEnabledStates = updated)
                                            dirty = true
                                        },
                                        title = pluginId,
                                        summary = "plugins.$pluginId.enabled",
                                    )
                                    if (idx < entries.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    HyperOsInlineAction(
                                        text = "+ 添加插件开关",
                                        onClick = { showAddPluginDialog = true },
                                    )
                                }
                            }
                        }
                    }

                    item { SmallTitle(text = "WebUI 与 CLI 共享权限规则 (permissions)") }
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "优先级：Deny > Ask > Allow，对 WebUI 与 CLI 共同生效。其余未知字段（如 sidecars）可在「JSON 源码」模式查看，保存时自动保留。",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    lineHeight = 16.sp,
                                )
                                RuleChipSection(
                                    title = "Allow 允许规则",
                                    items = webUiDraft.permissionsAllow,
                                    tint = AgySemanticColors.runningColor(),
                                    onAddClick = { addRuleBucket = RuleBucket.ALLOW },
                                    onRemove = { rule ->
                                        webUiDraft = webUiDraft.copy(permissionsAllow = webUiDraft.permissionsAllow - rule)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                RuleChipSection(
                                    title = "Ask 询问规则",
                                    items = webUiDraft.permissionsAsk,
                                    tint = AgySemanticColors.warningColor(),
                                    onAddClick = { addRuleBucket = RuleBucket.ASK },
                                    onRemove = { rule ->
                                        webUiDraft = webUiDraft.copy(permissionsAsk = webUiDraft.permissionsAsk - rule)
                                        dirty = true
                                    },
                                )
                                HorizontalDivider()
                                RuleChipSection(
                                    title = "Deny 禁止规则",
                                    items = webUiDraft.permissionsDeny,
                                    tint = AgySemanticColors.errorColor(),
                                    onAddClick = { addRuleBucket = RuleBucket.DENY },
                                    onRemove = { rule ->
                                        webUiDraft = webUiDraft.copy(permissionsDeny = webUiDraft.permissionsDeny - rule)
                                        dirty = true
                                    },
                                )
                            }
                        }
                    }
                } else {
                    // Raw JSON Source Editor Mode
                    item { SmallTitle(text = "${selectedConfigTarget.fileName} 源码编辑（自动校验与格式化）") }
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (fileExists) "已加载现有配置" else "保存后新建文件",
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (selectedConfigTarget == AgyConfigTarget.MCP_SHARED) {
                                            HyperOsInlineAction(
                                                text = "示例",
                                                onClick = {
                                                    rawJsonText = AgyWebUiConfigManager.MCP_SAMPLE_TEMPLATE
                                                    dirty = true
                                                    parseError = null
                                                },
                                            )
                                        }
                                        HyperOsInlineAction(
                                            text = "重读",
                                            onClick = { reloadNonce++ },
                                        )
                                        HyperOsInlineAction(
                                            text = "格式化",
                                            onClick = {
                                                AgyWebUiConfigManager.validateAndFormatRawJson(rawJsonText)
                                                    .onSuccess { (_, formatted) ->
                                                        rawJsonText = formatted
                                                        parseError = null
                                                    }
                                                    .onFailure { err ->
                                                        parseError = err.message ?: "JSON 格式错误"
                                                    }
                                            },
                                        )
                                        HyperOsInlineAction(
                                            text = "复制",
                                            onClick = {
                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                cm?.setPrimaryClip(ClipData.newPlainText(selectedConfigTarget.fileName, rawJsonText))
                                                Toast.makeText(context, "已复制 JSON", Toast.LENGTH_SHORT).show()
                                            },
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 260.dp, max = 440.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MiuixTheme.colorScheme.surface)
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp),
                                ) {
                                    BasicTextField(
                                        value = rawJsonText,
                                        onValueChange = {
                                            rawJsonText = it
                                            dirty = true
                                            parseError = AgySettingsManager.validateAndFormatRawJson(it)
                                                .exceptionOrNull()?.message
                                        },
                                        textStyle = TextStyle(
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            lineHeight = 18.sp,
                                        ),
                                        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Save & Save-and-Restart Actions (kept per user request; Back also auto-saves!)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "返回时会自动保存修改；也可直接点击下方按钮保存或立即重启终端与 WebUI 会话使配置生效（未知字段原样保留）。",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    lineHeight = 16.sp,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = { performSave(restartAfterSave = false) },
                                        enabled = !isLoading && (!isRawMode || parseError == null),
                                        colors = ButtonDefaults.buttonColors(),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("仅保存", style = MiuixTheme.textStyles.button)
                                    }
                                    Button(
                                        onClick = { performSave(restartAfterSave = true) },
                                        enabled = !isLoading && (!isRawMode || parseError == null),
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("保存并重启会话", style = MiuixTheme.textStyles.button)
                                    }
                                }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Invalid JSON on exit dialog
    if (showInvalidExitDialog) {
        WindowDialog(
            show = true,
            title = "JSON 格式有误，无法自动保存",
            summary = parseError ?: "请修复 JSON 语法后再保存，或放弃本次修改直接返回。",
            onDismissRequest = { showInvalidExitDialog = false },
        ) {
            DialogActionFooter(
                negativeText = "放弃修改返回",
                positiveText = "留在此页修复",
                onNegative = {
                    showInvalidExitDialog = false
                    onClose()
                },
                onPositive = { showInvalidExitDialog = false },
            )
        }
    }

    // Model Edit Dialog
    if (showModelDialog) {
        val modelState = rememberTextFieldState(draft.model)
        WindowDialog(
            show = true,
            title = "设置默认模型 (model)",
            summary = "输入模型显示名称（如 Gemini 4 Neon (XHigh)），留空则使用账号默认模型",
            onDismissRequest = { showModelDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = modelState,
                    label = "模型名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "确定",
                    onNegative = { showModelDialog = false },
                    onPositive = {
                        draft = draft.copy(model = modelState.text.toString().trim())
                        dirty = true
                        showModelDialog = false
                    },
                )
            }
        }
    }

    // Editor Command Dialog
    if (showEditorCmdDialog) {
        val editorState = rememberTextFieldState(draft.editor)
        WindowDialog(
            show = true,
            title = "设置外部编辑器 (editor)",
            summary = "输入 auto / vim / nano 或自定义编辑器命令",
            onDismissRequest = { showEditorCmdDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = editorState,
                    label = "编辑器命令",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "确定",
                    onNegative = { showEditorCmdDialog = false },
                    onPositive = {
                        draft = draft.copy(editor = editorState.text.toString().trim().ifEmpty { "auto" })
                        dirty = true
                        showEditorCmdDialog = false
                    },
                )
            }
        }
    }

    // Usage Indicators Multi-Select Dialog
    if (showUsageIndicatorsDialog) {
        WindowDialog(
            show = true,
            title = "状态栏用量指示器",
            summary = "选择要在终端状态栏展示的用量信息（支持多选）",
            onDismissRequest = { showUsageIndicatorsDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    val options = AgySettingsManager.USAGE_INDICATOR_OPTIONS
                    options.forEachIndexed { idx, opt ->
                        val checked = opt.value in draft.usageIndicators
                        SwitchPreference(
                            checked = checked,
                            onCheckedChange = { enabled ->
                                val next = if (enabled) {
                                    (draft.usageIndicators + opt.value).distinct()
                                } else {
                                    draft.usageIndicators - opt.value
                                }
                                draft = draft.copy(usageIndicators = next)
                                dirty = true
                            },
                            title = opt.shortLabel,
                            summary = opt.description,
                        )
                        if (idx < options.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
                Button(
                    onClick = { showUsageIndicatorsDialog = false },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "完成", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // Add Permission Rule Dialog
    addRuleBucket?.let { bucket ->
        val ruleState = rememberTextFieldState("")
        WindowDialog(
            show = true,
            title = "添加 ${bucket.title}",
            summary = bucket.hint,
            onDismissRequest = { addRuleBucket = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AgySettingsManager.PERMISSION_RULE_TEMPLATES.forEach { tpl ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.13f))
                                .clickable {
                                    ruleState.edit { replace(0, length, tpl) }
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
                TextField(
                    state = ruleState,
                    label = "权限规则表达式",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "添加",
                    onNegative = { addRuleBucket = null },
                    onPositive = {
                        val rule = ruleState.text.toString().trim()
                        if (rule.isNotEmpty()) {
                            if (selectedConfigTarget == AgyConfigTarget.WEBUI_SHARED) {
                                webUiDraft = when (bucket) {
                                    RuleBucket.ALLOW -> webUiDraft.copy(permissionsAllow = (webUiDraft.permissionsAllow + rule).distinct())
                                    RuleBucket.ASK -> webUiDraft.copy(permissionsAsk = (webUiDraft.permissionsAsk + rule).distinct())
                                    RuleBucket.DENY -> webUiDraft.copy(permissionsDeny = (webUiDraft.permissionsDeny + rule).distinct())
                                }
                            } else {
                                draft = when (bucket) {
                                    RuleBucket.ALLOW -> draft.copy(permissionsAllow = (draft.permissionsAllow + rule).distinct())
                                    RuleBucket.ASK -> draft.copy(permissionsAsk = (draft.permissionsAsk + rule).distinct())
                                    RuleBucket.DENY -> draft.copy(permissionsDeny = (draft.permissionsDeny + rule).distinct())
                                }
                            }
                            dirty = true
                        }
                        addRuleBucket = null
                    },
                )
            }
        }
    }

    // WebUI Remote Control Hostname Dialog
    if (showRemoteHostDialog) {
        val hostState = rememberTextFieldState(webUiDraft.remoteControlHostname)
        WindowDialog(
            show = true,
            title = "WebUI Remote Control 主机名",
            summary = "对应 userSettings.remoteControlHostname，留空移除自定义名称",
            onDismissRequest = { showRemoteHostDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = hostState,
                    label = "主机名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "确定",
                    onNegative = { showRemoteHostDialog = false },
                    onPositive = {
                        webUiDraft = webUiDraft.copy(remoteControlHostname = hostState.text.toString().trim())
                        dirty = true
                        showRemoteHostDialog = false
                    },
                )
            }
        }
    }

    // CLI Remote Control Hostname Dialog
    if (showCliRemoteHostDialog) {
        val cliHostState = rememberTextFieldState(webUiDraft.cliRemoteControlHostname)
        WindowDialog(
            show = true,
            title = "CLI Remote Control 主机名",
            summary = "对应 userSettings.cliRemoteControlHostname，留空移除自定义名称",
            onDismissRequest = { showCliRemoteHostDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = cliHostState,
                    label = "主机名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "确定",
                    onNegative = { showCliRemoteHostDialog = false },
                    onPositive = {
                        webUiDraft = webUiDraft.copy(cliRemoteControlHostname = cliHostState.text.toString().trim())
                        dirty = true
                        showCliRemoteHostDialog = false
                    },
                )
            }
        }
    }

    // Add Plugin Toggle Dialog
    if (showAddPluginDialog) {
        val pluginState = rememberTextFieldState("")
        WindowDialog(
            show = true,
            title = "添加插件开关",
            summary = "填写插件 ID（如 swarm），将在 plugins.<id>.enabled 中创建开关",
            onDismissRequest = { showAddPluginDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = pluginState,
                    label = "插件 ID",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "添加",
                    onNegative = { showAddPluginDialog = false },
                    onPositive = {
                        val id = pluginState.text.toString().trim()
                        if (id.isNotEmpty()) {
                            val updated = LinkedHashMap(webUiDraft.pluginEnabledStates)
                            updated.putIfAbsent(id, true)
                            webUiDraft = webUiDraft.copy(pluginEnabledStates = updated)
                            dirty = true
                        }
                        showAddPluginDialog = false
                    },
                )
            }
        }
    }

    // Add Trusted Workspace Dialog
    if (showAddWorkspaceDialog) {
        val wsState = rememberTextFieldState("/root")
        WindowDialog(
            show = true,
            title = "添加受信任工作区",
            summary = "填入容器内绝对目录路径（如 /root、/root/agycli、/root/containers-shared）",
            onDismissRequest = { showAddWorkspaceDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = wsState,
                    label = "目录路径",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                DialogActionFooter(
                    negativeText = "取消",
                    positiveText = "添加",
                    onNegative = { showAddWorkspaceDialog = false },
                    onPositive = {
                        val path = wsState.text.toString().trim()
                        if (path.startsWith("/")) {
                            draft = draft.copy(trustedWorkspaces = (draft.trustedWorkspaces + path).distinct())
                            dirty = true
                        }
                        showAddWorkspaceDialog = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleChipSection(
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
