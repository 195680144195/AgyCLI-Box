package com.msls1441.agyclibox.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.ui.components.DialogActionFooter
import com.msls1441.agyclibox.ui.components.HyperOsInlineAction
import com.msls1441.agyclibox.ui.components.StatusPill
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
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Refresh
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgySettingsEditorScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    onRestartContainerSessions: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = true) { onClose() }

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
    var isLoading by remember { mutableStateOf(false) }
    var fileExists by remember { mutableStateOf(false) }
    var baseJson by remember { mutableStateOf(JsonObject(emptyMap())) }
    var draft by remember { mutableStateOf(AgyCliSettingsDraft()) }
    var rawJsonText by remember { mutableStateOf("{}\n") }
    var parseError by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }

    // Dialog states
    var showModelDialog by remember { mutableStateOf(false) }
    var showEditorCmdDialog by remember { mutableStateOf(false) }
    var addRuleBucket by remember { mutableStateOf<RuleBucket?>(null) }
    var showAddWorkspaceDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentContainer?.id, reloadNonce) {
        val target = currentContainer ?: return@LaunchedEffect
        isLoading = true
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
        isLoading = false
    }

    fun switchToRawMode() {
        if (!isRawMode) {
            val merged = AgySettingsManager.applyDraftToJson(baseJson, draft)
            rawJsonText = AgySettingsManager.formatJsonObject(merged)
            parseError = null
            isRawMode = true
        }
    }

    fun switchToVisualMode() {
        if (isRawMode) {
            val res = AgySettingsManager.validateAndFormatRawJson(rawJsonText)
            res.onSuccess { (obj, formatted) ->
                baseJson = obj
                draft = AgySettingsManager.parseDraftFromJson(obj)
                rawJsonText = formatted
                parseError = null
                isRawMode = false
            }.onFailure { err ->
                parseError = err.message ?: "JSON 语法错误，修复后再切回可视化模式"
            }
        }
    }

    fun performSave(restartAfterSave: Boolean) {
        val target = currentContainer ?: return
        scope.launch {
            val settingsFile = AgySettingsManager.settingsFileForContainer(context.filesDir, target.id)
            val result = withContext(Dispatchers.IO) {
                if (isRawMode) {
                    AgySettingsManager.saveRawJson(settingsFile, rawJsonText)
                } else {
                    AgySettingsManager.saveDraft(settingsFile, baseJson, draft)
                }
            }
            result.onSuccess { saved ->
                fileExists = saved.fileExists
                baseJson = saved.baseJson
                draft = saved.draft
                rawJsonText = saved.rawText
                parseError = null
                dirty = false
                if (restartAfterSave) {
                    Toast.makeText(
                        context,
                        "已保存 settings.json，正在重启「${target.name}」会话",
                        Toast.LENGTH_SHORT,
                    ).show()
                    onRestartContainerSessions(target.id)
                    onClose()
                } else {
                    Toast.makeText(
                        context,
                        "已保存到 ${target.name}，新启动或重启 agy 后生效",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }.onFailure { err ->
                parseError = err.message ?: "保存失败"
                Toast.makeText(context, "保存失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "Agy CLI 配置",
                subtitle = currentContainer?.let { "${it.name} · settings.json" } ?: "无可用容器",
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { reloadNonce++ },
                        enabled = currentContainer != null && !isLoading,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Refresh,
                            contentDescription = "重新读取",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    if (currentContainer != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (dirty) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                                )
                                .clickable(enabled = !isLoading) { performSave(restartAfterSave = false) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (dirty) "保存*" else "保存",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dirty) Color.White else MiuixTheme.colorScheme.primary,
                            )
                        }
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Container picker (when > 1 installed containers) & Mode switcher
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (installedContainers.size > 1) {
                            val idx = installedContainers.indexOfFirst { it.id == currentContainer.id }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = installedContainers.map { it.name },
                                selectedIndex = idx,
                                title = "目标容器",
                                summary = "/root/.gemini/antigravity-cli/settings.json",
                                onSelectedIndexChange = { nextIdx ->
                                    selectedContainerId = installedContainers[nextIdx].id
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ModeSegmentChip(
                                text = "可视化编辑",
                                selected = !isRawMode,
                                onClick = { switchToVisualMode() },
                                modifier = Modifier.weight(1f),
                            )
                            ModeSegmentChip(
                                text = "JSON 源码",
                                selected = isRawMode,
                                onClick = { switchToRawMode() },
                                modifier = Modifier.weight(1f),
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

                if (!isRawMode) {
                    // 1. One-tap Permission Presets
                    item { SmallTitle(text = "一键权限预设") }
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AgyPermissionPreset.entries.forEach { preset ->
                                    val isCurrentPreset = when (preset) {
                                        AgyPermissionPreset.STANDARD ->
                                            draft.agentMode == "" &&
                                                draft.toolPermission == "request-review" &&
                                                !draft.allowNonWorkspaceAccess &&
                                                draft.artifactReviewPolicy == "asks-for-review"
                                        AgyPermissionPreset.AUTO_EXEC_KEEP_PLAN ->
                                            draft.agentMode == "accept-edits" &&
                                                draft.toolPermission == "always-proceed" &&
                                                draft.allowNonWorkspaceAccess &&
                                                draft.artifactReviewPolicy == "asks-for-review"
                                        AgyPermissionPreset.FULL_OPEN ->
                                            draft.agentMode == "accept-edits" &&
                                                draft.toolPermission == "always-proceed" &&
                                                draft.allowNonWorkspaceAccess &&
                                                draft.artifactReviewPolicy == "always-proceed"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrentPreset) {
                                            MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MiuixTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(
                                            width = if (isCurrentPreset) 1.dp else 0.5.dp,
                                            color = if (isCurrentPreset) {
                                                MiuixTheme.colorScheme.primary.copy(alpha = 0.55f)
                                            } else {
                                                MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                draft = AgySettingsManager.applyPreset(draft, preset)
                                                dirty = true
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = preset.title,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isCurrentPreset) {
                                                        MiuixTheme.colorScheme.primary
                                                    } else {
                                                        MiuixTheme.colorScheme.onSurface
                                                    },
                                                )
                                                Text(
                                                    text = preset.summary,
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
                                            }
                                            if (isCurrentPreset) {
                                                StatusPill(text = "当前", color = MiuixTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Safety & Permissions
                    item { SmallTitle(text = "安全与权限") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val modeOptions = AgySettingsManager.AGENT_MODE_OPTIONS
                            val modeIdx = modeOptions.indexOfFirst { it.first == draft.agentMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = modeOptions.map { it.second },
                                selectedIndex = modeIdx,
                                title = "Agent 模式 (agentMode)",
                                summary = modeOptions[modeIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(agentMode = modeOptions[idx].first)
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
                            val permIdx = permOptions.indexOfFirst { it.first == draft.toolPermission }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = permOptions.map { it.second },
                                selectedIndex = permIdx,
                                title = "工具权限 (toolPermission)",
                                summary = permOptions[permIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(toolPermission = permOptions[idx].first)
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
                                title = "工作区外文件访问 (allowNonWorkspaceAccess)",
                                summary = "允许读写当前工作目录以外的文件（含共享目录等）",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val reviewOptions = AgySettingsManager.ARTIFACT_REVIEW_OPTIONS
                            val reviewIdx = reviewOptions.indexOfFirst { it.first == draft.artifactReviewPolicy }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = reviewOptions.map { it.second },
                                selectedIndex = reviewIdx,
                                title = "计划 / Artifact 审核 (artifactReviewPolicy)",
                                summary = reviewOptions[reviewIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(artifactReviewPolicy = reviewOptions[idx].first)
                                    dirty = true
                                },
                            )
                        }
                    }

                    // 2b. Permissions Rules & Trusted Workspaces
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

                    // 3. Model & Quota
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
                            val providerIdx = providerOptions.indexOfFirst { it.first == draft.modelProvider }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = providerOptions.map { it.second },
                                selectedIndex = providerIdx,
                                title = "模型提供方 (modelProvider)",
                                summary = providerOptions[providerIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(modelProvider = providerOptions[idx].first)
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
                                title = "使用 AI Credits (useG1Credits)",
                                summary = "套餐配额用完后是否自动消耗 AI Credits",
                            )
                        }
                    }

                    // 4. Interface & Behavior
                    item { SmallTitle(text = "界面与交互") }
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            val verbOptions = AgySettingsManager.VERBOSITY_OPTIONS
                            val verbIdx = verbOptions.indexOfFirst { it.first == draft.verbosity }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = verbOptions.map { it.second },
                                selectedIndex = verbIdx,
                                title = "输出详细度 (verbosity)",
                                summary = verbOptions[verbIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(verbosity = verbOptions[idx].first)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val schemeOptions = AgySettingsManager.COLOR_SCHEME_OPTIONS
                            val schemeIdx = schemeOptions.indexOfFirst { it.first == draft.colorScheme }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = schemeOptions.map { it.second },
                                selectedIndex = schemeIdx,
                                title = "CLI 配色 (colorScheme)",
                                summary = schemeOptions[schemeIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(colorScheme = schemeOptions[idx].first)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val altOptions = AgySettingsManager.ALT_SCREEN_OPTIONS
                            val altIdx = altOptions.indexOfFirst { it.first == draft.altScreenMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = altOptions.map { it.second },
                                selectedIndex = altIdx,
                                title = "渲染模式 (altScreenMode)",
                                summary = altOptions[altIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(altScreenMode = altOptions[idx].first)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val queueOptions = AgySettingsManager.QUEUED_MESSAGES_OPTIONS
                            val queueIdx = queueOptions.indexOfFirst { it.first == draft.queuedMessages }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = queueOptions.map { it.second },
                                selectedIndex = queueIdx,
                                title = "排队消息策略 (queuedMessages)",
                                summary = queueOptions[queueIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(queuedMessages = queueOptions[idx].first)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val speedOptions = AgySettingsManager.ANIMATION_SPEED_OPTIONS
                            val speedIdx = speedOptions.indexOfFirst { it.first == draft.runningLightSpeed }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = speedOptions.map { it.second },
                                selectedIndex = speedIdx,
                                title = "动画速度 (runningLightSpeed)",
                                summary = speedOptions[speedIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(runningLightSpeed = speedOptions[idx].first)
                                    dirty = true
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val edModeOptions = AgySettingsManager.EDITOR_MODE_OPTIONS
                            val edModeIdx = edModeOptions.indexOfFirst { it.first == draft.editorMode }.coerceAtLeast(0)
                            WindowDropdownPreference(
                                items = edModeOptions.map { it.second },
                                selectedIndex = edModeIdx,
                                title = "输入框编辑模式 (editorMode)",
                                summary = edModeOptions[edModeIdx].second,
                                onSelectedIndexChange = { idx ->
                                    draft = draft.copy(editorMode = edModeOptions[idx].first)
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
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "状态栏用量指示器 (usageIndicators)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AgySettingsManager.USAGE_INDICATOR_OPTIONS.forEach { (key, label) ->
                                        val selected = key in draft.usageIndicators
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(
                                                    if (selected) {
                                                        MiuixTheme.colorScheme.primary
                                                    } else {
                                                        MiuixTheme.colorScheme.surface
                                                    },
                                                )
                                                .clickable {
                                                    val next = if (selected) {
                                                        draft.usageIndicators - key
                                                    } else {
                                                        draft.usageIndicators + key
                                                    }
                                                    draft = draft.copy(usageIndicators = next)
                                                    dirty = true
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (selected) Color.White else MiuixTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.notifications,
                                onCheckedChange = {
                                    draft = draft.copy(notifications = it)
                                    dirty = true
                                },
                                title = "终端响铃通知 (notifications)",
                                summary = "需要审批或任务完成时发送终端响铃",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.showTips,
                                onCheckedChange = {
                                    draft = draft.copy(showTips = it)
                                    dirty = true
                                },
                                title = "显示使用小提示 (showTips)",
                                summary = "生成回复期间展示使用技巧提示",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.copyOnSelect,
                                onCheckedChange = {
                                    draft = draft.copy(copyOnSelect = it)
                                    dirty = true
                                },
                                title = "选中即复制 (copyOnSelect)",
                                summary = "在 alt-screen 模式下选区松手即自动复制",
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SwitchPreference(
                                checked = draft.useTerminalCursor,
                                onCheckedChange = {
                                    draft = draft.copy(useTerminalCursor = it)
                                    dirty = true
                                },
                                title = "使用终端原生光标 (useTerminalCursor)",
                                summary = "改用终端自身的光标形态替代块状光标",
                            )
                        }
                    }
                } else {
                    // Raw JSON Source Editor Mode
                    item { SmallTitle(text = "JSON 源码编辑（自动校验与格式化）") }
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
                                        text = if (fileExists) "已加载现有配置文件" else "文件尚未创建（保存后新建）",
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        HyperOsInlineAction(
                                            text = "格式化",
                                            onClick = {
                                                AgySettingsManager.validateAndFormatRawJson(rawJsonText)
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
                                                cm?.setPrimaryClip(ClipData.newPlainText("settings.json", rawJsonText))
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

                // Bottom Save Actions
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "保存将原子写入容器内 /root/.gemini/antigravity-cli/settings.json，未展示的高阶或未知字段会原样保留。",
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
                                    Text("保存并重启终端", style = MiuixTheme.textStyles.button)
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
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
                            draft = when (bucket) {
                                RuleBucket.ALLOW -> draft.copy(permissionsAllow = (draft.permissionsAllow + rule).distinct())
                                RuleBucket.ASK -> draft.copy(permissionsAsk = (draft.permissionsAsk + rule).distinct())
                                RuleBucket.DENY -> draft.copy(permissionsDeny = (draft.permissionsDeny + rule).distinct())
                            }
                            dirty = true
                        }
                        addRuleBucket = null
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

@Composable
private fun ModeSegmentChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surface,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else MiuixTheme.colorScheme.onSurface,
        )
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
