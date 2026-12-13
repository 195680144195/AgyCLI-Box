package com.msls1441.agyclibox.ui.files

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.engine.ContainerFileManager
import com.msls1441.agyclibox.engine.ProotCommandBuilder
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.formatBytes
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
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.AddFolder
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Import
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ContainerFileBrowserScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialPath: String = "/root",
    crossContainerShare: CrossContainerShareConfig = CrossContainerShareConfig(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val extraMounts = remember(crossContainerShare) {
        listOfNotNull(
            ProotCommandBuilder.buildCrossContainerSharedMount(
                filesDir = context.filesDir,
                shareConfig = crossContainerShare,
                ensureHostDir = true,
            ),
        )
    }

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
                ?: installedContainers.firstOrNull()?.id
                ?: containers.firstOrNull()?.id,
        )
    }

    val currentContainer = remember(selectedContainerId, containers, installedContainers) {
        installedContainers.firstOrNull { it.id == selectedContainerId }
            ?: installedContainers.firstOrNull()
            ?: containers.firstOrNull { it.id == selectedContainerId }
            ?: containers.firstOrNull()
    }

    var currentPath by rememberSaveable(initialPath) {
        mutableStateOf(initialPath.ifBlank { "/root" })
    }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<ContainerFileEntry>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showContainerPicker by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var selectedEntryForActions by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var renameTarget by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var previewTitle by remember { mutableStateOf("") }
    var previewText by remember { mutableStateOf<String?>(null) }
    var pendingExportEntry by remember { mutableStateOf<ContainerFileEntry?>(null) }

    BackHandler(enabled = true) {
        if (currentPath != "/") {
            currentPath = ContainerFileManager.parentGuestPath(currentPath)
        } else {
            onClose()
        }
    }

    LaunchedEffect(currentContainer?.id, currentPath, refreshNonce, extraMounts) {
        val target = currentContainer
        if (target == null) {
            entries = emptyList()
            errorMessage = "暂无已安装的容器"
            return@LaunchedEffect
        }
        isLoading = true
        errorMessage = null
        val res = ContainerFileManager.listDirectory(context, target, currentPath, extraMounts)
        res.onSuccess { list ->
            entries = list
        }.onFailure { err ->
            entries = emptyList()
            errorMessage = err.message ?: "无法读取目录"
        }
        isLoading = false
    }

    val multiImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        val target = currentContainer ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val importDir = currentPath
        scope.launch {
            var successCount = 0
            var failMessage: String? = null
            uris.forEach { uri ->
                val name = resolveDisplayName(context, uri) ?: "imported-${System.currentTimeMillis()}"
                val res = ContainerFileManager.importFromUri(
                    context = context,
                    container = target,
                    targetDirGuestPath = importDir,
                    sourceUri = uri,
                    displayName = name,
                    extraMounts = extraMounts,
                )
                if (res.isSuccess) {
                    successCount++
                } else {
                    failMessage = res.exceptionOrNull()?.message
                }
            }
            refreshNonce++
            val toastMsg = if (failMessage == null) {
                "已导入 $successCount 个文件到 $importDir"
            } else {
                "导入 $successCount 个成功；部分失败：$failMessage"
            }
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        }
    }

    val exportCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { destUri: Uri? ->
        val target = currentContainer ?: return@rememberLauncherForActivityResult
        val entry = pendingExportEntry ?: return@rememberLauncherForActivityResult
        pendingExportEntry = null
        if (destUri == null) return@rememberLauncherForActivityResult
        scope.launch {
            ContainerFileManager.exportToUri(
                context = context,
                container = target,
                sourceGuestPath = entry.guestPath,
                destUri = destUri,
                extraMounts = extraMounts,
            ).onSuccess { bytes ->
                Toast.makeText(
                    context,
                    "已导出 ${entry.name} (${formatBytes(bytes)})",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "导出失败：${err.message}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "容器文件",
                subtitle = currentContainer?.name ?: "未选择容器",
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
                        onClick = { showCreateFolderDialog = true },
                        enabled = currentContainer != null,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.AddFolder,
                            contentDescription = "新建文件夹",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = { multiImportLauncher.launch(arrayOf("*/*")) },
                        enabled = currentContainer != null,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Import,
                            contentDescription = "导入文件",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { refreshNonce++ }) {
                        Icon(
                            imageVector = MiuixIcons.Refresh,
                            contentDescription = "刷新",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            // Container selector pill + Path breadcrumb + quick jumps
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable { showContainerPicker = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "容器：${currentContainer?.name ?: "无"} ▾",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "${entries.size} 项",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }

                // Breadcrumb trail
                PathBreadcrumbBar(
                    currentPath = currentPath,
                    onSelectPath = { currentPath = it },
                )

                // Quick-jump chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (currentPath != "/") {
                        QuickJumpChip(
                            label = "上级目录",
                            selected = false,
                            onClick = { currentPath = ContainerFileManager.parentGuestPath(currentPath) },
                        )
                    }
                    listOf("/root", "/root/agycli", "/etc", "/").forEach { quickPath ->
                        QuickJumpChip(
                            label = quickPath,
                            selected = currentPath == quickPath,
                            onClick = { currentPath = quickPath },
                        )
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }

            val err = errorMessage
            if (err != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(18.dp),
                    ) {
                        Text(
                            text = "无法打开 $currentPath",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AgySemanticColors.errorColor(),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = err,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (currentPath != "/") {
                                TextButton(
                                    text = "返回上级",
                                    onClick = { currentPath = ContainerFileManager.parentGuestPath(currentPath) },
                                )
                            }
                            Button(
                                onClick = { refreshNonce++ },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text("重试", style = MiuixTheme.textStyles.button)
                            }
                        }
                    }
                }
            } else if (!isLoading && entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(20.dp),
                    ) {
                        Text(
                            text = "目录为空",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "可使用右上角按钮在此目录新建文件夹或从手机导入文件。",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(entries, key = { it.guestPath }) { entry ->
                        FileEntryRowCard(
                            entry = entry,
                            onTap = {
                                if (entry.isDirectory) {
                                    currentPath = entry.guestPath
                                } else {
                                    selectedEntryForActions = entry
                                }
                            },
                            onMoreClick = { selectedEntryForActions = entry },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    // Container switcher dialog
    if (showContainerPicker) {
        WindowDialog(
            show = true,
            title = "选择要浏览的容器",
            summary = "仅可浏览已安装 rootfs 的容器及其共享挂载目录",
            onDismissRequest = { showContainerPicker = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val list = if (installedContainers.isNotEmpty()) installedContainers else containers
                list.forEach { container ->
                    val isCurrent = container.id == currentContainer?.id
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(12.dp),
                        onClick = {
                            selectedContainerId = container.id
                            currentPath = "/root"
                            showContainerPicker = false
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = container.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = container.installProfile.displayName,
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            if (isCurrent) {
                                StatusPill(text = "当前", color = MiuixTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                TextButton(
                    text = "关闭",
                    onClick = { showContainerPicker = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Create folder dialog
    if (showCreateFolderDialog && currentContainer != null) {
        val folderState = rememberTextFieldState("")
        var folderErr by remember { mutableStateOf<String?>(null) }
        WindowDialog(
            show = true,
            title = "新建文件夹",
            summary = "目标目录：$currentPath",
            onDismissRequest = { showCreateFolderDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = folderState,
                    label = "文件夹名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                folderErr?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = AgySemanticColors.errorColor())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { showCreateFolderDialog = false },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val name = folderState.text.toString().trim()
                            if (name.isEmpty()) {
                                folderErr = "请输入文件夹名称"
                                return@Button
                            }
                            scope.launch {
                                ContainerFileManager.createDirectory(
                                    context = context,
                                    container = currentContainer,
                                    parentGuestPath = currentPath,
                                    folderName = name,
                                    extraMounts = extraMounts,
                                ).onSuccess {
                                    showCreateFolderDialog = false
                                    refreshNonce++
                                }.onFailure { err ->
                                    folderErr = err.message ?: "创建失败"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("创建", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // File/Directory Action Sheet Dialog
    selectedEntryForActions?.let { entry ->
        if (currentContainer != null) {
            WindowDialog(
                show = true,
                title = entry.name,
                summary = "${entry.guestPath} · ${if (entry.isDirectory) "文件夹" else formatBytes(entry.sizeBytes)}",
                onDismissRequest = { selectedEntryForActions = null },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        if (!entry.isDirectory) {
                            ArrowPreference(
                                title = "导出到手机 (另存为)",
                                summary = "通过系统文件选择器保存到手机任意目录",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Download,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    pendingExportEntry = entry
                                    exportCreateLauncher.launch(entry.name)
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                            ArrowPreference(
                                title = "快速导出到共享目录",
                                summary = "复制到默认共享目录 (/storage/emulated/0/Download/agycli)",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Folder,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    scope.launch {
                                        ContainerFileManager.quickExportToSharedDir(
                                            context = context,
                                            container = currentContainer,
                                            sourceGuestPath = entry.guestPath,
                                            extraMounts = extraMounts,
                                        ).onSuccess { dest ->
                                            Toast.makeText(
                                                context,
                                                "已导出到：${dest.absolutePath}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "快速导出失败：${err.message}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                            ArrowPreference(
                                title = "预览文本内容",
                                summary = "查看配置文件、脚本或日志前 256 KB 内容",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.File,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    scope.launch {
                                        ContainerFileManager.readTextPreview(
                                            context = context,
                                            container = currentContainer,
                                            guestPath = entry.guestPath,
                                            extraMounts = extraMounts,
                                        ).onSuccess { content ->
                                            previewTitle = entry.name
                                            previewText = content
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "预览失败：${err.message}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        }

                        if (!entry.isMountPoint) {
                            ArrowPreference(
                                title = "重命名",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Edit,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    renameTarget = entry
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                            ArrowPreference(
                                title = "删除",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Delete,
                                        contentDescription = null,
                                        tint = AgySemanticColors.errorColor(),
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    deleteTarget = entry
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        text = "取消",
                        onClick = { selectedEntryForActions = null },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    // Rename dialog
    renameTarget?.let { entry ->
        if (currentContainer != null) {
            val newNameState = rememberTextFieldState(entry.name)
            var renameErr by remember { mutableStateOf<String?>(null) }
            WindowDialog(
                show = true,
                title = "重命名「${entry.name}」",
                onDismissRequest = { renameTarget = null },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(
                        state = newNameState,
                        label = "新名称",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    renameErr?.let { err ->
                        Text(text = err, fontSize = 12.sp, color = AgySemanticColors.errorColor())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            text = "取消",
                            onClick = { renameTarget = null },
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val nextName = newNameState.text.toString().trim()
                                if (nextName.isEmpty()) {
                                    renameErr = "名称不能为空"
                                    return@Button
                                }
                                scope.launch {
                                    ContainerFileManager.renameEntry(
                                        context = context,
                                        container = currentContainer,
                                        guestPath = entry.guestPath,
                                        newName = nextName,
                                        extraMounts = extraMounts,
                                    ).onSuccess {
                                        renameTarget = null
                                        refreshNonce++
                                    }.onFailure { err ->
                                        renameErr = err.message ?: "重命名失败"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("保存", style = MiuixTheme.textStyles.button)
                        }
                    }
                }
            }
        }
    }

    // Delete confirmation dialog
    deleteTarget?.let { entry ->
        if (currentContainer != null) {
            WindowDialog(
                show = true,
                title = "确认删除「${entry.name}」？",
                summary = if (entry.isDirectory) {
                    "将递归删除该文件夹及内部全部内容：${entry.guestPath}"
                } else {
                    "将永久删除文件：${entry.guestPath}"
                },
                onDismissRequest = { deleteTarget = null },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { deleteTarget = null },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                ContainerFileManager.deleteEntry(
                                    context = context,
                                    container = currentContainer,
                                    guestPath = entry.guestPath,
                                    extraMounts = extraMounts,
                                ).onSuccess {
                                    deleteTarget = null
                                    refreshNonce++
                                }.onFailure { err ->
                                    deleteTarget = null
                                    Toast.makeText(
                                        context,
                                        "删除失败：${err.message}",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            color = AgySemanticColors.errorColor(),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("确认删除", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // Text preview dialog
    previewText?.let { content ->
        WindowDialog(
            show = true,
            title = previewTitle,
            summary = "文本预览（最多 256 KB）",
            onDismissRequest = { previewText = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 320.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                ) {
                    Text(
                        text = content.ifEmpty { "(空文件)" },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurface,
                        lineHeight = 15.sp,
                    )
                }
                Button(
                    onClick = { previewText = null },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("关闭", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

@Composable
private fun PathBreadcrumbBar(
    currentPath: String,
    onSelectPath: (String) -> Unit,
) {
    val segments = remember(currentPath) {
        if (currentPath == "/") emptyList() else currentPath.trim('/').split('/')
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "/",
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onSelectPath("/") }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
        segments.forEachIndexed { idx, seg ->
            val targetPath = "/" + segments.take(idx + 1).joinToString("/")
            val isLast = idx == segments.lastIndex
            Text(
                text = "›",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Text(
                text = seg,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isLast) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onSelectPath(targetPath) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun QuickJumpChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (selected) {
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)
                } else {
                    MiuixTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontFamily = if (label.startsWith("/")) FontFamily.Monospace else FontFamily.Default,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun FileEntryRowCard(
    entry: ContainerFileEntry,
    onTap: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val timeText = remember(entry.lastModifiedMs) {
        if (entry.lastModifiedMs > 0L) dateFormatter.format(Date(entry.lastModifiedMs)) else ""
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
        onClick = onTap,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (entry.isDirectory) MiuixIcons.Folder else MiuixIcons.File,
                contentDescription = null,
                tint = when {
                    entry.isMountPoint -> AgySemanticColors.accentColor()
                    entry.isDirectory -> MiuixTheme.colorScheme.primary
                    else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = entry.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.isMountPoint) {
                        StatusPill(text = "挂载点", color = AgySemanticColors.accentColor())
                    }
                    if (entry.isSymlink) {
                        StatusPill(text = "链接", color = AgySemanticColors.warningColor())
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                val meta = buildString {
                    append(if (entry.isDirectory) "文件夹" else formatBytes(entry.sizeBytes))
                    if (timeText.isNotEmpty()) append(" · $timeText")
                    if (!entry.symlinkTarget.isNullOrBlank()) append(" → ${entry.symlinkTarget}")
                }
                Text(
                    text = meta,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.isDirectory && !entry.isMountPoint) {
                IconButton(onClick = onMoreClick) {
                    Icon(
                        imageVector = MiuixIcons.More,
                        contentDescription = "更多操作",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()
}
