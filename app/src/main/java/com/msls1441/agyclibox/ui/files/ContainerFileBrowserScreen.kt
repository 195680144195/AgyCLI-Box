package com.msls1441.agyclibox.ui.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ContainerFileDetails
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.engine.ContainerFileManager
import com.msls1441.agyclibox.engine.FileOpenMode
import com.msls1441.agyclibox.engine.ProotCommandBuilder
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.ui.components.StatusPill
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.AddFolder
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Import
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FileSortOption(val label: String) {
    NAME_ASC("名称 A→Z"),
    NAME_DESC("名称 Z→A"),
    TIME_DESC("修改时间最新"),
    SIZE_DESC("大小从大到小"),
}

private enum class ClipboardOp { COPY, CUT }

private data class FileClipboardState(
    val op: ClipboardOp,
    val sourceContainer: ContainerConfig,
    val entries: List<ContainerFileEntry>,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContainerFileBrowserScreen(
    containers: List<ContainerConfig>,
    statuses: Map<String, ContainerStatus>,
    initialContainerId: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialPath: String = "/root",
    crossContainerShare: CrossContainerShareConfig = CrossContainerShareConfig(),
    onInsertPathsToTerminal: (containerId: String, paths: List<String>) -> Unit = { _, _ -> },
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
    var isBusyOperation by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<ContainerFileEntry>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // View / filter / sort controls
    var sortOptionName by rememberSaveable { mutableStateOf(FileSortOption.NAME_ASC.name) }
    val sortOption = remember(sortOptionName) {
        runCatching { FileSortOption.valueOf(sortOptionName) }.getOrDefault(FileSortOption.NAME_ASC)
    }
    var showHiddenFiles by rememberSaveable { mutableStateOf(true) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Multi-select & clipboard state
    var selectedGuestPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboard by remember { mutableStateOf<FileClipboardState?>(null) }

    // Dialog / overlay states
    var showContainerPicker by remember { mutableStateOf(false) }
    var showCreateMenuDialog by remember { mutableStateOf(false) }
    var showViewOptionsDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var selectedEntryForActions by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var renameTarget by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var deleteTargets by remember { mutableStateOf<List<ContainerFileEntry>>(emptyList()) }
    var detailsInfo by remember { mutableStateOf<ContainerFileDetails?>(null) }
    var pendingExportEntry by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var extensionlessPromptTarget by remember { mutableStateOf<Pair<ContainerConfig, ContainerFileEntry>?>(null) }
    var activeEditor by remember { mutableStateOf<CodeEditorSession?>(null) }
    var lastRenderedEditor by remember { mutableStateOf<CodeEditorSession?>(null) }
    var activeHtmlViewer by remember { mutableStateOf<HtmlViewerSession?>(null) }
    var lastRenderedHtmlViewer by remember { mutableStateOf<HtmlViewerSession?>(null) }
    var activeImageViewer by remember { mutableStateOf<ImageViewerSession?>(null) }
    var lastRenderedImageViewer by remember { mutableStateOf<ImageViewerSession?>(null) }

    // Per-directory scroll state preservation (containerId:path -> firstVisibleItemIndex, scrollOffset)
    val listState = rememberLazyListState()
    val directoryScrollCache = remember { mutableMapOf<String, Pair<Int, Int>>() }
    var lastLoadedDirKey by remember { mutableStateOf<String?>(null) }

    fun navigateToPath(nextPath: String) {
        if (nextPath == currentPath) return
        val cid = currentContainer?.id
        if (cid != null) {
            directoryScrollCache["$cid:$currentPath"] =
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
        searchQuery = ""
        currentPath = nextPath
    }

    fun switchToContainer(nextContainerId: String) {
        val cid = currentContainer?.id
        if (cid != null) {
            directoryScrollCache["$cid:$currentPath"] =
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
        searchQuery = ""
        selectedContainerId = nextContainerId
        currentPath = "/root"
    }

    LaunchedEffect(activeEditor) {
        if (activeEditor != null) {
            lastRenderedEditor = activeEditor
        }
    }
    LaunchedEffect(activeHtmlViewer) {
        if (activeHtmlViewer != null) {
            lastRenderedHtmlViewer = activeHtmlViewer
        }
    }
    LaunchedEffect(activeImageViewer) {
        if (activeImageViewer != null) {
            lastRenderedImageViewer = activeImageViewer
        }
    }

    // Clear selection when changing directory or container
    LaunchedEffect(currentContainer?.id, currentPath) {
        selectedGuestPaths = emptySet()
    }

    val displayedEntries = remember(entries, showHiddenFiles, searchQuery, sortOption) {
        val trimmedQuery = searchQuery.trim()
        entries
            .asSequence()
            .filter { showHiddenFiles || !it.name.startsWith(".") }
            .filter { trimmedQuery.isEmpty() || it.name.contains(trimmedQuery, ignoreCase = true) }
            .sortedWith(
                when (sortOption) {
                    FileSortOption.NAME_ASC -> compareBy<ContainerFileEntry>(
                        { !it.isDirectory },
                        { it.name.lowercase(Locale.ROOT) },
                    )
                    FileSortOption.NAME_DESC -> compareBy<ContainerFileEntry>(
                        { !it.isDirectory },
                    ).thenByDescending { it.name.lowercase(Locale.ROOT) }
                    FileSortOption.TIME_DESC -> compareBy<ContainerFileEntry>(
                        { !it.isDirectory },
                    ).thenByDescending { it.lastModifiedMs }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                    FileSortOption.SIZE_DESC -> compareBy<ContainerFileEntry>(
                        { !it.isDirectory },
                    ).thenByDescending { it.sizeBytes }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                },
            )
            .toList()
    }

    val quickJumpChips = remember(currentContainer, crossContainerShare) {
        val list = mutableListOf<Pair<String, String>>()
        val seen = LinkedHashSet<String>()
        fun addChip(label: String, path: String) {
            val norm = runCatching { ContainerFileManager.normalizeGuestPath(path) }.getOrNull() ?: return
            if (seen.add(norm)) {
                list += label to norm
            }
        }
        addChip("/root", "/root")
        if (crossContainerShare.enabled && crossContainerShare.guestPath.isNotBlank()) {
            addChip("容器共享", crossContainerShare.guestPath)
        }
        currentContainer?.mounts?.forEach { m ->
            if (m.enabled && m.guestPath.isNotBlank()) {
                val label = if (m.isDefault) "agycli" else m.guestPath
                addChip(label, m.guestPath)
            }
        }
        addChip("/root/agycli", "/root/agycli")
        addChip("/etc", "/etc")
        addChip("/", "/")
        list
    }

    fun copyTextToClipboard(label: String, text: String, toastMessage: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun openExternalWithChooser(
        container: ContainerConfig,
        entry: ContainerFileEntry,
        forceChooser: Boolean,
        mimeTypeOverride: String? = null,
    ) {
        scope.launch {
            ContainerFileManager.prepareFileForExternalOpen(
                context = context,
                container = container,
                guestPath = entry.guestPath,
                extraMounts = extraMounts,
            ).onSuccess { (uri, detectedMime) ->
                val effectiveMime = mimeTypeOverride?.takeIf { it.isNotBlank() } ?: detectedMime
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, effectiveMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val finalIntent = if (forceChooser) {
                    Intent.createChooser(viewIntent, "打开 ${entry.name}").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    viewIntent
                }
                val launched = runCatching {
                    context.startActivity(finalIntent)
                    true
                }.getOrElse {
                    // Fallback to generic chooser when direct MIME lookup finds no handler.
                    runCatching {
                        val generic = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "*/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(
                            Intent.createChooser(generic, "选择应用打开 ${entry.name}").apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                        true
                    }.getOrDefault(false)
                }
                if (!launched) {
                    Toast.makeText(context, "未找到可打开此类型文件的应用", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                Toast.makeText(context, "打开失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun shareFile(container: ContainerConfig, entry: ContainerFileEntry) {
        if (entry.isDirectory) {
            Toast.makeText(context, "暂不支持直接分享文件夹", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            ContainerFileManager.prepareFileForExternalOpen(
                context = context,
                container = container,
                guestPath = entry.guestPath,
                extraMounts = extraMounts,
            ).onSuccess { (uri, mimeType) ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, entry.name)
                    clipData = ClipData.newRawUri(entry.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, "分享 ${entry.name}").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching {
                    context.startActivity(chooser)
                }.onFailure {
                    Toast.makeText(context, "未找到可用的分享目标应用", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                Toast.makeText(context, "准备分享失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun shareMultipleFiles(container: ContainerConfig, targets: List<ContainerFileEntry>) {
        val filesOnly = targets.filterNot { it.isDirectory }
        if (filesOnly.isEmpty()) {
            Toast.makeText(context, "请选择至少一个文件进行分享（不支持直接分享文件夹）", Toast.LENGTH_SHORT).show()
            return
        }
        if (filesOnly.size == 1) {
            shareFile(container, filesOnly.first())
            return
        }
        scope.launch {
            isBusyOperation = true
            val uris = ArrayList<Uri>()
            val mimeTypes = HashSet<String>()
            var lastErr: String? = null
            for (item in filesOnly) {
                ContainerFileManager.prepareFileForExternalOpen(
                    context = context,
                    container = container,
                    guestPath = item.guestPath,
                    extraMounts = extraMounts,
                ).onSuccess { (uri, mime) ->
                    uris.add(uri)
                    mimeTypes.add(mime)
                }.onFailure { err ->
                    lastErr = err.message
                }
            }
            isBusyOperation = false
            if (uris.isEmpty()) {
                Toast.makeText(context, "准备分享失败：${lastErr ?: "未知错误"}", Toast.LENGTH_LONG).show()
                return@launch
            }
            val sharedMime = if (mimeTypes.size == 1) mimeTypes.first() else "*/*"
            val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = sharedMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val firstClip = ClipData.newRawUri("Share Files", uris.first())
                for (i in 1 until uris.size) {
                    firstClip.addItem(ClipData.Item(uris[i]))
                }
                clipData = firstClip
            }
            val chooser = Intent.createChooser(sendIntent, "分享 ${uris.size} 个文件").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(chooser)
            }.onFailure {
                Toast.makeText(context, "未找到可用的分享目标应用", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openTextEditor(container: ContainerConfig, entry: ContainerFileEntry) {
        scope.launch {
            ContainerFileManager.readTextForEdit(
                context = context,
                container = container,
                guestPath = entry.guestPath,
                maxBytes = 1024 * 1024,
                extraMounts = extraMounts,
            ).onSuccess { loaded ->
                activeHtmlViewer = null
                activeImageViewer = null
                activeEditor = CodeEditorSession(
                    container = container,
                    entry = entry,
                    initialContent = loaded.content,
                    truncated = loaded.truncated,
                    totalBytes = loaded.totalBytes,
                )
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "无法以文本打开", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openHtmlViewer(container: ContainerConfig, entry: ContainerFileEntry) {
        scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    ContainerFileManager.resolveGuestPathToHostFile(
                        filesDir = context.filesDir,
                        container = container,
                        guestPath = entry.guestPath,
                        followLeafSymlink = true,
                        extraMounts = extraMounts,
                    )
                }
            }
            resolved.onSuccess { hostFile ->
                if (!hostFile.exists() || !hostFile.isFile) {
                    Toast.makeText(context, "HTML 文件不存在或不可访问", Toast.LENGTH_SHORT).show()
                } else {
                    activeEditor = null
                    activeImageViewer = null
                    activeHtmlViewer = HtmlViewerSession(
                        container = container,
                        entry = entry,
                        hostFile = hostFile,
                    )
                }
            }.onFailure { err ->
                Toast.makeText(context, "无法打开 HTML：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openImageViewer(container: ContainerConfig, entry: ContainerFileEntry) {
        scope.launch {
            val siblingImages = displayedEntries.filter {
                !it.isDirectory && (it.guestPath == entry.guestPath || ContainerFileManager.isImageFile(it.name))
            }.ifEmpty { listOf(entry) }

            val resolvedItems = withContext(Dispatchers.IO) {
                siblingImages.mapNotNull { item ->
                    val file = runCatching {
                        ContainerFileManager.resolveGuestPathToHostFile(
                            filesDir = context.filesDir,
                            container = container,
                            guestPath = item.guestPath,
                            followLeafSymlink = true,
                            extraMounts = extraMounts,
                        )
                    }.getOrNull()
                    if (file != null && file.exists() && file.isFile) {
                        ImageViewerItem(entry = item, hostFile = file)
                    } else {
                        null
                    }
                }
            }
            if (resolvedItems.isEmpty()) {
                Toast.makeText(context, "图片文件不存在或不可访问", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val startIdx = resolvedItems.indexOfFirst { it.entry.guestPath == entry.guestPath }
                .coerceAtLeast(0)
            activeEditor = null
            activeHtmlViewer = null
            activeImageViewer = ImageViewerSession(
                container = container,
                items = resolvedItems,
                initialIndex = startIdx,
            )
        }
    }

    fun openEntryDirectly(container: ContainerConfig, entry: ContainerFileEntry) {
        if (entry.isDirectory) {
            navigateToPath(entry.guestPath)
            return
        }
        when (ContainerFileManager.classifyFileOpenMode(entry.name)) {
            FileOpenMode.IMAGE -> openImageViewer(container, entry)
            FileOpenMode.HTML -> openHtmlViewer(container, entry)
            FileOpenMode.TEXT -> openTextEditor(container, entry)
            FileOpenMode.EXTENSIONLESS_UNKNOWN -> extensionlessPromptTarget = container to entry
            FileOpenMode.EXTERNAL -> openExternalWithChooser(container, entry, forceChooser = false)
        }
    }

    fun insertPathsAndReturn(paths: List<String>) {
        val target = currentContainer ?: return
        if (paths.isEmpty()) return
        onInsertPathsToTerminal(target.id, paths)
    }

    // Back handling when in-app viewer/editor is NOT active
    BackHandler(enabled = activeEditor == null && activeHtmlViewer == null && activeImageViewer == null) {
        when {
            selectedGuestPaths.isNotEmpty() -> selectedGuestPaths = emptySet()
            showSearchBar -> {
                showSearchBar = false
                searchQuery = ""
            }
            currentPath != "/" -> navigateToPath(ContainerFileManager.parentGuestPath(currentPath))
            else -> onClose()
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
            val dirKey = "${target.id}:$currentPath"
            if (dirKey != lastLoadedDirKey) {
                lastLoadedDirKey = dirKey
                val savedPos = directoryScrollCache[dirKey]
                if (savedPos != null) {
                    val safeIndex = savedPos.first.coerceIn(0, (list.size - 1).coerceAtLeast(0))
                    listState.scrollToItem(safeIndex, savedPos.second.coerceAtLeast(0))
                } else {
                    listState.scrollToItem(0, 0)
                }
            }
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
            isBusyOperation = true
            var successCount = 0
            var failMessage: String? = null
            uris.forEachIndexed { idx, uri ->
                val name = ContainerFileManager.resolveDisplayName(context, uri)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: "imported-${System.currentTimeMillis()}-$idx"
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
            isBusyOperation = false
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

    val inMultiSelect = selectedGuestPaths.isNotEmpty()
    val accent = AgySemanticColors.accentColor()

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (inMultiSelect) {
                    val allSelected = displayedEntries.isNotEmpty() &&
                        displayedEntries.all { it.guestPath in selectedGuestPaths }
                    SmallTopAppBar(
                        title = "已选 ${selectedGuestPaths.size} 项",
                        subtitle = currentPath,
                        navigationIcon = {
                            IconButton(onClick = { selectedGuestPaths = emptySet() }) {
                                Icon(
                                    imageVector = MiuixIcons.Back,
                                    contentDescription = "退出多选",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        },
                        actions = {
                            Text(
                                text = if (allSelected) "全不选" else "全选",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selectedGuestPaths = if (allSelected) {
                                            emptySet()
                                        } else {
                                            displayedEntries.map { it.guestPath }.toSet()
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        },
                    )
                } else {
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
                                onClick = { showCreateMenuDialog = true },
                                enabled = currentContainer != null,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Add,
                                    contentDescription = "新建或导入",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { showViewOptionsDialog = true }) {
                                Icon(
                                    imageVector = MiuixIcons.Tune,
                                    contentDescription = "排序与显示选项",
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
                }
            },
            containerColor = MiuixTheme.colorScheme.surface,
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Header toolbar: container selector + insert current path + breadcrumb + quick jumps
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.surfaceContainer)
                                    .clickable { showContainerPicker = true }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "${currentContainer?.name ?: "无容器"} ▾",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${displayedEntries.size} 项",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        }

                        // Primary action: insert current directory path directly at active terminal cursor
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f))
                                .border(0.75.dp, accent.copy(alpha = 0.4f), CircleShape)
                                .clickable(enabled = currentContainer != null) {
                                    insertPathsAndReturn(listOf(currentPath))
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "填入当前路径",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    // Breadcrumb trail + inline filter toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PathBreadcrumbBar(
                            currentPath = currentPath,
                            onSelectPath = { navigateToPath(it) },
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (showSearchBar || searchQuery.isNotBlank()) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        MiuixTheme.colorScheme.surfaceContainer
                                    },
                                )
                                .clickable {
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = if (showSearchBar) "收起" else "搜索",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (showSearchBar || searchQuery.isNotBlank()) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                                maxLines = 1,
                            )
                        }
                    }

                    if (showSearchBar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "筛选当前目录中的文件或文件夹...",
                                        fontSize = 13.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 13.sp,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Text(
                                    text = "清空",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clickable { searchQuery = "" }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    // Quick-jump chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (currentPath != "/") {
                            QuickJumpChip(
                                label = "↑ 上级",
                                selected = false,
                                onClick = { navigateToPath(ContainerFileManager.parentGuestPath(currentPath)) },
                            )
                        }
                        quickJumpChips.forEach { (label, targetPath) ->
                            QuickJumpChip(
                                label = label,
                                selected = currentPath == targetPath,
                                onClick = { navigateToPath(targetPath) },
                            )
                        }
                    }
                }

                if (isLoading || isBusyOperation) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    )
                }

                // Directory listing body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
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
                                            onClick = {
                                                navigateToPath(ContainerFileManager.parentGuestPath(currentPath))
                                            },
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
                    } else if (!isLoading && displayedEntries.isEmpty()) {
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
                                    text = if (searchQuery.isNotBlank()) "未找到匹配项" else "目录为空",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "当前目录中没有包含「$searchQuery」的文件或文件夹。"
                                    } else {
                                        "可点击右上角 + 新建文件、新建文件夹或从手机导入文件；长按列表项支持多选批量操作。"
                                    },
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            itemsIndexed(
                                items = displayedEntries,
                                key = { _, entry -> entry.guestPath },
                            ) { index, entry ->
                                val isFirst = index == 0
                                val isLast = index == displayedEntries.lastIndex
                                val isSelected = entry.guestPath in selectedGuestPaths
                                FileEntryGroupedRow(
                                    entry = entry,
                                    isFirst = isFirst,
                                    isLast = isLast,
                                    inMultiSelect = inMultiSelect,
                                    isSelected = isSelected,
                                    onTap = {
                                        if (inMultiSelect) {
                                            selectedGuestPaths = if (isSelected) {
                                                selectedGuestPaths - entry.guestPath
                                            } else {
                                                selectedGuestPaths + entry.guestPath
                                            }
                                        } else {
                                            currentContainer?.let { openEntryDirectly(it, entry) }
                                        }
                                    },
                                    onLongPress = {
                                        selectedGuestPaths = if (isSelected) {
                                            selectedGuestPaths - entry.guestPath
                                        } else {
                                            selectedGuestPaths + entry.guestPath
                                        }
                                    },
                                    onMoreClick = { selectedEntryForActions = entry },
                                )
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }

                // Bottom sticky bar: multi-select actions OR clipboard paste banner
                if (inMultiSelect && currentContainer != null) {
                    val selectedEntries = remember(entries, selectedGuestPaths) {
                        entries.filter { it.guestPath in selectedGuestPaths }
                    }
                    MultiSelectBottomBar(
                        onInsertPaths = {
                            val paths = selectedEntries.map { it.guestPath }
                            selectedGuestPaths = emptySet()
                            insertPathsAndReturn(paths)
                        },
                        onCopy = {
                            clipboard = FileClipboardState(
                                op = ClipboardOp.COPY,
                                sourceContainer = currentContainer,
                                entries = selectedEntries,
                            )
                            selectedGuestPaths = emptySet()
                            Toast.makeText(
                                context,
                                "已复制 ${selectedEntries.size} 项，前往目标目录粘贴",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onCut = {
                            val movable = selectedEntries.filterNot { it.isMountPoint }
                            if (movable.isEmpty()) {
                                Toast.makeText(context, "活动挂载点根目录不可剪切移动", Toast.LENGTH_SHORT).show()
                            } else {
                                clipboard = FileClipboardState(
                                    op = ClipboardOp.CUT,
                                    sourceContainer = currentContainer,
                                    entries = movable,
                                )
                                selectedGuestPaths = emptySet()
                                Toast.makeText(
                                    context,
                                    "已剪切 ${movable.size} 项，前往目标目录粘贴",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onDelete = {
                            val deletable = selectedEntries.filterNot { it.isMountPoint }
                            if (deletable.isEmpty()) {
                                Toast.makeText(context, "活动挂载点根目录不可删除", Toast.LENGTH_SHORT).show()
                            } else {
                                deleteTargets = deletable
                            }
                        },
                        onShare = {
                            shareMultipleFiles(currentContainer, selectedEntries)
                        },
                    )
                } else if (clipboard != null && currentContainer != null) {
                    val clip = clipboard!!
                    ClipboardPasteBar(
                        clipboard = clip,
                        busy = isBusyOperation,
                        onPasteHere = {
                            scope.launch {
                                isBusyOperation = true
                                var ok = 0
                                var lastErr: String? = null
                                for (item in clip.entries) {
                                    val res = if (clip.op == ClipboardOp.COPY) {
                                        ContainerFileManager.copyEntry(
                                            context = context,
                                            sourceContainer = clip.sourceContainer,
                                            sourceGuestPath = item.guestPath,
                                            targetContainer = currentContainer,
                                            targetDirGuestPath = currentPath,
                                            sourceExtraMounts = extraMounts,
                                            targetExtraMounts = extraMounts,
                                        )
                                    } else {
                                        ContainerFileManager.moveEntry(
                                            context = context,
                                            sourceContainer = clip.sourceContainer,
                                            sourceGuestPath = item.guestPath,
                                            targetContainer = currentContainer,
                                            targetDirGuestPath = currentPath,
                                            sourceExtraMounts = extraMounts,
                                            targetExtraMounts = extraMounts,
                                        )
                                    }
                                    if (res.isSuccess) ok++ else lastErr = res.exceptionOrNull()?.message
                                }
                                isBusyOperation = false
                                if (clip.op == ClipboardOp.CUT && lastErr == null) {
                                    clipboard = null
                                }
                                refreshNonce++
                                val opText = if (clip.op == ClipboardOp.COPY) "复制" else "移动"
                                val msg = if (lastErr == null) {
                                    "已$opText $ok 项到 $currentPath"
                                } else {
                                    "${opText}完成 $ok 项；部分失败：$lastErr"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onCancel = { clipboard = null },
                    )
                }
            }
        }

        // Full-screen MT-style code viewer & editor overlay with smooth HyperOS slide transition
        val isDarkTheme = MiuixTheme.colorScheme.background.luminance() < 0.5f
        AnimatedVisibility(
            visible = activeEditor != null,
            enter = slideInHorizontally(animationSpec = tween(240)) { it / 2 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(animationSpec = tween(210)) { it / 2 } + fadeOut(tween(170)),
        ) {
            val session = activeEditor ?: lastRenderedEditor
            if (session != null) {
                CodeTextEditorOverlay(
                    session = session,
                    isDark = isDarkTheme,
                    onSave = { updatedContent ->
                        val res = ContainerFileManager.writeTextFile(
                            context = context,
                            container = session.container,
                            guestPath = session.entry.guestPath,
                            content = updatedContent,
                            extraMounts = extraMounts,
                        )
                        if (res.isSuccess) {
                            refreshNonce++
                        }
                        res
                    },
                    onInsertPath = {
                        activeEditor = null
                        onInsertPathsToTerminal(session.container.id, listOf(session.entry.guestPath))
                    },
                    onOpenExternal = {
                        openExternalWithChooser(session.container, session.entry, forceChooser = true)
                    },
                    onShare = {
                        shareFile(session.container, session.entry)
                    },
                    onOpenHtmlPreview = if (ContainerFileManager.isHtmlFile(session.entry.name)) {
                        { openHtmlViewer(session.container, session.entry) }
                    } else {
                        null
                    },
                    onCopyAll = { text ->
                        copyTextToClipboard(session.entry.name, text, "已复制全部文本")
                    },
                    onClose = { activeEditor = null },
                )
            }
        }

        // Full-screen HTML viewer overlay
        AnimatedVisibility(
            visible = activeHtmlViewer != null,
            enter = slideInHorizontally(animationSpec = tween(240)) { it / 2 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(animationSpec = tween(210)) { it / 2 } + fadeOut(tween(170)),
        ) {
            val htmlSession = activeHtmlViewer ?: lastRenderedHtmlViewer
            if (htmlSession != null) {
                HtmlFileViewerOverlay(
                    session = htmlSession,
                    isDark = isDarkTheme,
                    onEditSource = { openTextEditor(htmlSession.container, htmlSession.entry) },
                    onShare = { shareFile(htmlSession.container, htmlSession.entry) },
                    onOpenExternal = {
                        openExternalWithChooser(htmlSession.container, htmlSession.entry, forceChooser = true)
                    },
                    onInsertPath = {
                        activeHtmlViewer = null
                        onInsertPathsToTerminal(htmlSession.container.id, listOf(htmlSession.entry.guestPath))
                    },
                    onClose = { activeHtmlViewer = null },
                )
            }
        }

        // Full-screen Image viewer overlay
        AnimatedVisibility(
            visible = activeImageViewer != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            val imgSession = activeImageViewer ?: lastRenderedImageViewer
            if (imgSession != null) {
                ImageFileViewerOverlay(
                    session = imgSession,
                    onShare = { itemEntry -> shareFile(imgSession.container, itemEntry) },
                    onOpenExternal = { itemEntry ->
                        openExternalWithChooser(imgSession.container, itemEntry, forceChooser = true)
                    },
                    onInsertPath = { itemEntry ->
                        activeImageViewer = null
                        onInsertPathsToTerminal(imgSession.container.id, listOf(itemEntry.guestPath))
                    },
                    onClose = { activeImageViewer = null },
                )
            }
        }
    }

    // Extensionless file type chooser dialog (Text / Image / Video / Audio / More)
    extensionlessPromptTarget?.let { (container, entry) ->
        WindowDialog(
            show = true,
            title = "选择打开方式",
            summary = "「${entry.name}」没有文件后缀，请选择文件类型",
            onDismissRequest = { extensionlessPromptTarget = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "文本",
                        summary = "使用内置文本 / 代码编辑器查看或编辑",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Edit,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            extensionlessPromptTarget = null
                            openTextEditor(container, entry)
                        },
                    )
                    ArrowPreference(
                        title = "图片",
                        summary = "使用内置图片查看器打开（支持缩放）",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.File,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            extensionlessPromptTarget = null
                            openImageViewer(container, entry)
                        },
                    )
                    ArrowPreference(
                        title = "视频",
                        summary = "调用系统视频播放器打开",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Layers,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            extensionlessPromptTarget = null
                            openExternalWithChooser(container, entry, forceChooser = true, mimeTypeOverride = "video/*")
                        },
                    )
                    ArrowPreference(
                        title = "音频",
                        summary = "调用系统音频播放器打开",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Layers,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            extensionlessPromptTarget = null
                            openExternalWithChooser(container, entry, forceChooser = true, mimeTypeOverride = "audio/*")
                        },
                    )
                    ArrowPreference(
                        title = "更多",
                        summary = "通过系统应用选择器打开",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.More,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            extensionlessPromptTarget = null
                            openExternalWithChooser(container, entry, forceChooser = true, mimeTypeOverride = "*/*")
                        },
                    )
                }
                TextButton(
                    text = "取消",
                    onClick = { extensionlessPromptTarget = null },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Create / Import Menu Dialog (clean divider-free layout)
    if (showCreateMenuDialog && currentContainer != null) {
        WindowDialog(
            show = true,
            title = "新建与导入",
            summary = "目标目录：$currentPath",
            onDismissRequest = { showCreateMenuDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "新建文件",
                        summary = "创建空白脚本、配置文件或文本并打开编辑",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.File,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            showCreateMenuDialog = false
                            showCreateFileDialog = true
                        },
                    )
                    ArrowPreference(
                        title = "新建文件夹",
                        summary = "在当前目录创建子文件夹",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.AddFolder,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            showCreateMenuDialog = false
                            showCreateFolderDialog = true
                        },
                    )
                    ArrowPreference(
                        title = "从手机导入文件",
                        summary = "选择手机里的图片、代码或文档导入到此目录",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.Import,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            showCreateMenuDialog = false
                            multiImportLauncher.launch(arrayOf("*/*"))
                        },
                    )
                }
                TextButton(
                    text = "取消",
                    onClick = { showCreateMenuDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // View & Sort Options Dialog (divider-free, full-row active highlight, native Miuix Switch)
    if (showViewOptionsDialog) {
        WindowDialog(
            show = true,
            title = "排序与显示选项",
            summary = "文件夹始终优先显示在顶部",
            onDismissRequest = { showViewOptionsDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(6.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FileSortOption.entries.forEach { opt ->
                            val active = opt == sortOption
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        else Color.Transparent,
                                    )
                                    .clickable {
                                        sortOptionName = opt.name
                                        showViewOptionsDialog = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = opt.label,
                                    fontSize = 14.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showHiddenFiles = !showHiddenFiles }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Text(
                                text = "显示隐藏文件 (点文件)",
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "如 .gemini、.bashrc、.gitignore 等",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Switch(
                            checked = showHiddenFiles,
                            onCheckedChange = { showHiddenFiles = it },
                        )
                    }
                }
                TextButton(
                    text = "关闭",
                    onClick = { showViewOptionsDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Container switcher dialog
    if (showContainerPicker) {
        WindowDialog(
            show = true,
            title = "选择要浏览的容器",
            summary = "切换容器后支持跨容器复制与粘贴文件",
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
                            switchToContainer(container.id)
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

    // Create File Dialog
    if (showCreateFileDialog && currentContainer != null) {
        val fileNameState = rememberTextFieldState("")
        var fileErr by remember { mutableStateOf<String?>(null) }
        WindowDialog(
            show = true,
            title = "新建文件",
            summary = "目标目录：$currentPath",
            onDismissRequest = { showCreateFileDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    state = fileNameState,
                    label = "文件名称（例如 notes.md / test.sh）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                fileErr?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = AgySemanticColors.errorColor())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { showCreateFileDialog = false },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val name = fileNameState.text.toString().trim()
                            if (name.isEmpty()) {
                                fileErr = "请输入文件名称"
                                return@Button
                            }
                            scope.launch {
                                ContainerFileManager.createFile(
                                    context = context,
                                    container = currentContainer,
                                    parentGuestPath = currentPath,
                                    fileName = name,
                                    extraMounts = extraMounts,
                                ).onSuccess { created ->
                                    showCreateFileDialog = false
                                    refreshNonce++
                                    openTextEditor(currentContainer, created)
                                }.onFailure { err ->
                                    fileErr = err.message ?: "创建失败"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("创建并编辑", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // Create Folder Dialog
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

    // File / Directory Action Sheet Dialog (divider-free, with HTML/Image/Share actions)
    selectedEntryForActions?.let { entry ->
        if (currentContainer != null) {
            val openMode = remember(entry.name) { ContainerFileManager.classifyFileOpenMode(entry.name) }
            WindowDialog(
                show = true,
                title = entry.name,
                summary = "${entry.guestPath} · ${if (entry.isDirectory) "文件夹" else formatBytes(entry.sizeBytes)}",
                onDismissRequest = { selectedEntryForActions = null },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = "填入路径到终端",
                            summary = "直接将 ${entry.guestPath} 填入当前终端光标位置",
                            startAction = {
                                Icon(
                                    imageVector = MiuixIcons.Edit,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                insertPathsAndReturn(listOf(entry.guestPath))
                            },
                        )

                        if (!entry.isDirectory) {
                            val (primaryTitle, primarySummary) = when (openMode) {
                                FileOpenMode.IMAGE -> "内置图片查看器打开" to "支持双指缩放、双击放大与同目录切换"
                                FileOpenMode.HTML -> "内置 HTML 查看器预览" to "在应用内直接渲染网页效果"
                                FileOpenMode.TEXT -> "内置编辑器打开" to "查看并直接编辑保存文本内容"
                                FileOpenMode.EXTENSIONLESS_UNKNOWN -> "选择打开方式" to "按文本、图片、视频/音频或更多方式打开"
                                FileOpenMode.EXTERNAL -> "直接打开" to "使用系统默认应用打开此文件"
                            }
                            ArrowPreference(
                                title = primaryTitle,
                                summary = primarySummary,
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.File,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    openEntryDirectly(currentContainer, entry)
                                },
                            )
                            if (openMode == FileOpenMode.HTML) {
                                ArrowPreference(
                                    title = "编辑 HTML 源码",
                                    summary = "在内置代码编辑器中直接修改",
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
                                        openTextEditor(currentContainer, entry)
                                    },
                                )
                            } else if (openMode != FileOpenMode.TEXT) {
                                ArrowPreference(
                                    title = "以文本查看 / 编辑",
                                    summary = "强制以 UTF-8 文本模式打开",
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
                                        openTextEditor(currentContainer, entry)
                                    },
                                )
                            }
                            ArrowPreference(
                                title = "分享文件",
                                summary = "通过系统分享面板发送给微信、QQ 或其他应用",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Import,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    shareFile(currentContainer, entry)
                                },
                            )
                            ArrowPreference(
                                title = "用其他应用打开",
                                summary = "通过系统应用选择器打开（图片/PDF/文档/视频等）",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Layers,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    openExternalWithChooser(currentContainer, entry, forceChooser = true)
                                },
                            )
                        }

                        ArrowPreference(
                            title = "复制路径",
                            summary = entry.guestPath,
                            startAction = {
                                Icon(
                                    imageVector = MiuixIcons.Copy,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                copyTextToClipboard("Container Path", entry.guestPath, "已复制路径：${entry.guestPath}")
                            },
                        )

                        ArrowPreference(
                            title = "复制",
                            summary = "复制到其他目录或其他容器",
                            startAction = {
                                Icon(
                                    imageVector = MiuixIcons.Copy,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                clipboard = FileClipboardState(
                                    op = ClipboardOp.COPY,
                                    sourceContainer = currentContainer,
                                    entries = listOf(entry),
                                )
                                Toast.makeText(context, "已复制「${entry.name}」，前往目标目录粘贴", Toast.LENGTH_SHORT).show()
                            },
                        )

                        if (!entry.isMountPoint) {
                            ArrowPreference(
                                title = "剪切 / 移动",
                                summary = "移动到其他目录或其他容器",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Folder,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    clipboard = FileClipboardState(
                                        op = ClipboardOp.CUT,
                                        sourceContainer = currentContainer,
                                        entries = listOf(entry),
                                    )
                                    Toast.makeText(context, "已剪切「${entry.name}」，前往目标目录粘贴", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }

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
                            ArrowPreference(
                                title = "快速导出到 agycli 共享目录",
                                summary = "复制到手机 Download/agycli",
                                startAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Folder,
                                        contentDescription = null,
                                        tint = accent,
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
                        }

                        ArrowPreference(
                            title = "属性详情",
                            summary = "查看权限、大小、宿主机路径与类型",
                            startAction = {
                                Icon(
                                    imageVector = MiuixIcons.Info,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                scope.launch {
                                    ContainerFileManager.getEntryDetails(
                                        context = context,
                                        container = currentContainer,
                                        guestPath = entry.guestPath,
                                        extraMounts = extraMounts,
                                    ).onSuccess { details ->
                                        detailsInfo = details
                                    }.onFailure { err ->
                                        Toast.makeText(context, "读取属性失败：${err.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )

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
                                    deleteTargets = listOf(entry)
                                },
                            )
                        }
                    }
                    TextButton(
                        text = "取消",
                        onClick = { selectedEntryForActions = null },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    // Properties Details Dialog
    detailsInfo?.let { details ->
        val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
        val modTime = if (details.entry.lastModifiedMs > 0L) {
            dateFormatter.format(Date(details.entry.lastModifiedMs))
        } else {
            "未知"
        }
        WindowDialog(
            show = true,
            title = "属性详情",
            summary = details.entry.name,
            onDismissRequest = { detailsInfo = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailInfoRow("容器内路径", details.entry.guestPath, mono = true)
                        DetailInfoRow("类型", if (details.entry.isDirectory) "文件夹" else details.mimeType)
                        DetailInfoRow(
                            "大小",
                            if (details.entry.isDirectory) {
                                details.childCount?.let { "$it 个直接子项" } ?: "目录"
                            } else {
                                "${formatBytes(details.entry.sizeBytes)} (${details.entry.sizeBytes} B)"
                            },
                        )
                        DetailInfoRow("权限", details.permissions, mono = true)
                        DetailInfoRow("修改时间", modTime)
                        details.entry.symlinkTarget?.let { target ->
                            DetailInfoRow("符号链接目标", target, mono = true)
                        }
                        DetailInfoRow("宿主机路径", details.hostPath, mono = true)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        text = "复制路径",
                        onClick = {
                            copyTextToClipboard("Container Path", details.entry.guestPath, "已复制容器路径")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { detailsInfo = null },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("关闭", style = MiuixTheme.textStyles.button)
                    }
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

    // Single or Batch Delete Confirmation Dialog
    if (deleteTargets.isNotEmpty() && currentContainer != null) {
        val targets = deleteTargets
        val title = if (targets.size == 1) {
            "确认删除「${targets.first().name}」？"
        } else {
            "确认批量删除 ${targets.size} 项？"
        }
        val summary = if (targets.size == 1) {
            val single = targets.first()
            if (single.isDirectory) {
                "将递归删除该文件夹及内部全部内容：${single.guestPath}"
            } else {
                "将永久删除文件：${single.guestPath}"
            }
        } else {
            "将永久删除所选 ${targets.size} 个文件/文件夹（含子目录内容），操作不可撤销。"
        }
        WindowDialog(
            show = true,
            title = title,
            summary = summary,
            onDismissRequest = { deleteTargets = emptyList() },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    text = "取消",
                    onClick = { deleteTargets = emptyList() },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        deleteTargets = emptyList()
                        scope.launch {
                            isBusyOperation = true
                            var deleted = 0
                            var lastErr: String? = null
                            for (item in targets) {
                                val res = ContainerFileManager.deleteEntry(
                                    context = context,
                                    container = currentContainer,
                                    guestPath = item.guestPath,
                                    extraMounts = extraMounts,
                                )
                                if (res.isSuccess) deleted++ else lastErr = res.exceptionOrNull()?.message
                            }
                            isBusyOperation = false
                            selectedGuestPaths = emptySet()
                            refreshNonce++
                            if (lastErr != null) {
                                Toast.makeText(
                                    context,
                                    "已删除 $deleted 项；部分失败：$lastErr",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } else if (targets.size > 1) {
                                Toast.makeText(context, "已删除 $deleted 项", Toast.LENGTH_SHORT).show()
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

@Composable
private fun MultiSelectBottomBar(
    onInsertPaths: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = AgySemanticColors.accentColor()
    val errorColor = AgySemanticColors.errorColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomActionChip(
                label = "填入",
                bg = accent.copy(alpha = 0.16f),
                fg = accent,
                onClick = onInsertPaths,
                modifier = Modifier.weight(1f),
            )
            BottomActionChip(
                label = "分享",
                bg = MiuixTheme.colorScheme.surface,
                fg = MiuixTheme.colorScheme.primary,
                onClick = onShare,
                modifier = Modifier.weight(1f),
            )
            BottomActionChip(
                label = "复制",
                bg = MiuixTheme.colorScheme.surface,
                fg = MiuixTheme.colorScheme.onSurface,
                onClick = onCopy,
                modifier = Modifier.weight(1f),
            )
            BottomActionChip(
                label = "剪切",
                bg = MiuixTheme.colorScheme.surface,
                fg = MiuixTheme.colorScheme.onSurface,
                onClick = onCut,
                modifier = Modifier.weight(1f),
            )
            BottomActionChip(
                label = "删除",
                bg = errorColor.copy(alpha = 0.14f),
                fg = errorColor,
                onClick = onDelete,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ClipboardPasteBar(
    clipboard: FileClipboardState,
    busy: Boolean,
    onPasteHere: () -> Unit,
    onCancel: () -> Unit,
) {
    val accent = AgySemanticColors.accentColor()
    val opLabel = if (clipboard.op == ClipboardOp.COPY) "已复制" else "已剪切"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$opLabel ${clipboard.entries.size} 项",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "来源容器：${clipboard.sourceContainer.name}",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surface)
                    .clickable(enabled = !busy, onClick = onCancel)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "取消",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (busy) accent.copy(alpha = 0.5f) else accent)
                    .clickable(enabled = !busy, onClick = onPasteHere)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = if (busy) "处理中..." else "粘贴到此",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun BottomActionChip(
    label: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    mono: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PathBreadcrumbBar(
    currentPath: String,
    onSelectPath: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val segments = remember(currentPath) {
        if (currentPath == "/") emptyList() else currentPath.trim('/').split('/')
    }
    Row(
        modifier = modifier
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
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileEntryGroupedRow(
    entry: ContainerFileEntry,
    isFirst: Boolean,
    isLast: Boolean,
    inMultiSelect: Boolean,
    isSelected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val dateFormatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val timeText = remember(entry.lastModifiedMs) {
        if (entry.lastModifiedMs > 0L) dateFormatter.format(Date(entry.lastModifiedMs)) else ""
    }
    val visual = rememberFileVisualStyle(entry)
    val accent = AgySemanticColors.accentColor()

    val rowShape = RoundedCornerShape(
        topStart = if (isFirst) 16.dp else 0.dp,
        topEnd = if (isFirst) 16.dp else 0.dp,
        bottomStart = if (isLast) 16.dp else 0.dp,
        bottomEnd = if (isLast) 16.dp else 0.dp,
    )
    val rowBg = if (isSelected) {
        accent.copy(alpha = 0.12f)
    } else {
        MiuixTheme.colorScheme.surfaceContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onTap,
                    onLongClick = onLongPress,
                )
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            // File-type tinted rounded icon badge
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(visual.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.tint,
                    modifier = Modifier.size(20.dp),
                )
            }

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
                        StatusPill(text = "挂载", color = accent)
                    } else if (entry.isSymlink) {
                        StatusPill(text = "链接", color = AgySemanticColors.warningColor())
                    } else if (visual.extTag != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(visual.tint.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = visual.extTag,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = visual.tint,
                                maxLines = 1,
                            )
                        }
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

            if (inMultiSelect) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) accent else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (isSelected) accent else MiuixTheme.colorScheme.outline.copy(alpha = 0.55f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Text(
                            text = "✓",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            } else {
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

        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 61.dp, end = 14.dp),
                color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f),
            )
        }
    }
}

private data class FileVisualStyle(
    val icon: ImageVector,
    val tint: Color,
    val extTag: String? = null,
)

@Composable
private fun rememberFileVisualStyle(entry: ContainerFileEntry): FileVisualStyle {
    val primary = MiuixTheme.colorScheme.primary
    val accent = AgySemanticColors.accentColor()
    val running = AgySemanticColors.runningColor()
    val warning = AgySemanticColors.warningColor()
    val neutral = MiuixTheme.colorScheme.onSurfaceVariantSummary

    return remember(entry.name, entry.isDirectory, entry.isSymlink, primary, accent, running, warning, neutral) {
        when {
            entry.isDirectory -> FileVisualStyle(MiuixIcons.Folder, primary)
            else -> {
                val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                when (ext) {
                    "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" ->
                        FileVisualStyle(MiuixIcons.File, running, ext.uppercase(Locale.ROOT))
                    "mp4", "mkv", "webm", "mov", "mp3", "wav", "flac", "ogg", "m4a" ->
                        FileVisualStyle(MiuixIcons.File, Color(0xFFE06C75), ext.uppercase(Locale.ROOT))
                    "zip", "tar", "gz", "xz", "bz2", "7z", "rar", "apk" ->
                        FileVisualStyle(MiuixIcons.Layers, warning, ext.uppercase(Locale.ROOT))
                    "pdf" ->
                        FileVisualStyle(MiuixIcons.File, Color(0xFFE55353), "PDF")
                    "json", "yaml", "yml", "toml", "xml", "ini", "conf", "env", "properties" ->
                        FileVisualStyle(MiuixIcons.Tune, accent, ext.uppercase(Locale.ROOT))
                    "sh", "bash", "zsh", "py", "kt", "kts", "java", "js", "ts", "tsx", "jsx", "go", "rs", "c", "cpp", "h" ->
                        FileVisualStyle(MiuixIcons.Edit, Color(0xFF7C6CF6), ext.uppercase(Locale.ROOT))
                    "md", "txt", "log", "csv" ->
                        FileVisualStyle(MiuixIcons.File, primary, ext.uppercase(Locale.ROOT))
                    else -> {
                        val tag = if (ext.length in 1..4 && ext.all { it.isLetterOrDigit() }) {
                            ext.uppercase(Locale.ROOT)
                        } else {
                            null
                        }
                        FileVisualStyle(MiuixIcons.File, neutral, tag)
                    }
                }
            }
        }
    }
}
