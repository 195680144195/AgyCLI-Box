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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.engine.ContainerFileDetails
import com.msls1441.agyclibox.engine.ContainerFileEntry
import com.msls1441.agyclibox.engine.ContainerFileManager
import com.msls1441.agyclibox.engine.FileOpenMode
import com.msls1441.agyclibox.engine.ProotCommandBuilder
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.model.ContainerStatus
import com.msls1441.agyclibox.model.CrossContainerShareConfig
import com.msls1441.agyclibox.ui.components.formatBytes
import com.msls1441.agyclibox.ui.theme.LocalGlassBlurEnabled
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BreadcrumbBar
import top.yukonga.miuix.kmp.basic.BreadcrumbItem
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ToolbarPosition
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.glass.rememberGlassSearchBarAlpha
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.AddFolder
import top.yukonga.miuix.kmp.icon.symbol.Audio
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Cut
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.HtmlViewer
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.MoveFile
import top.yukonga.miuix.kmp.icon.symbol.OpenWithOtherApp
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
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

/**
 * Pure Miuix HyperOS 4 container file browser using [GlassTopAppBar], [BreadcrumbBar],
 * [GlassScrollableTabRow], [GlassSearchOverlay], [GlassFloatingToolbar], [Card], [Checkbox],
 * [GlassBottomSheet], and [GlassDialog].
 */
@OptIn(ExperimentalScrollBarApi::class, ExperimentalFoundationApi::class)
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

    val blurEnabled = LocalGlassBlurEnabled.current
    val contentBackdrop = rememberGlassBackdrop()
    val pageBackdrop = rememberGlassBackdrop()
    val scrollBehavior = MiuixScrollBehavior()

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
    var showSearchOverlay by remember { mutableStateOf(false) }
    val searchBarAlpha = rememberGlassSearchBarAlpha(showSearchOverlay)

    // Multi-select & clipboard state
    var selectedGuestPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboard by remember { mutableStateOf<FileClipboardState?>(null) }

    // Dialog / sheet / viewer states
    var showContainerPicker by remember { mutableStateOf(false) }
    var showCreateMenuSheet by remember { mutableStateOf(false) }
    var showViewOptionsSheet by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }

    var selectedEntryForActions by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var lastSelectedEntryForActions by remember { mutableStateOf<ContainerFileEntry?>(null) }

    var renameTarget by remember { mutableStateOf<ContainerFileEntry?>(null) }
    var lastRenameTarget by remember { mutableStateOf<ContainerFileEntry?>(null) }

    var deleteTargets by remember { mutableStateOf<List<ContainerFileEntry>>(emptyList()) }
    var lastDeleteTargets by remember { mutableStateOf<List<ContainerFileEntry>>(emptyList()) }

    var detailsInfo by remember { mutableStateOf<ContainerFileDetails?>(null) }
    var lastDetailsInfo by remember { mutableStateOf<ContainerFileDetails?>(null) }

    var pendingExportEntry by remember { mutableStateOf<ContainerFileEntry?>(null) }

    var extensionlessPromptTarget by remember { mutableStateOf<Pair<ContainerConfig, ContainerFileEntry>?>(null) }
    var lastExtensionlessTarget by remember { mutableStateOf<Pair<ContainerConfig, ContainerFileEntry>?>(null) }

    SideEffect {
        selectedEntryForActions?.let { if (lastSelectedEntryForActions !== it) lastSelectedEntryForActions = it }
        renameTarget?.let { if (lastRenameTarget !== it) lastRenameTarget = it }
        if (deleteTargets.isNotEmpty() && lastDeleteTargets != deleteTargets) lastDeleteTargets = deleteTargets
        detailsInfo?.let { if (lastDetailsInfo !== it) lastDetailsInfo = it }
        extensionlessPromptTarget?.let { if (lastExtensionlessTarget !== it) lastExtensionlessTarget = it }
    }

    var activeEditor by remember { mutableStateOf<CodeEditorSession?>(null) }
    var lastRenderedEditor by remember { mutableStateOf<CodeEditorSession?>(null) }
    var activeHtmlViewer by remember { mutableStateOf<HtmlViewerSession?>(null) }
    var lastRenderedHtmlViewer by remember { mutableStateOf<HtmlViewerSession?>(null) }
    var activeImageViewer by remember { mutableStateOf<ImageViewerSession?>(null) }
    var lastRenderedImageViewer by remember { mutableStateOf<ImageViewerSession?>(null) }

    val anySheetOrDialogActive = showContainerPicker ||
        showCreateMenuSheet ||
        showViewOptionsSheet ||
        showCreateFolderDialog ||
        showCreateFileDialog ||
        selectedEntryForActions != null ||
        lastSelectedEntryForActions != null ||
        renameTarget != null ||
        lastRenameTarget != null ||
        deleteTargets.isNotEmpty() ||
        lastDeleteTargets.isNotEmpty() ||
        detailsInfo != null ||
        lastDetailsInfo != null ||
        extensionlessPromptTarget != null ||
        lastExtensionlessTarget != null
    var keepOverlayBackdrop by remember { mutableStateOf(false) }
    LaunchedEffect(anySheetOrDialogActive) {
        if (anySheetOrDialogActive) {
            keepOverlayBackdrop = true
        } else {
            delay(320L)
            keepOverlayBackdrop = false
        }
    }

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
        currentPath = nextPath
    }

    fun switchToContainer(nextContainerId: String) {
        val cid = currentContainer?.id
        if (cid != null) {
            directoryScrollCache["$cid:$currentPath"] =
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
        selectedContainerId = nextContainerId
        currentPath = "/root"
    }

    LaunchedEffect(activeEditor) {
        if (activeEditor != null) lastRenderedEditor = activeEditor
    }
    LaunchedEffect(activeHtmlViewer) {
        if (activeHtmlViewer != null) lastRenderedHtmlViewer = activeHtmlViewer
    }
    LaunchedEffect(activeImageViewer) {
        if (activeImageViewer != null) lastRenderedImageViewer = activeImageViewer
    }
    LaunchedEffect(currentContainer?.id, currentPath) {
        selectedGuestPaths = emptySet()
    }

    val displayedEntries = remember(entries, showHiddenFiles, sortOption) {
        entries
            .asSequence()
            .filter { showHiddenFiles || !it.name.startsWith(".") }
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

    val breadcrumbItems = remember(currentPath) {
        val segs = if (currentPath == "/") emptyList() else currentPath.trim('/').split('/')
        buildList {
            add(BreadcrumbItem(path = "/", text = "/"))
            segs.forEachIndexed { idx, seg ->
                add(BreadcrumbItem(path = "/" + segs.take(idx + 1).joinToString("/"), text = seg))
            }
        }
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
            try {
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
            } finally {
                isBusyOperation = false
            }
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

    BackHandler(enabled = activeEditor == null && activeHtmlViewer == null && activeImageViewer == null && !showSearchOverlay) {
        when {
            selectedGuestPaths.isNotEmpty() -> selectedGuestPaths = emptySet()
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
            if (selectedGuestPaths.isNotEmpty()) {
                val validPaths = list.mapTo(HashSet()) { it.guestPath }
                val pruned = selectedGuestPaths.filterTo(LinkedHashSet()) { it in validPaths }
                if (pruned.size != selectedGuestPaths.size) {
                    selectedGuestPaths = pruned
                }
            }
            val dirKey = "${target.id}:$currentPath"
            if (dirKey != lastLoadedDirKey) {
                lastLoadedDirKey = dirKey
                val visibleCount = if (showHiddenFiles) list.size else list.count { !it.name.startsWith(".") }
                val savedPos = directoryScrollCache[dirKey]
                val restoredScrolled = if (savedPos != null && visibleCount > 0) {
                    val safeIndex = savedPos.first.coerceIn(0, (visibleCount - 1).coerceAtLeast(0))
                    val safeOffset = savedPos.second.coerceAtLeast(0)
                    listState.scrollToItem(safeIndex, safeOffset)
                    safeIndex > 0 || safeOffset > 0
                } else {
                    listState.scrollToItem(0, 0)
                    false
                }
                // Sync GlassTopAppBar scrollBehavior after programmatic scrollToItem
                scrollBehavior.state.overscrollOffset = 0f
                if (!restoredScrolled) {
                    scrollBehavior.state.heightOffset = 0f
                    scrollBehavior.state.contentOffset = 0f
                } else if (scrollBehavior.state.heightOffsetLimit < 0f &&
                    scrollBehavior.state.heightOffsetLimit > -Float.MAX_VALUE / 2f
                ) {
                    scrollBehavior.state.heightOffset = scrollBehavior.state.heightOffsetLimit
                    scrollBehavior.state.contentOffset = scrollBehavior.state.heightOffsetLimit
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
            try {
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
                    if (res.isSuccess) successCount++ else failMessage = res.exceptionOrNull()?.message
                }
            } finally {
                isBusyOperation = false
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

    val inMultiSelect = selectedGuestPaths.isNotEmpty()
    val dateFormatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = searchBarAlpha.value }
                .then(if (pageBackdrop != null && (anySheetOrDialogActive || keepOverlayBackdrop)) Modifier.layerBackdrop(pageBackdrop) else Modifier),
            topBar = {
                GlassTopAppBar(
                    title = if (inMultiSelect) "已选 ${selectedGuestPaths.size} 项" else "容器文件",
                    subtitle = if (inMultiSelect) currentPath else "${currentContainer?.name ?: "未选择容器"} · ${displayedEntries.size} 项",
                    contentModifier = Modifier.glassSearchBarTransition(showSearchOverlay, blurEnabled) { 1f },
                    isContentScrolled = listState.canScrollBackward,
                    backdrop = contentBackdrop,
                    progressiveBlur = contentBackdrop != null,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        GlassIconButton(
                            onClick = {
                                if (inMultiSelect) selectedGuestPaths = emptySet() else onClose()
                            },
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(
                                    if (inMultiSelect) MiuixIcons.Symbol.Close1 else MiuixIcons.Symbol.ChevronBackward,
                                ),
                                contentDescription = if (inMultiSelect) "退出多选" else "返回",
                                modifier = Modifier.size(28.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    actions = {
                        if (inMultiSelect) {
                            val allSelected = displayedEntries.isNotEmpty() &&
                                displayedEntries.all { it.guestPath in selectedGuestPaths }
                            GlassIconButton(
                                onClick = {
                                    selectedGuestPaths = if (allSelected) {
                                        emptySet()
                                    } else {
                                        displayedEntries.map { it.guestPath }.toSet()
                                    }
                                },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.SelectAll),
                                    contentDescription = if (allSelected) "全不选" else "全选",
                                    modifier = Modifier.size(26.dp),
                                    tint = if (allSelected) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GlassIconButton(onClick = { showSearchOverlay = true }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                        contentDescription = "搜索",
                                        modifier = Modifier.size(26.dp),
                                        tint = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                                if (currentContainer != null) {
                                    GlassIconButton(onClick = { showCreateMenuSheet = true }) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                                            contentDescription = "新建或导入",
                                            modifier = Modifier.size(26.dp),
                                            tint = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                GlassIconButton(onClick = { showViewOptionsSheet = true }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Tune),
                                        contentDescription = "排序与显示",
                                        modifier = Modifier.size(26.dp),
                                        tint = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                                GlassIconButton(onClick = { refreshNonce++ }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                        contentDescription = "刷新",
                                        modifier = Modifier.size(26.dp),
                                        tint = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    },
                    bottomContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BreadcrumbBar(
                                items = breadcrumbItems,
                                onItemClick = { idx ->
                                    breadcrumbItems.getOrNull(idx)?.path?.let(::navigateToPath)
                                },
                                highlightIndex = breadcrumbItems.lastIndex,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (quickJumpChips.isNotEmpty()) {
                                val selectedQuickIdx = quickJumpChips.indices
                                    .filter { idx ->
                                        val target = quickJumpChips[idx].second
                                        currentPath == target ||
                                            (target != "/" && currentPath.startsWith("$target/"))
                                    }
                                    .maxByOrNull { quickJumpChips[it].second.length }
                                    ?: quickJumpChips.indexOfFirst { it.second == "/" }.coerceAtLeast(0)
                                GlassScrollableTabRow(
                                    tabs = quickJumpChips.map { it.first },
                                    selectedIndex = selectedQuickIdx,
                                    onSelect = { idx ->
                                        quickJumpChips.getOrNull(idx)?.second?.let(::navigateToPath)
                                    },
                                    backdrop = contentBackdrop,
                                    surfaceAlpha = if (listState.canScrollBackward) 1f else 0f,
                                    height = GlassTabRowDefaults.NeutralHeight,
                                    colors = GlassTabRowDefaults.neutralColors(),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    },
                )
            },
            floatingToolbar = {
                if (inMultiSelect && currentContainer != null) {
                    val selectedEntries = remember(entries, selectedGuestPaths) {
                        entries.filter { it.guestPath in selectedGuestPaths }
                    }
                    GlassFloatingToolbar(backdrop = contentBackdrop) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    val paths = selectedEntries.map { it.guestPath }
                                    selectedGuestPaths = emptySet()
                                    insertPathsAndReturn(paths)
                                },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Send),
                                    contentDescription = "填入路径到终端",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = { shareMultipleFiles(currentContainer, selectedEntries) },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Share),
                                    contentDescription = "分享",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = {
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
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                                    contentDescription = "复制",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = {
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
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Cut),
                                    contentDescription = "剪切",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val deletable = selectedEntries.filterNot { it.isMountPoint }
                                    if (deletable.isEmpty()) {
                                        Toast.makeText(context, "活动挂载点根目录不可删除", Toast.LENGTH_SHORT).show()
                                    } else {
                                        deleteTargets = deletable
                                    }
                                },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                    contentDescription = "删除",
                                    tint = MiuixTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                } else if (clipboard != null && currentContainer != null) {
                    val clip = clipboard!!
                    val opLabel = if (clip.op == ClipboardOp.COPY) "已复制" else "已剪切"
                    GlassFloatingToolbar(backdrop = contentBackdrop) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "$opLabel ${clip.entries.size} 项",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            IconButton(
                                onClick = { clipboard = null },
                                enabled = !isBusyOperation,
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                    contentDescription = "取消剪贴板",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                enabled = !isBusyOperation,
                                onClick = {
                                    scope.launch {
                                        isBusyOperation = true
                                        var ok = 0
                                        var lastErr: String? = null
                                        try {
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
                                        } finally {
                                            isBusyOperation = false
                                        }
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
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Paste),
                                    contentDescription = "粘贴到此目录",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            },
            floatingToolbarPosition = ToolbarPosition.BottomCenter,
        ) { innerPadding ->
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val toolbarClearance = if (inMultiSelect || clipboard != null) 88.dp else 24.dp
            val contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = maxOf(innerPadding.calculateBottomPadding(), navBottom) + toolbarClearance,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    overscrollEffect = null,
                    contentPadding = contentPadding,
                ) {
                    if (isLoading || isBusyOperation) {
                        item(key = "loading_indicator") {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                            )
                        }
                    }

                    val err = errorMessage
                    if (err != null) {
                        item(key = "error_card") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = "无法打开 $currentPath",
                                    summary = err,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (currentPath != "/") {
                                        TextButton(
                                            text = "返回上级",
                                            onClick = {
                                                navigateToPath(ContainerFileManager.parentGuestPath(currentPath))
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Button(
                                        onClick = { refreshNonce++ },
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("重试", style = MiuixTheme.textStyles.button)
                                    }
                                }
                            }
                        }
                    } else if (!isLoading && displayedEntries.isEmpty()) {
                        item(key = "empty_card") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = "目录为空",
                                    summary = "点击右上角 + 新建文件、新建文件夹或从手机导入；长按列表项可多选批量操作。",
                                )
                            }
                        }
                    } else {
                        val lastIdx = displayedEntries.lastIndex
                        itemsIndexed(
                            items = displayedEntries,
                            key = { _, it -> it.guestPath },
                        ) { index, entry ->
                            val isSelected = entry.guestPath in selectedGuestPaths
                            val timeText = remember(entry.lastModifiedMs) {
                                if (entry.lastModifiedMs > 0L) dateFormatter.format(Date(entry.lastModifiedMs)) else ""
                            }
                            val fileSymbol = remember(entry.name, entry.isDirectory) {
                                symbolForFileEntry(entry)
                            }
                            val metaSummary = buildString {
                                append(if (entry.isDirectory) "文件夹" else formatBytes(entry.sizeBytes))
                                if (entry.isMountPoint) append(" · 挂载")
                                if (entry.isSymlink) append(" · 链接")
                                if (timeText.isNotEmpty()) append(" · $timeText")
                                if (!entry.symlinkTarget.isNullOrBlank()) append(" → ${entry.symlinkTarget}")
                            }
                            val isFirst = index == 0
                            val isLast = index == lastIdx
                            val topRadius = if (isFirst) CardDefaults.CornerRadius else 0.dp
                            val bottomRadius = if (isLast) CardDefaults.CornerRadius else 0.dp
                            val rowColor = if (isSelected) {
                                MiuixTheme.colorScheme.tertiaryContainer
                            } else {
                                MiuixTheme.colorScheme.surfaceContainer
                            }
                            val seamBleed = if (!isLast && bottomRadius == 0.dp && rowColor.alpha == 1f) {
                                Modifier.drawBehind {
                                    val bleedTop = (size.height - 2f).coerceAtLeast(0f)
                                    drawRect(
                                        color = rowColor,
                                        topLeft = Offset(0f, bleedTop),
                                        size = Size(size.width, size.height - bleedTop + 2f),
                                    )
                                }
                            } else {
                                Modifier
                            }
                            val bgModifier = if (topRadius == 0.dp && bottomRadius == 0.dp) {
                                Modifier.background(rowColor)
                            } else {
                                Modifier.squircleSurface(rowColor, topRadius, topRadius, bottomRadius, bottomRadius)
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(seamBleed)
                                    .then(bgModifier)
                                    .combinedClickable(
                                        onClick = {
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
                                        onLongClick = {
                                            selectedGuestPaths = if (isSelected) {
                                                selectedGuestPaths - entry.guestPath
                                            } else {
                                                selectedGuestPaths + entry.guestPath
                                            }
                                        },
                                    ),
                            ) {
                                BasicComponent(
                                    title = entry.name,
                                    summary = metaSummary,
                                    startAction = {
                                        Icon(
                                            painter = rememberSymbolPainter(fileSymbol),
                                            contentDescription = null,
                                            tint = if (entry.isDirectory || isSelected) {
                                                MiuixTheme.colorScheme.primary
                                            } else {
                                                MiuixTheme.colorScheme.onSurfaceVariantActions
                                            },
                                            modifier = Modifier
                                                .padding(end = 12.dp)
                                                .size(24.dp),
                                        )
                                    },
                                    endActions = {
                                        if (inMultiSelect) {
                                            Checkbox(
                                                state = ToggleableState(isSelected),
                                                onClick = {
                                                    selectedGuestPaths = if (isSelected) {
                                                        selectedGuestPaths - entry.guestPath
                                                    } else {
                                                        selectedGuestPaths + entry.guestPath
                                                    }
                                                },
                                            )
                                        } else {
                                            IconButton(onClick = { selectedEntryForActions = entry }) {
                                                Icon(
                                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                                                    contentDescription = "更多操作",
                                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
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

        // Native HyperOS 4 GlassSearchOverlay for current directory
        val searchListState = rememberLazyListState()
        var searchSnapshotEntries by remember { mutableStateOf<List<ContainerFileEntry>>(emptyList()) }
        SideEffect {
            if (showSearchOverlay && searchSnapshotEntries != displayedEntries) {
                searchSnapshotEntries = displayedEntries
            }
        }
        val searchTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
            GlassSearchOverlayDefaults.BarHeight +
            GlassSearchOverlayDefaults.VerticalPadding * 2 +
            16.dp
        val searchBottomInset = WindowInsets.navigationBars
            .exclude(WindowInsets.ime)
            .asPaddingValues()
            .calculateBottomPadding() + 24.dp
        GlassSearchOverlay(
            expanded = showSearchOverlay,
            onDismissRequest = { showSearchOverlay = false },
            scrollMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding + 16.dp,
            label = "筛选当前目录中的文件或文件夹...",
            blurEnabled = blurEnabled,
            scrollOffset = {
                when {
                    searchListState.layoutInfo.totalItemsCount == 0 -> 0f
                    searchListState.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
                    else -> searchListState.firstVisibleItemScrollOffset.toFloat()
                }
            },
        ) { query ->
            val trimmed = query.trim()
            val sourceEntries = if (showSearchOverlay) displayedEntries else searchSnapshotEntries
            val results = remember(sourceEntries, trimmed) {
                if (trimmed.isEmpty()) sourceEntries
                else sourceEntries.filter { it.name.contains(trimmed, ignoreCase = true) }
            }
            LaunchedEffect(showSearchOverlay, trimmed) {
                if (searchListState.firstVisibleItemIndex != 0 || searchListState.firstVisibleItemScrollOffset != 0) {
                    searchListState.scrollToItem(0)
                }
            }
            LazyColumn(
                state = searchListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = searchTopInset,
                    bottom = searchBottomInset,
                ),
            ) {
                if (results.isEmpty()) {
                    item(key = "search_empty") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = "未找到匹配项",
                                summary = "当前目录中没有包含「$trimmed」的文件或文件夹",
                            )
                        }
                    }
                } else {
                    val lastSearchIdx = results.lastIndex
                    itemsIndexed(results, key = { _, it -> it.guestPath }) { idx, entry ->
                        val fileSymbol = remember(entry.name, entry.isDirectory) {
                            symbolForFileEntry(entry)
                        }
                        val isFirst = idx == 0
                        val isLast = idx == lastSearchIdx
                        val topRadius = if (isFirst) CardDefaults.CornerRadius else 0.dp
                        val bottomRadius = if (isLast) CardDefaults.CornerRadius else 0.dp
                        val rowColor = MiuixTheme.colorScheme.surfaceContainer
                        val seamBleed = if (!isLast && bottomRadius == 0.dp && rowColor.alpha == 1f) {
                            Modifier.drawBehind {
                                val bleedTop = (size.height - 2f).coerceAtLeast(0f)
                                drawRect(
                                    color = rowColor,
                                    topLeft = Offset(0f, bleedTop),
                                    size = Size(size.width, size.height - bleedTop + 2f),
                                )
                            }
                        } else {
                            Modifier
                        }
                        val bgModifier = if (topRadius == 0.dp && bottomRadius == 0.dp) {
                            Modifier.background(rowColor)
                        } else {
                            Modifier.squircleSurface(rowColor, topRadius, topRadius, bottomRadius, bottomRadius)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(seamBleed)
                                .then(bgModifier),
                        ) {
                            BasicComponent(
                                title = entry.name,
                                summary = if (entry.isDirectory) "文件夹" else formatBytes(entry.sizeBytes),
                                startAction = {
                                    Icon(
                                        painter = rememberSymbolPainter(fileSymbol),
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantActions
                                        },
                                        modifier = Modifier.padding(end = 12.dp).size(24.dp),
                                    )
                                },
                                onClick = {
                                    searchSnapshotEntries = results
                                    showSearchOverlay = false
                                    currentContainer?.let { openEntryDirectly(it, entry) }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Full-screen Code / Markdown Editor Overlay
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
                        if (res.isSuccess) refreshNonce++
                        res
                    },
                    onInsertPath = {
                        activeEditor = null
                        onInsertPathsToTerminal(session.container.id, listOf(session.entry.guestPath))
                    },
                    onOpenExternal = {
                        openExternalWithChooser(session.container, session.entry, forceChooser = true)
                    },
                    onShare = { shareFile(session.container, session.entry) },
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

        // Full-screen HTML Viewer Overlay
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

        // Full-screen Image Viewer Overlay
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

    // =============================================================================================
    // GlassBottomSheet & GlassDialog Overlays (always composed for native HyperOS 4 motion)
    // =============================================================================================

    // 1. Extensionless file type chooser GlassBottomSheet
    val extTarget = extensionlessPromptTarget ?: lastExtensionlessTarget
    GlassBottomSheet(
        show = extensionlessPromptTarget != null,
        backdrop = pageBackdrop,
        title = extTarget?.let { "选择打开方式 · ${it.second.name}" },
        onDismissRequest = { extensionlessPromptTarget = null },
        onDismissFinished = {
            if (extensionlessPromptTarget == null) lastExtensionlessTarget = null
        },
    ) { innerPadding ->
        if (extTarget != null) {
            val (container, entry) = extTarget
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "文本",
                        summary = "使用内置文本 / 代码编辑器查看或编辑",
                        startAction = {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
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
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Image),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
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
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Video),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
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
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Audio),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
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
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.OpenWithOtherApp),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            )
                        },
                        onClick = {
                            extensionlessPromptTarget = null
                            openExternalWithChooser(container, entry, forceChooser = true, mimeTypeOverride = "*/*")
                        },
                    )
                }
                GlassDialogButton(
                    onClick = { extensionlessPromptTarget = null },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 2. Create / Import Menu GlassBottomSheet
    GlassBottomSheet(
        show = showCreateMenuSheet && currentContainer != null,
        backdrop = pageBackdrop,
        title = "新建与导入",
        onDismissRequest = { showCreateMenuSheet = false },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "新建文件",
                    summary = "在 $currentPath 创建空白脚本、配置文件或文本并打开编辑",
                    startAction = {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.File),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                        )
                    },
                    onClick = {
                        showCreateMenuSheet = false
                        showCreateFileDialog = true
                    },
                )
                ArrowPreference(
                    title = "新建文件夹",
                    summary = "在 $currentPath 创建子文件夹",
                    startAction = {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.AddFolder),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                        )
                    },
                    onClick = {
                        showCreateMenuSheet = false
                        showCreateFolderDialog = true
                    },
                )
                ArrowPreference(
                    title = "从手机导入文件",
                    summary = "选择手机里的图片、代码或文档导入到此目录",
                    startAction = {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Import),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp).size(22.dp),
                        )
                    },
                    onClick = {
                        showCreateMenuSheet = false
                        multiImportLauncher.launch(arrayOf("*/*"))
                    },
                )
            }
            GlassDialogButton(
                onClick = { showCreateMenuSheet = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("取消", style = MiuixTheme.textStyles.button)
            }
        }
    }

    // 3. View & Sort Options GlassBottomSheet
    GlassBottomSheet(
        show = showViewOptionsSheet,
        backdrop = pageBackdrop,
        title = "排序与显示选项",
        onDismissRequest = { showViewOptionsSheet = false },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallTitle(text = "排序方式（文件夹始终置顶）")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                FileSortOption.entries.forEach { opt ->
                    RadioButtonPreference(
                        title = opt.label,
                        selected = opt == sortOption,
                        onClick = {
                            sortOptionName = opt.name
                            showViewOptionsSheet = false
                        },
                    )
                }
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = showHiddenFiles,
                    onCheckedChange = { showHiddenFiles = it },
                    title = "显示隐藏文件 (点文件)",
                    summary = "如 .gemini、.bashrc、.gitignore 等",
                )
                ArrowPreference(
                    title = "切换浏览容器",
                    summary = "当前：${currentContainer?.name ?: "无容器"}",
                    onClick = {
                        showViewOptionsSheet = false
                        showContainerPicker = true
                    },
                )
            }
            GlassDialogButton(
                onClick = { showViewOptionsSheet = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("关闭", style = MiuixTheme.textStyles.button)
            }
        }
    }

    // 4. Container Switcher GlassBottomSheet
    GlassBottomSheet(
        show = showContainerPicker,
        backdrop = pageBackdrop,
        title = "选择要浏览的容器",
        onDismissRequest = { showContainerPicker = false },
    ) { innerPadding ->
        val list = if (installedContainers.isNotEmpty()) installedContainers else containers
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                list.forEach { container ->
                    RadioButtonPreference(
                        title = container.name,
                        summary = container.installProfile.displayName,
                        selected = container.id == currentContainer?.id,
                        onClick = {
                            switchToContainer(container.id)
                            showContainerPicker = false
                        },
                    )
                }
            }
            GlassDialogButton(
                onClick = { showContainerPicker = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("关闭", style = MiuixTheme.textStyles.button)
            }
        }
    }

    // 5. Create File GlassDialog
    val createFileNameState = rememberTextFieldState("")
    var createFileErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showCreateFileDialog) {
        if (showCreateFileDialog) {
            createFileNameState.edit { replace(0, length, "") }
            createFileErr = null
        }
    }
    GlassDialog(
        show = showCreateFileDialog && currentContainer != null,
        backdrop = pageBackdrop,
        title = "新建文件",
        summary = "目标目录：$currentPath",
        onDismissRequest = { showCreateFileDialog = false },
    ) {
        val targetContainer = currentContainer
        if (targetContainer != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    state = createFileNameState,
                    label = "文件名称（例如 notes.md / test.sh）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                createFileErr?.let { err ->
                    Text(
                        text = err,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { showCreateFileDialog = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val name = createFileNameState.text.toString().trim()
                            if (name.isEmpty()) {
                                createFileErr = "请输入文件名称"
                                return@GlassDialogButton
                            }
                            scope.launch {
                                ContainerFileManager.createFile(
                                    context = context,
                                    container = targetContainer,
                                    parentGuestPath = currentPath,
                                    fileName = name,
                                    extraMounts = extraMounts,
                                ).onSuccess { created ->
                                    showCreateFileDialog = false
                                    refreshNonce++
                                    openTextEditor(targetContainer, created)
                                }.onFailure { err ->
                                    createFileErr = err.message ?: "创建失败"
                                }
                            }
                        },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("创建并编辑", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 6. Create Folder GlassDialog
    val createFolderState = rememberTextFieldState("")
    var createFolderErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showCreateFolderDialog) {
        if (showCreateFolderDialog) {
            createFolderState.edit { replace(0, length, "") }
            createFolderErr = null
        }
    }
    GlassDialog(
        show = showCreateFolderDialog && currentContainer != null,
        backdrop = pageBackdrop,
        title = "新建文件夹",
        summary = "目标目录：$currentPath",
        onDismissRequest = { showCreateFolderDialog = false },
    ) {
        val targetContainer = currentContainer
        if (targetContainer != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    state = createFolderState,
                    label = "文件夹名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                createFolderErr?.let { err ->
                    Text(
                        text = err,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { showCreateFolderDialog = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val name = createFolderState.text.toString().trim()
                            if (name.isEmpty()) {
                                createFolderErr = "请输入文件夹名称"
                                return@GlassDialogButton
                            }
                            scope.launch {
                                ContainerFileManager.createDirectory(
                                    context = context,
                                    container = targetContainer,
                                    parentGuestPath = currentPath,
                                    folderName = name,
                                    extraMounts = extraMounts,
                                ).onSuccess {
                                    showCreateFolderDialog = false
                                    refreshNonce++
                                }.onFailure { err ->
                                    createFolderErr = err.message ?: "创建失败"
                                }
                            }
                        },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("创建", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 7. File / Directory Actions GlassBottomSheet
    val actionEntry = selectedEntryForActions ?: lastSelectedEntryForActions
    GlassBottomSheet(
        show = selectedEntryForActions != null && currentContainer != null,
        backdrop = pageBackdrop,
        title = actionEntry?.name,
        onDismissRequest = { selectedEntryForActions = null },
        onDismissFinished = {
            if (selectedEntryForActions == null) lastSelectedEntryForActions = null
        },
    ) { innerPadding ->
        val targetContainer = currentContainer
        if (actionEntry != null && targetContainer != null) {
            val openMode = remember(actionEntry.name) { ContainerFileManager.classifyFileOpenMode(actionEntry.name) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "填入路径到终端",
                        summary = actionEntry.guestPath,
                        startAction = {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Send),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            )
                        },
                        onClick = {
                            selectedEntryForActions = null
                            insertPathsAndReturn(listOf(actionEntry.guestPath))
                        },
                    )

                    if (!actionEntry.isDirectory) {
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
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.File),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                openEntryDirectly(targetContainer, actionEntry)
                            },
                        )
                        if (openMode == FileOpenMode.HTML) {
                            ArrowPreference(
                                title = "编辑 HTML 源码",
                                summary = "在内置代码编辑器中直接修改",
                                startAction = {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    openTextEditor(targetContainer, actionEntry)
                                },
                            )
                        } else if (openMode != FileOpenMode.TEXT) {
                            ArrowPreference(
                                title = "以文本查看 / 编辑",
                                summary = "强制以 UTF-8 文本模式打开",
                                startAction = {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                    )
                                },
                                onClick = {
                                    selectedEntryForActions = null
                                    openTextEditor(targetContainer, actionEntry)
                                },
                            )
                        }
                        ArrowPreference(
                            title = "分享文件",
                            summary = "通过系统分享面板发送给其他应用",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Share),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                shareFile(targetContainer, actionEntry)
                            },
                        )
                        ArrowPreference(
                            title = "用其他应用打开",
                            summary = "通过系统应用选择器打开",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.OpenWithOtherApp),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                openExternalWithChooser(targetContainer, actionEntry, forceChooser = true)
                            },
                        )
                    }

                    ArrowPreference(
                        title = "复制路径",
                        summary = actionEntry.guestPath,
                        startAction = {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            )
                        },
                        onClick = {
                            selectedEntryForActions = null
                            copyTextToClipboard("Container Path", actionEntry.guestPath, "已复制路径：${actionEntry.guestPath}")
                        },
                    )
                    ArrowPreference(
                        title = "复制",
                        summary = "复制到其他目录或其他容器",
                        startAction = {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            )
                        },
                        onClick = {
                            selectedEntryForActions = null
                            clipboard = FileClipboardState(
                                op = ClipboardOp.COPY,
                                sourceContainer = targetContainer,
                                entries = listOf(actionEntry),
                            )
                            Toast.makeText(context, "已复制「${actionEntry.name}」，前往目标目录粘贴", Toast.LENGTH_SHORT).show()
                        },
                    )

                    if (!actionEntry.isMountPoint) {
                        ArrowPreference(
                            title = "剪切 / 移动",
                            summary = "移动到其他目录或其他容器",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.MoveFile),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                clipboard = FileClipboardState(
                                    op = ClipboardOp.CUT,
                                    sourceContainer = targetContainer,
                                    entries = listOf(actionEntry),
                                )
                                Toast.makeText(context, "已剪切「${actionEntry.name}」，前往目标目录粘贴", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }

                    if (!actionEntry.isDirectory) {
                        ArrowPreference(
                            title = "导出到手机 (另存为)",
                            summary = "通过系统文件选择器保存到手机任意目录",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                pendingExportEntry = actionEntry
                                exportCreateLauncher.launch(actionEntry.name)
                            },
                        )
                        ArrowPreference(
                            title = "快速导出到 agycli 共享目录",
                            summary = "复制到手机 Download/agycli",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Folder),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                scope.launch {
                                    ContainerFileManager.quickExportToSharedDir(
                                        context = context,
                                        container = targetContainer,
                                        sourceGuestPath = actionEntry.guestPath,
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
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Info),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
                            )
                        },
                        onClick = {
                            selectedEntryForActions = null
                            scope.launch {
                                ContainerFileManager.getEntryDetails(
                                    context = context,
                                    container = targetContainer,
                                    guestPath = actionEntry.guestPath,
                                    extraMounts = extraMounts,
                                ).onSuccess { details ->
                                    detailsInfo = details
                                }.onFailure { err ->
                                    Toast.makeText(context, "读取属性失败：${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )

                    if (!actionEntry.isMountPoint) {
                        ArrowPreference(
                            title = "重命名",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                renameTarget = actionEntry
                            },
                        )
                        ArrowPreference(
                            title = "删除",
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.error,
                                    modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                )
                            },
                            onClick = {
                                selectedEntryForActions = null
                                deleteTargets = listOf(actionEntry)
                            },
                        )
                    }
                }
                GlassDialogButton(
                    onClick = { selectedEntryForActions = null },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 8. Properties Details GlassDialog
    val details = detailsInfo ?: lastDetailsInfo
    GlassDialog(
        show = detailsInfo != null,
        backdrop = pageBackdrop,
        title = "属性详情",
        summary = details?.entry?.name,
        onDismissRequest = { detailsInfo = null },
        onDismissFinished = {
            if (detailsInfo == null) lastDetailsInfo = null
        },
    ) {
        if (details != null) {
            val fullDateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
            val modTime = if (details.entry.lastModifiedMs > 0L) {
                fullDateFormatter.format(Date(details.entry.lastModifiedMs))
            } else {
                "未知"
            }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(title = "容器内路径", summary = details.entry.guestPath)
                    BasicComponent(
                        title = "类型",
                        summary = if (details.entry.isDirectory) "文件夹" else details.mimeType,
                    )
                    BasicComponent(
                        title = "大小",
                        summary = if (details.entry.isDirectory) {
                            details.childCount?.let { "$it 个直接子项" } ?: "目录"
                        } else {
                            "${formatBytes(details.entry.sizeBytes)} (${details.entry.sizeBytes} B)"
                        },
                    )
                    BasicComponent(title = "权限", summary = details.permissions)
                    BasicComponent(title = "修改时间", summary = modTime)
                    details.entry.symlinkTarget?.let { target ->
                        BasicComponent(title = "符号链接目标", summary = target)
                    }
                    BasicComponent(title = "宿主机路径", summary = details.hostPath)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = {
                            copyTextToClipboard("Container Path", details.entry.guestPath, "已复制容器路径")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("复制路径", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = { detailsInfo = null },
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("关闭", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 9. Rename GlassDialog
    val renameEntry = renameTarget ?: lastRenameTarget
    val renameState = rememberTextFieldState("")
    var renameErr by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(renameTarget?.guestPath) {
        val target = renameTarget ?: return@LaunchedEffect
        renameState.edit { replace(0, length, target.name) }
        renameErr = null
    }
    GlassDialog(
        show = renameTarget != null && currentContainer != null,
        backdrop = pageBackdrop,
        title = renameEntry?.let { "重命名「${it.name}」" },
        onDismissRequest = { renameTarget = null },
        onDismissFinished = {
            if (renameTarget == null) lastRenameTarget = null
        },
    ) {
        val targetContainer = currentContainer
        if (renameEntry != null && targetContainer != null) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    state = renameState,
                    label = "新名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                renameErr?.let { err ->
                    Text(
                        text = err,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassDialogButton(
                        onClick = { renameTarget = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", style = MiuixTheme.textStyles.button)
                    }
                    GlassDialogButton(
                        onClick = {
                            val nextName = renameState.text.toString().trim()
                            if (nextName.isEmpty()) {
                                renameErr = "名称不能为空"
                                return@GlassDialogButton
                            }
                            if (nextName == renameEntry.name) {
                                renameTarget = null
                                return@GlassDialogButton
                            }
                            scope.launch {
                                ContainerFileManager.renameEntry(
                                    context = context,
                                    container = targetContainer,
                                    guestPath = renameEntry.guestPath,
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
                        role = GlassDialogButtonRole.Primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("保存", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        }
    }

    // 10. Single or Batch Delete Confirmation GlassDialog
    val delList = deleteTargets.ifEmpty { lastDeleteTargets }
    val delTitle = when (delList.size) {
        0 -> null
        1 -> "确认删除「${delList.first().name}」？"
        else -> "确认批量删除 ${delList.size} 项？"
    }
    val delSummary = when (delList.size) {
        0 -> null
        1 -> {
            val single = delList.first()
            if (single.isDirectory) "将递归删除该文件夹及内部全部内容：${single.guestPath}"
            else "将永久删除文件：${single.guestPath}"
        }
        else -> "将永久删除所选 ${delList.size} 个文件/文件夹（含子目录内容），操作不可撤销。"
    }
    GlassDialog(
        show = deleteTargets.isNotEmpty() && currentContainer != null,
        backdrop = pageBackdrop,
        title = delTitle,
        summary = delSummary,
        onDismissRequest = { deleteTargets = emptyList() },
        onDismissFinished = {
            if (deleteTargets.isEmpty()) lastDeleteTargets = emptyList()
        },
    ) {
        val targetContainer = currentContainer
        if (delList.isNotEmpty() && targetContainer != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassDialogButton(
                    onClick = { deleteTargets = emptyList() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = {
                        val targets = delList.toList()
                        deleteTargets = emptyList()
                        scope.launch {
                            isBusyOperation = true
                            var deleted = 0
                            var lastErr: String? = null
                            for (item in targets) {
                                val res = ContainerFileManager.deleteEntry(
                                    context = context,
                                    container = targetContainer,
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
                    role = GlassDialogButtonRole.Destructive,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("确认删除", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

private fun symbolForFileEntry(entry: ContainerFileEntry): VariableSymbol {
    if (entry.isDirectory) return MiuixIcons.Symbol.Folder
    val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (ext) {
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" -> MiuixIcons.Symbol.Image
        "mp4", "mkv", "webm", "mov" -> MiuixIcons.Symbol.Video
        "mp3", "wav", "flac", "ogg", "m4a" -> MiuixIcons.Symbol.Audio
        "html", "htm" -> MiuixIcons.Symbol.HtmlViewer
        "zip", "tar", "gz", "xz", "bz2", "7z", "rar", "apk" -> MiuixIcons.Symbol.Layers
        "json", "yaml", "yml", "toml", "xml", "ini", "conf", "env", "properties" -> MiuixIcons.Symbol.Tune
        "sh", "bash", "zsh", "py", "kt", "kts", "java", "js", "ts", "tsx", "jsx", "go", "rs", "c", "cpp", "h" -> MiuixIcons.Symbol.Edit
        "md", "txt", "log", "csv", "pdf" -> MiuixIcons.Symbol.Document
        else -> MiuixIcons.Symbol.File
    }
}
